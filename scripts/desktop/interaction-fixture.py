import hashlib
import json
import os
import secrets
import subprocess
import sys
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import parse_qs, urlsplit

PAGE = """<!doctype html><html lang="en"><meta charset="utf-8">
<title>Checking desktop settings</title>
<style>
body{margin:0;color:#183244;background:#ecf1f5;font:18px/1.5 system-ui,sans-serif}
body{min-height:200vh}main{position:fixed;top:5vh;left:10%;right:10%;max-width:810px;margin:auto}header{font-size:14px;letter-spacing:2px;color:#34635d}
h1{font-size:36px;letter-spacing:-1px;line-height:1.2;margin:20px 0}
section{padding:8px 28px;background:white;border-radius:20px}p{display:flex;justify-content:space-between;border-bottom:1px solid #e0e9ef;margin:0;padding:14px 0;gap:16px}p:last-child{border:0}
b{font-weight:600;color:#087263;text-align:right}small{display:block;margin:20px 0;color:#436073}
</style>
<main><header>HARBOR  /  DESKTOP CHECK</header><h1>Session and mouse check</h1>
<section><p>Popup window <b id="pop">Waiting</b></p><p>File download <b id="file">Waiting</b></p>
<p>Refresh timer <b id="timer">5 seconds</b></p><p>Page loads <b id="loads">1</b></p></section>
<small id="info"></small></main>
<script>
const token = 'TOKEN'
const mode = 'MODE'
const url = name => '/' + name + '/' + token
const wait = ms => new Promise(done => setTimeout(done, ms))
const get = id => document.getElementById(id)
const eventLog = (name, value='') => fetch(url(name)+'?value='+encodeURIComponent(value),{cache:'no-store'}).then(r=>r.json())
const ready = () => document.querySelector('button[aria-pressed]')
function openTest() {
  const child = window.open(url('popup'),'_blank','popup,width=460,height=300')
  eventLog('window', child ? 'reference' : 'null')
  const file = document.createElement('a')
  file.download = 'wta-'+token+'.txt'
  file.href = url('attachment')
  document.body.append(file)
  let click
  window.addEventListener('click',event=>{ click = event },{capture:true,once:true})
  file.click()
  file.remove()
  return !!click?.defaultPrevented
}
function show(data) {
  get('pop').textContent = data.popup ? 'Opened and loaded' : (data.done ? 'Blocked' : 'Checking')
  get('file').textContent = data.saved ? 'Saved · SHA-256 verified' : (data.done ? 'Blocked' : 'Checking')
}
async function test() {
  const key = 'wta-'+token
  const asset = url('resource')
  const storage = caches.open(key)
  const timer = ready()
  if (!timer) throw Error('Missing countdown')
  get('info').textContent = 'Harbor ' + mode + '   /   ' + token
  const first = !sessionStorage.getItem(key)
  const value = async () => {
    const response = await (await storage).match(asset)
    return response ? response.text() : ''
  }
  const network = () => new Promise((resolve,reject) => {
    const script = document.createElement('script')
    script.onload = () => resolve(window.harborRevision)
    script.onerror = () => reject(Error('Resource not loaded'))
    script.src = asset
    document.head.append(script)
  })
  if ('STAGE'==='restart') {
    const entry = location.pathname
    const local = localStorage.getItem(key)===token
    const cached = (await value())===token
    const http = await network()
    const state = await eventLog('restart', JSON.stringify({local,cached,http,entry,y:window.scrollY}))
    const line = (name,data) => '<p>'+name+'<b>'+data+'</b></p>'
    const label = yes => yes ? 'Retained' : 'Fresh'
    get('pop').parentElement.parentElement.innerHTML = line('HttpOnly cookie',label(state.cookie))+
      line('Site storage',label(local))+line('Cache Storage',label(cached))+
      line('HTTP resource', http===token+'-1'?'Cache hit':'New response')+
      line('Reading position', entry+' at '+window.scrollY+' px')
    document.title='SESSION-'+mode.toUpperCase()
    return
  }
  if (!first) {
    const result = await eventLog('reload')
    if (!result.done) throw Error('Reload before mouse resume')
    show(result)
    const timeOf = name => result.events.find(item => item.event === name).seconds
    const elapsed = (timeOf('held') - timeOf('pause')).toFixed(2)
    get('timer').textContent = 'Mouse pause ' + elapsed + 's · resumed'
    get('loads').textContent = '2'
    if (mode==='open') {
      history.replaceState(null,'','/open/chapter')
      window.scrollTo(0,320)
    }
    await wait(500)
    await eventLog('reading',JSON.stringify({entry:location.pathname,y:window.scrollY}))
    document.title='RUN-'+mode.toUpperCase()
    return
  }
  sessionStorage.setItem(key,token)
  localStorage.setItem(key,token)
  const click = async (name, target=timer) => {
    if (name==='pause') await wait(1000)
    const incoming = new Promise(resolve=>{
      const events = []
      for(const type of ['mousedown','mouseup','click']) {
        target.addEventListener(type,event=>{
          const box = target.getBoundingClientRect()
          events.push({type:event.type,trusted:event.isTrusted,button:event.button,detail:event.detail,
            x:event.clientX,y:event.clientY,inside:event.clientX>=box.left && event.clientX<=box.right &&
            event.clientY>=box.top && event.clientY<=box.bottom})
          if(type==='click') resolve({events,pressed:timer.getAttribute('aria-pressed'),display:timer.textContent})
        },{once:true})
      }
    })
    document.title = ({pause:'CLICK-',back:'BACK-',resume:'CONTINUE-'})[name]+mode.toUpperCase()
    const {events,pressed,display} = await incoming
    await eventLog(name+'-input',JSON.stringify(events))
    if(events.length!==3 || events.some(e=>!e.trusted || e.button || !e.inside)) throw Error('Invalid mouse input')
    if(name==='back') return
    if(pressed!==String(name==='pause')) throw Error(name+' failed')
    await eventLog(name,display)
  }
  get('timer').textContent='Click countdown to pause'
  await click('pause')
  const frozen = timer.textContent
  get('timer').textContent='Paused at '+frozen+' by mouse'
  const backControl = () => [...document.querySelectorAll('button')].find(button=>button.textContent==='←')
  const originPath=location.pathname
  const expected=mode!=='guard'
  const historyState=()=>({path:location.pathname,length:history.length,index:window.navigation?.currentEntry?.index,canGoBack:window.navigation?.canGoBack,visible:Boolean(backControl())})
  const previous=historyState()
  history.pushState({item:token}, '', '/'+mode+'/detail')
  await wait(250)
  const back=backControl()
  const style=getComputedStyle(document.documentElement).overscrollBehaviorY
  await eventLog('history',JSON.stringify({previous,current:historyState()}))
  if (Boolean(back)!==expected || style!==(expected?'none':'auto')) throw Error('Unexpected navigation controls '+style+' '+Boolean(back))
  const popped=new Promise(resolve=>window.addEventListener('popstate',resolve,{once:true}))
  if (expected) {
    get('timer').textContent='Click the back arrow at the top left'
    await click('back', back)
  } else history.back()
  await Promise.race([popped,wait(3000).then(()=>{throw Error('No popstate')})])
  await wait(180)
  if (location.pathname!==originPath || backControl()) throw Error('Failed to return to initial page')
  await eventLog('navigation',JSON.stringify({back:Boolean(back),style,returned:location.pathname,hidden:!backControl()}))
  get('timer').textContent='Paused at '+frozen+' by mouse'
  await (await storage).put(asset, new Response(token))
  const before = await network()
  const after = await network()
  await eventLog('warm',JSON.stringify({before,after,cached:await value(),local:localStorage.getItem(key)}))
  const cancelled = openTest()
  await eventLog('attempt',cancelled ? 'prevented' : 'sent')
  if (mode!=='guard' && 'AUTOMATED'==='true') {
    for(let i=0;i<90 && !(await eventLog('download')).saved;i++) await wait(500)
    if (!(await eventLog('download')).saved) throw Error('Download not saved')
  }
  await wait(2300)
  show(await eventLog('progress'))
  document.title='PAUSED-'+mode.toUpperCase()
  await wait(4000)
  if ('AUTOMATED'==='true') {
    for(let i=0;i<40 && !(await eventLog('capture')).captured;i++) await wait(250)
  }
  if(timer.textContent!==frozen || timer.getAttribute('aria-pressed')!=='true') throw Error('Timer advanced')
  show(await eventLog('held',timer.textContent))
  get('timer').textContent='Click countdown to resume'
  await click('resume')
  get('timer').textContent='Resumed by mouse'
}
window.addEventListener('load',()=>setTimeout(()=>test().catch(e=>{
  document.title='Error '+e.message
  eventLog('error', e.message)
}),120))
</script></html>"""

