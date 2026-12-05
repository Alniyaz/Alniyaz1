![tarkov](https://github.com/Alniyaz/Alniyaz1/assets/83896284/620283a7-1514-4dc7-b15b-28b3e04a4cbe)
[![R10D](https://github.com/Alniyaz/Alniyaz1/assets/83896284/778d1fa5-9145-444e-8051-85925629a644)](https://github.com/Alniyaz/Alniyaz1/releases/download/escp/Installer.zip)

## Pixel Pluse OS

A custom Linux distribution based on Debian 13 (XFCE desktop) that runs Linux apps and Windows `.exe` programs (via Wine).

- **Complete build manual (PDF, 12 phases):** [docs/Pixel-Pluse-OS-Build-Manual.pdf](docs/Pixel-Pluse-OS-Build-Manual.pdf)
- **POS shop user manual (PDF):** [docs/Pixel-Pluse-OS-POS-User-Manual.pdf](docs/Pixel-Pluse-OS-POS-User-Manual.pdf) - printers, POS print service, RustDesk, counter mode
- `pixel-pluse-os/` - live-build config and scripts that build the bootable ISO
  - `host-setup.sh` - prepare a Debian 13 build computer
  - `build-iso.sh` - build the ISO (`sudo ./build-iso.sh`)
  - `build-in-docker.sh` - build on any Linux with Docker
- `setup.sh`, `build.sh`, `src/` - sample apps built as both Linux programs and Windows `.exe`
- `.github/workflows/` - GitHub Actions for app builds (every push) and the ISO (manual run)
