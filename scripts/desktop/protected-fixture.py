import ctypes
import struct
import zlib
import json
import os
import hashlib
import subprocess
import sys
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from contextlib import contextmanager
from urllib.parse import urlsplit

PAGE = b"""<!doctype html><meta charset="utf-8"><title>Harbor</title>
<style>
body{margin:0;background:#f4f6f2;color:#143932;font:16px system-ui,sans-serif}
main{max-width:590px;margin:14vh auto;padding:25px}
small{letter-spacing:3px;font-weight:700;color:#107665}
h1{font-size:39px;margin:16px 0 28px;letter-spacing:-1px}
li{list-style:none;background:white;border-radius:14px;padding:17px 22px;margin:8px 0}
b{float:right;color:#107665}
</style><main><small>HARBOR &nbsp; / &nbsp; SECURE</small><h1>Workspace</h1>
<div class=sponsor>Sponsored content</div><div id=status></div></main>
<script>
const state={ua:navigator.userAgent}
function report(){
  state.viewport=[innerWidth,innerHeight]
  const frame=document.querySelector('dialog iframe')
  if(frame) {
    const box=frame.getBoundingClientRect(),close=frame.previousSibling.getBoundingClientRect()
    state.panel=[box.left+box.width/2,box.top,close.x+close.width/2,close.y+close.height/2]
  } else delete state.panel
  state.canFind=typeof window.__wtaFindInPageNativeUpdate==='function'
  if(state.canFind) {
    const highlighted=CSS.highlights?.get('wta-current')
    const selected=highlighted ? [...highlighted][0] : getSelection()?.rangeCount ? getSelection().getRangeAt(0) : null
    const hit=selected?.startContainer.parentElement?.closest('[data-hit]')
    state.find={index:Number(hit?.dataset.hit||0),word:selected?.toString()||'',total:CSS.highlights?.get('wta-matches')?.size||0,highlights:!!CSS.highlights}
  }
  state.pageMenu=typeof window.__wtaPageMenuInit==='function'
  state.module=!!document.getElementById('wta-extensions')
  state.dark=!!document.getElementById('wta-dark-mode') && getComputedStyle(document.documentElement).filter.includes('invert')
  state.hidden=getComputedStyle(document.querySelector('.sponsor')).display==='none'
  const entries=[['HTTP proxy',state.allowed],['Ad requests',state.fetch && state.xhr && state.image],['Sponsored content',state.hidden],['Extension menu',state.module],['Dark mode',state.dark]]
  document.getElementById('status').innerHTML=entries.map(([k,on],i)=>'<li>'+k+'<b>'+(on?['Connected','Blocked','Hidden','Loaded','Active'][i]:'Waiting')+'</b></li>').join('')
  document.title=state.dark?'ACTIVE':'READY'
  fetch('/report',{method:'POST',body:JSON.stringify(state),keepalive:true})
}
addEventListener('load',async()=>{
  addEventListener('message',event=>{
    if(event.source===document.querySelector('dialog iframe')?.contentWindow && event.data?.type==='plugin' &&
        ['search','next','prev','clear'].includes(event.data.value?.cmd)) setTimeout(report,80)
  })
  state.allowed=(await (await fetch('/allowed')).text())==='ok'
  try{await fetch('http://ads.harbor.test/banner')}catch(e){state.fetch=e.message.includes('Blocked')}
  const xhr=new XMLHttpRequest()
  try{xhr.open('GET','http://ads.harbor.test/xhr');xhr.send()}catch(e){state.xhr=e.name==='NetworkError'}
  const img=new Image()
  img.onerror=()=>state.image=!img.hasAttribute('src')
  img.src='http://ads.harbor.test/poster'
  await new Promise(resolve=>setTimeout(resolve,400))
  report()
  new MutationObserver(records=>{
    if(records.some(r=>[...r.addedNodes,...r.removedNodes].some(n=>n.tagName==='DIALOG'||n.id==='wta-dark-mode')))report()
  }).observe(document.documentElement,{subtree:true,childList:true})
})
</script>"""

requests, events = [], []


