---
name: update-translations
description: "Use when: adding new translation keys, revising existing translations, preparing translation update files for owlcms4, or deciding how to modify translation4.csv without editing it directly. Keywords: translation, translation4.csv, i18n, TSV, localization, add translation key, update translation text."
---

# Update Translations

This skill prepares translation updates for the `owlcms4` repository.

## Scope

Use this skill only for translation work in `owlcms4`.

## Canonical Reference File

The reference file is:

- `shared/src/main/resources/i18n/translation4.csv`

This file is never edited directly.

## Goal

Prepare a `.tsv` file containing only the translation rows to add or revise, using the exact same header order as `translation4.csv`.

This includes UI wording changes such as revising the text of an existing button, label, tooltip, or menu item.

## Workflow

1. If the task is revising existing UI wording, find the translation key in the source code first.
2. Read the first line of `shared/src/main/resources/i18n/translation4.csv`.
3. Copy that header exactly, preserving the language column order.
4. Create a new `.tsv` file in `shared/src/main/resources/i18n/`.
5. Add only the keys that are being added or updated.
6. Put the proposed translations in the `.tsv` rows.
7. Leave `translation4.csv` unchanged.

If the task is to change existing UI wording, update the existing translation key row in the `.tsv` file unless the wording change represents a genuinely different concept that requires a new key.

## Translator Class

The `Translator` class used by `owlcms4` is located here:

- `shared/src/main/java/app/owlcms/i18n/Translator.java`

Do not look for `Translator` under `owlcms/src/main/java`; the implementation lives in the shared module and is imported as `app.owlcms.i18n.Translator`.

Use the Java or frontend source that renders the UI to identify the exact translation key before preparing a TSV row.

Common usage patterns:

- `Translator.translate("Key")` for the normal UI translation lookup
- `Translator.translate("Key", params...)` when the UI string uses parameters
- `Translator.translateExplicitLocale("Key", locale)` when code pins a specific locale
- `Translator.translateNoOverrideOrElseNull("Key", locale)` when code wants a nullable result instead of fallback markup
- `Translator.translateOrElseEn("Key", locale)` when code explicitly falls back to English

When updating wording, derive the key from the actual `Translator.*` call in code rather than guessing from the displayed English text.

## TSV Rules

- The file must be tab-delimited, not comma-delimited.
- Do not use quoted TSV fields or RFC-style CSV quoting. Double quote characters (`"`) inside a value are literal text and must not affect parsing.
- The header must exactly match the header from `translation4.csv`.
- Include one row per translation key being added or edited.
- Use the existing key if revising a translation.
- Use a new key only when the source text represents a genuinely new concept.
- Keep unrelated translation keys out of the `.tsv` file.
- Provide translations for all base language columns: `en`, `es`, `fr`, `pt`, `ru`, `de`, `sv`, `da`, `fi`, `no`, `fo`, `hu`, `ro`, `pl`, `hy`, `he`, `ar`, `el`, `ja`, `zh_HANT`, `et`.
- Leave the derived regional-variant columns blank by default (`en_US`, `en_CA`, `en_AU`, `fr_CA`, `fr_FR`, `es_419`).
- Exception: provide translations for the regional variants `es_ES`, `es_SV`, and `es_EC`.
- Exception: fill `fr_CA` when the text uses a term that is different in Canada: France `plateau`, Canada `session`; also `disques`/`plaques`, `modèle`/`gabarit`, `replay`/`reprise`, `score`/`pointage`.
- A session is `pulje` in Norwegian and `ryhmä` in Finnish, as in the documents of the two federations, even where `translation4.csv` has `økt` or `istunto`.
- Leave fake language columns such as `ia` and `io` blank if they are present in the header.
- Button text changes such as revising wording to `Keep Latest Official Records` are translation-update tasks and should normally reuse the existing key.
- When revising existing UI wording, derive the key from the UI code that renders the text, label, tooltip, or menu item rather than guessing the key name.

## Translation Writing Rules

- Use Olympic Weightlifting terminology.
- Use competition management software terminology where applicable.
- Follow the capitalization rules of each language.
- Claude (or the AI agent doing the task) is the translator. Write the translations yourself, from your own knowledge of each language and of how Olympic Weightlifting competitions are managed. Translate the meaning in that context: no literal or word-for-word translation, no dictionary, no translation service. Use a script only afterwards, to assemble or check the TSV file, never to produce the translations.
- Be consistent with the rest of `translation4.csv`. Before writing, look up the terms that each language already uses there (platform, session, clock, decision, no lift, jury review, ranking, scoreboard...) and use them. When the file has several terms for the same thing, say which one you chose.
- Prefer terminology already used elsewhere in the project when the same concept already exists.
- Keep wording consistent across related keys.
- Avoid overly literal translations when domain terminology has a standard accepted form.

## Tracker

The texts of the tracker and of its standard plugins (home page, cards, options dialogs, messages, pages) are in the tracker repository, in English. `npm run translations`, run there, writes `tracker-home.tsv` with the texts that `translation4.csv` does not have, or has with another English. It fills only the `en` column. The translations are then written as described above, except `ar` and `he`: the command puts the English in these two columns, because the tracker shows these two languages in English. Leave them as they are.

The plugins in the `plugins` folder of the tracker, such as `OBS` and `books`, are not in `translation4.csv`. Each folder has its own `translations.xlsx`, with the same columns, and the same command adds the missing English texts to it. The translations are written in that file, with the same rules and the same terms.

## Repository-Specific Notes

- `shared/src/main/resources/i18n/translation4.csv` is managed externally and must not be edited by hand.
- The `.tsv` file is the proposal file for human review and later import into the translation workflow.
- The runtime translation helper class is `shared/src/main/java/app/owlcms/i18n/Translator.java`.
- If the task is only to add or change a few keys, create a focused `.tsv` file rather than a broad export.
- If translation certainty is low for some languages, preserve the row structure and use the best domain-consistent wording available for review.
- Wording refinements to existing UI strings should generally be treated as translation revisions, not as a reason to proliferate near-duplicate keys.

## Expected Output

When using this skill:

- Do not modify `translation4.csv`.
- Create a `.tsv` file in `shared/src/main/resources/i18n/`.
- Use the exact header from `translation4.csv`.
- Include only the proposed new or updated rows.
- Summarize which keys were added or revised.

## Do Not

- Do not edit `shared/src/main/resources/i18n/translation4.csv` directly.
- Do not create CSV output instead of TSV.
- Do not reorder or shorten the language columns.
- Do not invent non-standard sports terminology when established Olympic Weightlifting wording exists.
- Do not stage, commit, or push unless explicitly requested.