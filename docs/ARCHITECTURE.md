# Architecture

`BridgeService` exposes an AndroidX `MediaBrowserServiceCompat` and a complete `MediaSessionCompat` protocol to Android Auto. Google/Android Auto callers are checked against package names and the packages assigned to the calling UID. Own-process and Android system calls are also allowed.

Voice search arrives through browser search or media session search callbacks. `SearchRequest` retains the incoming query and structured title/artist. `RequestRegistry` provides short-lived (60 seconds), single-use request IDs and preparation state. The car catalogue exposes help, never a saved playable default. Phone setup provides no manual search fields or saved test song. Generic Play without a prepared request fails.

With the user's consent, `MetadataResolver` searches Apple's Italian music catalogue using up to three terms from the current request. `CatalogQuery` preserves explicit fields and proposes boundaries for a single transcription. `MetadataMatcher` ranks whole title/artist pairs using exact keys followed by normalized edit distance, allowing a distinctive title to survive a misheard artist. The worker has a time budget, bounded response size and cancellation on a newer request. Failure or disabled recognition leads to a direct Amazon search using the current request. Upgrades keep the old consent limited to incomplete requests until the user accepts correction of complete pairs.

The bridge forwards `MediaController.TransportControls.playFromSearch` with structured extras to a ready Amazon session. On a cold request it tries Amazon's advertised media browser and watches for a restored public session. If the browser supplies a matching playable item, it can send that specific media ID. Otherwise the bridge may open Amazon's search for the current song and wait briefly for a usable player. A timeout ends the attempt. The phone may show the Amazon search results. The bridge mirrors Amazon's reported metadata and playback state to the car. Pause, Stop and a new request invalidate pending work. A generic Play without a prepared search cannot start a saved default.

`SessionAccess` is an empty notification listener needed for Android media-session access. `MainActivity` provides guided phone-only setup, explicit metadata consent, current session metadata and manual report sharing under help. It never supplies a default for car requests.

There is no custom Gemini extension, backend, Amazon credential handling, accessibility automation or audio interception. If Gemini does not dispatch a request, this architecture has no opportunity to fix it.


The 0.5.0-beta.3 preview adds a bounded on-device command grammar before optional catalogue identification and canonical title/artist forwarding. It does not send rewritten requests to Gemini. See [local interpretation and languages](LANGUAGES.md) for quoted offline requests, matching ambiguity and language limits.
