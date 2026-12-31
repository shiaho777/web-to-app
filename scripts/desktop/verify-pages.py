import argparse
import gzip
import hashlib
import io
import json
import os
import plistlib
import queue
import secrets
import shutil
import signal
import subprocess
import tempfile
import threading
import time
import zipfile
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import unquote

from runtime_pack import digest, native_target


ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "app/src/main/assets/desktop"
ICON = ROOT / "app/src/main/res/mipmap-mdpi/ic_launcher.png"
FIXTURES = ROOT / "app/build/desktop-fixtures"
MANIFEST = json.loads((ASSETS / "templates.json").read_text())
TARGET = native_target()
PIN = MANIFEST["templates"][TARGET]
SERVERS = {
    "NODEJS_APP": ("node", "index.js", """require('http').createServer((req,res)=>{
        res.writeHead(200,{'Content-Type':'text/html'})
        res.end('<p>Sample</p>')
    }).listen(Number(process.env.PORT),'127.0.0.1')"""),
    "PYTHON_APP": ("python", "app.py", """import os
from http.server import HTTPServer, BaseHTTPRequestHandler
class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        self.send_response(200)
        self.send_header("Content-Type", "text/html")
        self.end_headers()
        self.wfile.write(b'<p>Sample</p>')
HTTPServer(('127.0.0.1',int(os.environ['PORT'])), Handler).serve_forever()
"""),
    "GO_APP": ("go", "main.go", """package main
import ("os"; "net/http"; "fmt")
func main(){
    http.HandleFunc("/",func(w http.ResponseWriter,r *http.Request){fmt.Fprint(w,"<p>Sample</p>")})
    panic(http.ListenAndServe(os.Getenv("ADDR"), nil))
}"""),
    "PHP_APP": ("php", "index.php", "<?php echo '<p>Sample</p>';"),
    "WORDPRESS": ("php", "index.php", "<?php echo is_dir('wp-content/database') ? '<p>Sample</p>' : 'missing';"),
}


