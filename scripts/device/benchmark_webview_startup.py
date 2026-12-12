#!/usr/bin/env python3
import argparse
import http.server
import json
from pathlib import Path
import queue
import re
import statistics
import subprocess
import threading
import time
from urllib.parse import parse_qs, urlsplit


PORT = 18767
PAGE = b"""<!doctype html><meta name="viewport" content="width=device-width, initial-scale=1">
<title>Cold start fixture</title><style>main{margin:2rem}button{font-size:20px}</style>
<main><h1>Cold start fixture</h1><button id="action">Ready to tap</button></main>
<script>
const metricsOrigin = ''
const report = path => {
  if (location.protocol === 'file:') console.info('WTA_STARTUP ' + path)
  else fetch(metricsOrigin + path, {cache:'no-store', mode:'no-cors'})
}
const action = document.querySelector('#action')
action.onclick = () => { action.textContent = 'Clicked' }
let reportPaint
const paint = new Promise(resolve => {
  reportPaint = resolve
  if (!PerformanceObserver.supportedEntryTypes.includes('paint')) return
  new PerformanceObserver((entries, observer) => {
    const firstContent = entries.getEntriesByName('first-contentful-paint')[0]
    if (!firstContent) return
    observer.disconnect()
    resolve(firstContent.startTime)
  }).observe({type:'paint', buffered:true})
})
requestAnimationFrame(() => requestAnimationFrame(() => {
  action.click()
  const ready = performance.now()
  const clicked = action.textContent === 'Clicked'
  report('/ready?t=' + ready + '&clicked=' + (clicked ? '1' : '0'))
  setTimeout(() => reportPaint(-1), 1500)
  paint.then(t => report('/paint?t=' + t))
}))
</script>"""


class FixtureHandler(http.server.BaseHTTPRequestHandler):
    def log_message(self, *_):
        pass

    def do_GET(self):
        route = urlsplit(self.path)
        if route.path == "/":
            self.server.events.put(("request", time.monotonic(), {}))
            self.send_response(200)
            self.send_header("Content-Type", "text/html; charset=utf-8")
            self.send_header("Content-Length", str(len(PAGE)))
            self.send_header("Cache-Control", "no-store")
            self.end_headers()
            self.wfile.write(PAGE)
        elif route.path in ("/ready", "/paint"):
            self.server.events.put((route.path[1:], time.monotonic(), parse_qs(route.query)))
            self.send_response(204)
            self.end_headers()
        else:
            self.send_error(404)


def adb(device, *args):
    return subprocess.check_output([*device, *args], text=True, timeout=30).strip()


def find_launcher(device, package):
    output = adb(device, "shell", "cmd", "package", "resolve-activity", "--brief",
                 "-a", "android.intent.action.MAIN", "-c", "android.intent.category.LAUNCHER", "-p", package)
    component = output.splitlines()[-1] if output else ""
    if not component.startswith(package + "/"):
        raise RuntimeError(f"No launcher found for {package}: {output}")
    return component


def collect_page_metrics(events, started, packaged):
    deadline = time.monotonic() + 15
    observed = {}
    required = {"ready", "paint"} if packaged else {"request", "ready", "paint"}
    while not required.issubset(observed):
        try:
            event, at, data = events.get(timeout=max(0, deadline - time.monotonic()))
        except queue.Empty as error:
            raise RuntimeError("Test page did not report readiness and paint. Verify the APK opens the fixture URL.") from error
        observed.setdefault(event, (at, data))
    request = observed.get("request")
    ready, interaction = observed["ready"]
    if interaction.get("clicked") != ["1"]:
        raise RuntimeError("Test page button handler did not run")
    paint, paint_data = observed["paint"]
    paint_ms = float(paint_data["t"][0])
    return {
        "first_request_ms": round(1000 * (request[0] - started), 1) if request else None,
        "first_content_ms": round(1000 * (paint - started), 1) if paint_ms >= 0 else None,
        "ready_ms": round(1000 * (ready - started), 1),
        "page_fcp_ms": round(paint_ms, 1) if paint_ms >= 0 else None,
        "page_ready_ms": round(float(interaction["t"][0]), 1),
    }


