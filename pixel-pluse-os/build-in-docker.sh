#!/usr/bin/env bash
# build-in-docker.sh - build Pixel Pluse OS on ANY Linux that has Docker (Ubuntu, Fedora, Arch, WSL2...).
# Usage: ./build-in-docker.sh       (Docker must be installed and running)
set -euo pipefail
cd "$(dirname "$0")"
SUDO=""; [[ $EUID -ne 0 ]] && ! groups | grep -q docker && SUDO="sudo"

$SUDO docker run --rm --privileged \
  -v "$PWD":/build -w /build \
  debian:trixie \
  bash -c "./host-setup.sh && ./build-iso.sh"
