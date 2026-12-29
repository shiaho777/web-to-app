import argparse
import hashlib
import json
import os
import secrets
import shutil
import subprocess
import sys
import tempfile
import threading
from http.cookies import SimpleCookie
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import urlsplit

PAGE = """<!doctype html><meta charset="utf-8"><title>Checking isolation</title>
<style>body{background:#ecf1f5;color:#183244;font:21px/1.6 system-ui;margin:9% auto;max-width:760px}
section{background:white;padding:24px 30px;border-radius:20px}b{color:#087263;float:right}</style>
<h2>Storage isolation · MODE</h2><section>Checking this origin</section>
<script>
async function check() {
  const key='TOKEN', view=document.querySelector('section')
  const store=await caches.open(key)
  const url='/asset/'+key
  const before=await store.match(url)
  const http=await new Promise((resolve,reject)=>{
    const script=document.createElement('script')
    script.onload=()=>resolve(window.assetOwner)
    script.onerror=reject
    script.src=url
    document.head.append(script)
  })
  const state={local:localStorage.getItem(key),cache:before?await before.text():null,http}
  const round=await fetch('/read/'+key,{method:'POST',body:JSON.stringify(state)}).then(r=>r.json())
  localStorage.setItem(key,'MODE')
  await store.put(url,new Response('MODE'))
  const saved=await (await store.match(url)).text()
  const after=await fetch('/write/'+key,{method:'POST',body:JSON.stringify({local:localStorage.getItem(key),cache:saved})}).then(r=>r.json())
  view.innerHTML=[['Cookie on entry',round.cookie],['Site storage',state.local],['Cache Storage',state.cache],
    ['HTTP resource',state.http],['Cookie after write',after.cookie]].map(([name,value])=>'<p>'+name+'<b>'+(value||'Empty')+'</b></p>').join('')
  document.title='SESSION-'+'MODE'.toUpperCase()
}
window.addEventListener('load',()=>setTimeout(check,150))
</script>"""

parser = argparse.ArgumentParser()
parser.add_argument('root', type=Path)
args = parser.parse_args()
root = args.root.resolve()
scripts = Path(__file__).resolve().parent
system = {'darwin':'macos','win32':'windows','linux':'linux'}[sys.platform]
archive = {'windows':'windows.zip','macos':'macos.zip','linux':'linux.tar.gz'}[system]
token = 'isolation_' + secrets.token_hex(8)
modes = ['open','guard','private']
results = []
output = root / 'isolation' / system
output.mkdir(parents=True, exist_ok=False)


class Origin(BaseHTTPRequestHandler):
    def send(self, data, mime, cache=False, cookie=False):
        self.send_response(200)
        self.send_header('Content-Type', mime)
        self.send_header('Cache-Control', 'public, max-age=86400, immutable' if cache else 'no-store')
        if cookie:
            self.send_header('Set-Cookie', f'{token}={mode}; Path=/; Max-Age=86400; HttpOnly; SameSite=Lax')
        self.end_headers()
        self.wfile.write(data.encode())

    def do_GET(self):
        path = urlsplit(self.path).path
        if path in ('/' + mode, '/' + mode + '/chapter'):
            self.send(PAGE.replace('TOKEN', token).replace('MODE', mode), 'text/html; charset=utf-8')
        elif path == '/asset/' + token:
            record['requests'] += 1
            self.send(f'window.assetOwner="{mode}"', 'text/javascript', cache=True)
        else:
            self.send_error(404)

    def do_POST(self):
        name = self.path.split('/')[1]
        length = int(self.headers.get('Content-Length', 0))
        if name not in ('read','write') or self.path != f'/{name}/{token}' or not 0 < length < 512 or name in record:
            self.send_error(400)
            return
        cookies = SimpleCookie(self.headers.get('Cookie',''))
        value = json.loads(self.rfile.read(length))
        value['cookie'] = cookies[token].value if token in cookies else None
        record[name] = value
        self.send(json.dumps(value), 'application/json', cookie=name=='read')


def launch(folder):
    env = dict(os.environ, WTA_STAGE='restart', WTA_PROFILE=str(profile))
    env.pop('GH_TOKEN', None)
    if system == 'windows':
        command = ['pwsh','-NoProfile','-File', scripts/'verify-windows.ps1','-Archive',folder/archive,
                   '-Hash',record['sha256'],'-Title','RUN-'+mode.upper(),'-WebSession']
    else:
        command = ['bash', scripts/f'verify-{system}.sh', folder]
    subprocess.run(command, cwd=folder, env=env, check=True, timeout=120)


with tempfile.TemporaryDirectory() as temp, ThreadingHTTPServer(('127.0.0.1',48765),Origin) as server:
    profile = Path(temp)/'home'
    profile.mkdir()
    threading.Thread(target=server.serve_forever, daemon=True).start()
    try:
        for index,mode in enumerate(modes+['open']):
            folder = output/f'{index+1}-{mode}'
            folder.mkdir()
            original = root/mode/archive
            shutil.copyfile(root/mode/'android.json', folder/'android.json')
            info = json.loads((folder/'android.json').read_text(encoding='utf-8'))
            expected = next(a['sha256'] for a in info['artifacts'] if a['archive']==archive)
            digest = hashlib.sha256(original.read_bytes()).hexdigest()
            if expected != digest:
                raise ValueError('Android archive does not match')
            record = dict(mode=mode,sha256=digest,requests=0)
            results.append(record)
            shutil.copyfile(original, folder/archive)
            try:
                launch(folder)
            finally:
                (folder/archive).unlink()
                (output/'results.json').write_text(json.dumps(dict(token=token,results=results),indent=2),encoding='utf-8')
            previous = 'open' if index==3 else None
            if record.get('read') != dict(cookie=previous,local=previous,cache=previous,http=mode):
                raise RuntimeError(f'Unexpected data on entry {record}')
            if record.get('write') != dict(cookie=mode,local=mode,cache=mode):
                raise RuntimeError(f'Write verification failed {record}')
            if record['requests'] != (0 if index==3 else 1):
                raise RuntimeError(f'Unexpected HTTP cache use {record}')
        print('Verified same-origin isolation on',system,token)
    finally:
        server.shutdown()
