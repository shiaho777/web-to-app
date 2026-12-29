#!/bin/sh
set -eu
out=$(mkdir -p "$1" && cd "$1" && pwd)
for platform in arm64 amd64
do
    docker run --rm -i --platform "linux/$platform" -v "$out:/dist" alpine:3.21 sh -eu <<'BUILD'
apk add --no-cache clang19 lld
case "$(uname -m)" in
    aarch64) target=arm64 ;;
    x86_64) target=x64 ;;
    *) exit 1 ;;
esac
dest="/dist/llvm-$target"
mkdir "$dest"
mkdir "$dest/bin" "$dest/lib" "$dest/resource"
cp -L /lib/ld-musl-*.so.1 "$dest/bin/ld-musl"
clang=$(command -v clang-19 || command -v clang || echo /usr/lib/llvm19/bin/clang)
lld=$(command -v lld-19 || command -v lld || echo /usr/lib/llvm19/bin/lld)
cp -L "$clang" "$dest/bin/clang"
cp -L "$lld" "$dest/bin/lld"
cp -RL "$("$clang" -print-resource-dir)/include" "$dest/resource/"
for program in "$dest/bin/clang" "$dest/bin/lld"
do
    ldd "$program" | awk '$2 == "=>" && $3 ~ /^\// { print $1, $3 }' | while read -r name path
    do
        case "$name" in
            libc.musl-*) continue ;;
        esac
        cp -L "$path" "$dest/lib/$name"
    done
done
apk info -v > "$dest/resource/packages.txt"
if [ -d /usr/share/licenses ]; then cp -RL /usr/share/licenses "$dest/resource/"; fi
BUILD
done
