# Media

Open **Create App → Media Gallery**. With one file and no folders, choose [Single file](/guide/app-types/media) or [Gallery](/guide/app-types/gallery). Multiple files or folders use Gallery. Existing projects retain their playback mode.

![One image in Single file mode](../screenshots/media.jpg)

## Make a single-video player

Add one local video, leave the folder list empty and choose Single file. Save, start playback, seek and rotate the device. If you see an album, check for a second media item or a folder.

## When to use

Single-image viewers, course media, or looping signage-style video.

## Variants

- **Image** — displays a picture full-screen.
- **Video** — plays a video with configurable playback.

## Core config

Backed by `MediaConfig`.

### Source

- **Media path** (`mediaPath`) — a local media file packaged into the app (optionally encrypted).

### Playback

- **Auto-play** (`autoPlay`) — start playback on launch.
- **Loop** (`loop`) — repeat playback.
- **Enable audio** (`enableAudio`) — sound on/off.

### Display

- **Fill screen** (`fillScreen`) — crop to fill vs fit.
- **Orientation** (`orientation`) — portrait/landscape.
- **Background color** (`backgroundColor`).
- **Keep screen on** (`keepScreenOn`).

## Notes

- Preview launches the media player activity directly (not a WebView).
- For a *collection* of media, use [Gallery](/guide/app-types/gallery).
