import hashlib
import json
import subprocess
import time
from urllib.parse import quote


def file_hash(path, algorithm):
    digest = hashlib.new(algorithm)
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(1048576), b""):
            digest.update(block)
    return digest.hexdigest()


def release_asset(repository, tag, name, partial):
    release = json.loads(subprocess.check_output(["gh", "api", f"repos/{repository}/releases/tags/{quote(tag, safe='')}"]))
    asset = next((item for item in release["assets"] if item["name"] == name), None)
    if not asset:
        raise ValueError(f"Missing release asset {name}")
    offset = partial.stat().st_size if partial.exists() else 0
    if offset >= asset["size"]:
        offset = 0
    args = ["gh", "api", f"repos/{repository}/releases/assets/{asset['id']}", "-H", "Accept: application/octet-stream"]
    if offset:
        args.extend(["-H", f"Range: bytes={offset}-"])
    with partial.open("ab" if offset else "wb") as stream:
        subprocess.run(args, stdout=stream, check=True)
    if partial.stat().st_size != asset["size"]:
        if partial.stat().st_size > asset["size"]:
            partial.unlink()
        raise ValueError(f"Unexpected length for {name}")


def download(path, urls, verify, release=None, maximum=None):
    partial = path.with_name(path.name + ".part")
    if path.is_file() and verify(path):
        return path
    if partial.is_file() and verify(partial):
        partial.replace(path)
        return path
    routes = ([None] if release else []) + list(urls)
    if not routes:
        raise ValueError(path.name)
    for attempt in range(3):
        if attempt:
            time.sleep(attempt)
        for url in routes:
            try:
                if url is None:
                    release_asset(*release, path.name, partial)
                else:
                    command = ["curl", "--proto", "=https", "--proto-redir", "=https", "-fsSL",
                               "--connect-timeout", "20", "--speed-limit", "1", "--speed-time", "45",
                               "--continue-at", "-", "-o", str(partial)]
                    if maximum:
                        command.extend(["--max-filesize", str(maximum)])
                    result = subprocess.run(command + ["-w", "%{http_code}", url], stdout=subprocess.PIPE)
                    if result.stdout == b"416":
                        partial.unlink(missing_ok=True)
                        raise ValueError(f"Invalid range for {path.name}")
                    result.check_returncode()
                if not verify(partial):
                    partial.unlink(missing_ok=True)
                    raise ValueError(f"Invalid artifact {path.name}")
                partial.replace(path)
                return path
            except subprocess.CalledProcessError as exc:
                if url and exc.returncode in (33, 36, 63):
                    partial.unlink(missing_ok=True)
                error = exc
            except ValueError as exc:
                error = exc
    raise RuntimeError(f"Unable to download {path.name}") from error


def pinned(path, spec, maximum=None):
    algorithm = "sha512" if "sha512" in spec else "sha256"
    expected = spec[algorithm]
    release = None
    if "repo" in spec:
        release = spec["repo"], spec["tag"]
        urls = []
        if spec["repo"] in ("shiaho777/webtoapp-desktop-templates", "astral-sh/python-build-standalone", "godotengine/godot-builds"):
            asset = f"{spec['repo']}/releases/download/{quote(spec['tag'], safe='')}/{quote(path.name)}"
            urls.append("https://v6.gh-proxy.org/https://github.com/" + asset)
    else:
        url = spec["url"]
        urls = [url]
        for primary, mirror in (("https://nodejs.org/dist/", "https://npmmirror.com/mirrors/node/"),
                                ("https://dl.google.com/go/", "https://go.dev/dl/")):
            if url.startswith(primary):
                urls.append(mirror + url[len(primary):])
    return download(path, urls, lambda file: file_hash(file, algorithm) == expected, release, maximum)
