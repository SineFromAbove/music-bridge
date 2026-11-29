# Privacy

Music Bridge has no account, advertising, analytics, telemetry or project-operated backend.

## On the phone

Android notification access is used to obtain Amazon Music's active media session and send playback controls. This Android permission is broad. The notification listener implements no notification-reading callbacks and does not collect notification messages. Revoke access at any time in Android notification access settings.

The app stores the online metadata preference, whether that optional setup choice was made, last request/observation, and a bounded local diagnostic report in private app preferences. The report includes requested songs/artists, timestamps, playback metadata, caller package names and Android UIDs. It is capped at approximately 45,000 characters. Clear it with **Settings → Help and support → Clear local report**; uninstalling also removes app data. Android backup and device-transfer extraction are disabled.

Sharing a report is manual through Android's share sheet, after an explanation. Review and redact it in the receiving app before sending. Nothing is sent automatically to the maintainer. Public GitHub issues are public.

## Optional network lookup

The offline command interpreter runs on the phone, without a microphone, downloaded model, language-detection service or requests back to Gemini. It can remove recognised command wrappers from lookup text. Interface resources are bundled locally.

Online identification is off by default. If enabled, a request lacking separate title and artist is sent as search text to `https://itunes.apple.com/search`, using the Italian metadata catalogue. Apple receives the query and network information including your IP address. Apple's own service policies apply. No microphone audio, Amazon credentials, Apple account, music previews or artwork are sent/fetched. Matching results are cached in memory (up to 50 entries).

Structured requests and explicit quoted title/artist pairs parsed locally do not require this lookup. Ambiguous or unavailable metadata stops the request. Amazon Music separately handles streaming, its account and its own network activity. Gemini and Android Auto separately handle voice recognition and their account/network activity.

The app does not request microphone, location or accessibility permissions. Its documentation button opens GitHub in an external app; donation links in GitHub documentation open PayPal, which has its own policies. Donations are optional and have no effect on features.
