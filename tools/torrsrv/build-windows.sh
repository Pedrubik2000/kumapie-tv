#!/bin/bash
set -e
cd "$(dirname "$0")"
command -v go >/dev/null || { echo "put Go $(sed -n 's/^go //p' go.mod) on PATH" >&2; exit 1; }
CGO_ENABLED=0 GOOS=windows GOARCH=amd64 go build -tags nosqlite,noboltdb -trimpath -ldflags "-s -w -H=windowsgui" -o ../../desktop/appResources/windows/torrsrv.exe .
ls -l ../../desktop/appResources/windows/torrsrv.exe