def measure(device, events, package, component, packaged):
    adb(device, "shell", "am", "force-stop", package)
    adb(device, "shell", "input", "keyevent", "KEYCODE_HOME")
    time.sleep(0.6)
    while not events.empty():
        events.get_nowait()

    started = time.monotonic()
    try:
        output = adb(device, "shell", "am", "start", "-W", "-n", component,
                     "-a", "android.intent.action.MAIN", "-c", "android.intent.category.LAUNCHER")
        ttid = re.search(r"TotalTime:\s*(\d+)", output)
        launch_state = re.search(r"LaunchState:\s*(\w+)", output)
        if "Status: ok" not in output or ttid is None or (launch_state and launch_state[1] != "COLD"):
            raise RuntimeError(f"Expected a cold start of {package}: {output}")
        return {"ttid_ms": int(ttid[1]), **collect_page_metrics(events, started, packaged)}
    finally:
        adb(device, "shell", "am", "force-stop", package)


def main():
    parser = argparse.ArgumentParser(
        description=f"Compare cold launches using a test page at http://127.0.0.1:{PORT}/ or bundled in the APK.",
        epilog="Pass dedicated benchmark packages. Each launch force-stops the package and then opens its launcher activity.",
    )
    parser.add_argument("packages", nargs="*")
    parser.add_argument("--serial", help="ADB device serial. Defaults to the single connected device.")
    parser.add_argument("--iterations", type=int, default=15)
    modes = parser.add_mutually_exclusive_group()
    modes.add_argument("--packaged", action="store_true", help="Measure APKs serving the bundled test page over local HTTP.")
    modes.add_argument("--write-fixture", type=Path, help="Write the HTML entry page for a packaged benchmark.")
    args = parser.parse_args()
    if args.write_fixture:
        if args.packages:
            parser.error("Writing the fixture does not take package names")
        origin = f"const metricsOrigin = 'http:' + '//127.0.0.1:{PORT}'".encode()
        page = PAGE.replace(b"const metricsOrigin = ''", origin)
        with args.write_fixture.open("xb") as fixture:
            fixture.write(page)
        return
    if not args.packages or args.iterations < 1 or len(set(args.packages)) != len(args.packages):
        parser.error("Use a positive iteration count and distinct package names")
    if any(not re.fullmatch(r"[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+", package) for package in args.packages):
        parser.error("Supply Android application IDs for the benchmark packages")

    device = ["adb", "-s", args.serial] if args.serial else ["adb"]
    endpoint = f"tcp:{PORT}"
    launchers = {package: find_launcher(device, package) for package in args.packages}
    samples = {package: [] for package in args.packages}
    provider = re.search(r"Current WebView package \(name, version\): (.+)", adb(device, "shell", "dumpsys", "webviewupdate"))
    print(json.dumps({"device": {
        "model": adb(device, "shell", "getprop", "ro.product.model"),
        "sdk": adb(device, "shell", "getprop", "ro.build.version.sdk"),
        "webview_provider": provider[1] if provider else None,
    }, "iterations_per_package": args.iterations}), flush=True)
    with http.server.ThreadingHTTPServer(("127.0.0.1", PORT), FixtureHandler) as server:
        server.events = queue.Queue()
        adb(device, "reverse", "--no-rebind", endpoint, endpoint)
        server_thread = threading.Thread(target=server.serve_forever, daemon=True)
        server_thread.start()
        try:
            for package, component in launchers.items():
                measure(device, server.events, package, component, args.packaged)

            packages = args.packages
            for iteration in range(args.iterations):
                offset = iteration % len(packages)
                for package in packages[offset:] + packages[:offset]:
                    result = measure(device, server.events, package, launchers[package], args.packaged)
                    samples[package].append(result)
                    print(json.dumps({"package": package, "iteration": iteration + 1, **result}), flush=True)
        finally:
            try:
                adb(device, "reverse", "--remove", endpoint)
            finally:
                server.shutdown()
                server_thread.join()

    for package, runs in samples.items():
        medians = {}
        for metric in runs[0]:
            values = [run[metric] for run in runs if run[metric] is not None]
            medians[metric] = round(statistics.median(values), 1) if values else None
        print(json.dumps({"package": package, "median": medians}))


if __name__ == "__main__":
    main()
