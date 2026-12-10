#!/usr/bin/env bash
set -euo pipefail
COMMIT=${1:-2b6a697}
HERE=$(cd "$(dirname "$0")" && pwd)
OUT=$HERE/../../desktop/src/main/resources/natives/hoshidicts_jni.dll
export PATH=/ucrt64/bin:$PATH
mkdir -p "$(dirname "$OUT")"
TMP=$(mktemp -d)
git clone -q https://github.com/bee-san/hoshidicts.git "$TMP/src"
git -C "$TMP/src" checkout -q "$COMMIT"
git -C "$TMP/src" submodule update -q --init --recursive
cmake -S "$HERE/jni" -B "$TMP/build" -G Ninja -DCMAKE_BUILD_TYPE=Release -DHOSHIDICTS_SRC="$TMP/src" \
  -DJAVA_HOME="${JAVA_HOME:-/c/dojo/apps/jdk17}" -DIconv_LIBRARY=/ucrt64/lib/libiconv.a > "$TMP/cmake.log"
cmake --build "$TMP/build" -j6 > "$TMP/build.log"
strip -o "$OUT" "$TMP/build/libhoshidicts_jni.dll"
echo "built hoshidicts $COMMIT -> $OUT ($(stat -c %s "$OUT") bytes)"
rm -rf "$TMP"
