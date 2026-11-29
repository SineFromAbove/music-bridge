# Testing and evidence

## Development voice test, 29 November 2026

The forwarding implementation was tested in private prototype 0.3.4 on an OPPO Find X8 Pro running Android 17, with Amazon Music Unlimited Family. A real phone was projected into Google's official Desktop Head Unit 2.0 on Windows. Synthetic Italian speech was supplied through the DHU microphone test path; this exercised Gemini's actual voice routing. It was not a manual call substituted for Gemini.

| Italian request | Result |
| --- | --- |
| Chiedi a Music Bridge di riprodurre Poker Face di Lady Gaga | Request reached bridge; Amazon reported matching title/artist and PLAYING |
| Chiedi a Music Bridge di riprodurre Bad Romance di Lady Gaga | Request reached bridge; Amazon reported matching title/artist and PLAYING |
| Chiedi a Music Bridge di riprodurre Due Vite di Marco Mengoni | Request reached bridge; Amazon reported matching title/artist and PLAYING |
| Riproduci Poker Face di Lady Gaga su Music Bridge | Gemini sometimes requested a supported app such as Spotify/YouTube Music; no bridge callback |

Online metadata identification was enabled for these raw-text requests. These are limited observations, not a compatibility guarantee. Playback metadata does not prove the audio content heard. An actual vehicle, other phones, other languages, other Amazon profiles and later Google/Amazon app versions need independent testing. The public beta changes packaging, setup UI and explicit opt-in defaults; the above voice matrix describes the private prototype, not a repeat of every voice test against the public APK.

Private reports, device identifiers, home-location screenshots and account information are intentionally not included in this repository.

## Automated checks

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest
```

The 20 JVM tests exercise query validation, single-use/expired requests, no saved default, preparation consumption and strict metadata matching, including ambiguity and distinct recording versions.

The first public beta passed these 20 tests and Android Lint (no errors; a Gradle update advisory). Its debug package also passed the six non-playback device checks below on the same attached phone. These packaging checks did not repeat the Gemini voice/audio matrix.

`BridgeDeviceChecks` is an explicit device instrumentation runner. It checks Google package visibility, the full browser/session handshake, no playable default, rejection of generic Play and rejection of obsolete IDs. Install the two debug APKs, then run:

```sh
adb shell am instrument -w io.github.sinefromabove.musicbridge.dev.test/io.github.sinefromabove.musicbridge.BridgeDeviceChecks
```

Optional `-e playback true` additionally changes playback to four requests (structured and raw Bad Romance/Poker Face). It needs notification access, an existing Amazon session and online metadata explicitly enabled for the raw requests. Run only while parked and expecting playback changes. The ordinary checks do not require these playback prerequisites.

For a new voice test, record the exact phrase, whether the bridge received a callback, Amazon's returned title/artist/state, and what you heard. Do not conflate successful routing with exact audio verification.
