import gzip
import hashlib
import json
import os
import platform
import re
import shutil
import struct
import tempfile
from pathlib import Path


KINDS = ("node", "python", "php", "go", "gecko", "godot")
TARGETS = ("MACOS_ARM64", "WINDOWS_X64", "LINUX_X64")
LIMIT = 2 * 1024**3


def native_target():
    system = platform.system()
    machine = platform.machine().lower()
    if system == "Darwin" and machine in ("arm64", "aarch64"):
        return "MACOS_ARM64"
    if machine in ("amd64", "x86_64") and system in ("Linux", "Windows"):
        return system.upper() + "_X64"
    raise ValueError(f"No desktop template for {system} {machine}")


def digest(path):
    with path.open("rb") as stream:
        checksum = hashlib.sha256()
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            checksum.update(block)
        return checksum.hexdigest()


def executable_name(target, kind):
    if kind == "godot":
        return {"WINDOWS_X64": "godot.exe", "LINUX_X64": "bin/godot", "MACOS_ARM64": "Contents/MacOS/Godot"}[target]
    if kind == "gecko":
        return {"WINDOWS_X64": "firefox.exe", "LINUX_X64": "firefox", "MACOS_ARM64": "Contents/MacOS/firefox"}[target]
    if target == "WINDOWS_X64":
        return {"node": "node.exe", "python": "python.exe", "php": "php.exe", "go": "bin/go.exe"}[kind]
    return "bin/" + ("python3" if kind == "python" else kind)


def architecture(file, target):
    with file.open("rb") as stream:
        header = stream.read(64)
        if len(header) < 64:
            return False
        if target == "WINDOWS_X64":
            if header[:2] != b"MZ":
                return False
            stream.seek(int.from_bytes(header[60:64], "little"))
            return stream.read(6) == b"PE\0\0\x64\x86"
        if target == "LINUX_X64":
            return header[:6] == b"\x7fELF\x02\x01" and header[18:20] == b"\x3e\x00"
        if header[:4] in (b"\xca\xfe\xba\xbe", b"\xca\xfe\xba\xbf"):
            stride = 32 if header[3] == 191 else 20
            stream.seek(8)
            return any(stream.read(stride)[:4] == b"\x01\x00\x00\x0c"
                       for _ in range(min(int.from_bytes(header[4:8], "big"), 32)))
        return header[:8] == b"\xcf\xfa\xed\xfe\x0c\x00\x00\x01"


def paths(root, directory=None, parents=()):
    directory = directory or root
    real = directory.resolve(strict=True)
    if real in parents or not real.is_relative_to(root):
        raise ValueError(f"Invalid runtime link {directory}")
    for path in sorted(directory.iterdir()):
        if path.name in (".git", ".DS_Store", "__pycache__", ".npmrc", ".env", ".pypirc"):
            continue
        if path.is_dir():
            yield from paths(root, path, parents + (real,))
        elif path.is_file() and path.resolve().is_relative_to(root):
            yield path
        else:
            raise ValueError(f"Not a portable runtime file {path}")


def pack(root, dest, target, kind):
    root = root.resolve(strict=True)
    executable = executable_name(target, kind)
    if not architecture(root / executable, target):
        raise ValueError(f"{root / executable} does not target {target}")
    if kind == "gecko" and not any(root.rglob("omni.ja")):
        raise ValueError(f"Gecko resources missing in {root}")
    if kind == "go":
        if not (root / "src/runtime").is_dir() or not (root / "pkg/tool").is_dir():
            raise ValueError("The Go runtime needs src and pkg/tool")
    entries = []
    total = 0
    seen = set()
    for file in paths(root):
        path = file.relative_to(root).as_posix()
        if re.search(r'[\x00-\x1f:\\*?"<>|]', path) or any(part.endswith((" ", ".")) for part in path.split("/")):
            raise ValueError(f"Non-portable path {path}")
        if path.casefold() in seen:
            raise ValueError(f"Duplicate path {path}")
        seen.add(path.casefold())
        size = file.stat().st_size
        total += size
        if total > LIMIT or len(entries) >= 100000:
            raise ValueError("Runtime pack exceeds extraction limits")
        mode = path == executable or path.startswith("pkg/tool/") or bool(file.stat().st_mode & 0o111)
        entries.append([path, size, mode, digest(file)])
    if kind != "gecko" and not any(Path(entry[0]).name.lower().startswith(("license", "licence", "copying")) for entry in entries):
        raise ValueError(f"Include runtime licenses in {root}")
    meta = json.dumps({"format": 1, "target": target, "kind": kind, "binary": executable, "entries": entries},
                      separators=(",", ":"), ensure_ascii=False).encode()
    if len(meta) > 16 * 1024**2:
        raise ValueError("Runtime manifest exceeds extraction limits")
    output = dest / f"{target}-{kind}.wtr"
    with tempfile.TemporaryDirectory(dir=dest) as work:
        temp = Path(work) / "pack"
        with temp.open("wb") as raw, gzip.GzipFile(filename="", fileobj=raw, mode="wb", mtime=0, compresslevel=6) as stream:
            stream.write(b"WTR1" + struct.pack(">I", len(meta)) + meta)
            for path, size, _, _ in entries:
                with (root / path).open("rb") as data:
                    shutil.copyfileobj(data, stream, 1024 * 1024)
                    if data.tell() != size:
                        raise ValueError(f"Runtime changed while packing {path}")
        os.replace(temp, output)
    result = {"sha256": digest(output), "bytes": output.stat().st_size, "expanded": total}
    result.update(runtime_metadata(kind, entries))
    return result


def runtime_metadata(kind, entries):
    result = {}
    if kind in ("node", "python", "php"):
        folder, suffixes = {"node": ("node_modules/", (".node",)), "python": ("packages/", (".so", ".pyd")),
                            "php": ("ext/", (".dll", ".so"))}[kind]
        result["bindings"] = [name for name, *_ in entries if name.startswith(folder) and name.lower().endswith(suffixes)]
    if kind in ("node", "php"):
        for name, *_ in entries:
            version = re.fullmatch(rf"wta-{kind}-version-(\d+\.\d+(?:\.\d+|-(?:ts|nts)))", name)
            if version:
                result["runtimeVersion"] = version[1]
            marker = re.fullmatch(r"wta-node-abi-(\d+)-(\d+)", name)
            if marker:
                result.update(nodeAbi=int(marker[1]), napi=int(marker[2]))
    if kind == "python":
        seen = {entry[0].casefold() for entry in entries}
        versions = {match[1] for name in seen if (match := re.fullmatch(r"lib/python3\.(\d+)/os\.py", name))}
        versions.update(match[1] for name in seen if (match := re.fullmatch(r"python3(\d+)\.dll", name)))
        if len(versions) != 1:
            raise ValueError("Expected one CPython runtime version")
        result["python"] = "3." + versions.pop()
    return result

