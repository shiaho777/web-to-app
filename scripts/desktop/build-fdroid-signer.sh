#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
ndk="${1:?Android NDK path required}"
dest="${2:?JNI output directory required}"
toolchain=("$ndk"/toolchains/llvm/prebuilt/*/bin)
export CARGO_TARGET_DIR="$PWD/build/desktop/fdroid-signer"
export CARGO_PROFILE_RELEASE_DEBUG=0
build_signer() {
    local target="$1" abi="$2" compiler="$3"
    local suffix="${target//-/_}"
    local upper
    upper=$(printf '%s' "$suffix" | tr '[:lower:]' '[:upper:]')
    export "CC_$suffix=$toolchain/${compiler}24-clang"
    export "CXX_$suffix=$toolchain/${compiler}24-clang++"
    export "AR_$suffix=$toolchain/llvm-ar"
    export "CARGO_TARGET_${upper}_LINKER=$toolchain/${compiler}24-clang"
    export "CARGO_TARGET_${upper}_RUSTFLAGS=--remap-path-prefix=$HOME=/build -C link-arg=-Wl,-z,max-page-size=16384"
    cargo build --locked --manifest-path desktop-shell/signer/Cargo.toml --target "$target" --release -j "${CARGO_BUILD_JOBS:-4}"
    mkdir -p "$dest/$abi"
    cp "$CARGO_TARGET_DIR/$target/release/libwta_macos_sign.so" "$dest/$abi/"
}
build_signer aarch64-linux-android arm64-v8a aarch64-linux-android
build_signer armv7-linux-androideabi armeabi-v7a armv7a-linux-androideabi
build_signer i686-linux-android x86 i686-linux-android
build_signer x86_64-linux-android x86_64 x86_64-linux-android
