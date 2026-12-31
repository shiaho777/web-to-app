import argparse
import hashlib
import http.server
import os
import pathlib
import re
import subprocess
import tempfile
import threading
import time
import urllib.parse
import uuid
import xml.etree.ElementTree as ET

port = 18215
payload = bytes(range(256)) * 2401
prefix = "wta-" + uuid.uuid4().hex[:8]
requests = []
agents = {}
fixture = "com.webtoapp.core.apkbuilder.BrowserDownloadExportTest"
runner = "com.webtoapp.test/androidx.test.runner.AndroidJUnitRunner"


class Server(http.server.BaseHTTPRequestHandler):
    def reply(self, status, body, headers):
        self.send_response(status)
        for key, value in headers.items():
            self.send_header(key, value)
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        if not self.path.startswith("/page/") or self.path.endswith("/other"):
            if self.path.startswith("/export/"):
                requests.append(("GET", self.path))
            self.reply(403, b"", {})
            return
        label = self.path.split("/")[-1]
        agents[label] = self.headers.get("User-Agent", "")
        html = """<!doctype html><meta name="viewport" content="width=device-width">
        <title>Download fixture</title><h1>Export</h1>
        <script>
        setTimeout(() => {
            const form = document.createElement('form');
            form.method = 'post';
            form.action = '/export/LABEL';
            form.innerHTML = '<input type="hidden" name="key" value="a+b &amp; ="><input type="hidden" name="key" value="2">';
            document.body.appendChild(form);
            form.submit();
            form.remove();
        }, 1200);
        </script>""".replace("LABEL", label)
        self.reply(200, html.encode(), {"Content-Type": "text/html", "Set-Cookie": "fixture=yes; Path=/; HttpOnly"})

    def do_POST(self):
        requests.append(("POST", self.path))
        body = self.rfile.read(int(self.headers["Content-Length"]))
        if urllib.parse.parse_qsl(body.decode()) != [("key", "a+b & ="), ("key", "2")] or "fixture=yes" not in self.headers.get("Cookie", ""):
            self.reply(403, b"", {})
            return
        name = prefix + "-" + self.path.split("/")[-1] + ".tar.gz"
        self.reply(200, payload, {"Content-Type": "application/octet-stream",
                                  "Content-Disposition": 'attachment; filename="' + name + '"'})


def adb(*args, binary=False):
    result = subprocess.check_output(["adb", *args], timeout=240)
    return result if binary else result.decode().strip()


def instrument(method, engine, *args):
    return ["adb", "shell", "am", "instrument", "-w", "-e", "class", fixture + "#" + method,
            "-e", "downloadFixture", engine, *args, runner]


def save_dialog(name):
    xml = adb("exec-out", "uiautomator", "dump", "/dev/tty")
    if name not in xml or "</hierarchy>" not in xml:
        return False
    for node in ET.fromstring(xml[:xml.index("</hierarchy>") + 12]).iter("node"):
        if node.get("resource-id") == "android:id/button1" and node.get("enabled") == "true":
            left, top, right, bottom = map(int, re.findall(r"\d+", node.get("bounds")))
            adb("shell", "input", "tap", str((left + right) // 2), str((top + bottom) // 2))
            return True
    return False


def verify(engine, ask, preview):
    label = ("preview" if preview else "export") + engine + ("ask" if ask else "public")
    name = prefix + "-" + label + ".tar.gz"
    package = "com.webtoapp" if preview else "org.example." + label
    path = "/sdcard/Download/" + name
    requests.clear()
    process = None
    if preview:
        process = subprocess.Popen(instrument("previewDownloadFixture", engine, *(["-e", "ask", "yes"] if ask else [])),
                                   stdout=subprocess.PIPE, text=True)
    else:
        adb("shell", "am", "start", "-W", "-n", package + "/com.webtoapp.ui.shell.ShellActivity")
    try:
        clicked = False
        deadline = time.monotonic() + 50
        while time.monotonic() < deadline:
            time.sleep(0.6)
            if ask and not clicked and requests:
                clicked = save_dialog(name)
            if name in adb("shell", "ls", "/sdcard/Download"):
                if adb("exec-out", "cat", path, binary=True) == payload:
                    break
        else:
            raise AssertionError((label, requests, agents, adb("shell", "dumpsys window | grep mCurrentFocus")))
        time.sleep(0.6)
        assert not ask or clicked
        assert requests == [("POST", "/export/" + label)], requests
        assert ("Firefox/" in agents[label]) == (engine == "gecko"), agents[label]
        assert package in adb("shell", "dumpsys window | grep mCurrentFocus")
        print(label, len(payload), hashlib.sha256(payload).hexdigest(), requests, agents[label], flush=True)
        adb("shell", "rm", path)
    finally:
        if process:
            adb("shell", "run-as", package, "touch", "cache/download-test-complete")
            output = process.communicate(timeout=20)[0]
            assert "OK (1 test)" in output, output
        adb("shell", "am", "force-stop", package)


def run(engine):
    output = subprocess.check_output(instrument("exportDownloadFixtures", engine), timeout=360, text=True)
    assert "OK (1 test)" in output, output
    with tempfile.TemporaryDirectory() as temp:
        for ask in [False, True]:
            label = "export" + engine + ("ask" if ask else "public")
            apk = pathlib.Path(temp) / (label + ".apk")
            with apk.open("wb") as destination:
                subprocess.run(["adb", "exec-out", "run-as", "com.webtoapp", "cat", "cache/" + apk.name],
                               stdout=destination, check=True)
            print(adb("install", "-r", "-g", str(apk)), label, flush=True)
            verify(engine, ask, True)
            verify(engine, ask, False)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="Run on a disposable emulator with standardDebug and its test APK installed")
    parser.add_argument("serial")
    parser.add_argument("engine", choices=["system", "gecko"])
    options = parser.parse_args()
    os.environ["ANDROID_SERIAL"] = options.serial
    with http.server.ThreadingHTTPServer(("127.0.0.1", port), Server) as server:
        threading.Thread(target=server.serve_forever, daemon=True).start()
        adb("reverse", f"tcp:{port}", f"tcp:{port}")
        try:
            run(options.engine)
        finally:
            adb("reverse", "--remove", f"tcp:{port}")
            server.shutdown()
