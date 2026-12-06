# Music Bridge

In 1.0.0-rc.1, missing or uncertain Deezer matches and explicit live or Amazon Original requests go to Amazon with the original wording. When MusicLink reports a limit, the app continues with Amazon search. Results and timing can vary. Settings shows the number of requests sent by this phone with the current key this UTC month, plus official account usage and upgrade links. Music Bridge is independent of MusicLink.

Experimental personal MusicLink lookup is available in 0.7.0-beta.1 under **Settings → Connect MusicLink**. Create a key in the [MusicLink dashboard](https://musiclink.one/dashboard) and save it on the phone. Deezer identifies the recording, then MusicLink finds its Amazon Music track. If the link is missing, Amazon Music automatically searches for the identified title and artist. While the phone is locked, Music Bridge sends the identified title and artist straight to Amazon Music without using your MusicLink quota. Removing the key restores standard search. The maintainer tests releases in the car. The signed RC is prepared for the next locked-phone trial.

[Italiano](README.it.md) · [Download the beta APK](https://github.com/SineFromAbove/music-bridge/releases) · [Privacy](PRIVACY.md)

A free, open-source Android app that takes song requests from Android Auto, identifies the track when possible and connects to Amazon Music to start playback.

**Experimental workaround.** Gemini must actually send the request to Music Bridge. It can refuse unsupported music apps before this app receives anything. This project cannot change Gemini's supported-app list or guarantee the selected Amazon recording.

## What worked

On the 0.6 preview, the Italian command **“Riproduci Che guaio l’amore di Seltz Men su Music Bridge”** went through Gemini in the Android Auto simulator with the Amazon player idle. Gemini sent “che guaio l'amore salesman”. The bridge identified Seltsam and Amazon reported *Che Guaio L'Amore* playing. A second cold voice request played *Bad Romance* by Lady Gaga. No manual playback was used. The maintainer also tests releases in the car.

On one Android phone connected to Google's official Android Auto Desktop Head Unit, the Italian phrase **“Chiedi a Music Bridge di riprodurre Poker Face di Lady Gaga”** reached the bridge and Amazon reported the correct track playing. The same route worked for *Bad Romance* by Lady Gaga and *Due Vite* by Marco Mengoni. In the first vehicle test of the previous beta, the driver reported having to start playback manually and frequent misidentification, including “Seltz Men” for Seltsam. The shorter “Riproduci … su Music Bridge” has also been refused by Gemini.

The simulator tests used optional online song identification. It is **off by default**. Version 0.6 uses the catalogue to correct imperfect transcriptions and tries the current search directly in Amazon when catalogue identification is disabled or unavailable. [Test details and limits](docs/TESTING.md).

## Install and set up

Requires Android 11+, Android Auto, Amazon Music installed and signed in, and an Amazon plan that permits on-demand playback of the requested song. Development testing used Amazon Music Unlimited Family. Music Bridge has no subscriptions, ads or paid features; it does not supply music or bypass Amazon subscription requirements.

1. Download the signed APK from [Releases](https://github.com/SineFromAbove/music-bridge/releases) and install it on the phone. Android may ask you to allow installation from that download source.
2. Open Music Bridge. Read the permission explanation and grant notification access. Android requires this broad permission to access another app's media session. Music Bridge does not read notification messages. On recent Android versions, first enable **Allow restricted settings** from Music Bridge's App info menu if access is blocked.
3. Optionally enable **Automatic song recognition** for misheard names. It searches Apple's Italian music catalogue using the search text, title or artist. Existing users can choose whether to extend their consent to requests that already contain both fields. [Privacy details](PRIVACY.md).
4. If Music Bridge is missing from Android Auto, open Android Auto settings on the phone, tap its version repeatedly to enable developer settings, and enable **Unknown sources** there. Reconnect Android Auto and check its launcher customization list.
5. Ask Gemini for the track in Android Auto. Try the Italian phrase above or the unverified English wording “Ask Music Bridge to play Poker Face by Lady Gaga”. The bridge attempts to connect to Amazon on the first request even when its player is idle.

The phone interface guides setup one step at a time and detects the Amazon connection automatically. Settings contains a single recognition switch; help and reports are in secondary sheets. Voice requests never use a saved test song. A generic Play without a prepared search is rejected; use Amazon Music to resume an existing queue.

## Local command interpretation and languages

The app recognises common command patterns and provides interface resources in 27 European languages, selected automatically. It works on text Gemini delivers to Music Bridge. The optional catalogue lookup can correct a misheard artist using the title and vice versa. Titles and artists are never translated. [Language coverage, examples and limits](docs/LANGUAGES.md).

## Troubleshooting

- **Gemini asks for Spotify or YouTube Music:** the request was probably refused before delivery. Try “Chiedi a Music Bridge di riprodurre [title] di [artist]”. There is no guaranteed workaround if Gemini still refuses.
- **Amazon did not respond:** while parked, check Amazon sign-in and the bridge's notification access. The local report records whether the request arrived and whether Amazon reported playback.
- **Misheard title or artist:** enable optional recognition. If a combined search fails, the bridge can search by the title or artist alone and rank the results using the transcription. Amazon still chooses the recording.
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
