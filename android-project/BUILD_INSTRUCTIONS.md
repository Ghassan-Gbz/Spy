# Build & GitHub Actions APK Instructions

## Option 1: Mobile-Friendly GitHub Upload (No PC Required)
1. Download and extract **`GBZ-Spy-Camera-Android.zip`**.
2. Open **github.com** in your mobile browser and create a new repository (e.g., `gbz-spy-camera`).
3. Tap **Add file → Upload files** (or use a mobile Git client like Termux/MGit) and upload the contents of `android-project/` so `.github/workflows/build-apk.yml`, `app/`, `gradle/`, `build.gradle.kts`, and `settings.gradle.kts` are at the repository root.
4. Commit the upload.
5. Open the **Actions** tab in your GitHub repository — the **Build GBZ Spy Camera APK** workflow starts automatically!
6. Once finished (~3-5 minutes), scroll to **Artifacts** and download **`GBZ-Spy-Camera-Release-APK`** or **`GBZ-Spy-Camera-Debug-APK`**.

## Option 2: Production Release Keystore Signing via GitHub Secrets
Never commit `.jks` keystores or passwords to Git. Add these 4 Repository Secrets in **Settings → Secrets and variables → Actions**:
- `GBZ_KEYSTORE_BASE64`: Base64 string of your `.jks` keystore (`base64 -w 0 release.jks`)
- `GBZ_KEYSTORE_PASSWORD`: Keystore password
- `GBZ_KEY_ALIAS`: Signing key alias
- `GBZ_KEY_PASSWORD`: Key password

If those secrets are not set, the workflow automatically falls back to debug-key signing for `assembleRelease` and also produces `app-debug.apk`.

## Option 3: Local Android Studio / CLI Build
```bash
gradle assembleRelease
# Output: app/build/outputs/apk/release/app-release.apk
```

## Verification & Testing Checklist
- Install APK on two Android devices (Android 8.0+ / API 26+).
- Grant Camera + Nearby Wi-Fi/Location permissions when prompted on Camera mode.
- Test Wi-Fi Direct discovery, Mobile Hotspot discovery, QR/PIN pairing, front/rear camera switching, flash/zoom/exposure controls, adaptive bitrate on weak Wi-Fi, background/foreground transitions, and instant stop from notification.
