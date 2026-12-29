import hashlib
import json
import plistlib
import struct
import sys
import tarfile
import zipfile
from pathlib import Path


def check(condition, reason):
    if not condition:
        raise SystemExit(reason)


def digest(data):
    return hashlib.sha256(data).hexdigest()


def macho_info(data):
    magic, cpu = struct.unpack_from("<II", data)
    check((magic, cpu) == (0xFEEDFACF, 0x0100000C), "Unexpected Mach-O target")
    count, length = struct.unpack_from("<II", data, 16)
    offset = 32
    signature = None
    for _ in range(count):
        command, size = struct.unpack_from("<II", data, offset)
        check(8 <= size <= 32 + length - offset, "Bad Mach-O load command")
        if command == 0x1D:
            check(signature is None and size == 16, "Invalid LC_CODE_SIGNATURE")
            signature = struct.unpack_from("<II", data, offset + 8)
        offset += size
    check(offset == 32 + length, "Invalid Mach-O header")
    return offset, signature


folder, templates = map(Path, sys.argv[1:])
report = json.loads((folder / "android.json").read_text())
archives = {"MACOS_ARM64": "macos.zip", "WINDOWS_X64": "windows.zip", "LINUX_X64": "linux.tar.gz"}
for item in report["artifacts"]:
    target = item["target"]
    check(archives.pop(target, None) == item["archive"], "Unexpected export")
    archive = folder / item["archive"]
    check(archive.stat().st_size == item["bytes"], f"Size mismatch: {archive}")
    check(digest(archive.read_bytes()) == item["sha256"], f"Digest mismatch: {archive}")
    check(digest((templates / target).read_bytes()) == item["templateSha256"], f"Template mismatch: {target}")
check(not archives, "Incomplete Android export")

project = report.get("project", "Orbit Notes")
mac = project + ".app/Contents/"
with zipfile.ZipFile(folder / "macos.zip") as z:
    files = {name: z.read(name) for name in z.namelist()}
    check(z.getinfo(mac + "MacOS/WebToApp").external_attr >> 16 & 0o111, "Missing macOS executable mode")
    check(files[mac + "_CodeSignature/CodeResources"], "Missing macOS resource seal")
    if report.get("scenario") in ("fox", "board"):
        info = plistlib.loads(files[mac + "Info.plist"])
        check("NSAppTransportSecurity" not in info, "Gecko must not change WKWebView HTTP policy")
    if report.get("scenario") in ("secure", "basic", "pac", "socks", "dns"):
        info = plistlib.loads(files[mac + "Info.plist"])
        expected_ats = {"NSExceptionDomains": {"portal.harbor.test": {"NSExceptionAllowsInsecureHTTPLoads": True}}}
        check(info.get("NSAppTransportSecurity") == expected_ats, "macOS HTTP exceptions must match the permitted host")
    unsigned = (templates / "MACOS_ARM64").read_bytes()
    signed = files[mac + "MacOS/WebToApp"]
    check(macho_info(unsigned)[1] is None, "Mac template already signed")
    header_end, signature = macho_info(signed)
    check(signature is not None, "Missing Mach-O signature")
    position, length = signature
    check(position >= len(unsigned) and length > 0 and position + length == len(signed), "Bad signature range")
    check(unsigned[header_end:] == signed[header_end:len(unsigned)], "Mach-O payload changed")
    prefix = mac + "Resources/runtime/"
    runtime = {key[len(prefix):]: data for key, data in files.items() if key.startswith(prefix)}
    check(files[mac + "Resources/AppIcon.icns"][16:] == runtime["icon.png"], "Unexpected macOS icon")

scenario = report.get("scenario", "html")
protected = scenario in ("secure","sealed","socks","pac","basic","dns","fox","board")
salts = set()
if protected:
    from protected_payload import verify
    runtime = verify(folder, report, runtime, salts)
elif scenario == "html":
    session = json.loads(runtime["www/assets/session.json"])
    check("WTA-" + session["id"] == report["title"], "Session mismatch")
elif scenario == "frontend":
    session = json.loads(runtime["www/data/stock.json"])
    check("VITE-" + session["batch"] == report["title"], "Frontend build mismatch")
elif scenario in ("web", "https", "open", "guard", "private"):
    expected_files = {"icon.png", "config.json"}
    if json.loads(runtime["config.json"]).get("gecko"):
        expected_files.update("gecko/" + name for name in
                              ("application.ini", "chrome.manifest", "chrome/main.xhtml", "chrome/main.js", "chrome/page.js"))
    check(set(runtime) == expected_files, "Unexpected embedded web content")
else:
    raise SystemExit("Unknown scenario")
expected = {project + "/runtime/" + name: data for name, data in runtime.items()}
def normalized(files):
    if not protected:
        return files
    prefix = project + "/runtime/"
    check(all(key.startswith(prefix) for key in files), "Unexpected unprotected resource")
    plain = verify(folder, report, {key[len(prefix):]: value for key,value in files.items()}, salts)
    return {prefix + key: value for key,value in plain.items()}


with zipfile.ZipFile(folder / "windows.zip") as z:
    files = {name: z.read(name) for name in z.namelist()}
    exe = files.pop(f"{project}/{project}.exe")
    check(normalized(files) == expected, "Windows project differs from macOS")
    original = (templates / "WINDOWS_X64").read_bytes()
    header = struct.pack("<IiiHHI", 40, 256, 512, 1, 32, 0)
    check(original.count(header) == 1, "Expected one template icon")
    start = original.index(header) + 40
    end = start + 256 * 256 * 4 + 256 * 256 // 8
    check(original[:start] == exe[:start] and original[end:] == exe[end:], "Unexpected PE changes")
    check(original[start:end] != exe[start:end], "Unchanged Windows icon")

with tarfile.open(folder / "linux.tar.gz") as tar:
    files = {entry.name: tar.extractfile(entry).read() for entry in tar if entry.isfile()}
    name = f"{project}/{project}"
    check(tar.getmember(name).mode & 0o111, "Missing Linux executable mode")
    check(files.pop(name) == (templates / "LINUX_X64").read_bytes(), "Unexpected ELF changes")
    check(normalized(files) == expected, "Linux project differs from macOS")

print(json.dumps({
    "title": report["title"],
    "protected": protected,
    "independentSalts": len(salts),
    "macSignatureOffset": position,
    "macSignatureBytes": length,
    "macPayloadMatchesUnsignedTemplate": True,
    "windowsExecutable": digest(exe),
    "windowsIconOnly": True,
    "linuxExecutableMatchesTemplate": True,
    "sharedFiles": {name: digest(data) for name, data in sorted(runtime.items())},
}, indent=2))
