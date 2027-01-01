# Privacy Policy & Security Architecture — GBZ Spy Camera

**Developer:** Ghassan Bin Zia  
**Package:** `com.gbz.spycamera`

1. **No Covert Surveillance:** GBZ Spy Camera never captures video without explicit runtime Android permission and explicit camera-owner approval for every viewer session.
2. **Always-Visible Active Camera Indicator:** Whenever the camera is streaming, a high-visibility red active banner appears in-app alongside a persistent Android Foreground Service notification with a one-tap **Stop Streaming** button.
3. **100% Local Network Only:** All video frames and control messages stay within your direct peer-to-peer Wi-Fi Direct link or local Wi-Fi/Hotspot network. Nothing is transmitted to external servers, clouds, or third parties.
4. **End-to-End Local Encryption:** Every session derives a 256-bit AES-GCM + HMAC-SHA256 key from a `SecureRandom` 6-digit pairing PIN and 256-bit session token.
5. **Local Storage Only:** Preferences, paired devices, and connection history are stored strictly locally in Jetpack DataStore and can be cleared anytime in Settings.
