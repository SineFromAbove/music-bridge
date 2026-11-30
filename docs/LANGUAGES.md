# Local command interpretation and languages

The offline rule engine processes **text already delivered to Music Bridge**. It does not intercept the microphone, send prompts back to Gemini, install a Gemini extension or change assistant routing. If Gemini refuses an application before a media callback, this code never sees the phrase. Italian voice results, including misheard artist names, are documented in [testing](TESTING.md). Other languages require independent voice tests.

## How it works

1. Android supplies a search query and, sometimes, separate title/artist fields. These remain the preferred source. A conflicting raw title clears stale fields.
2. The local interpreter recognises a bounded set of playback openings, provider endings, polite endings and title/artist separators. It preserves an original-text alternative because a command word can also belong to a song title.
3. Explicit quotes and common spoken separators help identify title and artist. For an undelimited phrase, the catalogue matcher can compare several possible splits. Titles and names are preserved, never translated.
4. Optional online recognition can search the full request, then the title or artist alone. Candidates are ranked against the words received, including approximate spellings. For example, an exact title and a misspelled artist can lead to the catalogue spelling. The catalogue region is Italy regardless of interface language.
5. The bridge sends the identified pair, or the user's current search when identification is unsuccessful or off. Amazon selects the final recording. There's no saved default song and no round trip back to Gemini.

Examples of delivered requests include `Puoi riprodurre Bad Romance di Lady Gaga su Music Bridge, per favore?`, `Could you play Bad Romance by Lady Gaga on Music Bridge please?`, and `Spiele Bad Romance von Lady Gaga auf Music Bridge`. The grammar targets single-song playback. Free word order, grammatical inflection, negation, albums and playlists can give unexpected results. Online matching is a best-effort interpretation of the text supplied by Android.

## Coverage

Commands and interface resources: English (`en`), Italian (`it`), French (`fr`), German (`de`), Spanish (`es`), Portuguese (`pt`), Dutch (`nl`), Polish (`pl`), Romanian (`ro`), Czech (`cs`), Slovak (`sk`), Hungarian (`hu`), Greek (`el`), Bulgarian (`bg`), Croatian (`hr`), Slovenian (`sl`), Swedish (`sv`), Danish (`da`), Norwegian Bokmål (`nb`), Finnish (`fi`), Estonian (`et`), Latvian (`lv`), Lithuanian (`lt`), Ukrainian (`uk`), Russian (`ru`), Turkish (`tr`) and Catalan (`ca`). This does not include every language spoken in Europe or every regional variety.

Command recognition checks these grammars regardless of the interface language. Android selects interface resources from system/app language preferences, with English fallback for other languages. Android 13+ also exposes the supported app languages through its system settings. There is no extra language setting in the app. Gemini's speech recognition, supported languages and application routing remain independent.

Translations and grammar examples are experimental and need native-speaker review, particularly inflected-language artist forms. Automated coverage verifies rule examples and resource loading; it does **not** establish natural speech recognition, translation quality, Gemini routing or Amazon catalogue availability in all 27 languages.

## Contributing

`CommandInterpreter.GRAMMAR` holds bounded command patterns. `tools/translations.json` holds the 25 additional locale dictionaries; edit those and run `node tools/generate-locales.cjs` to regenerate Android XML. English and Italian resources are edited directly. Keep privacy disclosures complete and never claim another language has been voice-tested without evidence. JVM tests exercise every command opening and quoted pairs in each grammar. Device UI checks resolve privacy/help/error resources and inflate Material layouts for every locale without changing the phone's language or playing music.
