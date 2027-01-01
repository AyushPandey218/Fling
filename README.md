# Fling

**Just fling it.**

Fling is a local sharing app in development for Android and Windows. Choose a file, paste a link or share text, then flick it toward any edge of the screen. The preview enters from the corresponding edge on the receiving device.

## Project status

This repository contains the initial project configuration. There are no runnable clients or installation packages yet.

## Planned experience

- **Android** — Send from the share sheet, a home screen widget or the circular workspace.
- **Windows** — Drop files from Explorer or paste text in the tray menu. Receive transfers without opening the main window.
- **Local network** — Pair with a QR code and confirm on both devices. Share between two phones or between a phone and a PC on the same reachable network.

## Privacy by design

Transfers will use an authenticated, encrypted local connection. Fling will require no account or cloud relay. Clipboard access will be explicit, and received links will open only on request.

## Development

| Component | Planned stack |
| --- | --- |
| Android | Kotlin, Jetpack Compose, Room |
| Windows | Tauri, Rust, React, TypeScript |
| Shared contracts | Versioned message schemas and interoperability tests |

Target `develop` with focused pull requests. Reserve `main` for releases. Include verification steps and identify any checks that still require physical devices.
