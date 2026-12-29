import hashlib
import json
from pathlib import Path

from runtime_pack import KINDS, TARGETS, digest


def write_release(templates, version, dest, assets=None):
    hashes = {}
    required = set(KINDS) | {"llvm-arm64", "llvm-x64", "sdk-php", "sdk-node", "sdk-python"}
    for target in TARGETS:
        item = templates[target]
        if not item["serverRuntime"] or set(item["engines"]) != required:
            raise ValueError(f"Incomplete release for {target}")
        hashes[target + ".gz"] = item["compressedSha256"]
        for kind, pin in item["engines"].items():
            name = kind + ".wtr" if kind.startswith("llvm-") else f"{target}-{kind}.wtr"
            if hashes.setdefault(name, pin["sha256"]) != pin["sha256"]:
                raise ValueError(f"Inconsistent shared runtime {name}")
    for name, expected in hashes.items():
        if digest(dest / name) != expected:
            raise ValueError(f"Cannot publish {name} with an inconsistent digest")
    manifest = json.dumps({"release": version, "schema": 9, "templates": templates}, indent=2) + "\n"
    hashes["templates.json"] = hashlib.sha256(manifest.encode()).hexdigest()
    (dest / "templates.json").write_text(manifest)
    (dest / "SHA256SUMS").write_text("".join(f"{value}  {name}\n" for name, value in sorted(hashes.items())))
    if assets is not None:
        assets.mkdir(exist_ok=True, parents=True)
        (assets / "templates.json").write_text(manifest)
        for target in TARGETS:
            (assets / (target + ".gz")).unlink(missing_ok=True)
            (assets / (target + ".bsdiff")).unlink(missing_ok=True)
