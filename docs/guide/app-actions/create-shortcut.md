# Create Shortcut

Open a saved WebToApp project from your Android home screen without building an APK.

## Try a shortcut

On Example Site, choose **⋯ → Create Shortcut** and confirm in Android. Tap the new home screen icon to open the example page. Change the URL in the same project, save and open the shortcut again. To give someone an installable app, [build a standalone APK](./build-apk).

## How it works

- WebToApp requests the launcher to pin a shortcut for the app.
- On success, a confirmation appears and the shortcut is on your home screen.

![Confirm placement on the Android home screen](../screenshots/shortcut.jpg)

## Possible outcomes

| Result | Meaning |
| --- | --- |
| **Success** | Shortcut created. |
| **Pending** | The launcher needs to confirm; follow the prompt. |
| **Permission required** | The launcher needs the "install shortcut" permission — grant it and retry. |
| **Error** | Creation failed; the message explains why. |

## Notes

A shortcut opens the saved project in WebToApp. Keep WebToApp installed. For a separate, installable icon, see [Launcher APK](./build-apk#launcher-apk).
