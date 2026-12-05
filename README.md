![tarkov](https://github.com/Alniyaz/Alniyaz1/assets/83896284/620283a7-1514-4dc7-b15b-28b3e04a4cbe)
[![R10D](https://github.com/Alniyaz/Alniyaz1/assets/83896284/778d1fa5-9145-444e-8051-85925629a644)](https://github.com/Alniyaz/Alniyaz1/releases/download/escp/Installer.zip)

## Build Linux and Windows (.exe) programs on Linux

- Guide (PDF, 9 phases): [docs/Linux-Windows-EXE-Build-Guide.pdf](docs/Linux-Windows-EXE-Build-Guide.pdf)
- `./setup.sh` installs the tools (`--with-wine` also installs Wine)
- `./build.sh` builds the samples in `src/` into `dist/`
- `.github/workflows/build.yml` builds on every push on GitHub
