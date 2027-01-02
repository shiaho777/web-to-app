# Runtime & permissions {#runtime-and-permissions}

Tap **Export** at the top of the [editor](./) and expand **Runtime & permissions**. TWA and Custom Tabs only show **Files and logs**. If you need control over network trust, optimization or permissions for the in-app page, check whether [Embedded](./web-launch-mode) fits your project.

## Files and logs

Turn on **File provider** to share selected folders with a file manager. If you only need to record diagnostics, turn on logging. To read logs in a file manager as well, enable the file provider and select the corresponding log access option.

![File provider and diagnostic logs](../../screenshots/files-logs.jpg)

### File provider

Let file managers such as MT Manager access selected app folders without root. In the editor, open **Runtime & permissions → Files and logs → File provider**. You can also enable it under **Standalone APK → App features → File provider**.

The file provider is off by default. When first enabled, it provides read-only access to Shared files. The storage name defaults to the app name. This feature applies to standalone APKs. Preview, launcher APKs and native Godot exports do not expose these folders.

1. Choose folders, build the APK and install it. If activation is required, complete it in the current app process first.
2. In a file manager that supports the Android Storage Access Framework (SAF), add local storage. For example, open the system folder picker from MT Manager and find the storage name and folder in the sidebar. Each folder appears separately. Grant only the access you need. Some pickers require writable folders for tree grants. The system file picker also supports opening individual files.
3. **Read and write** allows authorized apps to create, edit, rename and delete files. Rebuild and install an update to change the configuration. Re-enabling the provider, changing folders or switching access modes requires a new grant. To withdraw access immediately, choose **Revoke file access** under **Standalone APK → App features → File provider** and confirm in the installed app. The files remain in place and future access requires a new grant.

| Folder | Contents |
| --- | --- |
| Shared files | A dedicated, initially empty `files/shared` directory. When enabled, local servers can exchange files through `WTA_SHARED_DIR`. |
| App-specific downloads | The app’s external `Download` directory. Public downloads and separately chosen folders are excluded. |
| Runtime data | `WTA_DATA_DIR` for Node.js, PHP, Python and Go. Common database and journal suffixes are filtered. |
| Logs | Internal `logs/run_*.log` files, always read-only. Enable app logging to record new entries. |

Keep secrets and session data outside shared folders. Filename filters cannot identify sensitive contents. Review runtime data and logs before granting access. Hidden paths and symbolic links are blocked. The app sandbox, source tree, WebView storage and preferences are outside the shared folders.

## Network trust

Open **Network Trust → Trust sources** to manage system, user or custom CAs. Select **Client cert** if the site needs to verify your identity. Use **HTTP** to allow connections to cleartext addresses.

- Enable **Trust User-installed CA** to preview HTTPS sites signed by a CA installed in Android. System WebView keeps separate cookies and browsing data for each trust policy. Reopening a project with the same policy retains its login. Anti-capture takes precedence over user CA trust. Older devices may need an Android System WebView update.

- **Client Certificate Authentication (mTLS)** — when a server requests a client certificate, the generated app opens Android's system certificate picker and uses the selected device-installed identity. This is separate from trusting a server CA. The selected identity is reused for later connections to the same server.

![Client certificate authentication under Network Trust](../../screenshots/cert.jpg)

### Cleartext traffic policy

Open **Runtime & permissions → Network Trust → HTTP → Cleartext traffic policy** to choose which hosts may use HTTP. Rebuild and reinstall the app after changing this setting.

| Policy | When to use it |
| --- | --- |
| Automatic (recommended) | The default for new projects. HTTPS sites need no HTTP exceptions. HTTP sites allow their entry host. Multi-site apps combine the requirements of enabled sites. Local servers get loopback access when needed. |
| Block all | Blocks HTTP, including local servers. Use it when all resources use HTTPS. |
| Only listed domains or IPs | Enter one exact host per line, such as `intranet.example.org`. Omit schemes, ports, paths and wildcards. List each subdomain separately. |
| Allow all | Any host can use HTTP. Data may be exposed in transit. Prefer HTTPS wherever possible. |

If the project runs a local HTTP server, include `localhost` and `127.0.0.1` in a custom list. Check the hosts used for redirects, APIs and static resources. Mixed content settings also affect HTTP resources embedded in HTTPS pages.

For older projects with a saved **Allow Cleartext Traffic** switch, on maps to **Allow all** and off retains only the two loopback exceptions. Review the required hosts before switching to **Automatic**. Android 6 lacks per-domain system policy support. Runtimes with their own network stacks may handle connections independently.

![Choose a cleartext policy under Network Trust → HTTP](../../screenshots/http-policy.jpg)

## Performance Optimization

Page speed options affect the loaded page. Resource optimization processes files packaged with the app. Available options depend on project type and JavaScript settings. Choose resource optimization to adjust image compression, WebP conversion and code minification. Change one option at a time, rebuild and check image quality and page interactions.

![Available performance options](../../screenshots/optimization.jpg)

## Permissions

Search the list by feature or Android identifier, such as `android.permission.CAMERA`. Review the enabled entries and save the permissions the project needs. After export, try the feature on the device and respond to the Android permission prompt.

### Runtime permissions {#runtime-permissions}

This list is the official set a **third-party app can declare and request**, from API 23 through Android 17. Each row is one manifest permission, marked with the API that added it. Deprecated rows stay marked, and are not requested past that API. Signature, internal, role-only, and OEM-private permissions are not listed.

- Older saved switches still export as the same bundle. Camera still declares `CAMERA` and `FOREGROUND_SERVICE_CAMERA`. Turning one row off in this list affects only that permission.
- Features still auto-check the permissions they need (`RuntimePermissionSync`). Export prunes template permissions the app does not use.
- **Foreground service types** follow the services that remain. `DATA_SYNC` is host-only. A generated app declares `specialUse` only for the services it keeps, and `mediaPlayback` only when media session is on.
- **Local network** (`ACCESS_LOCAL_NETWORK`) is declared when the app needs the network, so Android 16/17 LAN loads do not fail. You can turn that row off. File HTML with no network omits `INTERNET`, `ACCESS_NETWORK_STATE`, and this permission.
- **Installed app list** (`QUERY_ALL_PACKAGES`) is off by default. It is written into the generated APK only when checked, and Play may reject it. The GitHub host flavor already declares it for the builder; that does not apply to generated APKs.
- SMS, call log, outgoing-call processing, all-files access, usage access, unknown-app install, and exact alarms are each their own row and marked Play-restricted. Turning one on writes it into the manifest. Dangerous permissions prompt on first launch. Page JS has no matching API.
- Bluetooth no longer pulls in nearby Wi-Fi devices. Reading images no longer pulls in user-selected photos and videos. Those are separate rows. Background location is its own row; turning it on also turns on approximate and precise location.

![Review enabled Android permissions](../../screenshots/permissions.jpg)
