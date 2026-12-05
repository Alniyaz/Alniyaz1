#!/usr/bin/env bash
# host-setup.sh - prepare a Debian 13 (trixie) computer to build Pixel Pluse OS.
# On Ubuntu, Fedora, Arch, etc. use build-in-docker.sh instead (their live-build is too old or missing).
set -euo pipefail
SUDO=""; [[ $EUID -ne 0 ]] && SUDO="sudo"
$SUDO apt-get update
$SUDO apt-get install -y live-build debootstrap xorriso squashfs-tools \
     grub-pc-bin grub-efi-amd64-bin mtools dosfstools ca-certificates
lb --version
echo "Host ready. Next: sudo ./build-iso.sh"
