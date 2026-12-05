#!/usr/bin/env bash
# setup.sh - install everything needed to build Linux AND Windows (.exe) programs on Linux.
# Usage:  chmod +x setup.sh && ./setup.sh            (add --with-wine to also install Wine)
set -euo pipefail

WITH_WINE=0
[[ "${1:-}" == "--with-wine" ]] && WITH_WINE=1
SUDO=""; [[ $EUID -ne 0 ]] && SUDO="sudo"

if command -v apt-get >/dev/null; then
  $SUDO apt-get update
  $SUDO apt-get install -y build-essential mingw-w64 golang-go file zip
  if [[ $WITH_WINE == 1 ]]; then
    $SUDO dpkg --add-architecture i386 && $SUDO apt-get update
    $SUDO apt-get install -y wine64 wine32 || $SUDO apt-get install -y wine
  fi
elif command -v dnf >/dev/null; then
  $SUDO dnf install -y gcc gcc-c++ make mingw64-gcc mingw64-gcc-c++ golang file zip
  [[ $WITH_WINE == 1 ]] && $SUDO dnf install -y wine
elif command -v pacman >/dev/null; then
  $SUDO pacman -Sy --noconfirm base-devel mingw-w64-gcc go file zip
  [[ $WITH_WINE == 1 ]] && $SUDO pacman -S --noconfirm wine
else
  echo "Unsupported package manager. Install gcc, mingw-w64 and Go manually." >&2
  exit 1
fi

echo
echo "== Check =="
gcc --version | head -1
x86_64-w64-mingw32-gcc --version | head -1
go version
if [[ $WITH_WINE == 1 ]]; then wine --version; fi
echo "Setup complete. Next: ./build.sh"
