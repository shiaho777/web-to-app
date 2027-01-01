# Gallery

Open **Create App → Media Gallery**. With one file and no folders, choose [Single file](/guide/app-types/media) or [Gallery](/guide/app-types/gallery). Multiple files or folders use Gallery. Existing projects retain their playback mode.

## When to use

Albums, portfolios, and offline media viewers.

## Try a two-photo album

1. In **Media Gallery**, choose bundled media and add two distinct pictures. Check that Gallery mode is active.
2. Create a folder called Trips. Long-press one photo and move it there. Open Trips to verify the move.
3. Save and preview. Open Trips from the folder list. Bundled media travels with the app. A local video directory requires a new grant on the recipient’s device.

## Content sources

- **Bundled media** — select several images or videos at once. Create folders in the editor, then long-press items to select and move them. Items added while a folder is selected go into that folder. The installed app opens with the folder list when the gallery has folders. Bundled files travel with the exported app for offline playback.
- **Device video folder** — install the app, open it, and choose a directory using the Android picker. The app browses videos and subfolders and plays the original files. Manage files with Android's file manager and tap **Refresh** in the gallery to see changes. Directory access is granted separately in preview and on each installation.

The device folder mode has no preset video count or file-size limit. Available storage and device playback support determine what you can keep and play. Bundled media increases the exported app's size and is subject to the distribution channel's size limits.

Use search to filter the current folder by name. Gallery saves progress separately for each video. Select **Continue watching** in the library overview to return to the last video with saved progress.

![Choose a media source and add files](../screenshots/gallery.jpg)
![Organize imported media in Gallery mode](../screenshots/gallery-content.jpg)

## Core config

Backed by `GalleryConfig`.

### Content

- **Items** (`items`) — the images/videos, each with path, type, name, duration, thumbnail, and size.
- **Categories** (`categories`) — organize items into named, colored, ordered categories.

### Playback

- **Play mode** (`playMode`) — `SEQUENTIAL`, `SHUFFLE`, or `SINGLE_LOOP`.
- **Image interval** (`imageInterval`) — seconds per image in a slideshow.
- **Loop** (`loop`) and **auto-play** (`autoPlay`).
- **Shuffle on loop** (`shuffleOnLoop`) — reshuffle the order every time playback wraps around (only meaningful with loop on).
- **Video auto-next** (`videoAutoNext`) — advance to the next item when a video ends.
- **Video controls** — play or pause, seek with the progress bar, skip ten seconds, and choose a speed from 0.5× to 2×.
- **Remember position** (`rememberPosition`) — restore the last item in a bundled gallery without videos.
- **Enable audio** (`enableAudio`).

### View

- **Default view** (`defaultView`) — `GRID`, `LIST`, or `TIMELINE`. The overview doubles as the player entry: tap an item to jump into the pager, back returns to the overview.
- **Grid columns** (`gridColumns`).
- **Sort order** (`sortOrder`) — `CUSTOM`, `NAME_ASC`/`NAME_DESC`, `DATE_ASC`/`DATE_DESC`, or `TYPE`.
- **Show thumbnail bar** (`showThumbnailBar`).
- **Show media info** (`showMediaInfo`).

### Display

- **Orientation** (`orientation`).
- **Background color** (`backgroundColor`).

![Configure gallery layout and playback](../screenshots/gallery-settings.jpg)

## Notes

- Preview launches the gallery player activity directly (not a WebView).
- The fullscreen image viewer in exported apps supports pinch-to-zoom (1x–5x around the focal point), pan while zoomed, and double-tap to toggle 1x/3x.
- For a single image or video, use [Media](/guide/app-types/media).
