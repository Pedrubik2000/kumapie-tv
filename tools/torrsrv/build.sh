#!/bin/bash
set -e
cd "$(dirname "$0")"
command -v go >/dev/null || { echo "put Go $(sed -n 's/^go //p' go.mod) on PATH" >&2; exit 1; }
sdk=${ANDROID_HOME:-$(sed -n 's/^sdk.dir=//p' ../../local.properties 2>/dev/null)}
ndkroot=${ANDROID_NDK_HOME:-$(ls -d "$sdk"/ndk/* | tail -1)}
ndk=$(ls -d "$ndkroot"/toolchains/llvm/prebuilt/*/bin | head -1)
build() {
  mkdir -p ../../core/src/$1/jniLibs/$2
  CGO_ENABLED=1 GOOS=android GOARCH=$3 GOARM=7 CC="$ndk/clang --target=$4" CXX="$ndk/clang++ --target=$4" \
    go build -tags nosqlite,noboltdb -trimpath -ldflags "-s -w -checklinkname=0 -extldflags=-static-libstdc++" -o ../../core/src/$1/jniLibs/$2/libtorrsrv.so .
}
build main arm64-v8a arm64 aarch64-linux-android24
build main armeabi-v7a arm armv7a-linux-androideabi24
build main x86 386 i686-linux-android24
build main x86_64 amd64 x86_64-linux-android24
ls -l ../../core/src/*/jniLibs/*/libtorrsrv.so
