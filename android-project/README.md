# GBZ Spy Camera — Ultimate Edition

**Package:** `com.gbz.spycamera`  
**Platform:** Native Android (Kotlin + Jetpack Compose + Material 3)  
**Developer & Creator:** Ghassan Bin Zia  
**Cost:** 100% Free — No paid APIs, no subscriptions, no cloud dependency.

## Overview
GBZ Spy Camera turns two Android phones into a local, encrypted, low-latency remote camera and live monitor system:
- **MODE A — Camera Device:** Streams live hardware-encoded H.264 video using CameraX + `MediaCodec` (`COLOR_FormatSurface`) after explicit owner approval, with a persistent active-camera foreground notification.
- **MODE B — Viewer Device:** Discovers nearby GBZ cameras via Wi-Fi Direct, Local Wi-Fi / Mobile Hotspot (mDNS/NSD), or BLE-assisted beacons, and decodes live H.264 video directly to a `SurfaceView`.

## Wireless Transport Architecture
1. **Wi-Fi Direct (`WifiP2pManager`):** Zero-router P2P discovery & group formation.
2. **Local Wi-Fi / Mobile Hotspot (`NsdManager` `_gbzcam._tcp.`):** Fast LAN discovery when both devices share Wi-Fi or a hotspot.
3. **BLE Discovery Assistant (`BluetoothLeAdvertiser`/`Scanner`):** Broadcasts lightweight local IP/port metadata for fast pairing (never carries video).

### Real-Time Protocol (`GBZ-RTP/TCP v1`)
- Framing header: `MAGIC("GZ") + PACKET_TYPE + FLAGS + SEQ + TIMESTAMP_US + PAYLOAD_LEN + 8B HMAC-SHA256 + AES-256-GCM PAYLOAD`
- 2-second heartbeat RTT probing drives adaptive bitrate scaling on weak Wi-Fi.
- Bounded decoder jitter queue drops stale non-keyframes to preserve real-time responsiveness.

## Security & Privacy
- Explicit camera-owner approval dialog with 6-digit PIN + 256-bit session token.
- AES-256-GCM encrypted media & control frames + HMAC-SHA256 integrity tags.
- Mandatory visible `CameraStreamingForegroundService` notification with instant **Stop Streaming** action.
- Zero covert background capture and zero external servers.

## Building the APK
The repository root ships a GitHub Actions workflow (`.github/workflows/build-apk.yml`)
that builds, verifies and publishes the APKs automatically. To build locally:

```bash
echo "sdk.dir=$ANDROID_HOME" > local.properties
gradle wrapper --gradle-version 8.11.1   # the repo intentionally has no committed ./gradlew
./gradlew assembleRelease                # app/build/outputs/apk/release/app-release.apk
./gradlew assembleDebug                  # app/build/outputs/apk/debug/app-debug.apk
```

Signing uses `keystore/gbz-release.p12` (see `keystore/README.md`) unless the
`GBZ_KEYSTORE_PATH` / `GBZ_KEYSTORE_PASSWORD` / `GBZ_KEY_ALIAS` / `GBZ_KEY_PASSWORD`
environment variables point at your own key.

---
*Developed by Ghassan Bin Zia*
