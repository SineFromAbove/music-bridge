# Local command interpretation and languages

The 0.5.0-beta.3 preview adds an offline rule engine for **text already delivered to Music Bridge**. It does not intercept the microphone, send prompts back to Gemini, install a Gemini extension or change assistant routing. If Gemini refuses an application before a media callback, this code never sees the phrase. The historical Italian routing wording remains the only voice-tested formulation; other languages and formulations require independent testing.

## How it works

1. Android supplies a search query and, sometimes, separate title/artist fields. These remain the preferred source. A conflicting raw title clears stale fields.
2. The local interpreter recognises a bounded set of playback openings, provider endings, polite endings and title/artist separators. It preserves an original-text alternative because a command word can also belong to a song title.
3. Explicit quoted boundaries, for example `Play "Stand by Me" by "Ben E. King" on Music Bridge`, can supply title and artist entirely locally. Titles and names are preserved, never translated. Arbitrary unquoted strings are **not guessed into two fields**.
4. For other requests with incomplete fields, the existing optional Apple metadata lookup must be enabled. Recognised command wrappers are removed from the lookup text; returned candidates must match the original query or a recognised interpretation. Merely similar results and ambiguous title/artist pairs are rejected. The metadata catalogue is still Italy, independently of interface language.
5. The bridge sends canonical `title + artist` text and separate structured fields to Amazon's media session. Amazon still selects the final recording. There is no saved default song and no round trip back to Gemini.

Examples accepted **if delivered** include `Puoi riprodurre Bad Romance di Lady Gaga su Music Bridge, per favore?`, `Could you play Bad Romance by Lady Gaga on Music Bridge please?`, and `Spiele Bad Romance von Lady Gaga auf Music Bridge`. These unquoted examples need catalogue identification unless Android supplies structured fields. This is a small grammar, not a general-purpose language model: free word order, grammatical inflection, implicit references, negation handling, arbitrary paraphrases, albums and playlists are not supported. Unsupported text must fail identification rather than choose an approximate song. Accents and punctuation are normalised only during matching; requested recording versions remain distinct.

## Coverage

Commands and interface resources: English (`en`), Italian (`it`), French (`fr`), German (`de`), Spanish (`es`), Portuguese (`pt`), Dutch (`nl`), Polish (`pl`), Romanian (`ro`), Czech (`cs`), Slovak (`sk`), Hungarian (`hu`), Greek (`el`), Bulgarian (`bg`), Croatian (`hr`), Slovenian (`sl`), Swedish (`sv`), Danish (`da`), Norwegian Bokmål (`nb`), Finnish (`fi`), Estonian (`et`), Latvian (`lv`), Lithuanian (`lt`), Ukrainian (`uk`), Russian (`ru`), Turkish (`tr`) and Catalan (`ca`). This does not include every language spoken in Europe or every regional variety.

Command recognition checks these grammars regardless of the interface language. Android selects interface resources from system/app language preferences, with English fallback for other languages. Android 13+ also exposes the supported app languages through its system settings. There is no extra language setting in the app. Gemini's speech recognition, supported languages and application routing remain independent.

Translations and grammar examples are experimental and need native-speaker review, particularly inflected-language artist forms. Automated coverage verifies rule examples and resource loading; it does **not** establish natural speech recognition, translation quality, Gemini routing or Amazon catalogue availability in all 27 languages.

## Contributing

`CommandInterpreter.GRAMMAR` holds bounded command patterns. `tools/translations.json` holds the 25 additional locale dictionaries; edit those and run `node tools/generate-locales.cjs` to regenerate Android XML. English and Italian resources are edited directly. Keep privacy disclosures complete and never claim another language has been voice-tested without evidence. JVM tests exercise every command opening and quoted pairs in each grammar. Device UI checks resolve privacy/help/error resources and inflate Material layouts for every locale without changing the phone's language or playing music.
