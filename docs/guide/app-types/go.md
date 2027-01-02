# Go

Builds and runs a Go project on-device; the WebView points at the local port.

## Import a module and check the build

1. Enable [Advanced features](/guide/more-features/about), choose **Create App → Go** and select the module containing `go.mod`. The executable entry needs `package main` and `func main()`.
2. Allow space for the toolchain and modules. For offline builds, keep `vendor/` in sync with dependencies. Check the target architecture against the device.
3. Preview the home page and a static asset. Resolve the first compiler error before investigating ports. If compilation succeeds but the connection fails, check the listening port.

![Select a Go project or open the samples](../screenshots/go.jpg "mark:20,223,320,52|20,302,320,52")

## Compile on the phone

Install the Go toolchain in [Runtime Manager](../more-features/runtime-management). The toolchain runs on the build device. The target architecture determines where the resulting binary runs. Start with the architecture of the device you will test on.

Check the binary name and static directory, then build. For offline builds, keep `vendor/` in sync with `go.mod`. Recompile after changing Go source and export a new APK.

## Troubleshoot the running service

- Listen on `ADDR` or read `HOST` and `PORT` from the environment. Avoid hard-coded development ports.
- If styles or images are missing, compare the static directory with the route prefix. For example, check that `/static/logo.png` maps to the directory containing `logo.png`.
- If the app builds but fails after installation, check the target architecture and [port status](../more-features/port-manager).
