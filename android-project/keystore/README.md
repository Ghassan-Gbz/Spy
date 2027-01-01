# Release signing keystore

`gbz-release.p12` is the **project signing key** used by the
[GitHub Actions APK workflow](../../.github/workflows/build-apk.yml) to sign
`app-release.apk`.

## Why it lives in the repository

The workflow must sign every release with the **same** key — Android refuses to
install an update whose signature differs from the installed app. Keeping the
key in the repository guarantees that:

* every published release can be installed over the previous one,
* the `v1.0.0-ultimate` Release assets on GitHub stay upgradable.

The credentials live next to the keystore in `signing.properties`:

```properties
storePassword=…
keyAlias=gbz
keyPassword=…
```

## Using your own private key

If you plan to publish to the Play Store, generate your own upload/app signing
key and keep it private. The workflow prefers repository secrets over the
committed keystore, so no code change is required:

| Secret | Value |
| --- | --- |
| `GBZ_KEYSTORE_BASE64` | `base64 -w0 your-release.p12` |
| `GBZ_KEYSTORE_PASSWORD` | keystore password |
| `GBZ_KEY_ALIAS` | key alias |
| `GBZ_KEY_PASSWORD` | key password |

```bash
keytool -genkeypair -v \
  -keystore your-release.p12 -storetype PKCS12 \
  -keyalg RSA -keysize 2048 -validity 10950 -alias gbz \
  -storepass "$PASS" -keypass "$PASS" \
  -dname "CN=Your Name, O=Your Org, C=US"
```

## Warning

Because this key is public, anyone can produce an APK that claims to be
`com.gbz.spycamera`. That is acceptable for a sideloaded, open-source build, but
replace the key with a private one before distributing through the Play Store.
