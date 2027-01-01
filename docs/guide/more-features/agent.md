# Agent

A tool-calling assistant inside the app that can operate the entire WebToApp surface. Open it from [Toolbox → Agent](/guide/main-screen/more).

![Start a task or reopen a recent Agent session](../../../.github/assets/screenshots/12-agent.jpg)
![ListApps finds the saved project. Replies use a local demo script.](../../../.github/assets/screenshots/13-agent-chat.jpg)

## First steps

Test the connection in [AI Settings](/guide/more-features/ai-settings). Start a task with “List the names and types of my apps without changing them.” Compare the response with My Apps. Before trying an edit, duplicate a project and specify the copy and the one setting to change.

## What it can do

Beyond generating web apps, plugins, userscripts, MV3 Chrome extensions, and local runtime projects, the Agent can directly perform actions across the app:

- **App lifecycle** — create, edit, duplicate, delete, build APK/AAB, export, share, create shortcuts, move to categories.
- **Ports & engines** — scan/kill ports, check/select/delete browser engines (WebView, GeckoView).
- **Runtimes** — check status, install, and clear caches for Node.js, PHP, Python, Go, WordPress, and the Linux environment.
- **Ad-block** — view rule counts and sources, import/remove/enable/disable hosts subscriptions.
- **Stats & health** — usage statistics, URL health checks.
- **App modifier** — list installed apps, clone/rebrand apps, batch import from text, export templates.
- **Build environment & compliance** — initialize the Linux build environment, install components, run Google Play policy checks.
- **Modules** — list, create, and update plugins.
- **Files** — read, write, edit, delete, list, glob, and grep project files.

## Features

- **Sessions** — each conversation has its own title and history.
- **Up to 60 built-in tools** — grouped by domain (files, apps, config templates, lifecycle, ports/engine, hosts/runtime, stats/modifier/import, build env/Play, modules, imagery, plan mode). That is 55 base tools, 2 plan-mode tools, and 3 imagery tools. The imagery tools only load with an image-capable model. Read-only tools run without confirmation; write tools ask for permission first. `ExportConfigTemplate` is read-only; `ImportConfigTemplate` asks first.
- **Plan mode** — proposes a plan and waits for your approval before applying changes (shown with a plan-mode badge).
- **Resilience** — automatic retry with backoff on 429/5xx responses.

## Background previews and checklists

Agent checks web pages in a background system WebView. Tap the play button at the top of the workbench to watch the same page. After you dismiss the panel, further checks stay in the background. The existing file preview is still available.

Repeated inspections of the same target in a session reuse the page. Tools can pass `reload: true` after editing files. Scripts still require approval. Use manual preview from the app list to verify native bridges, activation flows, isolation settings and custom certificate policies.

When Agent creates a checklist, a progress card stays above the conversation. Tap its header to expand or collapse it. Long checklists scroll inside the card. The card collapses when all tasks are complete.

Progress is saved per session. Reopening the workbench reconnects to a running service and its pending prompts. After process death, saved progress remains and tools are never replayed automatically. Older sessions can recover checklists from retained successful tool calls.

## Local MCP

Enable **Local MCP** in [About](/guide/more-features/about). The server runs only in the builder and listens on `127.0.0.1`. External clients can use the base tools, including preview. Plan mode and image tools are excluded. Writes still require confirmation on the phone.

For a USB connection, authorize debugging on the phone. On the computer, run `adb forward tcp:<port> tcp:<port>`, replacing both instances of `<port>` with the port shown on the phone. Configure the client with the displayed address and token. Keep the token private. When finished, turn off the server and run `adb forward --remove tcp:<port>`.

## Configuration

Agent uses the model and keys configured in [AI Settings](/guide/more-features/ai-settings).

## Notes

Agent produces *source* and performs *actions*. To install a generated extension, save it through the [Manage Plugins](/guide/more-features/extension-modules) flow.
