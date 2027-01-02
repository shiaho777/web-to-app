# F-Droid flavor

WebToApp ships one source tree for GitHub, Play, and F-Droid. The F-Droid build is a Gradle property, not a long-lived git branch.

Install the Android NDK and rustup. Run the first command from the repository root to check the signing library’s pinned Rust 1.98.0 toolchain. Its `rust-toolchain.toml` lists all four Android targets. The F-Droid build compiles the macOS signing library from source. The ordinary build continues to use the existing ARM64 library.

```bash
(cd desktop-shell/signer && rustup show active-toolchain)
./gradlew :app:assembleStandardRelease -Pfdroid=true
```

Output: `app/build/outputs/apk/standard/release/app-standard-release-unsigned.apk`. F-Droid signs it. Do not pass `-Pfdroid` in the same Gradle invocation as a normal release — there is one shell template per invocation.

## What users see

The F-Droid build uses the system font and still allows imported fonts. It omits the bundled MiSans files. When a feature needs a missing executable component, the app asks before starting the download. Download progress appears only after approval. When several components are missing, each prompt appears separately. Canceling leaves that component unstarted and retrying asks again. A cached runtime needs no new download. The app fetches these components directly, outside F-Droid’s checks.

The optional Plugin Market can list proprietary Chrome Web Store extensions. Opening it may contact GitHub through gh-proxy.com, gh.zwy.one or gh.llkk.cc. The metadata declares NonFreeAdd.

## Keep the signing key when moving devices

Use a full data backup and choose **Back up with keys**. Keep the password separate from the archive. Restore it before building on the new device and verify the signing certificate before updating an installed app. A project-only export does not include the shared signing key. Older backups may contain a keystore without its password. If the original device is available, make a new password-protected backup on it.

## What the flag does

| Piece | `-Pfdroid=true` |
| --- | --- |
| Google Sign-In (Play Services / Credential Manager) | Omitted. `NativeBridge.googleSignIn` returns `UNAVAILABLE`. |
| Browser engine | Android System WebView. |
| Cronet | Native libraries ship in the host and are copied into exports that use HTTP/3 or ECH. |
| Release signing | `signingConfig` is null so the APK stays unsigned. |
| Host editor | Google Sign-In entry is hidden. Saved config fields stay in the schema so export no-ops instead of forking JSON. |

`BuildConfig.FDROID` is `true` in both `:app` and `:shell`. Google-typed sources live in `app/src/google/java`; the F-Droid twins with the same FQCN live in `app/src/fdroid/java`. Shell sync copies one of those two trees.

## CI

The `check` job uses a separate Gradle invocation to compile the F-Droid variant and test download consent, source fallback, update channels and release metadata. Tests that depend on the Gecko SDK live in `app/src/testGecko/java` and run in the ordinary test suite.

```text
./gradlew -PskipShellTemplateSync=true -Pfdroid=true \
  :app:compileStandardReleaseKotlin \
  :shell:compileReleaseKotlin \
  :app:processStandardReleaseManifest \
  :shell:processReleaseManifest \
  :app:testStandardDebugUnitTest \
  --tests 'com.webtoapp.core.download.*' \
  --tests '*FdroidReviewTest' \
  --tests '*FdroidUpdateChannelGateTest' \
  --tests '*ReleaseVersionParityTest'
```

## Store listing copy

Fastlane files live at `fastlane/metadata/android/<locale>/`. F-Droid reads those from this repository.

Copy the full [build recipe](https://github.com/shiaho777/web-to-app/blob/main/metadata/com.webtoapp.yml) into the [fdroiddata merge request](https://gitlab.com/fdroid/fdroiddata/-/merge_requests/60050). Replace the version tag in `commit` with its full commit hash, keep only the latest build and run `fdroid rewritemeta` and `fdroid lint`. Verify that the commit contains the fixes and matches the host version. A tag that predates the changes will still build the old code.

The recipe removes the prebuilt signer, MiSans, downloadable documentation examples and development fixtures before the source scan. It installs Rust and builds the signer for all four Android ABIs. Keep using the original installation channel for updates so the Android signing certificate stays the same.

## Do not mix templates

A `-Pfdroid=true` assemble rebuilds `webview_shell.apk` for F-Droid and copies it into `app/src/main/assets/template/`. Regenerate the template before a normal GitHub or Play build. Run `:shell:assembleRelease :app:syncShellTemplateApk` **without** `-Pfdroid`.