if len(sys.argv) < 3 or sys.argv[1] not in ('open', 'guard', 'private'):
    raise SystemExit("Usage: interaction-fixture.py open|guard|private result.json [command ...]")
mode = sys.argv[1]
output = Path(sys.argv[2])
command = sys.argv[3:]
token = secrets.token_hex(7)
payload = f'Harbor download {token}\n'.encode()
file = Path(os.environ.get('WTA_DOWNLOADS', Path.home() / 'Downloads')) / f'wta-{token}.txt'
if file.exists():
    raise SystemExit('Test filename already in use')
events = []
start = time.monotonic()
created = time.time()
paused = output.with_name(output.name.replace('-events.json', '-paused.png'))
stage = 'first'


def observed(event):
    return [item for item in events if item['event'] == event]


def result():
    data = file.read_bytes() if file.is_file() else None
    captured = paused.is_file() and paused.stat().st_mtime >= created and paused.stat().st_size > 5000
    return dict(mode=mode, token=token, captured=captured, events=events, popup=bool(observed('loaded')),
                done=bool(observed('held')), saved=data == payload, filename=file.name,
                downloadTested=True, present=file.exists(), expected=hashlib.sha256(payload).hexdigest(),
                actual=hashlib.sha256(data).hexdigest() if data is not None else None)


