# Popup Announcement

Shows an announcement dialog in the generated app at configurable moments.

**Where:** the **Announcement** card in the [Edit Common Config](/guide/app-actions/edit-common-config/) editor.

![Edit the announcement text and preview the dialog](../../screenshots/announcement.jpg "mark:21,367,318,115")

## Try it and check the result

Enter a title such as Release notes and a one-line message. Check wrapping in the preview. Choose launch as the trigger and show it once. Save and launch twice. The first launch should show the message and the second should skip it.

## Options

- **Enable** — turn announcements on (`announcementEnabled`).
- **Content** — title and body; the body can be plain text or HTML (`announcementContentIsHtml`).
- **Link** — an optional action link with custom text.
- **Template** — visual style (`MINIMAL`, `XIAOHONGSHU`, `GRADIENT`, `GLASSMORPHISM`, `NEON`, `CUTE`, …).
- **Timing** — show on launch, on an interval, or when there is no network.
- **Show once / require confirmation** — control repeat behavior and whether the user must confirm.

## Notes

- Announcements are configured per app and ship inside the exported APK.
