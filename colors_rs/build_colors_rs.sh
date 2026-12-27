#!/usr/bin/env bash
# Test and build libdada_colors.so (16 KiB ELF alignment, minimal DT_NEEDED).
# Requires ANDROID_NDK pointing to an Android NDK r26+ directory and rustup target aarch64-linux-android.
set -euo pipefail
: "${ANDROID_NDK:?Set ANDROID_NDK to your Android NDK path}"
DIR="$(cd "$(dirname "$0")" && pwd)"
OUT="${1:-$DIR/out/libdada_colors.so}"
export PATH="$ANDROID_NDK/toolchains/llvm/prebuilt/linux-x86_64/bin:$PATH"
export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER=aarch64-linux-android34-clang
cd "$DIR"
RUSTFLAGS="-Dwarnings" cargo test
RUSTFLAGS="-Dwarnings -C link-arg=-Wl,-z,max-page-size=16384 -C link-arg=-Wl,-z,common-page-size=16384" \
    cargo build --release --target aarch64-linux-android
install -D -m 644 "target/aarch64-linux-android/release/libdada_colors.so" "$OUT"
llvm-readelf -lW "$OUT" | awk '/LOAD/ && $NF != "0x4000" { print "BAD ALIGN:", $0; bad = 1 } END { exit bad }'
llvm-nm -D --defined-only "$OUT" | grep Java_com_android_settings_dada_ColorsEngine_
ls -lh "$OUT"