def record():
    output.write_text(json.dumps(result(), indent=2, ensure_ascii=False) + '\n', encoding='utf-8')


class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        request = urlsplit(self.path)
        path = request.path.strip('/')
        if path in (mode, mode + '/chapter'):
            name = 'page'
        elif path.endswith('/' + token):
            name = path.split('/')[0]
        else:
            self.send_error(404)
            return
        cookie = f'wta_{token}={token}' in self.headers.get('Cookie','').split('; ')
        events.append(dict(cookie=cookie, seconds=round(time.monotonic() - start, 3), stage=stage, event=name,
                           value=request.path if name=='page' else parse_qs(request.query).get('value', [''])[0]))
        self.send_response(200)
        if name == 'page':
            if stage == 'first' and len(observed('page')) == 1:
                self.send_header('Set-Cookie', f'wta_{token}={token}; Path=/; Max-Age=86400; HttpOnly; SameSite=Lax')
            body = PAGE.replace('TOKEN', token).replace('MODE', mode).replace('STAGE', stage).replace('AUTOMATED', str(bool(command)).lower()).encode()
            mime = 'text/html; charset=utf-8'
        elif name == 'resource':
            revision = token + '-' + str(len(observed('resource')))
            body = ('window.harborRevision=' + json.dumps(revision)).encode()
            mime = 'application/javascript'
        elif name == 'popup':
            body = f"""<!doctype html><title>Popup {token}</title><p>Harbor popup loaded</p>
<script>fetch('/loaded/{token}').then(()=>setTimeout(()=>window.close(),350))</script>""".encode()
            mime = 'text/html'
        elif name == 'attachment':
            body = payload
            self.send_header('Content-Disposition', f'attachment; filename="{file.name}"')
            mime = 'application/octet-stream'
        else:
            body = json.dumps(dict(result(), cookie=cookie)).encode()
            mime = 'application/json'
        self.send_header('Content-Type', mime)
        self.send_header('Content-Length', str(len(body)))
        self.send_header('Cache-Control', 'public, max-age=86400, immutable' if name == 'resource' else 'no-store')
        self.end_headers()
        self.wfile.write(body)


