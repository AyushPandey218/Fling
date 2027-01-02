# Fling

**Just fling it.**

Fling is a local sharing app in development for Android and Windows. The goal is to send a file, link or text by flicking it toward any edge of the screen.

## Project status

Both clients build from source on `develop`. You can select and clear local files. Open **Nearby devices** on two devices to look for other Fling clients or check a manually entered address. See [discovery limits and device tests](shared/protocol/discovery.md). On Windows, closing the window keeps Fling running in the system tray. Pairing, gestures and transfers are still in development. No installation packages have been released.

| Client | Build and test instructions | Automated checks |
| --- | --- | --- |
| Android | [Android setup](apps/android/README.md) | Selection and discovery unit tests and debug APK assembly |
| Windows | [Windows setup](apps/desktop/README.md) | TypeScript, Vite, Rust formatting, discovery tests and a Tauri debug build |

The client guides include manual checks for the Android document picker, screen rotation and Windows tray controls. A successful build alone does not verify these interactions.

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
