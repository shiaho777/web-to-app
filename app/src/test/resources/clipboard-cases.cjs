const assert = require('node:assert/strict')
const {readFileSync} = require('node:fs')
const {createContext, runInContext} = require('node:vm')
const [web, script, gecko] = process.argv.slice(2).map(path => readFileSync(path, 'utf8'))
const denied = new DOMException('Not focused', 'NotAllowedError')
const text = '第一行\nSecond line 👋'
const item = {types: ['text/plain'], getType: async () => new Blob([text])}

async function fixture(engine, options = {}) {
    const writes = []
    const listeners = {}
    let now = 1
    function addEventListener(type, listener) {
        ;(listeners[type] ??= []).push(listener)
    }
    const fire = (type, isTrusted = true) => listeners[type].forEach(fn => fn({isTrusted}))
    const write = value => {
        writes.push(value)
        return options.ok !== false
    }
    const clipboard = {
        writeText: () => Promise.reject(denied),
        write: () => { throw denied },
        readText: () => Promise.reject(denied),
        read: () => { throw denied },
        ...options.methods
    }
    const document = {addEventListener, hidden: false, featurePolicy: {allowsFeature: () => options.allowed !== false}}
    const window = {addEventListener, isSecureContext: true, NativeBridge: {
        copyToClipboard: write, getClipboardText: () => assert.fail('read permission bypassed')
    }}
    window.top = window
    const context = createContext({
        window, document, navigator: {clipboard}, performance: {now: () => now}, DOMException, Blob, console,
        exportFunction: fn => fn,
        browser: {runtime: {sendNativeMessage: async (name, body) => {
            assert.equal(name, 'wta_native_bridge')
            const data = JSON.parse(body)
            if (data.op === 'clipboardOptions') return JSON.stringify({script})
            assert.equal(data.op, 'clipboardWrite')
            return JSON.stringify({ok:write(data.text)})
        }}}
    })
    window.wrappedJSObject = {eval: source => runInContext(source, context)}
    const installing = runInContext(engine, context)
    const saved = clipboard.writeText.bind(clipboard)
    await installing
    assert.equal(window.__webtoapp_clipboard_polyfill__, true)
    const wrapped = clipboard.writeText
    await runInContext(engine, context)
    assert.equal(wrapped, clipboard.writeText)
    return {clipboard, saved, document, writes, fire, delay: ms => { now += ms }}
}

async function check(engine) {
    const f = await fixture(engine)
    const c = f.clipboard
    await assert.rejects(c.writeText(text), denied)
    f.fire('click', false)
    await assert.rejects(c.writeText(text), denied)
    f.fire('click')
    f.delay(5600)
    await f.saved(text)
    await assert.rejects(c.writeText('second write'), denied)
    f.fire('keydown')
    await c.write([item])
    assert.deepEqual(f.writes, [text, text])
    f.fire('click')
    await assert.rejects(c.readText(), denied)
    await assert.rejects(async () => c.read(), denied)
    await assert.rejects(c.write([{types:['image/png']}]), {name:'NotSupportedError'})
    f.delay(11000)
    await assert.rejects(c.writeText(text), denied)
    f.fire('click')
    f.document.hidden = true
    f.fire('visibilitychange')
    f.document.hidden = false
    await assert.rejects(c.writeText(text), denied)
    f.fire('click')
    await assert.rejects(c.write([{...item, getType: async () => {
        f.fire('pagehide')
        return new Blob([text])
    }}]), {name:'NotAllowedError'})
    assert.deepEqual(f.writes, [text, text])
    const blocked = await fixture(engine, {allowed:false})
    blocked.fire('click')
    await assert.rejects(blocked.clipboard.writeText(text), denied)
    assert.deepEqual(blocked.writes, [])
    const failure = await fixture(engine, {ok:false})
    failure.fire('click')
    await assert.rejects(failure.clipboard.writeText(text), {name:'NotAllowedError'})
    const rich = [{types:['text/html','text/plain']}]
    const success = await fixture(engine, {methods:{
        write: async value => assert.equal(value, rich),
        writeText: async () => { throw new TypeError('bad input') }
    }})
    success.fire('click')
    await success.clipboard.write(rich)
    success.fire('click')
    await assert.rejects(success.clipboard.writeText(text), TypeError)
    assert.deepEqual(success.writes, [])
}

Promise.all([check(web), check(gecko)]).catch(error => { console.error(error); process.exitCode = 1 })
