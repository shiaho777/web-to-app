## What

<!-- What does this PR change, and why? Link the issue it resolves. -->

Fixes https://github.com/shiaho777/web-to-app/issues/N

## Affected outputs

List the project types, build modes, operating systems and engines affected. For desktop changes, identify the builder assets, launcher or runtime packs involved.

## Verification

<!-- Report the actual commands you ran and their results. Green CI is not a substitute for verifying the behavior you changed. -->

- [ ] `:app:compileStandardDebugKotlin` (or the targeted compile for the touched module)
- [ ] Relevant unit tests run and green (name them)
- [ ] UI changes verified on a device/emulator, not just compiled (screenshot or uiautomator check)
- [ ] Android shell changes: template rebuilt (`:shell:assembleRelease :app:syncShellTemplateApk`) and an exported APK exercised
- [ ] Desktop changes traced through the packaged configuration to the script or native reader. Record target architecture, launcher release and behavior observed in each affected app.

State which checks are inapplicable or still pending. Distinguish device, emulator and desktop results.

## Checklist

- [ ] Issue filed first and linked with its full URL (delivery loop: Issue → PR → CI green → squash merge)
- [ ] New user-visible strings cover all 10 languages in inline `when (Strings.lang)` blocks, no `else ->`, no `R.string`
- [ ] Editor settings that must affect exported APKs flow through model → ApkConfig JSON → shell config → runtime, with coverage tests updated (`WebViewConfigBooleanCoverageTest`, `ShellUiParityTest`)
- [ ] `checkConfigFieldDrift` passes if config fields changed
- [ ] New third-party dependencies are justified and registered in `app/src/main/assets/legal/third_party_licenses.json`
- [ ] No secrets, keystores, `local.properties`, or build artifacts committed
- [ ] Helper copy gated by the About descriptions switch where appropriate
