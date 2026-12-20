# Usage Stats

Per-app analytics and URL health monitoring. Open it from [⋮ → Usage Stats](/guide/main-screen/more).

## Usage statistics

- **Launches** — total and per-app launch counts.
- **Active apps** — how many apps have been used.
- **Average session** and **last session** — session duration metrics.
- **Rankings** — apps ranked by launches or recent use.
- **Sort** — by launches or recent.
- **Clear all** — reset statistics (with confirmation).

## URL health

**Site Health** counts websites. A single-site app contributes one URL. A multi-site app contributes each enabled HTTP or HTTPS website, including linked web projects. Disabled sites, local files and embedded runtimes are skipped.

- Tap a multi-site app to see the results for each website. Search by app name, site name or URL, or tap a status count to filter the list.
- Use the refresh button on an app to check its whole group, the one on a website to check just that site, or **Check all** to refresh every site.
- Tap a website for response times, the success rate over 24 hours and seven days of history. Sites keep separate results even when they share a URL. Changing a URL hides samples from the previous address.

By default, the [home screen](/guide/main-screen/app-list) shows one dot for the whole group. Turning off **Automatic site health checks** in [About](/guide/more-features/about) hides the dot. Manual checks and history remain available here.

If a site returns HTTP 401 and offers Basic authentication in `WWW-Authenticate`, Site Health shows it as online or, if the response takes at least two seconds, slow. History still shows the 401. The check confirms that the sign-in endpoint responds without signing in or testing protected content. Other 401 responses count as offline.

Automatic checks cover HTTP and HTTPS. For HTTPS, each project uses the same system, user and imported CA settings as site analysis. Anti-capture disables trust in user-installed CAs. The certificate must still match the hostname.

After installing a CA on the device, tap **Check Now** to refresh the result immediately. If the check fails, look for the reason next to the status, such as a DNS lookup error or a certificate mismatch.

## Notes

Statistics are collected locally on-device.
