# Frontend

Choose **Create App → Frontend** for React, Vue, Vite and similar projects. A Vite build turns the source into web files in `dist/`. WebToApp then packages those files into an APK.

![Import a frontend build or try a sample project](../screenshots/frontend.jpg)

## Import an existing dist folder

1. Check that `dist/` contains `index.html`. Keep scripts, styles and images in their original relative paths. A typical build looks like this.

   ```text
   dist/
   ├── index.html
   └── assets/
       ├── index.js
       └── index.css
   ```

2. Tap **Select Project Folder** and select the whole `dist/` folder, or import a ZIP containing those files. For full projects, WebToApp looks for `index.html` in `dist/`, `build/`, `out/`, `.output/public/` or `public/`.
3. Check the detected project and app name, then tap **Import Project**. On **My Apps**, tap the card to preview the home page, images and navigation.
4. Tap **⋯ → [Build app](/guide/app-actions/build-apk)** on the card. For offline use, disconnect after installation and test again. Remote APIs and CDN resources still need a connection.

### Try a built-in sample

Expand **Sample Projects** and choose **JSON tools**. Check that the framework is Vite and the output directory is `dist`, then tap **Import Project**. Open **JSON tools** in **My Apps** and tap **Minify** or **Format** to see the sample text change.

![Check the Vite project and its dist output folder](../screenshots/sample-json.jpg "mark:13,566,335,44")
![Preview the imported JSON tools project](../screenshots/sample-preview.jpg)

## Start with source files

- **Local folder or ZIP.** Run the project's build command first. For example, an npm project with dependencies installed and a `build` script in `package.json` can use `npm run build`. Import the resulting folder.
- **GitHub import.** If detection reports a missing output folder, the screen switches to **Build Project**. If the button is unavailable, check that the [Local Build Environment](/guide/more-features/linux-environment) is ready. If a build fails, open the logs using the icon at the top right.

If the app needs Express or another server at runtime, choose [Node.js](/guide/app-types/nodejs). For a standalone collection of HTML, CSS and JavaScript files, you can also use [HTML](/guide/app-types/html).

## APK runtime

Choose an available browser engine when building a typical frontend APK. If your Godot Web export includes the matching Android project pack, you can also select **Native Godot**. See the [native Android export recipe](/developer/recipes#export-a-native-godot-android-apk) for the pack name and device requirements.
