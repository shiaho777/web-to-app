import argparse
import json
import shutil
from pathlib import Path
from pecl_sources import populate
from runtime_pack import TARGETS, digest


def prepare(args, kind):
    target = args.target
    windows = target == "WINDOWS_X64"
    mac = target == "MACOS_ARM64"
    root = args.output / target / ("sdk-" + kind)
    src = args.source / kind
    runtime = args.runtime / f"{target}-{kind}.wtr"
    root.mkdir(parents=True)
    (root / "sdk").mkdir()
    (root / "lib").mkdir()
    config = dict(runtime=digest(runtime), target=target, include=[], cppInclude=[], startup=[], link=[],
                  cppLink=[], companions={})

    def copy(item, name):
        output = root / name
        output.parent.mkdir(exist_ok=True, parents=True)
        if item.is_dir():
            shutil.copytree(item, output, dirs_exist_ok=True)
        else:
            shutil.copyfile(item, output)
        return name

    def headers(item, name, cpp=False):
        config["cppInclude" if cpp else "include"].append(copy(item, name))

    def library(item, key="link", name=None):
        config[key].append(copy(item, "lib/" + (name or item.name)))

    header = {"node": "node_api.h", "php": "php.h", "python": "Python.h"}[kind]
    matches = list((src / "include").rglob(header))
    if len(matches) != 1:
        raise ValueError(f"{kind} needs exactly one matching {header}")
    base = matches[0].parent
    if kind == "php" and base.name == "main":
        base = base.parent
    headers(base, "api")
    if kind == "php":
        config["include"].extend("api/" + name for name in ("main", "Zend", "TSRM", "ext", "ext/date/lib")
                                 if (base / name).is_dir())
    if (src / "modules").exists():
        copy(src / "modules", "modules")
    if windows:
        mingw = args.sysroot / "x86_64-w64-mingw32"
        headers(mingw / "include", "sys/windows")
        headers(mingw / "include/c++/v1", "cpp", True)
        lib = mingw / "lib"
        library(lib / "dllcrt2.o", "startup")
        library(lib / "crtbegin.o", "startup")
        candidates = {"node": ["node.lib"], "php": ["php8.lib", "php8ts.lib"],
                      "python": ["python" + args.python.replace(".", "") + ".lib"]}[kind]
        imports = [path for path in src.rglob("*.lib") if path.name.lower() in candidates]
        if len(imports) != 1:
            raise ValueError(f"{src} needs one of {candidates}")
        library(imports[0])
        for entry in ("libc++.a", "libc++abi.a", "libunwind.a"):
            if (lib / entry).exists():
                library(lib / entry, "cppLink")
        for entry in ("mingw32", "mingwex", "moldname", "ucrt", "msvcrt", "kernel32", "advapi32", "user32", "shell32",
                      "ole32", "uuid", "ws2_32", "bcrypt"):
            library(lib / f"lib{entry}.a")
        builtins, = (args.sysroot / "lib/clang").glob("*/lib/windows/libclang_rt.builtins-x86_64.a")
        library(builtins)
        library(lib / "crtend.o")
    else:
        include = args.sysroot / "lib/libc/include"
        if mac:
            for name in ("aarch64-macos-none", "any-macos-any"):
                if (include / name).exists():
                    headers(include / name, "sys/" + name)
            headers(args.sysroot / "lib/libcxx/include", "cpp", True)
            if (args.sysroot / "lib/libcxxabi/include").exists():
                headers(args.sysroot / "lib/libcxxabi/include", "abi", True)
            library(args.source / "system/libSystem.tbd")
            library(args.source / "system/libc++.tbd", "cppLink")
        else:
            for name in ("x86_64-linux-gnu", "generic-glibc", "x86-linux-any", "any-linux-any"):
                headers(include / name, "sys/" + name)
            system = args.source / "system"
            headers(system / "include/c++/v1", "cpp", True)
            for item in ("libc++.a", "libc++abi.a", "libunwind.a"):
                library(system / "lib" / item, "cppLink")
            for item in ("libc.so.6", "libm.so.6", "libpthread.so.0", "libdl.so.2"):
                library(system / "lib" / item)
    extras = args.source / "extras"
    if (extras / "include").is_dir():
        headers(extras / "include", "extras")
    for item in (extras / "lib").glob("*"):
        if (root / "lib" / item.name).exists():
            raise ValueError(item)
        copy(item, "lib/" + item.name)
    for folder in (extras / "runtime").glob("*"):
        config["companions"][folder.name] = [copy(item, "runtime/" + folder.name + "/" + item.name)
                                             for item in sorted(folder.iterdir())]
    if kind == "php":
        populate(root, target, args.output / "pecl")
    for folder in (src, args.sysroot, args.source / "system", extras):
        for item in folder.glob("LICENSE*"):
            copy(item, "licenses/" + folder.name + "/" + item.name)
    (root / "sdk/config.json").write_text(json.dumps(config, sort_keys=True))


parser = argparse.ArgumentParser()
parser.add_argument("target", choices=TARGETS)
parser.add_argument("source", type=Path)
parser.add_argument("sysroot", type=Path)
parser.add_argument("runtime", type=Path)
parser.add_argument("output", type=Path)
parser.add_argument("--python", required=True)
args = parser.parse_args()
for engine in ("python", "node", "php"):
    prepare(args, engine)
