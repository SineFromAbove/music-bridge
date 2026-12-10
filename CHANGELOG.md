# Changelog

## 1.0.1 — phone interface updates

- Updated Italian Home, permission prompts and Android Auto guidance.
- Show MusicLink quota warnings directly in key management and identify invalid key formats.
- Moved local report deletion to the diagnostic report panel.

## 1.0.0 — first stable release

- Updated phone Home, setup and support screens, with an animated logo and a playback card that opens Amazon Music.
- Simplified MusicLink setup and key management. Account usage includes the local monthly request counter and quota recovery.
- Includes the RC.8 voice request and live recording recovery changes. The public APK uses Android system fonts.


## 1.0.0-rc.8 — keep the active search when Android Auto sends PLAY

- Ignore an unqualified PLAY during an active song request. The search, Amazon handoff and playback verification continue. A prepared search followed by PLAY still starts that search, and an idle PLAY without a prepared item still reports a missing request.

## 1.0.0-rc.7 — retry after an ineffective live media ID

- When a cached Amazon media ID fails to start the requested live recording, evict it and try the verified live track ASIN once. A later request or a pause from the bridge cancels outstanding recovery.
- Continue recovery when Gemini leaves the preceding song paused. Keep waiting while the expected track is loading and its buffer advances, up to the request deadline.
- If Amazon selects the verified live track but leaves it paused, request playback once. For a request allowing any live version, try one other matching track if the first stays paused.

## 1.0.0-rc.6 — live recording recovery

- Check the title, artist and playback state reported by Amazon Music after submitting a request. Keep Android Auto in the connecting state while waiting for the requested recording.
- If a live request starts a studio recording, retry using a matching Amazon media ID. With Italian app language, the bridge can also obtain a matching Amazon track identifier from public digital music listings and send its track URI to Amazon Music.
- Report an unconfirmed live recording when recovery fails. A request still needs to reach Music Bridge from Gemini for this recovery to run.

## 1.0.0-rc.1 — original Amazon searches and personal usage

- Send the original search to Amazon when the Deezer match is absent, weak or ambiguous. Explicit live and Amazon Original requests go directly to Amazon with the edition intact.
- Use the identified title and artist when MusicLink reaches a rate or monthly limit. Respect the retry interval or month reset.
- Show a monthly count for this phone and key, plus links to official MusicLink account usage and upgrade options. Music Bridge is independent of MusicLink.

## 0.7.0-beta.1 — personal MusicLink lookup and faster locked playback

- Connect a personal MusicLink key in Settings. Deezer identifies the recording. With the phone unlocked, MusicLink looks up its Amazon Music track link. If the link is missing, the bridge searches Amazon with the identified title and artist.
- With the phone locked, skip the recording details and link lookup. Send the identified title and artist directly to Amazon and detect a ready player sooner.
- On the test phone, cold playback of Seltsam's *Che Guaio L'Amore* took about 5.6 seconds from bridge request to Amazon reporting playback, previously about 8.6 seconds. Gemini listening and transcription time is outside this measurement.

## 0.6.0-beta.1 — first-request playback

- Attempt to restore the Amazon player when the first song request arrives. The phone setup no longer asks the driver to start playback in either app.
- Rank plausible title and artist matches, including names split or misspelled by voice transcription. If catalogue recognition is off or unsuccessful, pass the current search to Amazon.
- Preserve existing catalogue consent. Correcting a pair that already contains both title and artist requires a separate, optional consent upgrade.
- Add repeatable first-request device checks for Seltsam and Lady Gaga with misheard artist names. See [testing](docs/TESTING.md) for what Amazon reported.

## 0.5.0-beta.2 — icon preview

- Use the author-supplied SVG paths for the adaptive car, music-note and smile icon.
- Keep the original SVG as editable source and provide a matching monochrome icon.


## 0.5.0-beta.1 — preview

- Replace the diagnostic phone screen with guided setup and automatic prerequisite detection.
- Adopt Material 3 Expressive components with a turquoise and dark navy palette.
- Add an original adaptive car, music-note and smile icon, including themed-icon support.
- Keep one recognition setting, with explicit consent; move reports and technical help to secondary sheets.
- Preserve optional-recognition choices and existing opt-in when upgrading.
- Cancel pending metadata work when recognition is disabled.
- Add setup regression tests and device checks for the interface and consent cancellation.


## 0.4.0-beta.1 — first public beta

- Publish the Android Auto media bridge with a separate public application ID.
- Forward title/artist searches to Amazon Music's active media session.
- Offer explicit, optional online metadata identification; disabled by default.
- Reject ambiguous searches, expired/reused media IDs and generic Play without a prepared request.
- Provide English/Italian phone setup, manual testing and local report controls.
- Include JVM tests, device checks, Gradle wrapper, build CI, privacy details and installation instructions.

Voice evidence comes from private prototype 0.3.4 through the official Desktop Head Unit. Actual vehicle testing remains pending; see `docs/TESTING.md`.
