import hashlib
import json
import os
import secrets
import subprocess
import sys
import tempfile
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

from linux_window import close_window

root = Path(sys.argv[1]).resolve()
archive = root / 'linux.tar.gz'
digest = hashlib.sha256(archive.read_bytes()).hexdigest()
info = json.loads((root/'android.json').read_text())
if info['project'] != 'Harbor Open' or not any(a['archive']==archive.name and a['sha256']==digest for a in info['artifacts']):
    raise SystemExit('Expected the Android Harbor Open export')
page = """<!doctype html><title>Storage probe</title>
<script>
const load = path => new Promise((resolve,reject)=>{
  const script=document.createElement('script')
  script.src=path
  script.onload=resolve
  script.onerror=reject
  document.head.append(script)
})
window.onload=async()=>{
  await Promise.all([load('/cache/KEY'),load('/control/KEY')])
  await fetch('/done/KEY',{method:'POST',body:JSON.stringify([window.cache,window.control])})
}
</script>"""


class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        if self.path=='/open':
            content=page.replace('KEY',key).encode()
            mime='text/html'
        elif self.path in ('/cache/'+key,'/control/'+key):
            name=self.path.split('/')[1]
            counts[name]+=1
            content=f'window.{name}={counts[name]}'.encode()
            mime='text/javascript'
        else:
            self.send_error(404)
            return
        self.send_response(200)
        self.send_header('Content-Length',str(len(content)))
        self.send_header('Content-Type',mime)
        self.send_header('Cache-Control','public, max-age=86400, immutable' if self.path.startswith('/cache/') and method!='uncached' else 'no-store')
        self.end_headers()
        self.wfile.write(content)

    def do_POST(self):
        if self.path!='/done/'+key or int(self.headers.get('Content-Length',0))>32:
            self.send_error(400)
            return
        trial['values'].append(json.loads(self.rfile.read(int(self.headers['Content-Length']))))
        self.send_response(204)
        self.end_headers()
        ready.set()


def files():
    return [str(p.relative_to(home)) for p in home.rglob('*') if p.is_file() and 'Records' in p.parts]


def run(first):
    ready.clear()
    proc=subprocess.Popen([executable],env=dict(os.environ,HOME=str(home),XDG_RUNTIME_DIR=str(home/'run')))
    try:
        window=int(subprocess.check_output(['xdotool','search','--sync','--onlyvisible','--pid',str(proc.pid)],timeout=30).splitlines()[0])
        if not ready.wait(30):
            raise RuntimeError('WebKit did not report both loads')
        start=time.monotonic()
        wait=trial['waitMs']/1000 if first else 0
        if first:
            trial['recordsAtReady']=files()
            while time.monotonic()-start < wait:
                if 'firstRecordMs' not in trial and files():
                    trial['firstRecordMs']=round((time.monotonic()-start)*1000)
                time.sleep(.025)
            trial['recordsAtClose']=files()
        if first and trial['close']=='SIGTERM':
            proc.terminate()
        else:
            close_window(window,proc.pid)
        sent=time.monotonic()
        if first:
            while proc.poll() is None and time.monotonic()-sent<4 and 'firstRecordMs' not in trial:
                if files():
                    trial['firstRecordMs']=round((time.monotonic()-start)*1000)
                    break
                time.sleep(.02)
        code=proc.wait(timeout=15)
        if code != (-15 if first and trial['close']=='SIGTERM' else 0):
            raise RuntimeError(f'Unexpected exit {code}')
        if first:
            trial.update(exitCode=code,elapsedMs=round((sent-start)*1000),shutdownMs=round((time.monotonic()-sent)*1000),recordsAtExit=files())
    finally:
        if proc.poll() is None:
            proc.kill()
            proc.wait()


ready=threading.Event()
results=[]
plan=sys.argv[2:] or ['normal-0','normal-350','normal-1800','SIGTERM-0','uncached-0']
with tempfile.TemporaryDirectory() as scratch, ThreadingHTTPServer(('127.0.0.1',48765),Handler) as server:
    subprocess.run(['tar','-xzf',archive,'-C',scratch],check=True)
    executable=Path(scratch)/'Harbor Open'/'Harbor Open'
    threading.Thread(target=server.serve_forever,daemon=True).start()
    for i, case in enumerate(plan):
        method,delay=case.split('-')
        if method not in ('normal','SIGTERM','uncached'):
            raise ValueError(case)
        key=secrets.token_hex(8)
        home=Path(scratch)/key
        (home/'run').mkdir(parents=True,mode=0o700)
        counts={'cache':0,'control':0}
        trial=dict(close=method,waitMs=int(delay),key=key,values=[],requests=counts)
        run(True)
        time.sleep(.3)
        trial['recordsBeforeRestart']=files()
        run(False)
        if counts['control']!=2 or trial['values']!=[[1,1],[counts['cache'],2]] or counts['cache'] not in (1,2):
            raise RuntimeError(f'Invalid resource readings {trial}')
        trial['hit']=counts['cache']==1
        if method=='uncached' and trial['hit']:
            raise RuntimeError('Unexpected reuse of no-store response')
        results.append(trial)
        print(case,trial,flush=True)
        (root/'linux-cache.json').write_text(json.dumps(dict(sha256=digest,trials=results),indent=2))
    server.shutdown()

missed = [row['waitMs'] for row in results if row['close'] == 'normal' and not row['hit']]
if missed:
    raise SystemExit(f'HTTP cache missed after a normal window close at these delays in ms: {missed}')
