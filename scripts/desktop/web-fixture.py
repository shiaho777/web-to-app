import json
import secrets
import subprocess
import sys
import threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

PAGE = b"""<!doctype html>
<html lang="en"><head><meta charset="utf-8">
<title>Connecting to Harbor</title><link rel="stylesheet" href="/live.css"></head>
<body>
<main><header><b>Harbor Live</b><span>LIVE</span></header>
<section><h3>TEAM CORAL &nbsp; / &nbsp; TODAY</h3>
<h1>Dispatch board</h1>
<div><strong id="count">...</strong> shipments ready</div>
<p id="note">Waiting for the server</p></section></main>
<script type="module">
async function refresh() {
  if (location.search !== '?team=coral' || location.hash !== '#today') throw Error('URL')
  if (navigator.userAgent !== 'HarborLive/3.0') throw Error('User agent')
  if (getComputedStyle(document.body).getPropertyValue('--live').trim() !== 'yes') throw Error('CSS')
  const data = await fetch('/status?day=' + location.hash.slice(1)).then(r => r.json())
  document.querySelector('#count').textContent = data.count
  document.querySelector('#note').textContent = 'Session ' + data.token + '   /   ' + navigator.userAgent
  const receipt = await fetch('/seen/' + data.token)
  if (!receipt.ok || data.count !== 37) throw Error('Data')
  requestAnimationFrame(() => requestAnimationFrame(() => { document.title = 'WEB-harbor' }))
}
refresh().catch(error => { document.title = 'Error ' + error.message })
</script></body></html>"""

CSS = b"""
body{--live:yes;margin:0;font:20px Arial,sans-serif;background:#122738;color:#f6f5ee}
main{max-width:820px;margin:auto;padding:5vw}
header{display:flex;align-items:center;justify-content:space-between;font-size:24px}
span{font-size:13px;letter-spacing:2px;color:#82e9bd;border:1px solid #468f7e;border-radius:28px;padding:9px 18px}
section{margin-top:10vh}
h3{font-size:14px;color:#ffa986;letter-spacing:2px}
h1{font-size:60px;letter-spacing:-2px;margin:18px 0 38px}
div{display:flex;align-items:center;background:#203e51;padding:28px 35px;border-radius:18px}
strong{color:#ffa986;font-size:65px;margin-right:22px}
p{font-family:monospace;color:#bfd2dd;font-size:16px;white-space:pre;margin-top:34px}
"""

ROUTE = "/board?team=coral"
ADDRESS = ("127.0.0.1", 48763)


class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        routes = self.server.routes
        if self.path not in routes:
            self.send_error(404)
            return
        ua = self.headers.get("User-Agent")
        self.server.requests.append(dict(path=self.path, userAgent=ua))
        mime, body = routes[self.path]
        self.send_response(200)
        self.send_header("Content-Type", mime)
        self.send_header("Cache-Control", "no-store")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)


def main():
    token = secrets.token_hex(8)
    with ThreadingHTTPServer(ADDRESS, Handler) as server:
        server.requests = []
        server.routes = {
            ROUTE: ("text/html", PAGE),
            "/live.css": ("text/css", CSS),
            "/status?day=today": ("application/json", json.dumps(dict(token=token, count=37)).encode()),
            "/seen/" + token: ("text/plain", b"ok"),
        }
        print("http://127.0.0.1:48763/board?team=coral#today", flush=True)
        if len(sys.argv) == 1:
            server.serve_forever()
            return
        if len(sys.argv) < 3:
            raise SystemExit("Expected a log path and a verification command")
        thread = threading.Thread(target=server.serve_forever, daemon=True)
        thread.start()
        try:
            subprocess.run(sys.argv[2:], check=True)
        finally:
            server.shutdown()
            thread.join()
            Path(sys.argv[1]).write_text(json.dumps(dict(token=token, requests=server.requests), indent=2) + "\n")
        if {r["path"] for r in server.requests if r["userAgent"] == "HarborLive/3.0"} != set(server.routes):
            raise SystemExit("Incomplete website requests or unexpected user agent")


if __name__ == "__main__":
    main()
