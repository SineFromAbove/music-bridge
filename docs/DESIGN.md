# Expressive setup design

The phone interface uses Material Components for Android 1.14.0 with the real `Theme.Material3Expressive.Dark.NoActionBar` theme, expressive Material buttons, cards, switches and bottom sheets. This retains the Java media bridge while replacing the diagnostic phone UI.

Reference: [Start building with Material 3 Expressive](https://m3.material.io/blog/building-with-m3-expressive). The design uses a single expressive hero, distinct surface tones, emphasized typography, generous touch targets and short state transitions that respect disabled system animations. Content scrolls and uses scalable text; no fixed-height text containers.

The user-supplied Amazon Music APK was inspected read-only for visual reference. Its resource table declares `cyan_accent` #25D1DA, `vivace_blue_light` #6AE8EE, `background_dark_blue` #090B0F and `cyan_charcoal` #14191A. These informed the turquoise/navy palette. No Amazon code, artwork, font or packaged assets are redistributed. Static resource declarations do not establish every runtime screen colour. The ARM64 and density splits were unnecessary for this colour reference.

The adaptive icon uses the author's supplied `artwork/MusicBridge_Logo.svg`: its four path strings are preserved exactly, including the car, musical notes and smile/arrow. Only a shared scale/translation and foreground colour adapt it to Android's safe zone and the turquoise background. A monochrome version supports themed icons. The supplied SVG is retained as the editable source.

## Product flow

The home shows exactly one next action, derived from current prerequisites:

1. Install Amazon Music if absent.
2. Explain Android's broad notification permission and open its settings.
3. Offer optional automatic song recognition with an explicit Apple-query disclosure. Users can decline; an existing opt-in is preserved.
4. Open Amazon Music so the user can start a song once. Detect the active session automatically on returning.
5. Show connected status, the voice example and Amazon's current track if available.

There are no manual title/artist fields, saved test song, raw playback state codes or diagnostic reports on the home. Settings has one switch: online recognition. Help, privacy and manual report sharing sit behind secondary sheets. Reports remain local, and clearing them preserves the user's recognition choice.

Android permissions and third-party voice routing cannot be made automatic. “Connected” means the local prerequisites exist, not that Gemini has accepted an app or that exact audio has been verified. The beta notice and quick guide retain these limits.