def sample_image():
    def chunk(tag, data):
        return struct.pack(">I",len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data))
    row = bytes([0]) + bytes([18,116,94])*80
    return (bytes.fromhex("89504e470d0a1a0a") + chunk(b"IHDR", struct.pack(">IIBBBBB",80,80,8,2,0,0,0))
            + chunk(b"IDAT",zlib.compress(row*80)) + chunk(b"IEND",b""))


class Proxy(BaseHTTPRequestHandler):
    def log_message(self, *args):
        pass

    def respond(self, status, body, mime="text/plain"):
        self.send_response(status)
        self.send_header("Content-Type", mime)
        self.send_header("Cache-Control", "no-store")
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_CONNECT(self):
        if self.path not in ("portal.harbor.test:80", "ads.harbor.test:80"):
            return self.respond(403, b"")
        requests.append("CONNECT " + self.path)
        self.tunnel = self.path.split(":")[0]
        self.send_response_only(200, "Connection Established")
        self.end_headers()
        self.close_connection = False

    def parse_request(self):
        if not super().parse_request():
            return False
        if hasattr(self, "tunnel") and self.path.startswith("/"):
            self.path = "http://" + self.tunnel + self.path
        return True

    def do_GET(self):
        target = urlsplit(self.path)
        if target.hostname not in ("portal.harbor.test", "ads.harbor.test"):
            return self.respond(403, b"")
        requests.append(self.path)
        if target.path == "/harbor.png":
            return self.respond(200, sample_image(), "image/png")
        if target.hostname == "portal.harbor.test" and target.path == "/":
            page = PAGE
            if mode in ("BASIC","PAC","SOCKS","DNS","FOX"):
                extras = b"state.beacon=navigator.sendBeacon('http://ads.harbor.test/ping','x')===false;"
                if mode in ("DNS","FOX"):
                    extras+=b"""state.liveGecko=CSS.supports('-moz-appearance','none');
                      state.visit=String(Date.now());state.cookie=document.cookie.includes('wta_sample=1');document.cookie='wta_sample=1; path=/';
                      state.cookieStored=document.cookie.includes('wta_sample=1');state.previous=!!localStorage.getItem('wta_sample');localStorage.setItem('wta_sample','1');state.storageSet=localStorage.getItem('wta_sample')==='1';
"""
                    page=page.replace(b"<main>",b'<main><img src="/harbor.png" alt="Harbor" style="float:right;width:56px;border-radius:10px">')
                    page=page.replace(b"resolve,400",b"resolve,900")
                    page=page.replace(b'</main>',b'<p><span data-hit="1">Delta</span> &nbsp; / &nbsp; <span data-hit="2">de<em>lta</em></span><span hidden>delta</span></p></main>')
                if mode == "SOCKS":
                    extras += b"state.tracker=navigator.sendBeacon('http://www.google-analytics.com/test','x')===false && navigator.hardwareConcurrency===4;"
                page = page.replace(b"state.allowed=",extras + b"state.allowed=")
                page = page.replace(b"<main>", b'<img hidden src="http://ads.harbor.test/parser"><main>')
                page = page.replace(b"HTTP proxy", (mode + " proxy").encode())
            return self.respond(200, page, "text/html")
        self.respond(200, b"ok")

    def do_POST(self):
        if self.path != "http://portal.harbor.test/report":
            return self.respond(403, b"")
        data = json.loads(self.rfile.read(min(4096, int(self.headers["Content-Length"]))))
        events.append(data)
        print(data, flush=True)
        self.respond(200, b"ok")


def run(*args):
    return subprocess.check_output(list(map(str, args)), text=True).strip()


def wait_for(check, seconds=25):
    end = time.monotonic() + seconds
    while time.monotonic() < end:
        result = check()
        if result:
            return result
        if process.poll() is not None:
            raise RuntimeError(f"Application closed ({process.returncode})")
        time.sleep(.2)
    raise TimeoutError(check.__name__)


