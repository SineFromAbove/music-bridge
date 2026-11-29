# Build and release

Use JDK 17, Android SDK 36 and the checked-in Gradle wrapper. `assembleRelease` produces an unsigned APK unless release signing environment variables are supplied. Community builds should use their own signing key; they cannot update the official release in place.

Official release signing uses a dedicated key kept outside the repository. Never commit a keystore, password, private signing material, device report or account data. Keep a secure backup of the key and password; losing it prevents compatible APK updates.

Environment variables consumed by `app/build.gradle`:

- `MUSICBRIDGE_KEYSTORE_PATH`: absolute keystore path.
- `MUSICBRIDGE_KEYSTORE_PASSWORD`: store and key password (same value).
- `MUSICBRIDGE_KEY_ALIAS`: defaults to `musicbridge`.

```sh
./gradlew testDebugUnitTest lintRelease assembleRelease
```

Verify the resulting APK with Android SDK `apksigner verify --verbose --print-certs`. Publish a signed APK, SHA-256 checksums and the public signing certificate. A public certificate contains no private signing key. Mark experimental versions as GitHub prereleases and describe exactly which build/device/voice path was tested. Do not publish debug or instrumentation APKs as official downloads.

The public package is `io.github.sinefromabove.musicbridge`; debug adds `.dev`. Private 0.3.x prototypes used another package and signing identity. The public release is a separate app and needs its own permissions. Avoid leaving multiple Music Bridge providers enabled in Android Auto when testing voice routing.
