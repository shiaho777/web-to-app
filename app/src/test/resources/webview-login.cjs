const assert = require('node:assert/strict')
const vm = require('node:vm')
const source = require('node:fs').readFileSync(process.argv[2], 'utf8')

class Field {
    constructor(type, name, form) {
        Object.assign(this, { type, name, form, id: '', isConnected: true, autocomplete: '', events: [], value: '' })
    }
    get value() { return this.text }
    set value(value) { this.text = value }
    getRootNode() { return this.root }
    getBoundingClientRect() { return { width: 150, height: 24, left: 5, right: 155 } }
    matches() { return false }
    closest() { return null }
    hasAttribute() { return false }
    dispatchEvent(event) { this.events.push(event.type) }
}

class Form {
    constructor() {
        this.action = 'https://example.org/login'
        this.method = 'post'
        this.elements = [new Field('text', 'username', this), new Field('password', 'password', this)]
    }
    contains(input) { return this.elements.includes(input) }
}

function fixture({ iframe, insecure } = {}) {
    const form = new Form()
    const [user, pass] = form.elements
    const sent = []
    const handlers = {}
    const bridge = { postMessage: data => sent.push(data) }
    const location = new URL(form.action)
    const addEventListener = (name, callback) => { handlers[name] = callback }
    const document = { baseURI: location.href, activeElement: user, visibilityState: 'visible', querySelector: () => null, addEventListener }
    user.root = pass.root = document
    const window = { isSecureContext: !insecure, addEventListener }
    window.top = iframe ? {} : window
    vm.runInNewContext(source, {
        window, document, location, URL, innerWidth: 320, Event: class { constructor(type) { this.type = type } },
        HTMLFormElement: Form, HTMLInputElement: Field, HTMLFieldSetElement: class {}, HTMLButtonElement: class {},
        getComputedStyle: node => ({ visibility: node.hidden ? 'hidden' : 'visible', opacity: '1' })
    })(bridge, 'ticket')
    return {
        user, pass, form, sent, document, location, handlers,
        tap: (isTrusted = true) => handlers.click?.({ target: document.activeElement, isTrusted }),
        reply: args => bridge.onmessage({ data: JSON.stringify({ id: '1', ...args }) })
    }
}

const selection = { username: 'alice', password: 'sample' }
for (const config of [{ iframe: true }, { insecure: true }]) {
    const f = fixture(config)
    f.tap()
    assert.deepEqual(f.sent, [])
}

for (const change of [
    f => { f.form.method = 'get' },
    f => { f.form.action = 'https://[' },
    f => { f.form.action = 'https://example.org:444/login' },
    f => { f.form.action = 'http://example.org/login' },
    f => { f.form.action = 'https://other.example.org/login' },
    f => { f.form.target = '_blank' },
    f => { f.pass.autocomplete = 'new-password' },
    f => { f.user.autocomplete = 'one-time-code' },
    f => { f.pass.hidden = true },
    f => { f.user.readOnly = true },
    f => { f.user.root = {} },
    f => { f.user.value = 'typed' },
    f => { f.pass.value = 'typed' },
    f => { f.form.elements.push(new Field('password', 'repeat', f.form)) },
    f => { f.form.elements.push(new Field('text', 'otp', f.form)) },
    f => { f.form.elements.shift() },
    f => { f.user.hasAttribute = name => name === 'formaction' }
]) {
    const first = fixture()
    change(first)
    first.tap()
    assert.deepEqual(first.sent, [])
    const next = fixture()
    next.tap()
    change(next)
    next.reply({ check: true })
    assert.deepEqual(next.sent, ['ticket:1'])
}

for (const change of [
    f => { f.form.elements[1] = new Field('password', 'other', f.form) },
    f => { f.form.action = '/other' },
    f => { f.location.hash = 'changed' },
    f => { f.document.activeElement = f.pass },
    f => f.handlers.pagehide(),
    f => f.handlers.input(),
    f => f.handlers.submit()
]) {
    const f = fixture()
    f.tap()
    f.reply({ check: true })
    change(f)
    f.reply(selection)
    assert.equal(f.user.value, '')
    assert.equal(f.pass.value, '')
}

for (const field of ['user', 'pass']) {
    const f = fixture()
    f.document.activeElement = f[field]
    f.tap(false)
    assert.deepEqual(f.sent, [])
    f.tap()
    f.reply({ check: true })
    assert.deepEqual(f.sent, ['ticket:1', 'ticket:1:ready'])
    f.reply({ ...selection, id: 'stale' })
    assert.equal(f.pass.value, '')
    f.reply(selection)
    assert.equal(f.user.value, selection.username)
    assert.equal(f.pass.value, selection.password)
    assert.deepEqual(f.pass.events, ['input', 'change'])
    assert.deepEqual(f.user.events, ['input', 'change'])
    assert.deepEqual(f.sent, ['ticket:1', 'ticket:1:ready'])
}