class Mac:
    def window(self, prompt):
        if not prompt:
            if not gecko:
                return process.pid
            children = subprocess.run(["pgrep","-P",str(process.pid),"-f","gecko/application.ini"],text=True,capture_output=True).stdout.split()
            for child in children:
                if subprocess.run([os.environ["MAC_CONTROL"],child,"ready"]).returncode==0:
                    return int(child)
            return None
        ids = subprocess.run(["pgrep", "-P", str(process.pid), "-f", "webtoapp-access"],
                             text=True, capture_output=True).stdout.split()
        return int(ids[0]) if ids else None

    def call(self, *args):
        return run(os.environ["MAC_CONTROL"], window, *args)

    def submit(self, code, password):
        self.call("submit", code, password)

    def search(self, value):
        self.call("search",value)

    def snap(self, file):
        result = subprocess.run([os.environ["MAC_CONTROL"],str(window),"shot",str(file)],text=True,capture_output=True)
        if result.returncode:
            raise RuntimeError(result.stderr)
        return result.stdout.strip()

    def click(self, x, y):
        self.call("point" if interactive else "click", x, y)

    def focus(self, active):
        if active:
            self.close_panel()
            self.call("activate")
        else:
            self.panel = subprocess.Popen([os.environ["MAC_CONTROL"],str(window),"blur"])

    def close_panel(self):
        if getattr(self, "panel", None):
            self.panel.terminate()
            self.panel.wait(timeout=5)
            self.panel = None

class Linux:
    def window(self, prompt):
        ids = subprocess.run(["xdotool", "search", "--onlyvisible", "--name", "^"+name],
                             capture_output=True, text=True).stdout.split()
        for item in ids:
            pid = subprocess.run(["xdotool","getwindowpid",item],text=True,capture_output=True)
            if pid.returncode and "BadWindow" in pid.stderr:
                continue
            pid.check_returncode()
            owner = int(pid.stdout)
            if gecko and not prompt:
                file=Path(f"/proc/{owner}/cmdline")
                if file.exists() and b"gecko/application.ini" in file.read_bytes():
                    return item
            if owner == process.pid and not prompt:
                return item
            if prompt and f"PPid:\t{process.pid}\n" in Path(f"/proc/{owner}/status").read_text():
                return item

    def submit(self, code, password):
        self.focus(True)
        run("xdotool", "type", "--delay", 45, code)
        run("xdotool", "key", "Tab")
        run("xdotool", "type", "--delay", 45, password)
        run("xdotool", "key", "Return")

    def search(self, value):
        if value == "next":
            run("xdotool","key","Return")
        elif value == "prev":
            run("xdotool","key","shift+Return")
        else:
            run("xdotool","type","--delay",45,value)

    def snap(self, file):
        run("import", "-window", window, file)
        return run("xdotool", "getwindowname", window)

    def click(self, x, y):
        geom = dict(line.split("=") for line in run("xdotool", "getwindowgeometry", "--shell", window).splitlines())
        run("xdotool", "mousemove", "--window", window, int(geom["WIDTH"])-x, int(geom["HEIGHT"])-y, "click", "1")

    def focus(self, active):
        if active:
            run("xdotool","windowfocus","--sync",window)
            if hasattr(self,"focus_window"):
                api,display,other = self.focus_window
                api.XDestroyWindow(display,other)
                api.XCloseDisplay(display)
                del self.focus_window
            return
        api = ctypes.CDLL("libX11.so.6")
        api.XOpenDisplay.restype = ctypes.c_void_p
        display = ctypes.c_void_p(api.XOpenDisplay(None))
        assert display.value
        root = api.XDefaultRootWindow(display)
        api.XCreateSimpleWindow.restype = ctypes.c_ulong
        other = api.XCreateSimpleWindow(display, root, 7, 10, 90, 75, 0, 0, 0xffffff)
        api.XMapWindow(display, other)
        api.XSync(display, 0)
        run("xdotool", "windowfocus", "--sync", other)
        self.focus_window = (api, display, other)


