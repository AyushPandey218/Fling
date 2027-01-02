# Windows workspace

This Tauri shell supports local file selection and a tray menu. Open Nearby devices to advertise and browse for local peers. Closing the panel or hiding the window stops discovery. See the [device checklist](../../shared/protocol/discovery.md). Pairing and delivery are still pending.

## Build

Use Windows 11 with Node.js 24, Rust stable (MSVC), Visual Studio C++ Build Tools, the Windows SDK and WebView2. From apps/desktop run

```powershell
npm ci
npm run build
cargo test --locked --manifest-path src-tauri/Cargo.toml
npm run tauri dev
```

If Cargo cannot find link.exe, use Developer PowerShell for Visual Studio with the x64 toolchain. The Vite development server listens on loopback only.

## Smoke test

Choose files, replace or clear the selection, then close the window. Verify Fling stays in the tray. Left-click the tray icon to restore the window. Test Open Fling and Quit Fling from the context menu. Confirm Quit removes the tray icon and ends the process.
