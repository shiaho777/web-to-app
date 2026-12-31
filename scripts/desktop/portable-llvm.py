import argparse
import base64
import hashlib
import io
import json
import re
import shutil
import tarfile
import tempfile
import zlib
from pathlib import Path

from artifact_download import download


def member(data):
    stream = zlib.decompressobj(31)
    content = stream.decompress(data)
    if not stream.eof:
        raise ValueError("Truncated Alpine package")
    return content, stream.unused_data


def package(data, checksum):
    _, payload = member(data)
    meta, files = member(payload)
    if base64.b64encode(hashlib.sha1(payload[:-len(files)]).digest()).decode() != checksum[2:]:
        raise ValueError("Package metadata differs from APKINDEX")
    with tarfile.open(fileobj=io.BytesIO(meta)) as control:
        info = control.extractfile(".PKGINFO").read()
        if b"datahash = " + hashlib.sha256(files).hexdigest().encode() not in info:
            raise ValueError("Alpine package digest mismatch")
    return tarfile.open(fileobj=io.BytesIO(files), mode="r:gz")


def prepare(base, arch):
    directory = base / ("llvm-" + ("arm64" if arch == "aarch64" else "x64"))
    cache = base / "alpine" / arch
    cache.mkdir(parents=True, exist_ok=True)
    url = f"https://dl-cdn.alpinelinux.org/alpine/v3.21/main/{arch}/"
    def valid_index(path):
        try:
            with tarfile.open(path, mode="r:gz") as apk:
                return bool(apk.extractfile("APKINDEX").read())
        except (tarfile.TarError, OSError, EOFError, KeyError):
            return False

    index = download(cache / "APKINDEX.tar.gz", [url + "APKINDEX.tar.gz"], valid_index).read_bytes()
    with tarfile.open(fileobj=io.BytesIO(index), mode="r:gz") as apk:
        rows = apk.extractfile("APKINDEX").read().decode().strip().split("\n\n")
    records = {}
    providers = {}
    for row in rows:
        item = dict(line.split(":", 1) for line in row.splitlines() if ":" in line)
        if "P" not in item:
            continue
        records[item["P"]] = item
        for name in item.get("p", "").split():
            if name.startswith("so:"):
                providers[name.split("=")[0]] = item["P"]
    required = {"clang19", "clang19-headers", "lld"}
    libs = {}
    packages = {}
    while required:
        name = required.pop()
        if name in packages:
            continue
        info = records[name]
        packages[name] = info
        for dep in info.get("D", "").split():
            if dep.startswith("so:"):
                provider = providers[dep]
                required.add(provider)
                libs[dep[3:]] = provider
    with tempfile.TemporaryDirectory(dir=base) as tmp:
        tree = Path(tmp)
        aliases = {}
        for name, info in sorted(packages.items()):
            asset = name + "-" + info["V"] + ".apk"
            print(arch, asset, flush=True)
            def valid_package(path):
                try:
                    with package(path.read_bytes(), info["C"]):
                        return True
                except (ValueError, tarfile.TarError, zlib.error, OSError, EOFError, KeyError):
                    return False

            mirror = url.replace("dl-cdn.alpinelinux.org", "dl-2.alpinelinux.org")
            data = download(cache / asset, [url + asset, mirror + asset], valid_package).read_bytes()
            info["sha256"] = hashlib.sha256(data).hexdigest()
            with package(data, info["C"]) as archive:
                for entry in archive:
                    path = Path(entry.name)
                    if ".." in path.parts or path.is_absolute():
                        raise ValueError(entry.name)
                    key = path.name
                    if entry.issym() or entry.islnk():
                        aliases[key] = Path(entry.linkname).name
                        continue
                    if not entry.isfile():
                        continue
                    if re.search(r"/clang/19(?:\.\d+)*/include/", entry.name):
                        target = tree / "resource/include" / entry.name.split("/include/", 1)[1]
                    elif key in ("clang", "clang-19", "lld", "lld-19", "ld.lld") or ".so" in key:
                        target = tree / "payload" / key
                    elif entry.name.startswith("usr/share/licenses/"):
                        target = tree / "resource" / entry.name.removeprefix("usr/share/")
                    else:
                        continue
                    target.parent.mkdir(parents=True, exist_ok=True)
                    with target.open("wb") as stream:
                        shutil.copyfileobj(archive.extractfile(entry), stream)
        def move(name, output):
            path = tree / "payload" / name
            seen = set()
            while not path.exists() and path.name in aliases and path.name not in seen:
                seen.add(path.name)
                path = path.with_name(aliases[path.name])
            if not path.exists():
                raise FileNotFoundError((name, sorted(p.name for p in path.parent.iterdir())))
            (tree / output).parent.mkdir(exist_ok=True)
            shutil.copyfile(path, tree / output)
        move("clang", "bin/clang")
        move("lld", "bin/lld")
        move("ld-musl-" + arch + ".so.1", "bin/ld-musl")
        for lib in libs:
            if not lib.startswith("libc.musl-"):
                move(lib, "lib/" + lib)
        shutil.rmtree(tree / "payload")
        if not (tree / "resource/include/stddef.h").exists():
            raise FileNotFoundError("Clang headers")
        inventory = {key: {field: item[field] for field in ("V", "L", "o", "sha256")} for key, item in packages.items()}
        (tree / "resource/packages.json").write_text(json.dumps(inventory, sort_keys=True, indent=2))
        tree.rename(directory)


parser = argparse.ArgumentParser()
parser.add_argument("base", type=Path)
args = parser.parse_args()
for arch in ("aarch64", "x86_64"):
    prepare(args.base, arch)
