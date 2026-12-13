#!/usr/bin/env bash
set -euo pipefail
[ "${1:-}" = --help ] && { echo "builds lang/src/main/jniLibs/<ABI>/libhoshidicts_jni.so (bee-san/hoshidicts, GPL-3.0) with the Android NDK; needs cmake >= 3.31 and ninja on PATH. usage: [ABI=arm64-v8a|armeabi-v7a] [ANDROID_NDK_HOME=...] $0 [commit]"; exit; }
COMMIT=${1:-2b6a697}
HERE=$(cd "$(dirname "$0")" && pwd)
ABI=${ABI:-arm64-v8a}
SDK=${ANDROID_HOME:-$(sed -n 's/^sdk.dir=//p' "$HERE/../../local.properties" 2>/dev/null)}
NDK=${ANDROID_NDK_HOME:-$(ls -d "$SDK"/ndk/* | tail -1)}
OUT=$HERE/../../lang/src/main/jniLibs/$ABI/libhoshidicts_jni.so
mkdir -p "$(dirname "$OUT")"
TMP=$(mktemp -d)
git clone -q https://github.com/bee-san/hoshidicts.git "$TMP/src"
git -C "$TMP/src" checkout -q "$COMMIT"
git -C "$TMP/src" submodule update -q --init --recursive
cmake -S "$HERE/jni" -B "$TMP/build" -G Ninja -DCMAKE_BUILD_TYPE=Release -DHOSHIDICTS_SRC="$TMP/src" \
  -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" -DANDROID_ABI=$ABI \
  -DANDROID_PLATFORM=android-26 -DANDROID_STL=c++_static > "$TMP/cmake.log"
cmake --build "$TMP/build" -j"$(nproc)" > "$TMP/build.log"
"$(ls -d "$NDK"/toolchains/llvm/prebuilt/*/bin | head -1)/llvm-strip" -o "$OUT" "$TMP/build/libhoshidicts_jni.so"
echo "built hoshidicts $COMMIT -> $OUT ($(stat -c %s "$OUT") bytes)"
rm -rf "$TMP"
