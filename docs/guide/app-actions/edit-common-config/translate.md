# Webpage Auto Translation

Translates the *content* of pages in the generated app into a target language.

**Where:** the **Translate** card in the [Edit Common Config](/guide/app-actions/edit-common-config/) editor.

![Set the target language and when to translate](../../screenshots/translate.jpg "mark:14,350,171,50")

## Try it and check the result

On Example Site, turn on **Auto Translate**, choose a language other than English and enable **Translate on load**. Save and open the project online. Compare the first paragraph with the original. Use a public page because the translation service receives its text.

## Options

- **Enable** — turn the translation overlay on (`translateEnabled`).
- **Target languages** — 20 languages available.
- **Engines** — Google, MyMemory, LibreTranslate, or Lingva, with automatic failover across them.

## Notes

- This translates generated-app content; it is separate from the **builder's** UI language (set from the [language button](/guide/main-screen/language) on My Apps).
- A long page is sent in sized chunks. One request no longer has to carry the whole page.
