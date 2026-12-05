#!/usr/bin/env bash
# build.sh - build the sample programs for Linux and Windows into ./dist
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p dist

echo "== Go =="
( cd src/go
  GOOS=linux   GOARCH=amd64 go build -ldflags="-s -w" -o ../../dist/pixel-pluse-hello-linux-go .
  GOOS=windows GOARCH=amd64 go build -ldflags="-s -w" -o ../../dist/pixel-pluse-hello-go.exe . )

echo "== C =="
gcc                    -O2 -o dist/pixel-pluse-hello-linux-c       src/c/main.c
x86_64-w64-mingw32-gcc -O2 -static -o dist/pixel-pluse-hello-c.exe src/c/main.c

echo "== Result =="
file dist/*
