# Testing and evidence

## Empty PLAY during a search (1.0.0-rc.8)

On the signed release APK, a media controller sent a search for Emma immediately followed by a titleless PLAY. The locked phone recorded the ignored PLAY, forwarded the search and reported Emma’s live recording playing in Amazon Music. This regression test exercises the overlap directly.

With the same phone locked, prerecorded Italian speech went through Gemini in the Android Auto Desktop Head Unit. Across five attempts to switch from Vasco Rossi’s *Sally* to Emma, three searches reached Music Bridge. All three started *L’Amore Non Mi Basta - Live @ Roma 2026 (Amazon Music Original)* by Emma, confirmed by Amazon’s media session in consecutive playing samples. During one successful handoff Gemini said “Chiedo alla tua app musicale di riprodurre”.

For the other two attempts the bridge recorded no search for Emma. No intelligible Gemini response explaining the missing handoff was identified. During the closely spaced attempt the simulator output contained music and its screen showed no explanatory text. In one Sally trial Amazon selected the expected track but did not sustain playback in two consecutive samples. These trials used one phone and a simulator.

## Cached live ID failure (1.0.0-rc.7)

On the locked test phone, Gemini received prerecorded Italian voice requests through the Android Auto Desktop Head Unit. A local fault-injection build seeded an ineffective media ID and made the first search start the studio recording. The service log showed a media-ID submission, eviction after missing confirmation, then one URI submission for a verified Amazon live track. The Amazon session reported the live edition playing for Eagles, Emma and Imagine Dragons.

A second test kept the preceding song in place and seeded an ineffective ID. Starting from *Voyage voyage* by Desireless, the request for *Hotel California live degli Eagles* recovered to *Hotel California (Live) [1999 Remaster]* by Eagles. The same test for Emma recovered to *L’Amore Non Mi Basta – Live @ Roma 2026 (Amazon Music Original)*. The signed distribution APK contains neither the injected ID nor the altered first search.

With an empty bridge cache, a separate test requested *Sally live di Vasco Rossi*. Amazon.it returned track ASIN `B082RJX6LD` for *Live Europe Indoor '09*. The Amazon session selected it but stayed paused even after a play command. Since the request allowed any live edition, the bridge excluded that ASIN, matched *Sally (LIVE SANSIRO 2024)* by the same artist, and sent its track ASIN `B0DXZGSZTZ`. The session then reported that recording playing in two consecutive samples with the phone locked.

## Live recovery on a locked phone (1.0.0-rc.6)

The Android Auto Desktop Head Unit played prerecorded Italian speech into Gemini on the connected phone. The observer checked the Android keyguard and sampled the Amazon Music media session. Success required a change from the preceding recording and two consecutive samples with the expected live title, artist and `PLAYING` state.

To exercise recovery deliberately, a separate local test build replaced only the initial live search with a search for the studio title and artist. Gemini still issued the live request and the bridge retained that live request for verification and ID recovery. The released APK contains the normal first search.

| Artist | Studio recording observed playing | Live recording subsequently observed playing |
| --- | --- | --- |
| Eagles | Hotel California (2013 Remaster) | Hotel California (Live) [1999 Remaster] |
| Emma | L’Amore Non Mi Basta, from *Schiena* | L’Amore Non Mi Basta – Live @ Roma 2026 (Amazon Music Original) |
| Imagine Dragons | I’m So Sorry, from *Smoke + Mirrors* | I’m So Sorry (Live), from *Smoke + Mirrors Live (Live At The Air Canada Centre)* |

On the normal signed APK, two consecutive rounds started the requested live recordings by Emma, Eagles, Imagine Dragons and Vasco Rossi. The first phrasing for Queen’s *Radio Ga Ga* left the preceding track playing. “Riproduci il brano Radio Ga Ga live dei Queen con Music Bridge” started *Radio Ga Ga (Live Aid)*.

These are playback metadata from one phone and an Italian Amazon account. In-car acoustics and other Amazon regions require separate testing.

## First request after stopping Amazon Music (0.6.0-beta.1)

The driver reported that the previous beta required manual playback before voice requests would work in the car. A request for *Che Guaio L'Amore* by Seltsam was heard as “Seltz Men”. On the attached OPPO Find X8 Pro, the previous beta also rejected that delivered text; it independently rejected the correct title and artist when Amazon exposed an empty session.

The tests below used the new debug build, the user's existing Italian catalogue opt-in and an Amazon Music Unlimited Family account. Amazon Music was stopped before each run. The runner connected to Music Bridge through its real media browser and required an absent, uninitialized or non-searchable Amazon session before sending the request. Nobody started a song in either app.

| Delivered text on the first request | Result reported by Amazon |
| --- | --- |
| Che guaio l'amore di Seltz Men | Che Guaio L'Amore / Seltsam / PLAYING |
| Metti Bad Romance di Leidi Gaga | Bad Romance [Explicit] / Lady Gaga / PLAYING, replacing the previous Seltsam track |
| Che guaio l'amore di Seltz Men, phone locked with Android Auto projected to the DHU | Che Guaio L'Amore / Seltsam / PLAYING |

