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
assert.deepEqual(colors(), {top: '#3399DB', bottom: '#F0F0F0', page: '#F0F0F0', renderTop: false, renderBottom: false})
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

overlay = () => true
banner.backgroundColor = 'rgb(53, 152, 219)'
const label = { color: 'rgb(255, 255, 255)', parentElement: banner }
const secondary = { color: 'rgb(0, 0, 0)', parentElement: banner }
const text = (parentElement, top) => ({
    nodeType: 3, nodeValue: 'Header', parentElement,
    rect: { left: 20, right: 80, top, bottom: top + 16, width: 60, height: 16 }
})
let nodes = [text(label, 12)]
context.NodeFilter = { SHOW_ELEMENT: 1, SHOW_TEXT: 4 }
document.createTreeWalker = root => {
    let index = 0
    return { nextNode: () => root === banner && nodes[index++] }
}
document.createRange = () => ({
    selectNodeContents(node) { this.node = node },
    getBoundingClientRect() { return this.node.rect }
})
document.elementFromPoint = (x, y) => y < 30 ? label : secondary
assert.equal(colors().topForeground, '#FFFFFF')
label.color = 'rgb(0, 0, 0)'
assert.equal(colors().topForeground, '#000000')
banner.backgroundColor = 'rgb(232, 76, 61)'
label.color = 'rgb(255, 255, 255)'
assert.equal(colors().topForeground, '#FFFFFF')
label.opacity = '0.5'
assert.equal(colors().topForeground, undefined)
delete label.opacity
label.backgroundColor = 'rgb(20, 20, 20)'
assert.equal(colors().topForeground, undefined)
delete label.backgroundColor
label.webkitTextFillColor = 'rgba(255, 255, 255, 0.1)'
assert.equal(colors().topForeground, undefined)
delete label.webkitTextFillColor
nodes.push(text(secondary, 34))
assert.equal(colors().topForeground, undefined)
nodes = [text(secondary, 120)]
assert.equal(colors().topForeground, undefined)
nodes = [text(secondary, 12)]
assert.equal(colors().topForeground, undefined)
nodes = [text(label, 12)]
banner.backgroundImage = 'linear-gradient(red, blue)'
assert.equal(colors().topForeground, undefined)
delete banner.backgroundImage
banner.backgroundColor = 'rgba(232, 76, 61, 0.5)'
assert.equal(colors().topForeground, undefined)
banner.backgroundColor = 'rgb(232, 76, 61)'
overlay = x => x === 50
assert.equal(colors().topForeground, undefined)

overlay = () => false
header.backgroundColor = '#353a40'
body.backgroundColor = 'transparent'
const originalPoints = document.elementsFromPoint
const shade = { backgroundColor: 'rgba(0, 0, 0, 0.6)' }
const paper = { backgroundColor: 'rgb(255, 255, 255)' }
let layers = [shade, paper]
document.elementsFromPoint = (x, y) => y > 500 ? layers : originalPoints(x, y)
assert.equal(colors().bottom, '#666666')
assert.equal(colors().renderBottom, true)
assert.equal(colors().renderTop, false)
shade.backgroundColor = 'rgba(0, 0, 0, 0.714)'
assert.equal(colors().bottom, '#494949')
layers = [body]
assert.equal(colors().top, '#353A40')
assert.equal(colors().bottom, null)
assert.equal(colors().renderBottom, true)
body.backgroundColor = '#494949'
assert.equal(colors().bottom, '#494949')
assert.equal(colors().renderBottom, false)
layers = [paper, shade]
assert.equal(colors().bottom, '#FFFFFF')
assert.equal(colors().renderBottom, false)
for (const layer of [{tagName: 'CANVAS'}, {opacity: '0.5'}, {backgroundImage: 'linear-gradient(red, blue)'}]) {
    layers = [layer, paper]
    assert.equal(colors().renderBottom, true)
    assert.equal(colors().renderTop, false)
}
layers = [{backgroundColor: '#000', opacity: '0.6'}, paper]
assert.equal(colors().bottom, '#666666')
assert.equal(colors().renderBottom, true)
layers = [{backgroundColor: '#000', parentElement: {opacity: '0.6'}}, paper]
assert.equal(colors().renderBottom, true)
document.elementsFromPoint = undefined
document.elementFromPoint = (x, y) => y > 500 ? {...shade, parentElement: paper} : header
assert.equal(colors().bottom, '#494949')
