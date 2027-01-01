# Offline Pack

Scrapes a live website into a self-contained offline package, then wraps it like an [HTML](/guide/app-types/html) app.

## Save a manual for offline use

1. Open **Create App → Offline Pack** and enter a manual’s home URL and app name. Disable **Follow page links** for a single page. For linked pages, start with a depth of one.
2. Tap **Start Scraping**. In offline preview, open the home page, an illustrated page and a linked chapter. Check **Download CDN resources** if the missing list shows a separate image or font host.
3. Save and repeat the route offline. Keep a [live Web project](/guide/app-types/web) for search, sign-in and forms that depend on server responses.

![Set crawl depth and CDN downloads](../screenshots/offline.jpg "mark:16,300,328,167")

## Preview before saving

After the crawl finishes, **Offline preview** opens the captured site from local files. Follow links in the preview and open the missing-resource list to see which requested files are unavailable offline. Select **Save** to create the Offline Pack project.

## Control the download

- **Follow page links** controls whether to fetch additional pages. Greater depth can save more pages.
- Check **Download CDN resources** for external scripts and styles. Saved scripts may still request live data.
- Expand advanced settings to limit the file count and total size. Check exclusions and timeouts if a URL stalls.

## What it rewrites

HTML, CSS, JS, images, and fonts — including `url()`, `srcset`, and `@import` references — with path rewriting, subject to same-domain, depth, and size limits.

## Notes

- The result is a local, offline copy; dynamic server-side behavior won't be captured.
- For a site that stays online, use [Web](/guide/app-types/web).
