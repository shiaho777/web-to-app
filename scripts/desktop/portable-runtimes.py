import argparse
import hashlib
import json
import shutil
import subprocess
import tempfile
from contextlib import contextmanager
from pathlib import Path

from runtime_pack import TARGETS, KINDS, pack, executable_name


def run(*command, cwd=None):
    subprocess.run(command, check=True, cwd=cwd)


def notice(filename, repo, source, tag):
    output = inputs / filename
    path = f"repos/{repo}/contents/{source}?ref={tag}"
    data = subprocess.check_output(["gh", "api", path, "-H", "Accept: application/vnd.github.raw+json"])
    if not data.strip():
        raise ValueError(path)
    output.write_bytes(data)


def fetch(spec):
    name = spec.get("asset") or spec["url"].rsplit("/", 1)[1]
    path = inputs / name
    temp = inputs / (name + ".part")
    if not path.exists():
        if "repo" in spec:
            run("gh", "release", "download", spec["tag"], "-R", spec["repo"], "-p", name, "-O", temp, "--clobber")
        else:
            run("curl", "--proto", "=https", "--proto-redir", "=https", "-fsSL", "--retry", "4", "-o", temp, spec["url"])
    algo = "sha512" if "sha512" in spec else "sha256"
    data = hashlib.new(algo)
    with (path if path.exists() else temp).open("rb") as fp:
        for chunk in iter(lambda: fp.read(1048576), b""):
            data.update(chunk)
    if data.hexdigest() != spec[algo]:
        raise ValueError(f"Digest mismatch for {name}")
    if not path.exists():
        temp.replace(path)
    return path


def extract(path, root, strip=0, exclude=()):
    root.mkdir(exist_ok=True, parents=True)
    run("tar", "-xf", path, "-C", root, "--strip-components", str(strip), *["--exclude=" + item for item in exclude])


