#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
serial="${1:?Pass an authorized adb serial}"
dest="${2:?Pass a new output directory}"
templates="${3:-build/desktop/templates}"
apkroot="${4:-app/build/outputs/apk}"
pkg=com.webtoapp.desktopprobe
device=(adb -s "$serial")
python3 - "$apkroot" <<'PYTHON'
import json, pathlib, sys, zipfile
apk = pathlib.Path(sys.argv[1])
for subdir, package in (("standard/debug", "com.webtoapp.desktopprobe"), ("androidTest/standard/debug", "com.webtoapp.desktopprobe.test")):
    if json.loads((apk / subdir / "output-metadata.json").read_text())["applicationId"] != package:
        raise SystemExit("Run scripts/desktop/build-probe.sh before installing the probe")
with zipfile.ZipFile(apk / "standard/debug/app-standard-debug.apk") as z:
    z.getinfo("lib/arm64-v8a/libwta_macos_sign.so")
PYTHON
test "$("${device[@]}" shell getprop ro.product.cpu.abi | tr -d '\r')" = arm64-v8a
for target in MACOS_ARM64 WINDOWS_X64 LINUX_X64; do
    test -s "$templates/$target"
done
test ! -e "$dest"
mkdir -p "$dest"
"${device[@]}" install -r -t "$apkroot"/standard/debug/app-standard-debug.apk
"${device[@]}" install -r -t "$apkroot"/androidTest/standard/debug/app-standard-debug-androidTest.apk
"${device[@]}" shell run-as "$pkg" mkdir -p files/desktop-probe
params=()
for target in MACOS_ARM64 WINDOWS_X64 LINUX_X64; do
    binary="$templates/$target"
    test -s "$binary"
    digest="$(shasum -a 256 "$binary" | cut -d' ' -f1)"
    "${device[@]}" shell -T run-as "$pkg" dd of="files/desktop-probe/$target" bs=65536 < "$binary"
    params+=(-e "$target" "$digest")
done
"${device[@]}" shell am instrument -w -r -e class com.webtoapp.core.desktopbuilder.DesktopExportTest "${params[@]}" "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee "$dest/instrumentation.txt"
grep -q 'OK (1 test)' "$dest/instrumentation.txt"
for name in android.json macos.zip windows.zip linux.tar.gz; do
    "${device[@]}" exec-out run-as "$pkg" cat "files/desktop-probe/exports/$name" > "$dest/$name"
done
python3 scripts/desktop/verify-payload.py "$dest" "$templates" > "$dest/integrity.json"
cat "$dest/android.json"
