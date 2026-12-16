const assert = require('node:assert/strict')
const vm = require('node:vm')
const fs = require('node:fs')
const [install, stop, sample] = process.argv.slice(2).map(path => fs.readFileSync(path, 'utf8'))
const events = new EventTarget()
const listeners = new EventTarget()
const timers = new Set()
let delay
const messages = []
let mutations, options, observing = false
const body = { backgroundColor: 'rgb(240, 240, 240)' }
const header = { backgroundColor: 'rgb(244, 244, 246)', parentElement: body }
const banner = { backgroundColor: 'rgb(51, 153, 219)', parentElement: body }
let overlay = () => true
let theme = null
const document = Object.assign(listeners, {
    body,
    hidden: false,
    querySelectorAll: () => theme ? [{ getAttribute: key => key === 'content' ? theme : null }] : [],
    elementsFromPoint(x, y) {
        if (y > 50) return [body]
        return overlay(x) ? [banner, header, body] : [header, body]
    }
})
const window = Object.assign(events, {
    innerWidth: 100, innerHeight: 600,
    __wtaPageEdge: { postMessage: value => messages.push(value) }
})
const context = vm.createContext({
    window, document, performance: { now: () => 1000 },
    getComputedStyle: node => node,
    setTimeout(fn, ms) { delay = ms; timers.add(fn); return fn },
    clearTimeout(fn) { timers.delete(fn) },
    MutationObserver: class {
        constructor(fn) { mutations = fn }
        observe(target, config) { assert.equal(target, document); options = config; observing = true }
        disconnect() { observing = false }
    }
})
const run = script => vm.runInContext(script, context)
const colors = () => JSON.parse(run(sample))
const flush = () => {
    assert.equal(timers.size, 1)
    const [fn] = timers
    timers.clear()
    fn()
}
run(install)
const first = mutations
run(install)
assert.equal(first, mutations)
assert.ok(options.childList && options.subtree && options.attributes)
for (const name of ['style', 'class', 'hidden', 'data-theme', 'content']) assert.ok(options.attributeFilter.includes(name))
assert.equal(timers.size, 0)
assert.deepEqual(colors(), {top: '#3399DB', bottom: '#F0F0F0', page: '#F0F0F0', renderTop: false})
overlay = () => false
mutations()
assert.equal(delay, 120)
const [deadline] = timers
for (let i = 0; i < 100; i++) mutations()
assert.ok(timers.has(deadline))
flush()
assert.deepEqual(messages, ['change'])
mutations()
assert.ok(delay > 120 && delay <= 350)
flush()
assert.equal(colors().top, '#F4F4F6')
overlay = x => x <= 25
assert.equal(colors().top, '#F4F4F6')
overlay = x => x === 50
assert.equal(colors().top, '#F4F4F6')
overlay = () => true
banner.parentElement = {opacity: '0', parentElement: body}
assert.equal(colors().top, '#F4F4F6')
banner.parentElement.opacity = '0.5'
assert.equal(colors().renderTop, true)
banner.parentElement = body
banner.backgroundImage = 'linear-gradient(red, blue)'
assert.equal(colors().renderTop, true)
delete banner.backgroundImage
banner.backgroundColor = 'rgba(51, 153, 219, 0.5)'
assert.equal(colors().renderTop, true)
overlay = () => false
header.backgroundColor = body.backgroundColor = 'transparent'
theme = '#fed'
assert.equal(colors().top, '#FFEEDD')
for (const name of ['transitionend', 'animationend', 'animationcancel', 'transitioncancel', 'resize', 'pageshow']) {
    window.dispatchEvent(new Event(name))
    flush()
}
mutations()
document.hidden = true
document.dispatchEvent(new Event('visibilitychange'))
assert.equal(observing, false)
assert.equal(timers.size, 0)
document.hidden = false
document.dispatchEvent(new Event('visibilitychange'))
assert.ok(observing)
flush()
mutations()
run(stop)
window.dispatchEvent(new Event('transitionend'))
document.dispatchEvent(new Event('visibilitychange'))
assert.equal(observing, false)
assert.equal(timers.size, 0)
run(install)
assert.ok(observing)
