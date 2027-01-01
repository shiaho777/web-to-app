import argparse
import hashlib
import json
import re
from pathlib import Path
from zipfile import ZipFile


def inspect_bundle(path):
    with ZipFile(path) as bundle:
        metadata = json.loads(bundle.read("BUNDLE-METADATA/com.android.tools/r8.json"))
        files = [entry for entry in bundle.infolist() if re.fullmatch(r"base/dex/classes\d*\.dex", entry.filename)]
        digests = sorted(hashlib.sha256(bundle.read(entry)).hexdigest() for entry in files)
        if not files or digests != sorted(item["checksum"] for item in metadata["dexFiles"]):
            raise ValueError(f"{path}: DEX files do not match R8 metadata")
        metrics = {
            "bytes": path.stat().st_size,
            "dexBytes": sum(entry.file_size for entry in files),
            "dexCount": len(files),
            "r8": metadata["version"],
            "optimizedResources": metadata["resourceOptimization"]["isOptimizedShrinkingEnabled"],
        }
        for key in ("Optimization", "Obfuscation", "Shrinking"):
            metrics[key.lower()] = round(100 - metadata["stats"][f"no{key}Percentage"], 2)
        return metrics


def main():
    parser = argparse.ArgumentParser(description="Check the WebToApp Play release bundle against its embedded R8 statistics.")
    parser.add_argument("bundle", type=Path)
    parser.add_argument("--baseline", type=Path)
    args = parser.parse_args()
    current = inspect_bundle(args.bundle)
    report = {"current": current}
    if args.baseline:
        original = inspect_bundle(args.baseline)
        report["baseline"] = original
        report["delta"] = {
            key: round(current[key] - original[key], 2)
            for key in ("bytes", "dexBytes", "dexCount", "optimization", "obfuscation", "shrinking")
        }
    print(json.dumps(report, indent=2))
    if not current["optimizedResources"]:
        raise SystemExit("Optimized resource shrinking is off")
    for metric in ("optimization", "obfuscation", "shrinking"):
        if not 25 <= current[metric] <= 100:
            raise SystemExit(f"Check R8 {metric}: {current[metric]}%")


if __name__ == "__main__":
    main()