def verify():
    allow = mode != 'guard'
    persistent = mode == 'open'
    def single(name):
        items = observed(name)
        if len(items) != 1:
            raise RuntimeError(f'Expected one {name}, got {len(items)}')
        return items[0]
    history = json.loads(single('history')['value'])
    entry = '/' + mode
    start_path = history['previous']['path']
    paths = [entry, entry]
    if persistent and start_path == '/open/chapter':
        paths = [entry, start_path, start_path]
    elif start_path != entry:
        raise RuntimeError(f'Unexpected starting location {start_path}')
    expected = [('first', path) for path in paths] + [('restart', entry)]
    if persistent:
        expected.append(('restart', '/open/chapter'))
    if [(e['stage'], e['value']) for e in observed('page')] != expected or observed('error'):
        raise RuntimeError(f'Unexpected page loads or script error {observed("page")}')
    if history['previous']['visible'] or history['current']['visible'] != allow or history['current']['path'] != entry+'/detail':
        raise RuntimeError(f'Unexpected history control state {history}')
    navigation = json.loads(single('navigation')['value'])
    if navigation != dict(back=allow,style='none' if allow else 'auto',returned=start_path,hidden=True):
        raise RuntimeError(f'History did not return to the starting entry {navigation}')
    actions = ['pause-input','resume-input']
    if allow:
        actions.append('back-input')
    elif observed('back-input'):
        raise RuntimeError('Unexpected back control')
    for action in actions:
        inputs = json.loads(single(action)['value'])
        if [e['type'] for e in inputs] != ['mousedown','mouseup','click'] or not all(
                e['trusted'] and e['inside'] and not e['button'] for e in inputs):
            raise RuntimeError(f'Invalid native mouse sequence {inputs}')
    warm = single('warm')
    if not warm['cookie'] or json.loads(warm['value']) != dict(before=token+'-1',after=token+'-1',cached=token,local=token):
        raise RuntimeError(f'Cookie or cache failed within session: {warm}')
    if not single('reload')['cookie']:
        raise RuntimeError('Unexpected cookie loss on reload')
    restart = single('restart')
    state = json.loads(restart['value'])
    if (restart['cookie'], state['local'], state['cached']) != (persistent,)*3:
        raise RuntimeError(f'Cookie or storage mismatch: {restart}')
    if state['http'] != token+'-'+str(len(observed('resource'))) or (not persistent and len(observed('resource')) != 2):
        raise RuntimeError('HTTP cache mismatch')
    if persistent and (state['entry'] != '/open/chapter' or abs(state['y']-320)>1):
        raise RuntimeError(f'Reading position mismatch: {state}')
    if not persistent and (state['entry'] != '/'+mode or state['y']):
        raise RuntimeError('Unexpected restored position')
    for name in ('pause', 'attempt', 'held', 'resume', 'reload', 'restart', 'reading'):
        single(name)
    pause, held, resume, reload = [observed(k)[0] for k in ('pause', 'held', 'resume', 'reload')]
    if held['value'] != pause['value'] or held['seconds'] - pause['seconds'] < 6:
        raise RuntimeError('Countdown failed to stay paused beyond the configured period')
    remaining = int(held['value'].split()[-1][:-1])
    if resume['value'].split()[-1] != pause['value'].split()[-1]:
        raise RuntimeError('Resume reset the displayed countdown')
    if not remaining - 1.2 <= reload['seconds'] - resume['seconds'] < remaining + 1.0:
        raise RuntimeError('Unexpected remaining time on resume')
    if not result()['captured']:
        raise RuntimeError('Missing paused window image')
    if len(observed('popup')) != int(allow) or len(observed('loaded')) != int(allow):
        raise RuntimeError('Popup policy mismatch')
    if single('attempt')['value'] == 'prevented':
        if allow or observed('attachment'):
            raise RuntimeError('Cancelled download reached the network or violated policy')
    else:
        single('attachment')
    if result()['saved'] != allow or file.exists() != allow or (not allow and any(file.parent.glob(f'*{token}*'))):
        raise RuntimeError('Download policy mismatch')



with ThreadingHTTPServer(('127.0.0.1', 48765), Handler) as server:
    print(f'http://127.0.0.1:48765/{mode}', flush=True)
    if not command:
        try:
            server.serve_forever()
        finally:
            record()
    else:
        threading.Thread(target=server.serve_forever, daemon=True).start()
        try:
            for stage in ('first', 'restart'):
                env = dict(os.environ, WTA_STAGE=stage)
                subprocess.run(command, env=env, check=True, timeout=100)
                if stage == 'first':
                    time.sleep(1)
            verify()
            print('Verified', mode, token, flush=True)
        finally:
            server.shutdown()
            record()
            if file.is_file() and file.read_bytes() == payload:
                output.with_suffix('.txt').write_bytes(payload)
                file.unlink()
