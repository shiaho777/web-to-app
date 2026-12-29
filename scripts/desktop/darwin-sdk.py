import argparse
import ast
import json
import shutil
from pathlib import Path

parser = argparse.ArgumentParser()
parser.add_argument("zig", type=Path)
parser.add_argument("abi", type=Path)
parser.add_argument("system", type=Path)
args = parser.parse_args()
args.system.mkdir(exist_ok=True, parents=True)
shutil.copyfile(args.zig / "lib/libc/darwin/libSystem.tbd", args.system / "libSystem.tbd")
items = [ast.literal_eval(line) for line in args.abi.read_text().splitlines() if line.strip()]
symbols = sorted({item["name"] for item in items if item["is_defined"]})
if not symbols:
    raise ValueError(args.abi)
(args.system / "libc++.tbd").write_text(
    "--- !tapi-tbd\ntbd-version: 4\ntargets: [ arm64-macos ]\ninstall-name: '/usr/lib/libc++.1.dylib'\n"
    "exports:\n  - targets: [ arm64-macos ]\n    symbols: " + json.dumps(symbols) + "\n...\n")
