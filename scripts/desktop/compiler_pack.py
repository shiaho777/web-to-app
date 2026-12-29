import json
import re
import tempfile
import zipfile
from pathlib import Path
from runtime_pack import LIMIT, digest


def archive(root, destination):
    with tempfile.TemporaryDirectory(dir=destination.parent) as work:
        temp = Path(work) / destination.name
        pin = write_archive(root, temp)
        temp.replace(destination)
        return pin


def write_archive(root, destination):
    seen = set()
    expanded = 0
    with zipfile.ZipFile(destination, "w", zipfile.ZIP_DEFLATED, compresslevel=6) as output:
        for item in sorted(root.rglob("*")):
            name = item.relative_to(root).as_posix()
            if item.name == ".DS_Store" or "__MACOSX" in item.parts:
                continue
            if item.is_symlink():
                raise ValueError(f"Unexpected link {item}")
            if item.is_dir():
                continue
            if not item.is_file() or "/" not in name or "\\" in name or len(name) > 2048:
                raise ValueError(item)
            expanded += item.stat().st_size
            seen.add(name)
            output.write(item, name)
    if not 0 < expanded <= LIMIT or len(seen) >= 100000 or destination.stat().st_size > LIMIT:
        raise ValueError(destination)
    return dict(sha256=digest(destination), bytes=destination.stat().st_size, expanded=expanded)


def build_packs(source, destination, target, engines, shared):
    for arch, machine in (("arm64", 183), ("x64", 62)):
        kind = "llvm-" + arch
        root = source / kind
        for program in ("ld-musl", "clang", "lld"):
            with (root / "bin" / program).open("rb") as stream:
                header = stream.read(20)
            if header[:6] != b"\x7fELF\x02\x01" or int.from_bytes(header[18:20], "little") != machine:
                raise ValueError(root / "bin" / program)
        if not (root / "resource/include/stddef.h").is_file():
            raise ValueError(root)
        if kind not in shared:
            shared[kind] = archive(root, destination / f"{kind}.wtr")
        engines[kind] = shared[kind]
    for kind in ("node", "php", "python"):
        key = "sdk-" + kind
        root = source / target / key
        config = json.loads((root / "sdk/config.json").read_text())
        if config["target"] != target or config["runtime"] != engines[kind]["sha256"]:
            raise ValueError(f"Rebuild {root} for this runtime")
        for entry in ("include", "cppInclude", "startup", "cppLink", "link"):
            for path in config[entry]:
                item = (root / path).resolve(strict=True)
                if not item.is_relative_to(root.resolve()):
                    raise ValueError(item)
        modules = []
        for folder in (root / "modules").glob("*"):
            if not re.fullmatch(r"[A-Za-z_][A-Za-z_0-9.-]*", folder.name) or not folder.is_dir():
                raise ValueError(folder)
            modules.append(folder.name)
        engines[key] = dict(archive(root, destination / f"{target}-{key}.wtr"), bindings=sorted(modules))
