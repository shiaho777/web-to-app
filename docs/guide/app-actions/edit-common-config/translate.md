# Webpage Auto Translation

Translates the *content* of pages in the generated app into a target language.

**Where:** the **Translate** card in the [Edit Common Config](/guide/app-actions/edit-common-config/) editor.

![Set the target language and when to translate](../../screenshots/translate.jpg)

## Options

- **Enable** — turn the translation overlay on (`translateEnabled`).
- **Target languages** — 20 languages available.
- **Engines** — Google, MyMemory, LibreTranslate, or Lingva, with automatic failover across them.

## Notes

- This translates generated-app content; it is separate from the **builder's** UI language (set from the [language button](/guide/main-screen/language) on My Apps).
- A long page is sent in sized chunks. One request no longer has to carry the whole page.