@contextmanager
def stage(target, kind, source, work):
    spec = source[kind]
    path = fetch(spec)
    win = target == "WINDOWS_X64"
    mac = target == "MACOS_ARM64"
    root = work / "runtime"
    root.mkdir()
    api = base / "sdk" / target / kind
    exe = root / executable_name(target, kind)
    if kind in ("python", "node", "php"):
        api.mkdir(exist_ok=True, parents=True)
    if kind == "gecko":
        if not spec["build"].endswith("-add-on-devel"):
            raise ValueError("Use an unbranded Gecko build")
        if mac:
            run("hdiutil", "attach", "-readonly", "-nobrowse", "-noverify", "-mountpoint", root, path)
            try:
                app, = root.glob("*.app")
                yield app
            finally:
                run("hdiutil", "detach", root)
            return
        extract(path, root, 1)
    if kind == "godot":
        extract(path, root, exclude=("__MACOSX", "*_console.exe"))
        if mac:
            root, = root.glob("*.app")
        else:
            binary, = root.glob("Godot_v*_win64.exe" if win else "Godot_v*.x86_64")
            exe.parent.mkdir(exist_ok=True)
            binary.rename(exe)
        shutil.copyfile(inputs / "LICENSE.godot", root / "LICENSE.godot")
        shutil.copyfile(inputs / "COPYRIGHT.godot", root / "COPYRIGHT.godot")
    if kind == "go":
        extract(path, root, 1, ("go/test", "go/doc", "testdata"))
    if kind == "node":
        extract(path, root, 1, ("node_modules", "include", "npm", "npx", "corepack", "*.cmd", "*.ps1"))
        extract(fetch(source["node-headers"]), api, 1)
        if win:
            shutil.copyfile(fetch(source["node-lib"]), api / "node.lib")
        shutil.copyfile(root / "LICENSE", api / "LICENSE")
        for name in ("package.json", "package-lock.json"):
            shutil.copyfile(base / "deps" / name, root / name)
        shutil.copytree(base / "deps/node_modules", root / "node_modules")
        (root / f"wta-node-abi-{spec['abi']}-{spec['napi']}").touch()
        (root / ("wta-node-version-" + spec["version"])).touch()
    if kind == "python":
        extract(path, root, 1, ("*.pyc", "*._pth", "__pycache__"))
        shutil.copytree(root / "include", api / "include", dirs_exist_ok=True)
        if win:
            lib = "python" + spec["version"].replace(".", "") + ".lib"
            shutil.copyfile(root / "libs" / lib, api / lib)
        for entry in root.glob("LICENSE*"):
            if entry.is_file():
                shutil.copyfile(entry, api / entry.name)
        platform = "windows" if win else "aarch64-apple-darwin" if mac else "x86_64-manylinux_2_28"
        packages = root / "packages"
        run("uv", "pip", "install", "--no-cache", "--only-binary", ":all:", "--python-version", spec["version"],
            "--python-platform", platform, "--target", packages, "-r", locks / (target + ".txt"))
        for name in ("bin", "Scripts"):
            if (packages / name).is_dir():
                shutil.rmtree(packages / name)
    if kind == "php":
        if win:
            extract(path, root)
            extract(fetch(source["php-devel"]), work / "dev")
            headers, = (work / "dev").rglob("php.h")
            shutil.copytree(headers.parent.parent, api / "include", dirs_exist_ok=True)
            lib, = (work / "dev").rglob("php8.lib")
            shutil.copyfile(lib, api / lib.name)
        else:
            extract(path, work / "php")
            exe.parent.mkdir()
            binary, = (work / "php").rglob("php")
            shutil.copy2(binary, exe)
        shutil.copyfile(inputs / "LICENSE.php", api / "LICENSE")
        shutil.copyfile(inputs / "LICENSE.php", root / "LICENSE.php")
        (root / ("wta-php-version-" + spec["abi"])).touch()
        ini = ["expose_php=Off", "display_errors=Off", "log_errors=On", "enable_dl=Off", "upload_max_filesize=64M",
               "post_max_size=72M", "memory_limit=256M"]
        if win:
            ini.append('extension_dir="${WTA_PHP_EXT}"')
            for name in "openssl pdo_sqlite sqlite3 mbstring curl fileinfo gd intl exif sodium zip mysqli pdo_mysql".split():
                if not (root / "ext" / f"php_{name}.dll").is_file():
                    raise FileNotFoundError(name)
                ini.append(f"extension=php_{name}.dll")
        (root / "php.ini").write_text("\n".join(ini) + "\n")
    yield root


parser = argparse.ArgumentParser()
parser.add_argument("base", type=Path)
parser.add_argument("kinds", choices=KINDS, nargs="+")
parser.add_argument("--target", choices=TARGETS)
parser.add_argument("--replace", action="store_true")
args = parser.parse_args()
base = args.base.resolve()
inputs = base / "inputs"
inputs.mkdir(parents=True, exist_ok=True)
locks = Path(__file__).resolve().parent / "portable"
sources = json.loads((locks / "sources.json").read_text())
if "node" in args.kinds:
    deps = base / "deps"
    deps.mkdir(exist_ok=True)
    for name in ("package.json", "package-lock.json"):
        shutil.copyfile(locks / name, deps / name)
    run("npm", "ci", "--ignore-scripts", "--no-audit", "--no-fund", "--omit=dev", "--no-bin-links", cwd=deps)
if "godot" in args.kinds:
    for filename in ("LICENSE", "COPYRIGHT"):
        notice(filename + ".godot", "godotengine/godot", filename + ".txt", sources[TARGETS[0]]["godot"]["tag"])
if "php" in args.kinds:
    notice("LICENSE.php", "php/php-src", "LICENSE", "php-8.4.23")
dest = base / "dist"
dest.mkdir(exist_ok=True)
for kind in args.kinds:
    for target in ([args.target] if args.target else TARGETS):
        pin = dest / f"{target}-{kind}.json"
        if not args.replace and pin.is_file() and pin.with_suffix(".wtr").is_file():
            continue
        print(target, kind, flush=True)
        with tempfile.TemporaryDirectory(dir=base) as directory:
            with stage(target, kind, sources[target], Path(directory)) as root:
                meta = pack(root, dest, target, kind)
                pin.write_text(json.dumps(meta, indent=2) + "\n")
