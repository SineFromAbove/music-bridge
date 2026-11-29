# Architecture

`BridgeService` exposes an AndroidX `MediaBrowserServiceCompat` and a complete `MediaSessionCompat` protocol to Android Auto. Google/Android Auto callers are checked against package names and the packages assigned to the calling UID. Own-process and Android system calls are also allowed.

Voice search arrives through browser search or media session search callbacks. `SearchRequest` retains the incoming query and structured title/artist. `RequestRegistry` provides short-lived (60 seconds), single-use request IDs and preparation state. The car catalogue exposes help, never a saved playable default. A new voice command cannot reuse the phone's manual test fields. Generic Play without a prepared request fails.

If title or artist is missing and the user has opted in, `MetadataResolver` uses Apple's public song metadata search. `MetadataMatcher` requires a normalized complete title/artist pair, rejects ambiguous pairs, and never accepts merely the first result. Punctuation, accents and a trailing `[Explicit]` label are normalized; live/remix distinctions are retained. Network operations run on a bounded worker with timeouts, a response size limit and cancellation/generation checks.

The bridge forwards `MediaController.TransportControls.playFromSearch` to Amazon's active media session with structured extras. **Amazon chooses the final recording.** This does not resolve an Amazon catalogue ID or validate the audio stream. Amazon metadata and playback state are mirrored to the car. Pause, stop, skip and seek are forwarded; pause/stop cancel pending lookups. Resume without a newly prepared request is deliberately rejected by the bridge.

`SessionAccess` is an empty notification listener needed for Android media-session access. `MainActivity` provides phone-only setup, explicit metadata consent, a structured manual request, current session metadata and manual report sharing. It never supplies a default for car requests.

There is no custom Gemini extension, backend, Amazon credential handling, accessibility automation or audio interception. If Gemini does not dispatch a request, this architecture has no opportunity to fix it.