class Windows:
    def __init__(self):
        import ctypes.wintypes as w
        self.rect = w.RECT()
        self.api = ctypes.windll.user32
        self.api.SetProcessDPIAware()

    def window(self, prompt):
        found = []
        children = set()
        if gecko and not prompt:
            listing=run("pwsh","-NoProfile","-Command", "Get-CimInstance Win32_Process -Filter \"Name='firefox.exe'\" | Where-Object { $_.CommandLine -like '*gecko*application.ini*' } | ForEach-Object { $_.ProcessId }")
            children={int(item) for item in listing.split()}
        @ctypes.WINFUNCTYPE(ctypes.c_int, ctypes.c_void_p, ctypes.c_void_p)
        def visit(hwnd, lp):
            if self.api.IsWindowVisible(hwnd):
                title = self.title(hwnd)
                pid = ctypes.c_ulong()
                self.api.GetWindowThreadProcessId(hwnd, ctypes.byref(pid))
                if title.startswith(name) and ((prompt and title.endswith("WebToApp") and pid.value != process.pid)
                                                or (not prompt and (pid.value in children if gecko else pid.value == process.pid))):
                    found.append(hwnd)
            return 1
        self.api.EnumWindows(visit, 0)
        return found[0] if found else None

    def title(self, hwnd):
        title = ctypes.create_unicode_buffer(512)
        self.api.GetWindowTextW(hwnd, title, len(title))
        return title.value

    def submit(self, code, password):
        self.focus(True)
        time.sleep(.4)
        assert self.api.GetForegroundWindow() == window
        self.type_keys(code + "\t" + password + "\r")

    def search(self, value):
        assert self.api.GetForegroundWindow() == window
        if value == "prev":
            self.api.keybd_event(16,0,0,0)
        try:
            self.type_keys("\r" if value in ("next","prev") else value)
        finally:
            if value == "prev":
                self.api.keybd_event(16,0,2,0)

    def type_keys(self, value):
        for char in value:
            key = ord(char.upper())
            self.api.keybd_event(key, 0, 0, 0)
            self.api.keybd_event(key, 0, 2, 0)
            time.sleep(.05)

    def bounds(self):
        assert self.api.GetWindowRect(window, ctypes.byref(self.rect))
        r = self.rect
        return r.left, r.top, r.right-r.left, r.bottom-r.top

    def snap(self, file):
        x,y,w,h = self.bounds()
        run("pwsh", "-NoProfile", "-Command", f"""
        $ErrorActionPreference = 'Stop'
        Add-Type -AssemblyName System.Drawing
        $bmp = [Drawing.Bitmap]::new({w},{h})
        $g = [Drawing.Graphics]::FromImage($bmp)
        $g.CopyFromScreen({x},{y},0,0,$bmp.Size)
        $bmp.Save('{file.name}', [Drawing.Imaging.ImageFormat]::Png)
        $g.Dispose()
        $bmp.Dispose()
        """)
        if file.parent != Path.cwd():
            Path(file.name).replace(file)
        return self.title(window)

    def click(self, x, y):
        from ctypes.wintypes import POINT
        assert self.api.GetClientRect(window,ctypes.byref(self.rect))
        corner = POINT(self.rect.right-x, self.rect.bottom-y)
        assert self.api.ClientToScreen(window,ctypes.byref(corner))
        assert self.api.GetForegroundWindow() == window
        self.api.SetCursorPos(corner.x,corner.y)
        time.sleep(.15)
        self.api.mouse_event(2,0,0,0,0)
        self.api.mouse_event(4,0,0,0,0)

    def focus(self, active):
        self.api.ShowWindow(window, 9 if active else 6)
        if active:
            if not self.title(window).endswith("WebToApp"):
                width = min(940, self.api.GetSystemMetrics(0)-42)
                height = min(680, self.api.GetSystemMetrics(1)-88)
                self.api.SetWindowPos(window,0,16,16,width,height,0)
            self.api.SetForegroundWindow(window)


def shot(label):
    title = driver.snap(output/(system+"-"+label+".png"))
    evidence["titles"][label] = title
    print(label, title, flush=True)
    return title


