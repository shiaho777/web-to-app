#!/usr/bin/env bash
set -euo pipefail
export LC_ALL=C.UTF-8
folder="$(cd "${1:?Android export directory}" && pwd)"
scratch="$(mktemp -d)"
trap 'find "$scratch" -depth -delete' EXIT
expected="$(python3 -c 'import json,sys; print(next(r["sha256"] for r in json.load(open(sys.argv[1]))["artifacts"] if r["archive"]=="linux.tar.gz"))' "$folder/android.json")"
export title="$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1]))["title"])' "$folder/android.json")"
test "$(sha256sum "$folder/linux.tar.gz" | cut -d' ' -f1)" = "$expected"
tar -xzf "$folder/linux.tar.gz" -C "$scratch"
project="$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1])).get("project", "Orbit Notes"))' "$folder/android.json")"
if [[ "$title" =~ ^(SECURE|SEALED|BASIC|PAC|SOCKS|DNS|FOX|BOARD)$ ]]; then
    if [[ "$title" != SEALED && "$title" != BOARD ]]; then test "$project" = "Harbor Secure"; else test "$project" = "Harbor Board"; fi
    export HOME="$scratch" XDG_RUNTIME_DIR="$scratch/run" LIBGL_ALWAYS_SOFTWARE=1 LP_NUM_THREADS=2 WEBKIT_DISABLE_COMPOSITING_MODE=1
    mkdir -m 700 "$XDG_RUNTIME_DIR"
    uname -m
    python3 - <<'PYTHON'
from ctypes import CDLL
webkit = CDLL("libwebkit2gtk-4.1.so.0")
print("WebKitGTK", ".".join(str(getattr(webkit, f"webkit_get_{key}_version")()) for key in ("major", "minor", "micro")))
PYTHON
    xvfb-run -a -s '-screen 0 1366x900x24' dbus-run-session -- python3 "$(dirname "$0")/protected-fixture.py" "$scratch/$project/$project" "$folder" "$title"
    exit 0
fi
case "$project" in
    "Orbit Notes"|"Harbor Live"|"Example Web"|"Harbor Board") ;;
    "Harbor Open"|"Harbor Guard"|"Harbor Private")
        if [[ -z "${WTA_STAGE:-}" ]]; then
            export WTA_PROFILE="$scratch/profile" WTA_DOWNLOADS="$scratch/profile/Downloads"
            mkdir -p "$WTA_PROFILE/.config" "$WTA_DOWNLOADS"
            printf 'XDG_DOWNLOAD_DIR="$HOME/Downloads"\n' >"$WTA_PROFILE/.config/user-dirs.dirs"
            python3 "$(dirname "$0")/interaction-fixture.py" "$(echo "${title#RUN-}" | tr A-Z a-z)" "$folder/linux-events.json" bash "$0" "$folder"
            exit 0
        fi
        ;;
    *) exit 1 ;;
esac
export window_helper="$(cd "$(dirname "$0")" && pwd)/linux_window.py"
export executable="$scratch/$project/$project"
export expected_title="$project — $title"
test -x "$executable"
suffix=""
if [[ "${WTA_STAGE:-}" == restart ]]; then
    export expected_title="$project — SESSION-${title#RUN-}"
    suffix=-restart
fi
export back="$folder/linux-back.png"
export capture="$scratch/linux.png" paused="$folder/linux-paused.png"
export HOME="${WTA_PROFILE:-$scratch}" XDG_RUNTIME_DIR="$scratch/run" LIBGL_ALWAYS_SOFTWARE=1 LP_NUM_THREADS=2 WEBKIT_DISABLE_COMPOSITING_MODE=1
mkdir -m 700 "$XDG_RUNTIME_DIR"
uname -m
python3 - <<'PYTHON'
from ctypes import CDLL
from ctypes.util import find_library

library = find_library("webkit2gtk-4.1")
if not library:
    raise SystemExit("WebKitGTK 4.1 is required")
webkit = CDLL(library)
print("WebKitGTK", ".".join(str(getattr(webkit, f"webkit_get_{part}_version")())
                             for part in ("major", "minor", "micro")))
PYTHON
xvfb-run -a -s '-screen 0 1366x900x24' dbus-run-session -- bash -eu <<'BASH'
"$executable" &
pid=$!
trap 'if kill -0 "$pid" 2>/dev/null; then kill "$pid"; fi' EXIT
owner="$pid"
if [[ -e "$(dirname "$executable")/runtime/gecko/application.ini" ]]; then
    for attempt in {1..80}; do
        owner="$(pgrep -P "$pid" -x 'firefox(-bin)?' || true)"
        if [[ -n "$owner" ]]; then break; fi
        sleep .25
    done
    test -n "$owner"
    tr '\0' '\n' <"/proc/$owner/cmdline" | grep -Fx "$(dirname "$executable")/runtime/gecko/application.ini"
    printf 'Gecko process %s, parent %s\n' "$owner" "$pid"
fi
shot=0
clicks=0
actions=(CLICK- BACK- CONTINUE-)
if [[ "$title" == RUN-GUARD ]]; then actions=(CLICK- CONTINUE-); fi
last=""
for i in $(seq 1 150); do
    kill -0 "$pid"
    for window in $(xdotool search --onlyvisible --pid "$owner"); do
        actual="$(xdotool getwindowname "$window")"
        if [[ "$last" != "$actual" ]]; then
            printf '%(%T)T %s\n' -1 "$actual"
            last="$actual"
        fi
        if [[ "$actual" == *" — Error "* ]]; then exit 1; fi
        if [[ "${WTA_STAGE:-}" == first && "$clicks" -lt "${#actions[@]}" ]]; then
            action="${actions[clicks]}"
            if [[ "$actual" == "${expected_title/RUN-/$action}" ]]; then
                width="$(xdotool getwindowgeometry --shell "$window" | sed -n 's/^WIDTH=//p')"
                x=$((width-64))
                y=34
                if [[ "$action" == BACK- ]]; then
                    x=36
                    y=36
                    sleep 0.35
                    import -window "$window" "$back"
                fi
                xdotool windowraise "$window" windowfocus "$window" mousemove --window "$window" "$x" "$y" click 1
                clicks=$((clicks+1))
            fi
        fi
        if [[ "${WTA_STAGE:-}" == first && "$actual" == *" — PAUSED-"* && "$shot" == 0 ]]; then
            xdotool windowraise "$window"
            sleep 0.6
            import -window "$window" "$paused"
            shot=1
        fi
        if [[ "$actual" == "$expected_title" ]]; then
            if [[ "${WTA_STAGE:-}" == first && "$clicks" != "${#actions[@]}" ]]; then exit 1; fi
            xdotool windowraise "$window"
            sleep 0.25
            import -window "$window" "$capture"
            colors="$(identify -format '%k' "$capture")"
            if ((colors > 16)); then
                printf '%s (%s colors)\n' "$actual" "$colors"
                python3 "$window_helper" "$window" "$owner"
                for n in {1..80}; do
                    if ! kill -0 "$pid" 2>/dev/null; then break; fi
                    sleep .1
                done
                if kill -0 "$pid" 2>/dev/null; then echo "Window did not exit" >&2; exit 1; fi
                wait "$pid"
                trap - EXIT
                exit 0
            fi
        fi
    done
    sleep 0.25
done
printf 'No rendered window. Last title: %s\n' "${actual:-no window}" >&2
exit 1
BASH
cp "$capture" "$folder/linux$suffix.png"
echo "Verified Linux export $expected"
