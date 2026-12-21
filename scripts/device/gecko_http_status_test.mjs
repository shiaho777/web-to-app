import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { runInNewContext } from 'node:vm'

const extension = new URL('../../app/src/main/assets/web_extensions/wta_http_status/', import.meta.url)
const script = name => readFileSync(new URL(name + '.js', extension), 'utf8')
const listeners = {}
const event = name => ({ addListener(fn) { listeners[name] = fn } })
const browser = {
  webRequest: { onBeforeRequest: event('before'), onHeadersReceived: event('headers') },
  runtime: { onMessage: event('take') }
}
runInNewContext(script('background'), { browser })

const url = 'https://router.test/proxy'
const responseHeaders = [{ name: 'X-LuCI-Login-Required', value: 'yes' }]
const request = { type: 'main_frame', statusCode: 403, url, responseHeaders }
const take = tabId => listeners.take({ op: 'take', url }, { tab: { id: tabId } })

listeners.headers({ ...request, tabId: 1, method: 'POST' })
assert.equal(await take(2), undefined)
const messages = []
let delivery
const runtime = {
  sendMessage(message, done) {
    delivery = listeners.take(message, { tab: { id: 1 } }).then(done)
  },
  sendNativeMessage(channel, body, done) {
    assert.equal(channel, 'wta_http_status')
    messages.push(JSON.parse(body))
    done()
  }
}
runInNewContext(script('content_script'), { browser: { runtime }, location: { href: url }, setTimeout: fn => fn() })
await delivery
assert.equal(messages.length, 1)
assert.equal(messages[0].method, 'POST')
assert.equal(messages[0].statusCode, 403)
assert.deepEqual(messages[0].responseHeaders, responseHeaders)
assert.equal(await take(1), undefined)

listeners.headers({ ...request, tabId: 3, method: 'GET' })
assert.equal((await take(null)).method, 'GET')
listeners.headers({ ...request, tabId: 3, method: 'GET' })
listeners.before({ ...request, tabId: 3 })
assert.equal(await take(3), undefined)
