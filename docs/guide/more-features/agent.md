# Agent

Open **Toolbox → Agent** to inspect projects, edit files or run build tools. Available actions depend on the model, mode and permissions.

![Start a task or reopen a recent Agent session](../../../.github/assets/screenshots/12-agent.jpg)
![ListApps finds the saved project. Replies use a local demo script.](../../../.github/assets/screenshots/13-agent-chat.jpg)

## List projects without editing them

Test the connection in [AI Settings](/guide/more-features/ai-settings). Start a task with “List the names and types of my apps without changing them.” Compare the response with My Apps. Before trying an edit, duplicate a project and specify the copy and the one setting to change.

## Start with a small task

| Goal | Example prompt | Verify |
| --- | --- | --- |
| Find projects | Which projects use example.com? List their names and types. | Compare with search on My Apps |
| Edit a copy | Set web text size to 120% in Reading Copy only. Keep the URL. | Check line wrapping in the copy |
| Diagnose startup | Check this project’s entry file, dependencies and listening port. List problems first. | Compare with the first error in the launch log |
| Prepare for distribution | Review the package name, version and build settings. | Check the build summary and install before sharing |

Agent can also work with files, generate plugins, manage runtime components and inspect site health. Review the tools actually called in the session.

## Review changes before running them

Use plan mode to outline a multi-file change. When prompted, check the project, paths and operation before approving. Preview the project afterwards to verify the result. Image tools also require a compatible image model.

## Background previews and checklists

Agent checks web pages in a background system WebView. Tap the play button at the top of the workbench to watch the same page. After you dismiss the panel, further checks stay in the background. The existing file preview is still available.

Repeated inspections of the same target in a session reuse the page. Tools can pass `reload: true` after editing files. Scripts still require approval. Use manual preview from the app list to verify native bridges, activation flows, isolation settings and custom certificate policies.

When Agent creates a checklist, a progress card stays above the conversation. Tap its header to expand or collapse it. Long checklists scroll inside the card. The card collapses when all tasks are complete.

Progress is saved per session. Reopening the workbench reconnects to a running service and its pending prompts. After process death, saved progress remains and tools are never replayed automatically. Older sessions can recover checklists from retained successful tool calls.

## Local MCP

Enable **Local MCP** in [About](/guide/more-features/about). The server runs only in the builder and listens on `127.0.0.1`. External clients can use the base tools, including preview. Plan mode and image tools are excluded. Writes still require confirmation on the phone.

For a USB connection, authorize debugging on the phone. On the computer, run `adb forward tcp:<port> tcp:<port>`, replacing both instances of `<port>` with the port shown on the phone. Configure the client with the displayed address and token. Keep the token private. When finished, turn off the server and run `adb forward --remove tcp:<port>`.

## Install a generated plugin

Review the source, permissions and URL rules. Import the file in [Manage Plugins](./extension-modules). Enable plugins in a test project, select the new plugin and visit a matching page.
