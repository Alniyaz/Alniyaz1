#!/usr/bin/env bash
# build.sh - build the sample programs for Linux and Windows into ./dist
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p dist

echo "== Go =="
( cd src/go
  GOOS=linux   GOARCH=amd64 go build -ldflags="-s -w" -o ../../dist/hello-go-linux .
  GOOS=windows GOARCH=amd64 go build -ldflags="-s -w" -o ../../dist/hello-go-windows.exe . )

echo "== C =="
gcc                    -O2 -o dist/hello-c-linux       src/c/main.c
x86_64-w64-mingw32-gcc -O2 -static -o dist/hello-c-windows.exe src/c/main.c

echo "== Result =="
file dist/*
