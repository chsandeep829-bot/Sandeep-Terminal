# Sandeep Terminal

An Android terminal application with a no-root Debian userspace via PRoot, Android-shell mode, embedded Python 3.13, common Python libraries, and optional Ollama chat.

## Implemented

- Optional Debian Bookworm ARM64/x86_64 root filesystem installed on first use, with SHA-256 verification.
- Android-native PRoot engine built from pinned Termux PRoot and Samba talloc sources in GitHub Actions.
- `linux install`, `linux status`, `linux start`, `linux stop`, and `linux run CMD` commands.
- In Linux mode, ordinary commands run in Debian through PRoot; use `linux stop` to return to Android shell.
- Debian package manager (`apt`) can install packages inside the Debian root filesystem after `apt update`.

- Android app shell using the app's normal Android UID (no root required).
- Runs available Android `/system/bin/sh` commands.
- `help`, `clear`, `pwd`, and `cd` shortcuts.
- Embedded Python 3.13 via Chaquopy:
  - `python --version`
  - `python -c "print('hello')"`
  - `python script.py`
  - `python` opens a multiline code console.
- Python libraries bundled in the APK: `requests`, `numpy`, `pandas`, `Pillow`, and `PyYAML`.
- `pip list` and `pip show NAME` list the libraries bundled with the app.
- Optional Ollama `/api/chat` integration; configure a reachable server URL and model in Settings.
- GitHub Actions builds a debug APK.

## Important limitations

This is a PRoot-based Linux userspace, not a virtual machine or a rooted Android device.

- Android shell commands are limited to the utilities available on Android.
- Python is embedded in the app, not exposed as a standalone Linux executable.
- `pip install` at runtime is not enabled. Python packages must currently be added as Android-compatible wheels in `app/build.gradle` and included in a new APK. Packages containing native extensions must have Android-compatible builds.
- Debian's `apt` package manager is available in Linux mode. Termux's separate `pkg` repository is not bundled; install Linux tools with `apt install ...`.
- PRoot fakes root identity for Linux userland operations, but the process still has the Android app's UID. Kernel features, systemd, Docker daemon, kernel modules, and commands needing real root will not work.\n- PRoot requires Android/kernel support for ptrace; some OEM builds may block it.\n- The app's current UI runs commands one at a time; it is not yet a full interactive PTY terminal with job control, terminal resizing, or persistent background processes.\n- Debian rootfs uses app-private internal storage and requires several hundred MB of free space.

The Debian userspace is now integrated, but the app is not yet a complete Termux replacement: a real interactive PTY terminal, persistent foreground/background sessions, terminal resizing, and interactive editors are still future work. Linux packages and Android Python wheels are separate environments.

## Build

The CI workflow installs Android NDK 29 and builds the PRoot executable and loaders for ARM64 and x86_64 before assembling the APK. See `THIRD_PARTY_NOTICES.md` for PRoot/talloc licensing and source provenance.


Open in Android Studio with JDK 17, or run:

```bash
gradle :app:assembleDebug
```

The GitHub Actions workflow uploads the debug APK as an artifact.

## Requirements

- Android 7.0 (API 24) or later
- ARM64 or x86_64 device/emulator (the current build filters these ABIs)
- Android Studio / JDK 17 for local development

## Ollama

The app connects to an Ollama server reachable over the network. If Ollama runs on a computer, enter that computer's LAN IP and port in Settings. `127.0.0.1` on the phone refers to the phone itself. Only expose Ollama to trusted networks.
