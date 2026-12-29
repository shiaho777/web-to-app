import argparse
import json
import os
import shutil
import subprocess
import tempfile
from pathlib import Path

from runtime_pack import KINDS, architecture, executable_name, native_target, pack, paths


def copy_runtime(source, dest, kind):
    for src in paths(source):
        rel = src.relative_to(source)
        if kind == "go" and (rel.parts[0] in {"test", "doc"} or "testdata" in rel.parts):
            continue
        if kind == "python" and (src.suffix == ".pyc" or rel.name.endswith("._pth")):
            continue
        if kind == "node" and (rel.parts[:2] == ("lib", "node_modules") or rel.parts[0] == "node_modules"
                               or rel.name in {"npm", "npx", "corepack", "npm.cmd", "npx.cmd", "corepack.cmd"}):
            continue
        dst = dest / rel
        dst.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(src, dst)


def node_packages(source, root, lock):
    npm = source / ("node_modules" if os.name == "nt" else "lib/node_modules") / "npm/bin/npm-cli.js"
    if not npm.is_file():
        raise FileNotFoundError(npm)
    node = root / executable_name(native_target(), "node")
    abi = subprocess.check_output([node, "-p", "process.versions.modules+'-'+process.versions.napi"],
                                  cwd=root, text=True).strip()
    if len(abi.split("-")) != 2 or not all(part.isdecimal() for part in abi.split("-")):
        raise ValueError("Unknown Node module ABI")
    (root / ("wta-node-abi-" + abi)).touch()
    version = subprocess.check_output([node, "-p", "process.versions.node"], cwd=root, text=True).strip()
    if not all(part.isdecimal() for part in version.split(".")):
        raise ValueError("Invalid Node version")
    (root / ("wta-node-version-" + version)).touch()
    args = [node, npm, "--ignore-scripts", "--no-audit", "--no-fund", "--omit=dev", "--no-bin-links"]
    if lock:
        for name in ("package.json", "package-lock.json"):
            shutil.copyfile(lock / name, root / name)
        args.append("ci")
    else:
        (root / "package.json").write_text('{"name":"webtoapp-runtime","private":true}', encoding="utf-8")
        args.extend(["install", "--save-exact", "express@4", "fastify@5", "koa@2", "cors@2",
                     "dotenv@16", "body-parser@1", "ws@8", "socket.io@4", "ejs@3"])
    subprocess.run(args, cwd=root, check=True)


def python_packages(root, lock):
    python = root / executable_name(native_target(), "python")
    args = [python, "-I", "-m", "pip", "--isolated", "--disable-pip-version-check", "install",
            "--only-binary=:all:", "--no-compile", "--target", root / "packages"]
    if lock:
        args.extend(["--require-hashes", "-r", lock / "requirements.txt"])
    else:
        args.extend(["Flask>=3,<4", "uvicorn>=0.30,<1", "fastapi>=0.115,<1", "Django>=5.2,<6",
                     "waitress>=3,<4", "quart>=0.20,<1", "requests>=2.32,<3", "bottle>=0.13,<1"])
    subprocess.run(args, cwd=root, check=True)
    for name in ("bin", "Scripts"):
        directory = root / "packages" / name
        if directory.is_dir():
            shutil.rmtree(directory)


def php_settings(root):
    php = root / executable_name(native_target(), "php")
    version = subprocess.check_output([php, "-n", "-r", 'echo PHP_MAJOR_VERSION.".".PHP_MINOR_VERSION."-".(PHP_ZTS?"ts":"nts");'],
                                      cwd=root, text=True).strip()
    if version.split("-")[-1] not in ("ts", "nts") or not all(part.isdecimal() for part in version.split("-")[0].split(".")):
        raise ValueError("Invalid PHP ABI")
    (root / ("wta-php-version-" + version)).touch()
    settings = ["expose_php=Off", "display_errors=Off", "log_errors=On", "enable_dl=Off",
                "upload_max_filesize=64M", "post_max_size=72M", "memory_limit=256M"]
    directory = root / "ext"
    if directory.is_dir():
        settings.append('extension_dir="$' + '{WTA_PHP_EXT}"')
        for name in ("openssl", "pdo_sqlite", "sqlite3", "mbstring", "curl", "fileinfo", "gd", "intl",
                     "exif", "sodium", "zip", "mysqli", "pdo_mysql"):
            filename = f"php_{name}.dll" if os.name == "nt" else f"{name}.so"
            if (directory / filename).is_file():
                settings.append("extension=" + filename)
            elif os.name == "nt" and name in {"pdo_sqlite", "sqlite3", "mbstring", "openssl"}:
                raise FileNotFoundError(directory / filename)
    elif os.name == "nt":
        raise FileNotFoundError(directory)
    (root / "php.ini").write_text("\n".join(settings) + "\n", encoding="utf-8")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("source", type=Path)
    parser.add_argument("output", type=Path)
    parser.add_argument("--kind", action="append", choices=KINDS)
    parser.add_argument("--locks", type=Path)
    parser.add_argument("--archives", type=Path)
    args = parser.parse_args()
    target = native_target()
    out = args.output.resolve() / target
    out.mkdir(exist_ok=True, parents=True)
    locks = args.locks.resolve(strict=True) if args.locks else None
    for kind in args.kind or KINDS:
        source = (args.source / kind).resolve(strict=True)
        if out.is_relative_to(source) or (out / kind).exists():
            raise ValueError(f"Use a fresh runtime destination for {kind}")
        if not architecture(source / executable_name(target, kind), target):
            raise ValueError(f"Invalid {target} distribution at {source}")
        with tempfile.TemporaryDirectory(dir=out) as temp:
            stage = Path(temp) / kind
            stage.mkdir()
            copy_runtime(source, stage, kind)
            if kind == "node":
                node_packages(source, stage, locks)
            elif kind == "python":
                python_packages(stage, locks)
            elif kind == "php":
                php_settings(stage)
            stage.rename(out / kind)
        if args.archives:
            args.archives.mkdir(parents=True, exist_ok=True)
            info = pack(out / kind, args.archives, target, kind)
            record = args.archives / f"{target}-{kind}.json"
            record.write_text(json.dumps(info, sort_keys=True) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
