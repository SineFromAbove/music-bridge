# Music Bridge

[Italiano](README.it.md) · [Download the beta APK](https://github.com/SineFromAbove/music-bridge/releases) · [Privacy](PRIVACY.md)

A free, open-source Android media provider that forwards song requests from Android Auto to an active Amazon Music session with separate title and artist metadata.

**Experimental workaround.** Gemini must actually send the request to Music Bridge. It can refuse unsupported music apps before this app receives anything. This project cannot change Gemini's supported-app list or guarantee the selected Amazon recording.

## What worked

On one Android phone connected to Google's official Android Auto Desktop Head Unit, the Italian phrase **“Chiedi a Music Bridge di riprodurre Poker Face di Lady Gaga”** reached the bridge and Amazon reported the correct track playing. The same route worked for *Bad Romance* by Lady Gaga and *Due Vite* by Marco Mengoni. Actual vehicle testing is still pending. The shorter “Riproduci … su Music Bridge” sometimes caused Gemini to refuse the app.

The tested route used optional online metadata identification. It is **off by default** in this public beta; enable it after reading the disclosure if Gemini sends a single text query. [Test details and limits](docs/TESTING.md).

## Install and set up

Requires Android 11+, Android Auto, Amazon Music installed and signed in, and an Amazon plan that permits on-demand playback of the requested song. Development testing used Amazon Music Unlimited Family. Music Bridge has no subscriptions, ads or paid features; it does not supply music or bypass Amazon subscription requirements.

1. Download the signed APK from [Releases](https://github.com/SineFromAbove/music-bridge/releases) and install it on the phone. Android may ask you to allow installation from that download source.
2. Open Music Bridge. Read the permission explanation and grant notification access. Android requires this broad permission to access another app's media session. Music Bridge does not read notification messages. On recent Android versions, first enable **Allow restricted settings** from Music Bridge's App info menu if access is blocked.
3. Open Amazon Music and start a song once so that its media session exists. You can then pause it.
4. Enable **Automatic song recognition** in Music Bridge if you want to handle unstructured voice searches. This sends the query text to Apple's public iTunes search over HTTPS (Italian catalogue). No audio or Amazon credentials are sent. [Privacy details](PRIVACY.md).
5. If Music Bridge is missing from Android Auto, open Android Auto settings on the phone, tap its version repeatedly to enable developer settings, and enable **Unknown sources** there. Reconnect Android Auto and check its launcher customization list. Availability may vary by Android Auto version.
6. Open Music Bridge in Android Auto. Try the tested Italian phrase above. Suggested English equivalent, **not yet tested**: “Ask Music Bridge to play Poker Face by Lady Gaga”. Set up and verify everything while parked.

The phone interface guides setup one step at a time and detects the Amazon connection automatically. Settings contains a single recognition switch; help and reports are in secondary sheets. Voice requests never use a saved test song. A generic Play without a prepared search is rejected; use Amazon Music to resume an existing queue.

## Local command interpretation and languages

The 0.5.0-beta.3 preview recognises bounded command patterns and provides interface resources in 27 European languages, selected automatically. It handles more text formulations **after delivery to Music Bridge**; it cannot intercept a refusal by Gemini or send a rewritten prompt back to Gemini. Explicitly quoted title/artist pairs can be parsed locally; other incomplete requests still need optional catalogue recognition. Titles and artists are never translated. [Language coverage, examples and limits](docs/LANGUAGES.md). Other-language voice routing is unverified.

## Troubleshooting

- **Gemini asks for Spotify or YouTube Music:** the request was probably refused before delivery. Try “Chiedi a Music Bridge di riprodurre [title] di [artist]”. There is no guaranteed workaround if Gemini still refuses.
- **No Amazon session:** grant media session access, open Amazon Music and start a song. Check battery restrictions if Android later kills either app.
- **Missing title/artist or ambiguous match:** enable optional automatic recognition and specify both the title and artist. The bridge deliberately stops rather than choosing the first similar search result. The Italian metadata catalogue may not include your recording.
- **Wrong recording:** check Amazon's actual title/artist/version. The bridge sends structured search metadata; Amazon still chooses the final recording. It does not play a verified catalogue ID.
- **App missing or a request fails:** consult the local report. Detailed diagnostic logs currently use Italian; interface and controller error resources cover 27 languages. Reports stay on the phone unless you share them. Remove private details before attaching a report to a public issue.

## Build

Install JDK 17 and Android SDK Platform 36 / Build Tools 36.0.0. Set `ANDROID_HOME` or a local `local.properties` with your SDK path.

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
```

On Windows use `gradlew.bat`. Debug builds use the `.dev` application ID suffix and can coexist with the public release. The source includes the Gradle wrapper and its distribution checksum. [Architecture](docs/ARCHITECTURE.md) · [Testing](docs/TESTING.md) · [Contributing](CONTRIBUTING.md) · [Release signing](docs/RELEASING.md).

## License and support

Music Bridge is licensed under [MIT](LICENSE). Dependencies retain their own licenses; see [third-party notices](THIRD_PARTY_NOTICES.md). This is an independent community project, unaffiliated with Google, Amazon or Apple. It uses Android media APIs, not an official Gemini extension or Amazon Music SDK integration.

Donations are optional: [PayPal](https://paypal.me/morealuca). The app and source code remain freely available regardless of donations.