def check_extensions():
    initial = events[-1]
    assert initial['liveGecko']==gecko and initial['pageMenu']
    assert initial['cookieStored'] and initial['storageSet']
    width,height=initial['viewport']
    def click(x,y):
        driver.click(round(x),round(y))
        time.sleep(.6)
    def page():
        click(28, height*.6-24)
    click(38,40)
    shot("menu")
    if initial.get("canFind"):
        click(94,185)
        center,top,closeX,closeY=wait_for(lambda: events[-1].get("panel"),6)
        click(width-center+42,height-top-36)
        evidence["find"]=[]
        for command,index in (("delta",1),("next",2),("next",1),("prev",2)):
            cursor=len(events)
            driver.search(command)
            wait_for(lambda: len(events)>cursor and events[-1]["find"]["index"]==index,6)
            result=events[-1]["find"]
            assert result["word"].lower()=="delta" and (result["total"]==2 or not result["highlights"]),result
            evidence["find"].append(result)
            if command=="prev":
                shot("find")
        click(width-closeX,height-closeY)
        wait_for(lambda: "panel" not in events[-1] and events[-1]["find"]["index"]==0 and events[-1]["find"]["total"]==0,5)
        evidence["findCleared"]=True
        click(38,40)
    click(110,140)
    time.sleep(.7)
    shot("media")
    center,top,closeX,closeY=wait_for(lambda: events[-1].get("panel"),5)
    click(width-center-185,height-top-239)
    def image():
        for file in downloads.glob("generic_image_*.png"):
            if file.stat().st_mtime>started-2 and file.read_bytes()==sample_image():
                return file
    actual=wait_for(image,12)
    evidence['media']=dict(bytes=actual.stat().st_size,sha256=hashlib.sha256(actual.read_bytes()).hexdigest(),private=True)
    (output/(system+"-download.png")).write_bytes(actual.read_bytes())
    click(width-closeX,height-closeY)
    page()
    shot("page")
    click(width/2,54)
    shot("confirm")
    cursor=len(events)
    click(width/2-100,54)
    wait_for(lambda: len(events)>cursor and any(e.get("visit")!=initial["visit"] for e in events[cursor:]),20)
    assert not events[-1]['cookie'] and not events[-1]['previous'],events[-1]
    evidence['cleared']=True
    shot("cleared")
    page()
    click(width/2-100,112)
    assert process.wait(timeout=20)==0
    evidence["exit"]=True