class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        if self.path.startswith(self.server.prefix):
            self.server.results.put(unquote(self.path[len(self.server.prefix):]))
        if self.path == "/image.png":
            mime, data = "image/png", ICON.read_bytes()
        elif self.path == "/video.webm":
            mime, data = "video/webm", Path(__file__).with_name("fixtures").joinpath("teal.webm").read_bytes()
        else:
            mime, data = "text/html", b"<!doctype html><p>Sample</p><script>parent.postMessage('first','*')</script>"
        interval = self.headers.get("Range", "")
        if interval.startswith("bytes=") and mime == "video/webm":
            start, end = interval[6:].split("-")
            first, last = int(start or 0), min(len(data)-1, int(end or len(data)-1))
            self.send_response(206)
            self.send_header("Content-Range", f"bytes {first}-{last}/{len(data)}")
            data = data[first:last+1]
        else:
            self.send_response(200)
        self.send_header("Content-Type", mime)
        self.send_header("Content-Length", str(len(data)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(data)


def fetch(cache, name, sha, tag):
    file = cache / name
    if not file.exists():
        subprocess.run(["gh", "release", "download", tag, "--repo", "shiaho777/webtoapp-desktop-templates",
                        "--pattern", name, "--dir", cache], check=True)
    if digest(file) != sha:
        raise ValueError(f"Unexpected digest for {name}")
    return file


def launcher(work, cache, identifier):
    raw = gzip.decompress(fetch(cache, TARGET + ".gz", PIN["compressedSha256"], MANIFEST["release"]).read_bytes())
    if hashlib.sha256(raw).hexdigest() != PIN["sha256"]:
        raise ValueError("Launcher digest mismatch")
    if TARGET == "MACOS_ARM64":
        bundle = work / "PageTest.app/Contents"
        exe = bundle / "MacOS/PageTest"
        exe.parent.mkdir(parents=True)
        runtime = bundle / "Resources/runtime"
        (bundle / "Info.plist").write_bytes(plistlib.dumps(dict(
            CFBundleIdentifier=identifier, CFBundleExecutable=exe.name, CFBundlePackageType="APPL",
            CFBundleName="PageTest", LSUIElement=True, NSHighResolutionCapable=True,
            NSAppTransportSecurity=dict(NSAllowsLocalNetworking=True))))
    else:
        runtime = work / "runtime"
        exe = work / ("launcher.exe" if os.name == "nt" else "launcher")
    if os.name == "nt" and zipfile.is_zipfile(io.BytesIO(raw)):
        with zipfile.ZipFile(io.BytesIO(raw)) as archive:
            archive.extractall(work)
    else:
        exe.write_bytes(raw)
        exe.chmod(0o755)
    if TARGET == "MACOS_ARM64":
        subprocess.run(["codesign", "--force", "--sign", "-", exe], check=True)
    return exe, runtime


def pack(cache, runtime, kind):
    pin = PIN["engines"][kind]
    source = fetch(cache, f"{TARGET}-{kind}.wtr", pin["sha256"], MANIFEST.get("runtimeRelease", MANIFEST["release"]))
    path = runtime / ("gecko.wtr" if kind == "gecko" else "engine.wtr")
    try:
        os.link(source, path)
    except OSError:
        shutil.copyfile(source, path)
    return dict(kind=kind, target=TARGET, digest=pin["sha256"], bytes=pin["bytes"], expanded=pin["expanded"])


def prepare(cache, runtime, case, identifier, server):
    runtime.mkdir(parents=True)
    shutil.copyfile(ICON, runtime / "icon.png")
    if (case / "www").exists():
        shutil.copytree(case / "www", runtime / "www")
    local = runtime / "www/sites/1/index.html"
    if local.exists():
        with local.open("a") as html:
            html.write("<script>parent.postMessage('second','*')</script>")
    origin = f"http://127.0.0.1:{server.server_port}"
    config = json.loads((case / "config.json").read_text(encoding="utf8"))
    config = json.loads(json.dumps(config).replace("https://fixture.invalid", origin))
    config.update(identifier=identifier, freshSession=True, cleartextHosts=["127.0.0.1"])
    page = config["page"]
    if case.name == "VIDEO":
        page["content"]["src"] = origin + "/video.webm"
    page["desktop"].update(back="GO_BACK_EXIT", cleartext=["127.0.0.1"])
    if config["gecko"]:
        page["browserPack"] = pack(cache, runtime, "gecko")
        shutil.copytree(ASSETS / "gecko", runtime / "gecko")
        main = runtime / "gecko/chrome/main.js"
        main.write_bytes((case / "prefs.js").read_bytes() + main.read_bytes())
    if case.name in SERVERS:
        kind, entry, code = SERVERS[case.name]
        source = runtime / "server"
        source.mkdir()
        (source / entry).write_bytes(code.encode())
        revision = hashlib.sha256(entry.encode() + bytes(1) + hashlib.sha256(code.encode()).digest()).hexdigest()
        page["server"] = dict(kind=case.name, entry=entry, root="", module="", framework="", env={},
                              port=0, revision=revision, engine=pack(cache, runtime, kind))
    server.prefix = "/" + secrets.token_hex(16) + "/"
    report = json.dumps(origin + server.prefix)
    probe = Path(__file__).with_name("page-probe.js").read_text(encoding="utf8")
    config["bootstrap"] = "function(settings){(" + probe + ")(settings," + config["bootstrap"] + "," + report + ")}"
    (runtime / "config.json").write_text(json.dumps(config), encoding="utf8")


def run(exe, server, env, case):
    process = subprocess.Popen([exe], env=env, start_new_session=os.name != "nt")
    try:
        limit = time.monotonic() + (240 if case == "GO_APP" else 60)
        while time.monotonic() < limit:
            try:
                result = server.results.get(timeout=.5)
            except queue.Empty:
                if process.poll() is not None:
                    raise RuntimeError(f"Exited before rendering ({process.returncode})")
                continue
            if result != "ok":
                raise AssertionError(result)
            return
        raise TimeoutError("No render result")
    finally:
        if process.poll() is None:
            if os.name == "nt":
                subprocess.run(["taskkill", "/pid", str(process.pid), "/t", "/f"], check=True)
            else:
                os.killpg(process.pid, signal.SIGTERM)
            process.wait(timeout=15)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("cache", type=Path)
    parser.add_argument("--engine", choices=["system", "gecko"])
    parser.add_argument("--case", nargs="+")
    args = parser.parse_args()
    args.cache.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as temp, ThreadingHTTPServer(("127.0.0.1", 0), Handler) as server:
        work = Path(temp)
        identifier = "org.webtoapp.test" + secrets.token_hex(6)
        exe, runtime = launcher(work, args.cache, identifier)
        env = dict(os.environ, HOME=temp, XDG_DATA_HOME=temp, XDG_CACHE_HOME=temp, XDG_CONFIG_HOME=temp)
        env.pop("GH_TOKEN", None)
        server.results = queue.Queue()
        server.prefix = "/pending/"
        threading.Thread(target=server.serve_forever, daemon=True).start()
        for engine in [args.engine] if args.engine else ["system", "gecko"]:
            folder = FIXTURES / engine
            for name in args.case or sorted(case.name for case in folder.iterdir()):
                print(TARGET, engine, name, flush=True)
                prepare(args.cache, runtime, folder / name, identifier, server)
                run(exe, server, env, name)
                print("Passed", engine, name, flush=True)
                shutil.rmtree(runtime)
        server.shutdown()


if __name__ == "__main__":
    main()
