import argparse
import gzip
import hashlib
import json
import re
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path

parser = argparse.ArgumentParser()
parser.add_argument("serial")
parser.add_argument("destination", type=Path)
parser.add_argument("scenario", nargs="?", choices=["html", "web", "https", "frontend", "open", "guard", "private", "secure", "sealed", "socks", "basic", "pac", "dns", "fox", "board"], default="html")
parser.add_argument("--release-apk", type=Path)
parser.add_argument("--templates", type=Path)
parser.add_argument("--settings", type=Path)
parser.add_argument("--gecko", action="store_true")
parser.add_argument("--toolbar", action="store_true")
parser.add_argument("--fullscreen", action="store_true")
args = parser.parse_args()
if bool(args.release_apk) != bool(args.templates):
    parser.error("Pass --release-apk and --templates together")
serial, root, scenario = args.serial, args.destination, args.scenario
scripts = Path(__file__).resolve().parent
manifest = json.loads((scripts.parents[1] / "app/src/main/assets/desktop/templates.json").read_text())
targets = [
    ("MACOS_ARM64", "macOS-ARM64", "macos.zip"),
    ("WINDOWS_X64", "Windows-x64", "windows.zip"),
    ("LINUX_X64", "Linux-x64", "linux.tar.gz"),
]


def device(*command):
    return subprocess.check_output(["adb", "-s", serial, *command])


def shell(command):
    return device("shell", command).decode().strip()


def sha(data):
    return hashlib.sha256(data).hexdigest()


def pull(path, output):
    checksum = shell(f"sha256sum '{path}'").split()[0]
    if output.exists():
        if sha(output.read_bytes()) != checksum:
            raise SystemExit(f"Refusing to replace {output}")
        return checksum
    data = device("shell", "-T", f"cat '{path}'")
    if sha(data) != checksum:
        raise SystemExit(f"Transfer mismatch for {path}, received {len(data)} bytes")
    with output.open("xb") as archive:
        archive.write(data)
    return checksum


root.mkdir(parents=True, exist_ok=True)
site = {}
protected = scenario in ("secure", "sealed", "socks", "basic", "pac", "dns", "fox", "board")
if protected:
    if not args.release_apk:
        raise SystemExit("Protected fixtures require the release APK and templates")
    project = "Harbor Secure" if scenario not in ("sealed","board") else "Harbor Board"
    version, expected, settings = "1.0.0", scenario.upper(), {}
elif scenario == "html":
    project, version = "Orbit Notes", "2.4.1"
    with zipfile.ZipFile(root / "Orbit Notes.zip") as z:
        site = {key: z.read(key) for key in z.namelist() if not key.endswith("/")}
    expected = "WTA-" + json.loads(site["assets/session.json"])["id"]
    settings = dict(identifier="org.webtoapp.orbitnotes", zoom=12500, entry="home.html")
elif scenario == "web":
    project, version = "Harbor Live", "1.0.0"
    expected = "WEB-harbor"
    settings = dict(zoom=10000, userAgent="HarborLive/3.0", url="http://127.0.0.1:48763/board?team=coral#today")
elif scenario == "https":
    project, version = "Example Web", "1.0.0"
    expected = "Example Domain"
    settings = dict(zoom=10000, url="https://example.com/")
elif scenario in ("open", "guard", "private"):
    project, version = "Harbor " + scenario.title(), "1.0.0"
    expected = "RUN-" + scenario.upper()
    settings = dict(zoom=10000, url="http://127.0.0.1:48765/" + scenario)
elif scenario == "frontend":
    project, version = "Harbor Board", "1.0.0"
    prefix = project + "/dist/"
    with zipfile.ZipFile(root / (project + ".zip")) as z:
        site = {key[len(prefix):]: z.read(key) for key in z.namelist()
                if key.startswith(prefix) and not key.endswith("/")}
    expected = "VITE-" + json.loads(site["data/stock.json"])["batch"]
    settings = dict(zoom=10000, entry="index.html")
else:
    raise SystemExit("Unknown project type")
