# Third-party notices

Music Bridge source is MIT-licensed. Its dependencies and build tools keep their own licenses.

- jsoup 1.22.1 parses public catalog listings. Its MIT license is bundled under `META-INF/jsoup/LICENSE` in the upstream artifact.

- AndroidX Media 1.8.0 and transitive AndroidX libraries: Android Open Source Project, Apache License 2.0. See [AndroidX licensing](https://source.android.com/docs/setup/about/licenses) and the notices/licenses in the upstream artifacts.
- Material Components for Android 1.14.0: Google and contributors, Apache License 2.0. [Upstream source and license](https://github.com/material-components/material-components-android/tree/1.14.0).
- Gradle wrapper 8.13: Gradle, Inc. and contributors, Apache License 2.0. See `LICENSES/Apache-2.0.txt` and [Gradle source](https://github.com/gradle/gradle/tree/v8.13.0).
- JUnit 4.13.2 is used for tests only, Eclipse Public License 1.0; it is not packaged in the release APK.

The APK bundles license texts and these notices under `assets/licenses`. The wrapper JAR is included to support reproducible build setup; its upstream license is reproduced in `LICENSES/Apache-2.0.txt`.

Google, Android Auto, Gemini, Amazon Music, Apple and iTunes names belong to their respective owners. Mentioning them identifies interoperability targets and does not imply affiliation or endorsement.
