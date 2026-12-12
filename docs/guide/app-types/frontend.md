# Frontend

Packages a *built* front-end project — the production output of React, Vue, Vite, and similar frameworks.

## When to use

You have a framework project and want to ship its build output as an app.

## Core config

### Source

- **Build output** — the directory of the production build to package (a create-screen field; the saved config keeps the imported files, like the HTML type).
- **Framework** — detected or selected (React, Vue, Vite, etc.).

### Toolchain

- When a build step is needed on-device, the screen links to the [Local Build Environment](/guide/more-features/linux-environment) to set up Node and build tools.

## APK runtime

For a typical frontend project, choose the available browser engine when building the APK. If you import a compatible Godot Web export together with its Android project pack, you can also choose **Native Godot**. See the [native Android export recipe](/developer/recipes#export-a-native-godot-android-apk) for the pack name and runtime requirements.

## Notes

- **Frontend vs HTML:** Frontend is for a framework project's build output; [HTML](/guide/app-types/html) is for plain static files you already have.
- The packaged front-end is served locally, so offline-capable SPAs work well.
