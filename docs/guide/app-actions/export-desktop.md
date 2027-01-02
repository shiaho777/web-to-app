# Export a desktop app

You can turn a saved project into a Windows, macOS or Linux app on your Android phone. The desktop user opens the extracted app without installing WebToApp.

![Choose Windows, macOS or Linux and a browser engine](../../../.github/assets/screenshots/21-desktop.jpg "mark:232,102,117,39|11,217,336,63")

## Export your first archive

1. Create and save a [Web project](/guide/app-types/web) or open an existing project in **My Apps**. On its card, choose **⋯ → Build app → Desktop**.
2. Select the computer's operating system. For a website, start with the system engine. Choosing Gecko includes a separate browser runtime. Check the estimated download size and available space.
3. Review the settings shared with the editor under **Project**. Open **Export details** to confirm the target, browser engine and estimated download size. A dependency archive selected here applies only to this target and export session.
4. Tap **Export**. The phone downloads missing components, verifies them and assembles the archive locally. You do not need a GitHub account or a build server.
5. Save or share the result from the build screen. You can also find it in [File Manager](/guide/more-features/file-manager). Transfer the complete archive to the destination computer.

![Review settings shared by all platforms](../screenshots/desktop-project.jpg)
![Check the target and engine before export](../screenshots/desktop-details.jpg "mark:181,149,91,37")

## Export the checklist for three platforms

Try the [updated checklist](/guide/update-app). Keep the system engine and expand your target below. The first template download needs a connection. The archive name includes the app name, version, platform and architecture. For example, `Checklist-1.0.0-Windows-x64.zip` is the Windows build. If you export it twice, **My files** keeps both copies and adds ` (1)` before the extension of the second one.

::: details Windows x64 · ZIP
Choose **Windows → WebView2 → Export Windows**. Once **Saved to My files** appears, use **Save** to choose a destination or **Share** to transfer the ZIP.

![Select Windows in Platform](../screenshots/pack-windows.jpg "mark:11,216,116,65|12,727,335,44")
![Check Windows-x64 and the ZIP extension](../screenshots/pack-winresult.jpg "mark:21,157,317,48")
:::

::: details macOS ARM64 · ZIP
On an ARM64 Android device, tap **Build again** and switch to **macOS**. Keep WKWebView, tap **Export macOS** and look for `macOS-ARM64` in the filename.

![Choose macOS and the system engine](../screenshots/pack-mac.jpg "mark:123,216,113,65")
![Save or share the Mac archive](../screenshots/pack-macresult.jpg "mark:14,727,334,45")
:::

::: details Linux x64 · TAR.GZ
Select **Linux**, keep WebKitGTK and tap **Export Linux**. Transfer the intact `.tar.gz` to preserve executable permissions.

![Select Linux x64](../screenshots/pack-linux.jpg "mark:234,216,114,65")
![Check for the .tar.gz extension](../screenshots/pack-linuxresult.jpg "mark:21,157,317,48")
:::

On the target computer, look for `02`, the umbrella and the reset button. If you still see three items, check that you exported the updated project and opened the new extraction directory.

## Open the app

| Computer | Steps |
| --- | --- |
| Windows x64 | Extract the entire ZIP and run the EXE named after the project. Keep the DLLs and runtime folder with it. The default engine requires WebView2. The EXE is unsigned |
| Apple silicon Mac | Export on an ARM64 Android device. Unzip and open the app bundle. The phone signs it locally with an ad hoc signature. It has no Developer ID signature or Apple notarization |
| Linux x64 | Extract with `tar -xzf archive.tar.gz` and run the program inside the folder. Keep the executable bit. The system needs compatible glibc, GTK 3 and WebKitGTK 4.1 |

Export once for each target. A desktop archive contains the settings and content at export time. After changing the project, export it again and replace the complete copy. An Android preview cannot show how a computer handles permissions, file pickers or native windows.

## Choose content and dependencies

- **Web, Multi-Site, HTML and frontend.** A remote URL still needs a connection unless the required resources and data are available offline. Local projects need a valid entry and all referenced files. For a splash screen, choose an image or video instead of Android Lottie.
- **Images, video and galleries.** Keep the original media accessible on the phone until export completes.
- **Node.js, Python, PHP, WordPress and Go.** WebToApp packages the target runtime. WordPress uses PHP. Leave automatic dependency resolution on first. The phone can download compatible native binaries or compile supported extensions. Custom build scripts, external databases and arbitrary native dependencies may require project changes.
- **Godot.** Choose Godot in a frontend project. Supply a compatible desktop PCK for the target or a compatible shared `game.pck`. Android-only native plugins cannot be reused on a computer.

Review what you share. Project source, database files and environment values in an unprotected archive can be read by the recipient. Remove private data and server credentials. A temporary session may discard local changes on exit.

## Troubleshooting

- **No Desktop tab.** Check that the project type is listed above and the project has been saved with its entry or server configuration. Android home screen widgets are separate.
- **A large download with the system engine selected.** A server project needs its runtime. Some network features also include a compatibility browser for macOS 11–13. Verified components are cached for reuse. Clearing the template cache leaves exported files intact.
- **A dependency fails.** Check the target OS, CPU and runtime version. Retry the download on a stable connection. If a package needs a custom native build, use a compatible target dependency archive. Android binaries cannot substitute for desktop libraries.
- **The program cannot open.** Check the architecture, complete extraction and system libraries first. Review any OS warning and verify the source before running unfamiliar software.

For build and runtime details, see the [desktop pipeline](/developer/desktop-export).