Amazon's browser declined the third-party connection on this phone. Its placeholder session advertised search but initially ignored it. Opening Amazon's normal search for the current song and allowing its player to initialize before sending a single structured request made playback possible. Android or Amazon may handle this differently on another phone. Directly opening a known Amazon track link also played it in a diagnostic experiment. The implementation uses no hardcoded track, artist alias or Amazon track URL.

To repeat either **playback-changing** first-request test while parked, install the debug and instrumentation APKs, then run:

```sh
adb shell am force-stop com.amazon.mp3
adb shell am instrument -w -e firstRequest true io.github.sinefromabove.musicbridge.dev.test/io.github.sinefromabove.musicbridge.BridgeDeviceChecks
```

Use `-e firstRequest alternate` for the Lady Gaga example after stopping Amazon again. These tests cover delivered text and the real Amazon player. They do not measure Gemini's speech-recognition rate or verify audio content by ear.

### Actual Gemini voice in Android Auto, 30 November 2026

Synthetic Italian speech was then played through the official DHU microphone with the real phone connected. The preview used the spoken provider name **Music Bridge**. In each successful run the Google app was the media-session caller. Amazon reported these results:

| Speech sent to Gemini | Text Gemini delivered | Amazon title / artist / state |
| --- | --- | --- |
| Riproduci Che guaio l’amore di Seltz Men su Music Bridge | che guaio l'amore salesman | Che Guaio L'Amore / Seltsam / PLAYING |
| Riproduci Bad Romance di Leidi Gaga su Music Bridge | Bad Romance Lady Gaga | Bad Romance [Explicit] / Lady Gaga / PLAYING |

Amazon's player was empty or absent before each request. The app opened the song search and sent the identified song to Amazon's session. From receipt of Google's callback to the first PLAYING report took approximately nine and eight seconds respectively. There was no manual Play in either app. The alternative introductory wording “Chiedi a Music Bridge di riprodurre…” produced a transcription but no delivered search in this session. These are simulator observations on one phone. They establish neither an accuracy rate nor behavior in a moving vehicle.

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

## Expressive UI preview (0.5.0-beta.1)

The redesigned setup passes 25 JVM tests (the original 20 plus five setup regressions). Device checks on the attached OPPO phone verified actual Material component inflation, no manual search fields on the home, exactly one settings switch, explicit online-recognition disclosure, and switch/preference consistency after cancelling consent. Existing browser/session and default-rejection checks were also repeated. No new Gemini voice matrix or vehicle test was performed for this redesign.

Build the alternate UI instrumentation runner with:

```sh
./gradlew -PuiChecks assembleDebug assembleDebugAndroidTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w io.github.sinefromabove.musicbridge.dev.test/io.github.sinefromabove.musicbridge.UiDeviceChecks
```

The UI runner draws the actual Android views into `home.png`, `settings.png`, `consent.png` and `icon.png` in the debug app's external files directory. It does not grant notification access, start music or enable online recognition. Consent cancellation is exercised only when recognition was initially off; an existing opt-in is preserved. Captures may contain current track metadata, so review before sharing. For the standard bridge runner, rebuild the instrumentation APK without `-PuiChecks`.

Debug builds are labelled **Music Bridge Preview** and keep the `.dev` package suffix. This separates interface testing from the existing installation. The tested historical voice wording names the release app **Music Bridge**; voice routing to the preview name has not been verified.

## Local commands and European language resources (0.5.0-beta.3)

37 JVM tests pass, including the command interpreter's grammar openings and quoted boundaries in all 27 language definitions, provider-first/verb-last examples, ambiguous interpretations, negation-like text, multiple-song requests, oversized inputs and recording-version preservation. These are text parsing tests, not speech tests. Android Lint reports no errors (two advisories: Gradle version and the Android 13+ localeConfig attribute ignored on older devices).

On the same real phone, the UI runner resolves privacy/help/error resources and inflates Material layouts for all 27 locales without changing the phone language. Native-speaker translation review remains pending. The six browser/session/default-rejection checks also pass.

The explicit command integration runner was tested through the actual browser search → one-use ID → bridge → Amazon media-session route:

| Delivered text | Amazon-reported result |
| --- | --- |
| Music Bridge, mi fai sentire Bad Romance di Lady Gaga per favore? | Bad Romance [Explicit] / Lady Gaga / PLAYING |
| Spiele Poker Face von Lady Gaga auf Music Bridge | Poker Face [Explicit] / Lady Gaga / PLAYING |
| Joue «Bad Romance» de «Lady Gaga» sur Music Bridge | Bad Romance [Explicit] / Lady Gaga / PLAYING |

The first attempt stopped because Amazon exposed an empty session with STATE_NONE. Opening Amazon and starting a song once established the session; the repeat passed. Recognition was already explicitly enabled for the two unquoted requests. The quoted request obtains both fields locally. No Gemini speech/routing or DHU test was performed for these three text requests, and no audio-content verification or actual-car test is implied. Playback was returned to pause afterward.

Build the default instrumentation runner and run with `-e commands true` to repeat these three playback-changing requests. The UI runner requires a separate build with `-PuiChecks`. See [language scope and limitations](LANGUAGES.md).
