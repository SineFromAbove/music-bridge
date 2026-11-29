# Contributing

Bug reports, compatibility results, translations and focused pull requests are welcome. Use issues for reproducible bugs, including Android/Android Auto/Amazon Music versions, exact command, whether the bridge received it, and expected versus actual song. Redact reports and never post account details, location, credentials or device serial numbers.

Use JDK 17 and Android SDK 36. Run `./gradlew testDebugUnitTest lintDebug assembleDebug` before proposing changes. Preserve rejection of missing/ambiguous searches and saved defaults. Add meaningful tests for changes to matching or request ownership/lifetime.

Do not claim compatibility from a manual phone test alone. A voice-routing claim needs a real Gemini callback through Android Auto. Vehicle testing must be performed while parked. Contributions are under the repository's MIT license.
