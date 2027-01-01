# App Modifier

Repackage an *installed* app. Open it from [Toolbox → App Modifier](/guide/main-screen/more).

![Select an installed app to modify](../screenshots/modifier.jpg)

## Choose the right starting point

If you still have the WebToApp project, [edit it](/guide/app-actions/edit-common-config/) and rebuild with the original signing key. For a different home screen icon, try a shortcut. Cloning produces a separate APK. Only modify apps you have permission to change and retain the original app and data.

## Change the launcher entry or make a copy

1. Look under user apps, system apps or all apps. You can search by name or package.
2. For a different name or icon, choose a shortcut and confirm placement on the home screen. Open it to check that it launches the original app.
3. For a separate installation, choose cloning and supply a name, icon and unused package name. Review the preview before generating the APK. Retry in App Modifier if the installer does not open.

Apps installed as multiple split APKs support shortcuts only. Cloning signs the new package again. Check features tied to the original package or signature, such as sign-in.
