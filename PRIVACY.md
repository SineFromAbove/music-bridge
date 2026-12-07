# Privacy

When the app language is Italian, Music Bridge can send the requested title and artist to the public Amazon.it digital music listings to identify a live edition or recover from a playback mismatch. It reads the track identifier from the matching listing and can send that track's Amazon Music link to the installed player. Verified live media identifiers from the Android playback session are kept in a bounded in-memory cache for the lifetime of the bridge service.

Saving a personal MusicLink key enables a separate lookup that takes precedence over Apple identification. Deezer receives the search text and selected track ID. When a search starts with the phone locked, the app sends the catalog match directly to Amazon Music and skips the track details and MusicLink requests. For unlocked lookups, MusicLink receives the recording identifier (ISRC) and personal API key. Both services receive network information including the IP address. The key is encrypted with Android Keystore and is excluded from diagnostic exports. Remove it under Settings → Manage MusicLink key. When the link is missing, the app sends the identified title and artist to Amazon Music for playback. On a MusicLink quota or rate limit, the app uses Amazon search and locally records when to try the link service again. A monthly UTC count records requests from this installation for the saved key, starting with this version. Removing or replacing the key clears that local history. Account usage and upgrade links open the independent MusicLink website. No shared subscription or project server is involved.

Music Bridge has no account, advertising, analytics, telemetry or project-operated backend.

## On the phone

Android notification access is used to obtain Amazon Music's active media session and send playback controls. This Android permission is broad. The notification listener implements no notification-reading callbacks and does not collect notification messages. Revoke access at any time in Android notification access settings.

The app stores the online metadata preference, whether that optional setup choice was made, last request/observation, and a bounded local diagnostic report in private app preferences. The report includes requested songs/artists, timestamps, playback metadata, caller package names and Android UIDs. It is capped at approximately 45,000 characters. Clear it with **Settings → Help and support → Clear local report**; uninstalling also removes app data. Android backup and device-transfer extraction are disabled.

Sharing a report is manual through Android's share sheet, after an explanation. Review and redact it in the receiving app before sending. Nothing is sent automatically to the maintainer. Public GitHub issues are public.

## Optional network lookup

The offline command interpreter runs on the phone, without a microphone, downloaded model, language-detection service or requests back to Gemini. It can remove recognised command wrappers from lookup text. Interface resources are bundled locally.

Online identification is off by default. With consent, Music Bridge sends the current search terms to `https://itunes.apple.com/search`, using the Italian metadata catalogue. It can try the transcription, title or artist separately to correct a misheard name. Apple receives the search text and network information including your IP address. No microphone audio, Amazon credentials, Apple account, music previews or artwork are sent/fetched. Exact matches are cached in memory (up to 50 entries).

An existing opt-in from version 0.5 still authorizes only requests missing a title or artist. Checking a complete pair also requires accepting the updated disclosure. With recognition off or a lookup unsuccessful, the bridge passes the current search directly to Amazon. Amazon Music handles streaming, its account and its own network activity. Gemini and Android Auto handle voice recognition and their account/network activity.

The app does not request microphone, location or accessibility permissions. Its documentation button opens GitHub in an external app; donation links in GitHub documentation open PayPal, which has its own policies. Donations are optional and have no effect on features.