def verify():
    global window
    window = wait_for(lambda: driver.window(True), 60)
    time.sleep(2)
    driver.focus(True)
    if system == "linux":
        driver.focus(True)
        def rendered():
            frame = output/"linux-gate.png"
            driver.snap(frame)
            return int(run("convert", frame, "-format", "%k", "info:")) > 64
        wait_for(rendered)
        time.sleep(.5)
    if system == "windows":
        def painted():
            x, y, width, height = driver.bounds()
            dc = driver.api.GetDC(0)
            try:
                colors = [ctypes.windll.gdi32.GetPixel(dc, x+width//3, y+i) for i in range(height//2, height-25, 8)]
                return sum(1 for c in colors if (c & 255)<60 and ((c>>8)&255)>70) >= 3
            finally:
                driver.api.ReleaseDC(0,dc)
        wait_for(painted, 60)
    shot("gate")
    for label, code, password in [("invalid-code", "wrong", "grove8test"), ("invalid-password", "river921", "wrong")]:
        driver.submit(code, password)
        time.sleep(2)
        assert driver.window(True) == window and not requests and not events
        shot(label)
    if mode == "SOCKS":
        for code in ("unsigned","stale","expired"):
            driver.submit(code, "grove8test")
            time.sleep(2.3)
            assert driver.window(True) == window and not requests and not events
            shot(code)
    driver.submit("river921", "grove8test")
    wait_for(lambda: not driver.window(True), 30)
    if system == "macos":
        time.sleep(3)
    window = wait_for(lambda: driver.window(False),55)
    driver.focus(True)
    time.sleep(2)
    if sealed:
        wait_for(lambda: "VITE-" in shot("site"), 35)
        assert not requests and not events
        return
    wait_for(lambda: events)
    if system == "linux":
        driver.click(470,370)
        time.sleep(.5)
    shot("site")
    assert "http://portal.harbor.test/" in requests
    assert "http://portal.harbor.test/allowed" in requests
    assert all(events[-1].get(k) for k in ["allowed","module","hidden","fetch","xhr","image"])
    assert not any("ads.harbor.test" in url for url in requests)
    if mode in ("BASIC", "SOCKS", "PAC", "DNS", "FOX"):
        assert events[-1]["beacon"]
        route = evidence["route"]
        if mode == "SOCKS":
            assert events[-1]["tracker"]
            assert route["socks"] and all(x == ["portal.harbor.test",80] for x in route["socks"])
            records = route["activation"]
            assert [r["result"] for r in records] == ["denied","bad-signature","wrong-nonce","expired","accepted"]
            assert len({r["nonce"] for r in records}) == len(records)
            assert len({r["device"] for r in records}) == 1
        if mode == "BASIC":
            assert route["basic"] >= 1
        if mode in ("PAC","DNS","FOX"):
            assert route["pac"] == 1
    driver.focus(True)
    if interactive:
        check_extensions()
        return
    initial = events[-1]["dark"]
    driver.click(38, 40)
    time.sleep(.5)
    shot("menu")
    driver.click(111 if mode == "SOCKS" else 70, 179 if mode == "SOCKS" else 141)
    time.sleep(.8)
    shot("extension")
    wait_for(lambda: events[-1]["dark"] != initial, 5)
@contextmanager
def serve(mode, route):
    if mode in ("BASIC","PAC","SOCKS","DNS","FOX"):
        from routing_fixture import services
        with services(mode, Proxy, route):
            yield
    else:
        with ThreadingHTTPServer(("127.0.0.1",48773), Proxy) as server:
            threading.Thread(target=server.serve_forever,daemon=True).start()
            try:
                yield
            finally:
                server.shutdown()


if __name__ == "__main__":
    if sys.argv[1:2] == ["--serve"]:
        mode = sys.argv[2].upper() if len(sys.argv)>2 else "SECURE"
        if mode not in ("BASIC","SOCKS","PAC","SECURE","DNS","FOX"):
            raise SystemExit("Use BASIC, SOCKS, PAC, DNS, FOX or SECURE")
        with serve(mode, {}):
            print("Harbor Secure ·", mode, "· Ctrl+C", flush=True)
            try:
                threading.Event().wait()
            except KeyboardInterrupt:
                raise SystemExit(0)
    app, directory, mode = sys.argv[1:]
    output = Path(directory).resolve()
    output.mkdir(parents=True, exist_ok=True)
    sealed = mode.upper() in ("SEALED","BOARD")
    gecko = mode in ("FOX","BOARD")
    interactive = mode in ("DNS","FOX")
    started = time.time()
    if gecko and sys.platform=="darwin":
        assert Path(os.environ["WTA_FIREFOX_BIN"]).is_file()
    name = "Harbor Board" if sealed else "Harbor Secure"
    system, driver = {"darwin": ("macos",Mac), "linux": ("linux",Linux), "win32": ("windows",Windows)}[sys.platform]
    driver = driver()
    evidence = dict(requests=requests, events=events, titles={}, passed=False)
    evidence["route"] = {}
    evidence['gecko'] = gecko
    if interactive:
        runtime = Path(app).resolve().parent
        if system=="macos": runtime=runtime.parent/"Resources"
        appid=json.loads((runtime/"runtime/access.json").read_bytes())["id"]
        assert appid.startswith('com.w2a.') and appid.isascii() and all(ch.isalnum() or ch in '.-' for ch in appid)
        data={"macos":Path.home()/"Library/Application Support","linux":Path.home()/".local/share","windows":Path(os.environ.get("LOCALAPPDATA","."))}[system]
        downloads=data/appid/"Downloads"
    with serve(mode, evidence["route"]):
        process = subprocess.Popen([app], cwd=Path(app).resolve().parent)
        try:
            verify()
            evidence["passed"] = True
        finally:
            (output/(system+".json")).write_text(json.dumps(evidence,indent=2))
            if system=="macos":
                driver.close_panel()
            if system=="macos" and process.poll() is None:
                prompt=driver.window(True)
                if prompt:
                    subprocess.run([os.environ["MAC_CONTROL"],str(prompt),"exit"])
            if gecko and process.poll() is None:
                window = driver.window(False)
                if window:
                    if system == "macos":
                        driver.call("exit")
                    elif system == "windows":
                        driver.api.PostMessageW(window, 0x10, 0, 0)
                    else:
                        run("xdotool", "windowclose", window)
                    try:
                        process.wait(timeout=10)
                    except subprocess.TimeoutExpired:
                        process.terminate()
            if process.poll() is None:
                process.terminate()
                process.wait(timeout=10)
