import assert from "node:assert/strict"
import { readFileSync } from "node:fs"
import { runInNewContext } from "node:vm"

const file = new URL("../../app/src/main/java/com/webtoapp/core/webview/ControllerScript.kt", import.meta.url)
const script = readFileSync(file, "utf8").split('"""')[1]
const events = []
const real = { id: "physical", index: 0 }
const read = () => [real, null, null, null]
const browser = new EventTarget()
browser.top = browser
const doc = new EventTarget()
const target = new EventTarget()
class Mouse extends Event {
    constructor(type, args) {
        super(type)
        this.button = args.button
        this.x = args.clientX
    }
}
Object.assign(doc, {
    createElement: () => ({ style: {}, remove() {} }),
    documentElement: { appendChild() {} },
    elementFromPoint: () => target
})
const context = {
    window: browser, document: doc, navigator: { getGamepads: read }, performance, Event,
    MouseEvent: Mouse, WheelEvent: Mouse, innerWidth: 300, innerHeight: 400
}
for (const name of ["gamepadconnected", "gamepaddisconnected"]) {
    browser.addEventListener(name, e => events.push([name, e.gamepad.index]))
}
runInNewContext(script, context)
const send = browser.__wtaController
send("connect")
runInNewContext(script, context)
send("connect")
send("button", 4, 1)
send("axis", 2, -.75, .45)
const [physical, pad] = context.navigator.getGamepads()
assert.equal(physical, real)
assert.equal(pad.mapping, "standard")
assert.equal(pad.buttons[4].pressed, true)
assert.deepEqual([...pad.axes], [0, 0, -.75, .45])
send("button", 4, 0)
assert.equal(pad.buttons[4].pressed, false)
browser.dispatchEvent(new Event("blur"))
assert.equal(pad.connected, false)
assert.deepEqual([...pad.axes], [0, 0, 0, 0])
assert.equal(context.navigator.getGamepads, read)
assert.deepEqual(events, [["gamepadconnected", 1], ["gamepaddisconnected", 1]])
doc.activeElement = { isContentEditable: true }
send("connect")
assert.equal(context.navigator.getGamepads, read)
doc.activeElement = null
const mouse = []
for (const name of ["mousemove", "mousedown", "mouseup", "contextmenu", "click"]) {
    target.addEventListener(name, e => mouse.push([name, e.button, e.x]))
}
send("move", 0, 7, 0)
send("click", 2, 1)
send("click", 2, 0)
assert.deepEqual(mouse, [["mousemove", 0, 157], ["mousedown", 2, 157], ["mouseup", 2, 157], ["contextmenu", 2, 157]])
send("click", 0, 1)
send("clear")
assert.deepEqual(mouse.at(-1), ["mouseup", 0, 157])
