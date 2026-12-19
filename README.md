# Sandeep Terminal

An Android terminal application with Android-shell commands, embedded Python 3.13, common Python libraries, and optional Ollama chat.

## Implemented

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

This release is **not yet a full Termux/Linux replacement**.

- Android shell commands are limited to the utilities available on Android.
- Python is embedded in the app, not exposed as a standalone Linux executable.
- `pip install` at runtime is not enabled. Python packages must currently be added as Android-compatible wheels in `app/build.gradle` and included in a new APK. Packages containing native extensions must have Android-compatible builds.
- There is not yet a Linux root filesystem, `apt`/Termux `pkg` package manager, or complete set of Linux command-line packages.
- No root access is provided.

A full Linux environment is a separate milestone requiring a compatible ARM64 userspace and process/runtime integration (for example, a PRoot-based distribution). Linux packages are not interchangeable with Android Python wheels.

## Build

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
