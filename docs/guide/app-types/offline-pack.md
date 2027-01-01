# Offline Pack

Scrapes a live website into a self-contained offline package, then wraps it like an [HTML](/guide/app-types/html) app.

## Try it step by step

1. Open **Create App → Offline Pack**, enter a manual’s home URL and name the app. Disable **Follow page links** for one page or start with a shallow crawl for linked chapters.
2. Tap **Start Scraping**. In offline preview, open the home page, an illustrated page and a linked chapter. Check **Download CDN resources** if the missing list shows a separate image or font host.
3. Save and repeat the route offline. Keep a [live Web project](/guide/app-types/web) for search, sign-in and forms that depend on server responses.

![Set crawl depth and CDN downloads](../screenshots/offline.jpg "mark:16,300,328,167")

## Preview before saving

After the crawl finishes, **Offline preview** opens the captured site from local files. Follow links in the preview and open the missing-resource list to see which requested files are unavailable offline. Select **Save** to create the Offline Pack project.

## Core config (scraper)

### Crawl scope

- **Max depth** (`maxDepth`) — how many link hops to follow.
- **Follow links** (`followLinks`) — toggle crawling within the site.
- **Max files** (`maxFiles`) and **max total size** (`maxTotalSizeMb`) — caps on the scrape.

### Filtering

- **Skip patterns** (`skipPatterns`) — URL patterns to exclude.

### Network

- **Timeout** (`timeoutSeconds`) — per-request timeout.
- **Download CDN resources** (`downloadCdnResources`) — whether to pull CDN-hosted assets locally.

## What it rewrites

HTML, CSS, JS, images, and fonts — including `url()`, `srcset`, and `@import` references — with path rewriting, subject to same-domain, depth, and size limits.

## Notes

- The result is a local, offline copy; dynamic server-side behavior won't be captured.
- For a site that stays online, use [Web](/guide/app-types/web).
