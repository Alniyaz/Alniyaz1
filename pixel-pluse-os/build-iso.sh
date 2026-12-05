#!/usr/bin/env bash
# build-iso.sh - build the Pixel Pluse OS live/installer ISO with Debian live-build.
# Run as root on Debian 13:   sudo ./build-iso.sh
# Output: pixel-pluse-os-amd64.hybrid.iso (boots from USB or DVD, BIOS and UEFI)
set -euo pipefail
cd "$(dirname "$0")"

OS_NAME="Pixel Pluse OS"
MIRROR="http://deb.debian.org/debian/"

[[ $EUID -eq 0 ]] || { echo "Run as root: sudo $0" >&2; exit 1; }

# Clean an earlier build, but keep our own config/ files
lb clean --purge 2>/dev/null || true
rm -rf .build cache chroot binary auto 2>/dev/null || true

lb config \
  --mode debian \
  --distribution trixie \
  --architectures amd64 \
  --archive-areas "main contrib non-free non-free-firmware" \
  --mirror-bootstrap "$MIRROR" \
  --mirror-binary "$MIRROR" \
  --binary-images iso-hybrid \
  --bootloaders "grub-pc grub-efi" \
  --debian-installer none \
  --image-name pixel-pluse-os \
  --iso-application "$OS_NAME" \
  --iso-volume "PixelPluseOS" \
  --iso-publisher "Pixel Pluse OS project" \
  --bootappend-live "boot=live components quiet splash hostname=pixel-pluse-os username=pixel user-fullname=Pixel user-default-groups=audio,cdrom,dip,floppy,video,plugdev,netdev,powerdev,scanner,bluetooth,lp,lpadmin,dialout"

lb build 2>&1 | tee build.log

ls -lh ./*.iso
echo "Done. Test with: qemu-system-x86_64 -m 4G -cdrom pixel-pluse-os-amd64.hybrid.iso"
