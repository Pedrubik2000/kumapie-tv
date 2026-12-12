#!/bin/bash
set -e
cd "$(dirname "$0")"
export PATH=$HOME/gotool/go/bin:$PATH
CGO_ENABLED=0 GOOS=windows GOARCH=amd64 go build -tags nosqlite,noboltdb -trimpath -ldflags "-s -w -H=windowsgui" -o ../../desktop/appResources/windows/torrsrv.exe .
ls -l ../../desktop/appResources/windows/torrsrv.exe
