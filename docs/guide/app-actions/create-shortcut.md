# Create Shortcut

Adds a launcher shortcut to the generated app on your home screen. Tap ⋯ on an app card, then **Create Shortcut**.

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
