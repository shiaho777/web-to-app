# Virtual controller

Place keys, sticks and a touchpad over an embedded page. Use them for keyboard shortcuts, presentations or browser games. This feature is off by default and needs no system overlay permission.

1. Find **Virtual controller** in the editor and turn it on. Open **Controller layout** and tap the layout name in the toolbar.
2. Choose Classic gamepad, WASD with a touchpad, RPG, Platformer, Racing, Twin sticks or Custom. Choose **Copy layout** to keep the original.
3. Tap **+** to add a control. Drag it to move it, or tap it to change bindings, label, size, color, shape and opacity. Portrait and landscape store separate positions. Tap the vertical arrows to move the toolbar out of your way.
4. Tap the checkmark and save the project. In preview or in the exported app, use the sliders button at the top right to switch layouts, open the keyboard, hide controls or edit directly over the page.

![Choose a gamepad layout and edit its controls](../../screenshots/controller.jpg)

## Try it and check the result

Start with one direction button mapped to a key your page handles. Save, focus the page and tap the virtual control. Confirm the response before placing the remaining keys.

## Map inputs

- **Keys** support hold, rapid fire and toggle hold. For a shortcut, select the modifier first, turn on **Ctrl + …** and add the remaining keys. For example, select left Shift and add W. You can use a symbol or emoji as a label.
- **D-pads and sticks** can send WASD, arrow keys, gamepad directions or left and right analog axes. Classic gamepad uses the web Gamepad API. Use keyboard bindings for pages that only listen for keys.
- **Touchpad** moves a page cursor. Tap to left-click, or hold and release to right-click. Bind M1 or M2 to hold a mouse button, and ↕↑ or ↕↓ to scroll.
- **Virtual keyboard** modifiers Shift, Ctrl and Alt stay pressed until you tap them again. Controls pause while the system keyboard is visible.

## Sharing and compatibility

Use **Export to clipboard** in the layout picker to copy all layouts. Choose **Import from clipboard** in another project, review the layouts and save. Changes made during preview or in an installed app stay local to that instance. To distribute a layout, save it in the project editor and rebuild.

Custom Tabs and TWA run in an external browser and cannot show this overlay. Gamepad and mouse input need JavaScript and target the top-level page. Cross-origin frames and sites requiring physical devices, trusted mouse events or pointer lock may not work. Try the [input monitor](https://github.com/shiaho777/web-to-app/blob/main/examples/virtual-controller.html) in an HTML project to see which events reach the page.
