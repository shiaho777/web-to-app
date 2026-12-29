import ast
import base64
import csv
import hashlib
import io
import json
import re
import sys
import tarfile
import zipfile
from email.parser import BytesParser
from pathlib import Path, PurePosixPath
from urllib.parse import urlsplit
from pip._vendor import requests
from pip._vendor.packaging.requirements import Requirement
from pip._vendor.packaging.specifiers import SpecifierSet
from pip._vendor.packaging.utils import canonicalize_name
from pip._vendor.packaging.version import Version

operation, requested, folder = sys.argv[6:]
root = Path(folder)
source = root / "source"
plan = root / "plan.json"
limit = 128 * 1024 * 1024


def fetch(url, maximum, dest=None):
    parsed = urlsplit(url)
    if parsed.scheme != "https" or parsed.hostname not in ("pypi.org", "files.pythonhosted.org"):
        raise ValueError("PyPI URL")
    with requests.get(url, stream=True, timeout=(12, 45), allow_redirects=False) as response:
        if response.status_code != 200:
            raise ValueError(f"PyPI HTTP {response.status_code}")
        size = 0
        checksum = hashlib.sha256()
        with dest.open("wb") if dest else io.BytesIO() as stream:
            for chunk in response.iter_content(65536):
                size += len(chunk)
                if size > maximum:
                    raise ValueError("PyPI size")
                checksum.update(chunk)
                stream.write(chunk)
            return checksum.hexdigest() if dest else json.loads(stream.getvalue())


def unpack(archive):
    prefix = None
    size = 0
    source.mkdir()
    with tarfile.open(archive, "r|gz") as tar:
        for index, item in enumerate(tar):
            parts = PurePosixPath(item.name).parts
            size += item.size
            if not parts or len(parts) > 64 or index > 20000 or size > limit or item.size < 0:
                raise ValueError("sdist size")
            prefix = prefix or parts[0]
            if parts[0] != prefix or ".." in parts or "\\" in item.name or item.name.startswith("/"):
                raise ValueError("sdist path")
            if item.isdir():
                continue
            if len(parts) == 1 or not item.isreg():
                raise ValueError("sdist entry")
            file = source.joinpath(*parts[1:])
            file.parent.mkdir(parents=True, exist_ok=True)
            with file.open("xb") as output:
                output.write(tar.extractfile(item).read())


def extensions():
    script = source / "setup.py"
    if not script.exists() or script.stat().st_size > 512000:
        raise ValueError(f"{requested} · setup.py")
    tree = ast.parse(script.read_bytes())
    constants = {node.targets[0].id: node.value for node in tree.body if isinstance(node, ast.Assign)
                 and len(node.targets) == 1 and isinstance(node.targets[0], ast.Name)}

    def literal(value):
        if isinstance(value, ast.Name):
            value = constants[value.id]
        return ast.literal_eval(value)

    output = []
    for call in ast.walk(tree):
        if not isinstance(call, ast.Call) or getattr(call.func, "id", getattr(call.func, "attr", "")) != "Extension":
            continue
        args = dict(zip(("name", "sources"), call.args))
        args.update({kw.arg: kw.value for kw in call.keywords})
        if set(args) - {"name", "sources", "include_dirs", "libraries", "define_macros", "language", "depends", "optional"}:
            raise ValueError(f"{requested} · Extension options")
        fields = {key: literal(value) for key, value in args.items()}
        names = fields["name"].split(".")
        if not all(re.fullmatch(r"[A-Za-z_]\w*", part) for part in names):
            raise ValueError("Extension name")
        defines = [key if value is None else f"{key}={value}" for key, value in fields.get("define_macros", [])]
        output.append(dict(name=names[-1], package=names[:-1], sources=fields["sources"],
                           include=fields.get("include_dirs", []), libraries=fields.get("libraries", []), defines=defines))
    if not output:
        raise ValueError(f"{requested} · Extension")
    return output


def prepare():
    req = Requirement(requested)
    if req.url:
        raise ValueError("PyPI requirement")
    name = canonicalize_name(req.name)
    releases = fetch(f"https://pypi.org/pypi/{name}/json", 32 * 1024 * 1024)["releases"]
    versions = [version for version in releases if re.fullmatch(r"[0-9]+(?:[.][0-9]+)*(?:(?:a|b|rc|[.]post|[.]dev)[0-9]+)?", version)]
    for version in sorted(req.specifier.filter(versions), key=Version, reverse=True):
        asset = next((item for item in releases[version] if item["packagetype"] == "sdist"
                      and not item["yanked"] and item["filename"].endswith(".tar.gz")
                      and SpecifierSet(item.get("requires_python") or "").contains(python)), None)
        if asset:
            break
    else:
        raise ValueError(f"{requested} · sdist")
    archive = root / "source.tar.gz"
    if fetch(asset["url"], limit, archive) != asset["digests"]["sha256"]:
        raise ValueError("sdist SHA-256")
    unpack(archive)
    info = BytesParser().parsebytes((source / "PKG-INFO").read_bytes())
    if canonicalize_name(info["Name"]) != name or Version(info["Version"]) != Version(version):
        raise ValueError("sdist metadata")
    if "requires-dist" in [value.lower() for value in info.get_all("Dynamic", [])]:
        raise ValueError(f"{requested} · Dynamic Requires-Dist")
    plan.write_text(json.dumps(dict(name=name.replace("-", "_"), version=str(Version(version)), extensions=extensions())))


def wheel():
    spec = json.loads(plan.read_text())
    prefix = spec["name"] + "-" + spec["version"]
    abi = "cp" + python.replace(".", "")
    tag = f"{abi}-{abi}-{platform_tag}"
    dist = prefix + ".dist-info"
    entries = {}
    for index, module in enumerate(spec["extensions"]):
        directory = root / f"module-{index}" / "release"
        for file in directory.iterdir():
            entries["/".join(module["package"] + [file.name])] = file
    for base in (source / "src", source):
        if not base.exists():
            continue
        for item in base.iterdir():
            if item.name in ("tests", "test", "setup.py", "conftest.py", "src"):
                continue
            if item.is_dir() and (item / "__init__.py").exists():
                for file in item.rglob("*"):
                    if file.is_file() and file.suffix in (".py", ".pyi", ".typed", ".json", ".txt"):
                        entries[file.relative_to(base).as_posix()] = file
            elif item.suffix == ".py":
                entries[item.name] = item
    entries[f"{dist}/METADATA"] = source / "PKG-INFO"
    entries[f"{dist}/WHEEL"] = f"Wheel-Version: 1.0\nGenerator: WebToApp\nRoot-Is-Purelib: false\nTag: {tag}\n".encode()
    record = io.StringIO()
    rows = csv.writer(record)
    with zipfile.ZipFile(wheelhouse / f"{prefix}-{tag}.whl", "x", zipfile.ZIP_DEFLATED) as archive:
        for path, item in entries.items():
            data = item if isinstance(item, bytes) else item.read_bytes()
            archive.writestr(path, data)
            checksum = base64.urlsafe_b64encode(hashlib.sha256(data).digest()).rstrip(b"=").decode()
            rows.writerow((path, f"sha256={checksum}", len(data)))
        rows.writerow((f"{dist}/RECORD", "", ""))
        archive.writestr(f"{dist}/RECORD", record.getvalue())


if operation == "prepare":
    prepare()
else:
    wheel()
