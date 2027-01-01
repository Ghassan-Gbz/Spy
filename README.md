# GBZ Spy Camera — Ultimate Edition

Repository for the **GBZ Spy Camera** Android app and its companion web studio.

| Folder | What it is |
| --- | --- |
| `android-project/` | The real native Android app — Kotlin + Jetpack Compose + Material 3 (`com.gbz.spycamera`). |
| `src/` | The React + Vite + Tailwind web studio (Live Studio, Android Explorer, Build Guide, Settings & Privacy). |
| `.github/workflows/build-apk.yml` | GitHub Actions pipeline that builds, verifies and publishes the APKs. |
| `scripts/` | Small helper scripts for inspecting CI runs. |

## Download the app

Pre-built APKs are published on the GitHub Release
[`v1.0.0-ultimate`](https://github.com/Ghassan-Gbz/Spy/releases/tag/v1.0.0-ultimate):

| Asset | Package | Notes |
| --- | --- | --- |
| `app-release.apk` | `com.gbz.spycamera` | R8-optimised, signed with the project release key. |
| `app-debug.apk` | `com.gbz.spycamera.debug` | Debuggable build — can be installed alongside the release app. |

Requires **Android 8.0 (API 26)** or newer. On first launch grant camera permission;
the app shows a visible foreground-service notification while streaming so you can
always stop it.

## Build the APK yourself

The GitHub Actions pipeline builds the APKs on every push to `main`, on pull
requests, and on demand:

1. **Actions** tab → **Build GBZ Spy Camera APK** → **Run workflow**.
2. When it finishes, download `GBZ-Spy-Camera-Release-APK` /
   `GBZ-Spy-Camera-Debug-APK` from the run's **Artifacts** section, or grab the
   assets from the GitHub Release.

The pipeline performs the full validation chain:

| Stage | What it does |
| --- | --- |
| Set up Android SDK | Installs platform 35 + build-tools 35.0.0 and writes `local.properties`. |
| Set up Gradle | Uses Gradle 8.11.1 and generates the wrapper (the repo intentionally ships no `gradlew`). |
| Unit tests | Runs `testDebugUnitTest` (crypto, pairing code and QR round-trip tests). |
| Keystore | Uses `GBZ_KEYSTORE_*` secrets when present, otherwise the committed project key in `android-project/keystore/`. |
| Build | `assembleRelease` + `assembleDebug`. |
| Verify | `aapt2 dump badging`, `apksigner verify --print-certs`, zip integrity and DEX/manifest presence checks. |
| Publish | Uploads both APKs as artifacts and attaches them to the GitHub Release. |

### Local build

```bash
cd android-project
# point at your SDK
echo "sdk.dir=$ANDROID_HOME" > local.properties
gradle wrapper --gradle-version 8.11.1      # once, to create ./gradlew
./gradlew assembleRelease                   # -> app/build/outputs/apk/release/
./gradlew assembleDebug                     # -> app/build/outputs/apk/debug/
```

## Signing

`android-project/keystore/` holds the project release key so every published APK
is signed identically and users can install updates over previous versions.
See [`android-project/keystore/README.md`](android-project/keystore/README.md) for
how to swap in your own private key (recommended before publishing to the Play
Store).

## Features

* CameraX capture with front/rear switching and flash control, front/rear preview.
* Hardware H.264 encoding through MediaCodec (`H264VideoEncoder`) plus an NAL-unit
  decoder (`H264VideoDecoder`) for the viewer.
* `StreamTransportProtocol`: framed, sequenced, encrypted control/data channel.
* Peer discovery over Wi-Fi Direct, mDNS/local Wi-Fi and BLE-assisted pairing.
* Local security: AES-256-GCM payload encryption, HMAC-SHA256 frame tags, 6-digit
  pairing codes, PIN/QR approval, AES key wrapping.
* Visible `CameraStreamingForegroundService` with a one-tap **Stop Streaming** action.
* Dashboard, camera, viewer, pairing, settings and privacy/about screens.

## Privacy

The app is designed for **local, consent-based** use: pairing requires an explicit
approval step, the peer must know the 6-digit code, and streaming is always
announced by a foreground-service notification. See
[`android-project/PRIVACY.md`](android-project/PRIVACY.md).
