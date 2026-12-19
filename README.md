# Sandeep Terminal

An Android terminal app with a native command interface and optional Ollama chat integration.

## Features
- Runs commands through Android's `/system/bin/sh` under the app's normal Android UID.
- Command history, clear-screen shortcut, and built-in help.
- Optional Ollama `/api/chat` integration. Configure a reachable server URL and model in Settings.
- GitHub Actions builds a debug APK.

## Current limitations
This first version is an Android shell, **not yet a full Linux distribution or a Termux replacement**. Android's shell has a limited command set and does not include a Linux package manager or complete GNU/Linux userspace. It does not provide root access. Git, SSH, Python, and other utilities require a separately added userspace/toolchain.

For Ollama, the app connects over HTTP to a server reachable from the phone. If Ollama runs on your computer, use that computer's LAN IP; `localhost` on the phone means the phone itself. Only expose Ollama to trusted networks.

## Build
Open in Android Studio (JDK 17), or run `gradle :app:assembleDebug`. GitHub Actions uploads the debug APK as a workflow artifact.

Minimum Android version: 7.0 (API 24).
