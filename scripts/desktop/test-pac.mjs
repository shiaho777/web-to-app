import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { test } from 'node:test'
import { runInNewContext } from 'node:vm'

const source = readFileSync(new URL('../../desktop-shell/src/pac.js', import.meta.url), 'utf8')
function resolver(records) {
    const lookups = []
    const api = { __pacLookup: name => {
        lookups.push(name)
        return records.get(name) ?? ''
    } }
    runInNewContext(source, api, { timeout: 1000 })
    return { api, lookups }
}

test('A records are selected independently of address order', () => {
    const { api } = resolver(new Map([['dual.test','::1;192.0.2.41;192.0.2.42']]))
    assert.equal(api.dnsResolve('dual.test'), '192.0.2.41')
    assert.equal(api.dnsResolveEx('dual.test'), '::1;192.0.2.41;192.0.2.42')
    assert.equal(api.isResolvable('dual.test'), true)
    assert.equal(api.isInNet('dual.test', '192.0.2.0', '255.255.255.0'), true)
    assert.equal(api.isInNet('dual.test', '192.0.3.0', '255.255.255.0'), false)
})

test('IPv6-only and missing addresses never fall through to IPv4 zero', () => {
    const { api } = resolver(new Map([['v6.test', '2001:db8::1']]))
    assert.equal(api.isResolvableEx('v6.test'), true)
    assert.equal(api.isResolvable('v6.test'), false)
    assert.equal(api.isResolvableEx('missing.test'), false)
    for (const name of ['v6.test','missing.test']) {
        assert.equal(api.dnsResolve(name), null)
        assert.equal(api.isInNet(name,'0.0.0.0','0.0.0.0'), false)
    }
})

test('IPv4 literals bypass DNS and invalid network arguments fail', () => {
    const { api, lookups } = resolver(new Map())
    assert.equal(api.isInNet('0.0.0.0','0.0.0.0','255.255.255.255'), true)
    assert.equal(api.isInNet('255.255.255.255','255.255.0.0','255.255.0.0'), true)
    assert.equal(api.isInNet('192.0.2.19','192.0.2.0','255.255.256.0'), false)
    assert.equal(api.isInNet('192.0.2.19','192.0.2','255.255.255.0'), false)
    assert.deepEqual(lookups, [])
})
