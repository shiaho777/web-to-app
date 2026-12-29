#!/usr/bin/env bash
set -euo pipefail
folder="$(cd "${1:?Android export directory}" && pwd)"
archive="$folder/macos.zip"
expected="$(plutil -extract artifacts.0.sha256 raw -o - "$folder/android.json")"
title="$(plutil -extract title raw -o - "$folder/android.json")"
test "$(shasum -a 256 "$archive" | cut -d' ' -f1)" = "$expected"
temp="$(mktemp -d)"
trap 'find "$temp" -depth -delete' EXIT
case "$title" in
    SECURE|BASIC|PAC|SOCKS|DNS|FOX) project="Harbor Secure" ;;
    SEALED|BOARD) project="Harbor Board" ;;
    WTA-*) project="Orbit Notes" ;;
    "Example Domain") project="Example Web" ;;
    WEB-harbor) project="Harbor Live" ;;
    VITE-*) project="Harbor Board" ;;
    RUN-OPEN) project="Harbor Open" ;;
    RUN-GUARD) project="Harbor Guard" ;;
    RUN-PRIVATE) project="Harbor Private" ;;
    *) exit 1 ;;
esac
bundle="$temp/$project.app"
ditto -x -k "$archive" "$temp"
test -x "$bundle/Contents/MacOS/WebToApp"
plutil -lint "$bundle/Contents/Info.plist"
codesign --verify --strict --deep --verbose=4 "$bundle"
codesign -dv --verbose=4 "$bundle" 2>&1 | tee "$folder/signature.txt"
grep -q '^Signature=adhoc' "$folder/signature.txt"
if [[ "$title" =~ ^(SECURE|SEALED|BASIC|PAC|SOCKS|DNS|FOX|BOARD)$ ]]; then
    runtime="$bundle/Contents/Resources/runtime"
    identifier="$(plutil -extract id raw -o - "$runtime/access.json")"
    grep -Fx "Identifier=$identifier" "$folder/signature.txt"
    test "$(plutil -extract CFBundleIdentifier raw -o - "$bundle/Contents/Info.plist")" = "$identifier"
    test ! -e "$runtime/config.json"
    sw_vers >>"$folder/signature.txt"
    swiftc "$(dirname "$0")/protected-window.swift" -o "$temp/control"
    MAC_CONTROL="$temp/control" python3 "$(dirname "$0")/protected-fixture.py" "$bundle/Contents/MacOS/WebToApp" "$folder" "$title"
    printf x >>"$runtime/project.wta"
    if codesign --verify --strict --deep --verbose=3 "$bundle" >"$folder/altered-copy.txt" 2>&1; then exit 1; fi
    grep -F project.wta "$folder/altered-copy.txt"
    exit 0
fi
config="$bundle/Contents/Resources/runtime/config.json"
test "$(plutil -extract name raw -o - "$config")" = "$project"
identifier="$(plutil -extract identifier raw -o - "$config")"
if [[ "$project" == "Orbit Notes" ]]; then
    test "$identifier" = "org.webtoapp.orbitnotes"
fi
grep -Fx "Identifier=$identifier" "$folder/signature.txt"
test "$(plutil -extract CFBundleIdentifier raw -o - "$bundle/Contents/Info.plist")" = "$identifier"
if [[ "$title" == RUN-* && -z "${WTA_STAGE:-}" ]]; then
    mode="$(echo "${title#RUN-}" | tr A-Z a-z)"
    python3 "$(dirname "$0")/interaction-fixture.py" "$mode" "$folder/macos-events.json" \
        swift "$(dirname "$0")/mac-window.swift" "$bundle" "$title" "$folder/macos.png"
else
    swift "$(dirname "$0")/mac-window.swift" "$bundle" "$title" "$folder/macos.png"
fi
resource="$config"
if [[ "$project" == "Orbit Notes" ]]; then
    resource="$bundle/Contents/Resources/runtime/www/assets/app.js"
fi
printf '\n' >> "$resource"
if codesign --verify --strict --deep --verbose=4 "$bundle" > "$folder/altered-copy.txt" 2>&1; then
    echo 'Modified bundle passed verification' >&2
    exit 1
fi
grep -F "$(basename "$resource")" "$folder/altered-copy.txt"
echo "Verified macOS export $expected"
