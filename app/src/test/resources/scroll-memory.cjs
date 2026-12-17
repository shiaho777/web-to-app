const assert = require('node:assert/strict')
const fs = require('node:fs')
const vm = require('node:vm')
const script = fs.readFileSync(process.argv[2], 'utf8')
const base = 'https://dashboard.example.test:11111'
const storage = new Map()
const sessionStorage = {
    getItem: key => storage.get(key) ?? null,
    setItem: (key, value) => storage.set(key, value)
}

function page(path) {
    const location = new URL(path, base)
    const timers = new Set()
    const document = Object.assign(new EventTarget(), {
        documentElement: {scrollHeight: 2000, offsetHeight: 2000},
        visibilityState: 'visible'
    })
    const window = Object.assign(new EventTarget(), {
        scrollY: 0, innerHeight: 400, location,
        scrollTo(x, y) { this.scrollY = y }
    })
    const history = {
        state: {route: path},
        scrollRestoration: 'auto',
        replaceState(state, title, url) {
            this.state = state
            location.href = new URL(url, location)
        }
    }
    const original = history.replaceState
    const context = vm.createContext({
        window, document, location, history, sessionStorage,
        setTimeout(fn) { timers.add(fn); return fn },
        clearTimeout(fn) { timers.delete(fn) }
    })
    const tick = () => {
        for (const fn of Array.from(timers)) if (timers.delete(fn)) fn()
    }
    vm.runInContext(script, context)
    vm.runInContext(script, context)
    assert.equal(history.replaceState, original)
    return {window, document, history, tick}
}

for (const path of ['/nb-auth?code=one&state=two', '/?state=two&code=one#callback', '/#access_token=one']) {
    const {window, document, history, tick} = page(path)
    document.dispatchEvent(new Event('click'))
    window.dispatchEvent(new Event('scroll'))
    window.dispatchEvent(new Event('beforeunload'))
    window.dispatchEvent(new Event('pagehide'))
    tick()
    assert.deepEqual(history.state, {route: path})
    assert.equal(storage.size, 0)
}

const first = page('/article')
first.window.scrollY = 760
first.window.dispatchEvent(new Event('scroll'))
first.history.replaceState({route: 'next'}, '', '/next')
first.window.scrollY = 0
first.tick()
assert.equal(storage.get('__wta_scroll_' + base + '/article'), '760')
assert.equal(storage.size, 1)

const next = page('/next')
next.window.scrollY = 310
next.window.dispatchEvent(new Event('scroll'))
next.window.dispatchEvent(new Event('pagehide'))
assert.equal(storage.get('__wta_scroll_' + base + '/next'), '310')
assert.deepEqual(next.history.state, {route: '/next'})

const back = page('/article')
back.window.dispatchEvent(new Event('pageshow'))
back.tick()
assert.equal(back.window.scrollY, 760)
assert.equal(back.history.scrollRestoration, 'auto')

const delayed = page('/article')
delayed.document.documentElement.scrollHeight = delayed.document.documentElement.offsetHeight = 400
delayed.window.dispatchEvent(new Event('load'))
delayed.tick()
delayed.history.replaceState({}, '', '/nb-auth?code=one')
delayed.document.documentElement.scrollHeight = 2000
delayed.tick()
assert.equal(delayed.window.scrollY, 0)