evidence = {}
if args.release_apk:
    path = shell("pm path com.webtoapp").removeprefix("package:")
    if not re.fullmatch(r"/[a-zA-Z0-9~_=./+-]+/base\.apk", path):
        raise SystemExit("Expected one installed WebToApp APK")
    installed = shell(f"sha256sum '{path}'").split()[0]
    if installed != sha(args.release_apk.read_bytes()):
        raise SystemExit("Installed host differs from the supplied release APK")
    flags = shell(r"dumpsys package com.webtoapp | grep -E '^[[:space:]]*(flags|pkgFlags)=\['")
    if "HAS_CODE" not in flags or "DEBUGGABLE" in flags:
        raise SystemExit("Expected a non-debuggable release host")
    with zipfile.ZipFile(args.release_apk) as apk:
        manifest = json.loads(apk.read("assets/desktop/templates.json"))
    evidence = dict(hostSha256=installed, packageFlags=flags, templateSource="pinned release files")
else:
    evidence = dict(templateSource="debug app private cache")
schema = manifest.get("schema", 3 if "compressedSha256" in manifest["templates"]["WINDOWS_X64"] else 2)
if schema >= 3:
    settings.update(blockPopups=False, downloads=True, showCountdown=False, scripts=[])
    if scenario in ("html", "frontend"):
        settings["background"] = [255, 255, 255]
if schema >= 4:
    settings["freshSession"] = False
if scenario in ("open", "guard", "private"):
    if schema not in (4, 5, 6, 7, 8, 9) or args.settings or (schema == 4 and scenario == "private"):
        raise SystemExit("Interaction tests require matching templates and fixed project settings")
    settings.update(blockPopups=scenario == "guard", downloads=scenario != "guard",
                    freshSession=scenario == "guard", refreshSeconds=5, showCountdown=True)
if schema >= 5:
    settings.update(persistCookies=scenario not in ("private", "guard"), resumeLastPage=scenario == "open")
if schema >= 6:
    settings.update(floatingBack=scenario in ("open", "private"), overscroll=scenario not in ("open", "private"))
if args.settings:
    extra = json.loads(args.settings.read_text())
    allowed = {"blockPopups", "downloads", "refreshSeconds", "showCountdown", "scripts", "zoom", "userAgent", "background", "freshSession", "persistCookies", "resumeLastPage", "floatingBack", "overscroll"}
    if not isinstance(extra, dict) or set(extra) - allowed:
        raise SystemExit("Invalid verification settings")
    settings.update(extra)
resources = {}
if schema in (7, 8, 9):
    if not args.release_apk:
        raise SystemExit("Verify page resources against a release APK")
    source = scripts.parents[1] / "app/src/main/assets/desktop"
    with zipfile.ZipFile(args.release_apk) as apk:
        def asset(name):
            data = apk.read("assets/desktop/" + name)
            if data != (source / name).read_bytes():
                raise SystemExit("APK contains stale desktop assets")
            return data
        settings.update(gecko=args.gecko, fullscreen=args.fullscreen, zoomEnabled=True,
                        privateDownloads=False, cacheEnabled=True,
                        thirdPartyCookies=False, domStorage=True, autoplay=False,
                        cleartextHosts=["127.0.0.1", "localhost"] if scenario in ("html", "frontend") else
                                       ["127.0.0.1"] if scenario in ("web", "open", "guard", "private") else [],
                        bootstrap="function(settings){const wtaReady=(" + asset("ready.js").decode() +
                                  ");const wtaTones=(" + asset("appearance.js").decode() +
                                  ")(settings.themeColors);(" + asset("browser.js").decode() + ")(settings,[])}")
        if args.gecko:
            for name in ("application.ini", "chrome.manifest", "chrome/main.js", "chrome/main.xhtml", "chrome/page.js"):
                resources["gecko/" + name] = asset("gecko/" + name)
    page = dict(domStorage=True, cache=True, rememberScroll=not settings["resumeLastPage"],
                swipe="TOP_EDGE", viewport="DEFAULT", width=0, downloads=settings["downloads"],
                blockPopups=settings["blockPopups"])
    if args.fullscreen:
        page["padding"] = [0, 0, 0, 0]
    if args.toolbar:
        page["controls"] = dict(title=True, url=True, back=True, forward=True, refresh=True, find=True, console=True)
    settings.update(page=page)
