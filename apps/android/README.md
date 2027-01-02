# Android workspace

This development shell opens the system document picker and reads display names without loading file contents. Selection is in memory. No transfers or pairing are implemented.

## Build

Install JDK 17 or 21 and Android SDK Platform 36. Set JAVA_HOME and ANDROID_HOME, or configure the SDK path in local.properties. From apps/android on Windows run

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

Use ./gradlew on macOS or Linux. The first build needs network access to Gradle and the Maven repositories. The app requests INTERNET for local discovery. Opening Nearby devices starts Android NSD and a UDP responder. Closing the dialog or backgrounding the activity stops them. See the [device checklist](../../shared/protocol/discovery.md).

## Smoke test

Run the app on Android 8 or newer. Pick a test document and verify that its filename and the Fling heading appear in light text on the dark workspace. Cancel a replacement and check that the original remains readable. Select multiple files, rotate the device and verify the count persists. Clear the selection. Check that no transfer is reported.
