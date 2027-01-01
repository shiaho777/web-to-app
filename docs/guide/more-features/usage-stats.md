# Usage Stats

Per-app analytics and URL health monitoring. Open it from [Toolbox → Usage Stats](/guide/main-screen/more).

## First steps

Open Example Site, return and check the launch count. Refresh its URL separately under site health. Counts measure usage. A health result describes one request. If it fails, test the full URL in a browser on the same network and check for login prompts or redirects.

## Usage statistics

- **Launches** — total and per-app launch counts.
- **Active apps** — how many apps have been used.
- **Average session** and **last session** — session duration metrics.
- **Rankings** — apps ranked by launches or recent use.
- **Sort** — by launches or recent.
- **Clear all** — reset statistics (with confirmation).

![Usage time and launches for Example Site](../screenshots/usage.jpg)

## URL health

**Site Health** counts websites. A single-site app contributes one URL. A multi-site app contributes each enabled HTTP or HTTPS website, including linked web projects. Disabled sites, local files and embedded runtimes are skipped.

- Tap a multi-site app to see the results for each website. Search by app name, site name or URL, or tap a status count to filter the list.
- Use the refresh button on an app to check its whole group, the one on a website to check just that site, or **Check all** to refresh every site.
- Tap a website for response times, the success rate over 24 hours and seven days of history. Sites keep separate results even when they share a URL. Changing a URL hides samples from the previous address.

By default, the [home screen](/guide/main-screen/app-list) shows one dot for the whole group. Turning off **Automatic site health checks** in [About](/guide/more-features/about) hides the dot. Manual checks and history remain available here.

Site Health sends a HEAD request first. Some sites return 404, 405 or 501 for HEAD even when the page opens normally. In those cases Site Health checks the original URL once with GET, follows redirects and reads only the response headers. History records the final HTTP status and the total time for both requests. If GET also returns 404, the site counts as **offline**.

Site Health recognizes HTTP Basic authentication prompts (401) and LuCI sign-in pages (401 or 403), including those on OpenWrt and iStoreOS routers. A reachable sign-in page counts as **online**, or **slow** if the response takes at least two seconds. History keeps the HTTP status code. The check does not sign in or test protected content.

Site Health looks for `X-LuCI-Login-Required: yes` or an HTML response on a LuCI entry or admin path. If a 401 or 403 on one of those paths lacks both the content type and the LuCI header, Site Health can follow up with one GET request to check the headers. Other access denials still count as **offline**.

Automatic checks cover HTTP and HTTPS. For HTTPS, each project uses the same system, user and imported CA settings as site analysis. Anti-capture disables trust in user-installed CAs. The certificate must still match the hostname.

After installing a CA on the device, tap **Check Now** to refresh the result immediately. If the check fails, look for the reason next to the status, such as a DNS lookup error or a certificate mismatch.

## Notes

Statistics are collected locally on-device.