files = shell("ls -1t /sdcard/Download").splitlines()
results = []
with tempfile.TemporaryDirectory() as scratch:
    for target, platform, archive in targets:
        pattern = rf"{re.escape(project)}-{re.escape(version)}-{platform}-[0-9a-f]{{8}}\." + re.escape(archive.split(".", 1)[1])
        name = next((item for item in files if re.fullmatch(pattern, item)), None)
        if not name:
            raise SystemExit(f"Save {platform} from the build screen to Downloads first")
        output = root / archive
        checksum = pull("/sdcard/Download/" + name, output)
        pin = manifest["templates"][target]
        extra = {}
        if args.release_apk:
            packed = (args.templates / (target + ".gz")).read_bytes()
            if len(packed) != pin["compressed"] or sha(packed) != pin["compressedSha256"]:
                raise SystemExit(f"Release template mismatch for {platform}")
            cached = gzip.decompress(packed)
        else:
            original = shell(f"run-as com.webtoapp sha256sum 'files/file_library/{name}'").split()[0]
            if original != checksum:
                raise SystemExit(f"Document save mismatch for {platform}")
            extra["librarySha256"] = original
            cached_path = f"no_backup/desktop-templates/{target}/{pin['sha256']}"
            cached = device("shell", "-T", "run-as", "com.webtoapp", "cat", cached_path)
        if len(cached) != pin["bytes"] or sha(cached) != pin["sha256"]:
            raise SystemExit(f"Template mismatch for {platform}, received {len(cached)} bytes")
        (Path(scratch) / target).write_bytes(cached)
        results.append(dict(target=target, archive=archive, deviceName=name, bytes=output.stat().st_size,
                            sha256=checksum, templateSha256=sha(cached), **extra))
    report = dict(source="com.webtoapp UI + Android Downloads", release=manifest["release"],
                  fingerprint=shell("getprop ro.build.fingerprint"), abi=shell("getprop ro.product.cpu.abi"),
                  title=expected, project=project, scenario=scenario, artifacts=results, **evidence)
    (root / "android.json").write_text(json.dumps(report, indent=2) + "\n")
    if protected:
        proof = subprocess.check_output([sys.executable, str(scripts / "verify-payload.py"), str(root), scratch])
        (root / "integrity.json").write_bytes(proof)
        print(proof.decode())
        sys.exit(0)
    with zipfile.ZipFile(root / "windows.zip") as z:
        prefix = project + "/runtime/"
        config = json.loads(z.read(prefix + "config.json"))
        if scenario != "html":
            identifier = config.get("identifier", "")
            if not re.fullmatch(r"com\.w2a\.p[0-9a-f]{32}", identifier):
                raise SystemExit("Unexpected generated identifier")
            settings["identifier"] = identifier
        expected_config = dict(schema=schema, name=project, version=version, javaScript=True, **settings)
        if config != expected_config:
            differences = sorted(k for k in config.keys() | expected_config.keys() if k not in config or
                                 k not in expected_config or config[k] != expected_config[k])
            raise SystemExit(f"Unexpected mapping for {differences}")
        assets = {prefix + "www/" + key: value for key, value in site.items()}
        assets.update({prefix + name: data for name, data in resources.items()})
        assets[prefix + "icon.png"] = z.read(prefix + "icon.png")
        assets[prefix + "config.json"] = z.read(prefix + "config.json")
        if {key: z.read(key) for key in z.namelist() if key.startswith(prefix)} != assets:
            raise SystemExit("Exported resources do not match the project")
        (root / "config.json").write_text(json.dumps(config, indent=2) + "\n")
    proof = subprocess.check_output([sys.executable, str(scripts / "verify-payload.py"), str(root), scratch])
    (root / "integrity.json").write_bytes(proof)
    print(proof.decode())
