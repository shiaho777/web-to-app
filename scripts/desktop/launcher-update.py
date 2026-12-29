import argparse
import gzip
import hashlib
import json
from pathlib import Path

from launcher_archive import launcher
from runtime_pack import TARGETS


def sha(data):
    return hashlib.sha256(data).hexdigest()


parser = argparse.ArgumentParser()
parser.add_argument("source", type=Path)
parser.add_argument("base", type=Path)
parser.add_argument("output", type=Path)
parser.add_argument("release")
parser.add_argument("--local-delta", action="store_true")
args = parser.parse_args()
assets = Path(__file__).resolve().parents[2] / "app/src/main/assets/desktop"
args.output.mkdir(exist_ok=True, parents=True)
base = json.loads((args.base / "templates.json").read_text())
updated = json.loads(json.dumps(base))
updated["runtimeRelease"] = base.get("runtimeRelease", base["release"])
updated["release"] = args.release
sums = []
for target in TARGETS:
    raw = launcher(args.source, target)
    if b"Invalid project proxy" not in raw:
        raise ValueError("Missing HTTPS proxy support")
    web_policy = 6
    if target == "MACOS_ARM64" and b"macNetworkRuntime" not in raw:
        raise ValueError("Missing macOS network runtime support")
    if b"choose_system_identity" not in raw or b"WebToApp local session" not in raw or b"webToAppFramePolicy" not in raw or b"/Users/" in raw or b"/home/runner/work/" in raw:
        raise ValueError(target)
    data = gzip.compress(raw, mtime=0)
    (args.output / (target + ".gz")).write_bytes(data)
    sums.append(sha(data) + "  " + target + ".gz")
    pin = updated["templates"][target]
    pin.pop("delta", None)
    pin.update(bytes=len(raw), sha256=sha(raw), compressed=len(data), compressedSha256=sha(data), webPolicy=web_policy)
    if args.local_delta:
        import bsdiff4

        previous = base["templates"][target]
        before = gzip.decompress((args.base / (target + ".gz")).read_bytes())
        if sha(before) != previous["sha256"]:
            raise ValueError(target)
        delta = bsdiff4.diff(before, raw)
        (assets / (target + ".bsdiff")).write_bytes(delta)
        previous.update(webPolicy=web_policy, delta={"sha256": sha(delta), "bytes": len(raw), "result": sha(raw)})
        print(target, len(delta), flush=True)
manifest = (json.dumps(updated, indent=2) + "\n").encode()
(args.output / "templates.json").write_bytes(manifest)
sums.append(sha(manifest) + "  templates.json")
(args.output / "SHA256SUMS").write_text("\n".join(sums) + "\n")
if args.local_delta:
    (assets / "templates.json").write_text(json.dumps(base, indent=2) + "\n")
