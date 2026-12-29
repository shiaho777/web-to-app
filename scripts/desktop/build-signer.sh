#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
sdk="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/Library/Android/sdk}}"
ndk="${WTA_DESKTOP_NDK:-$sdk/ndk/28.2.13676358}"
toolchain=("$ndk"/toolchains/llvm/prebuilt/*/bin)
export CC_aarch64_linux_android="$toolchain/aarch64-linux-android24-clang"
export CXX_aarch64_linux_android="$toolchain/aarch64-linux-android24-clang++"
export AR_aarch64_linux_android="$toolchain/llvm-ar"
export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$CC_aarch64_linux_android"
export CARGO_TARGET_AARCH64_LINUX_ANDROID_RUSTFLAGS="--remap-path-prefix=$HOME=/build -C link-arg=-Wl,-z,max-page-size=16384"
export CARGO_TARGET_DIR="$PWD/build/desktop/signer"
cargo build --locked --manifest-path desktop-shell/signer/Cargo.toml --target aarch64-linux-android --release -j 5
dest=app/src/main/jniLibs/arm64-v8a
mkdir -p "$dest"
cp "$CARGO_TARGET_DIR/aarch64-linux-android/release/libwta_macos_sign.so" "$dest/"
