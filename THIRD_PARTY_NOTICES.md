# Third-party notices

## PRoot Android build helper

`scripts/proot/build.sh` and `scripts/proot/talloc-config.h` are based on the Android PRoot build work in [daryan044/tessera-linux](https://github.com/daryan044/tessera-linux), copyright Daryan Kamaran Karim, licensed under GPL-3.0-or-later. The build script is included as corresponding source and is intended to be modified for this project. The full GPLv3 text is in `LICENSES/GPL-3.0.txt`.

The build downloads and builds:
- [Termux PRoot](https://github.com/termux/proot), version 5.1.107.96, GPL-2.0-or-later.
- [Samba talloc](https://www.samba.org/), version 2.5.0, LGPL-3.0-or-later.

`scripts/proot/talloc-compat.c` is adapted from Samba's `rep_memset_explicit` implementation, copyright Andrew Tridgell and the Samba Team, LGPL-3.0-or-later.

The Debian Bookworm root filesystem is distributed by [termux/proot-distro](https://github.com/termux/proot-distro), release v4.7.0. Its archive is downloaded at install time and verified against the SHA-256 published in the Debian distro plugin source.
