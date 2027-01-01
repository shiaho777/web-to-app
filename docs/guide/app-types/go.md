# Go

Builds and runs a Go project on-device; the WebView points at the local port.

## Try it step by step

1. Enable [Advanced features](/guide/more-features/about), choose **Create App → Go** and select the module containing `go.mod`. The executable entry needs `package main` and `func main()`.
2. Allow space for the toolchain and modules. For offline builds, keep `vendor/` in sync with dependencies. Check the target architecture against the device.
3. Preview the home page and a static asset. Resolve the first compiler error before investigating ports. If compilation succeeds but the connection fails, check the listening port.

![Select a Go project or open the samples](../screenshots/go.jpg "mark:20,176,320,51")

## Runtime

- **Toolchain** — official Go 1.26.10 Linux arm64 (`.tar.gz` from `dl.google.com`, USTC mirror for CN). 1.26.10 is the 1.26 fix for GO-2026-6809. An extracted tree whose `VERSION` is older is downloaded again.
- **On-device** — `go build` / `go mod` / `go run`, `vendor/` offline builds, and static serving via the native `go_exec_loader` wrapper. On locked-down hosts (no fork+exec) the toolchain runs through a direct driver that replays single-shot compile/assemble/link steps with a content cache instead of spawning processes.
- Managed in the [Local Build Environment](/guide/more-features/linux-environment) and [Runtime Manager](/guide/more-features/runtime-management) screens.

## Export requirements

The exported APK embeds `libgo_exec_loader.so`.

## Core config

Backed by `GoAppConfig`.

### Project

- **Project** (`projectId`/`projectName`) — the Go module.
- **Framework** (`framework`) — detected framework, if any.

### Build

- **Binary name** (`binaryName`) — the output binary.
- **Target architecture** (`targetArch`) — e.g. `arm64`.
- `vendor/` enables offline builds.

### Server

- **Port** (`serverPort`) — allocated through the [Port Manager](/guide/more-features/port-manager).
- **Static directory** (`staticDir`) — directory to serve statically.
- **Environment variables** (`envVars`) — key/value pairs passed to the process.

## Notes

DNS and CA trust for the Go toolchain go through the same local JVM bridge used by PHP.
