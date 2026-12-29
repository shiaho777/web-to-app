import { createHash, randomUUID } from 'node:crypto'
import { mkdirSync, existsSync, readFileSync, writeFileSync, renameSync } from 'node:fs'
import { resolve } from 'node:path'
import webpush from 'web-push'

const root = '/.well-known/webtoapp-push/'
const feed = '/.well-known/webtoapp-notifications.json'
const assets = new Map(['index.html', 'enroll.js', 'worker.js'].map(file =>
    [file, readFileSync(new URL(file, import.meta.url))]))
const frame = item => 'id: ' + item.id + '\ndata: ' + JSON.stringify(item) + '\n\n'

function check(value, status = 400) {
    if (!value) throw Object.assign(new Error('Invalid notification request'), { status })
}

function target(endpoint, browser) {
    check(typeof endpoint === 'string' && endpoint.length <= 2048)
    const url = new URL(endpoint)
    check(url.protocol === 'https:' && !url.port && !url.username && !url.password && !url.hash)
    check(browser === 'Edge' ? url.hostname.endsWith('.notify.windows.com') :
        browser === 'Safari' && url.hostname.endsWith('.push.apple.com'))
    return url.href
}

function key(value, length) {
    check(typeof value === 'string' && /^[\w-]+$/.test(value) &&
        Buffer.from(value, 'base64url').length === length)
    return value
}

async function body(req) {
    check(req.headers['content-type']?.split(';')[0] === 'application/json', 415)
    let length = 0
    const chunks = []
    for await (const chunk of req) {
        length += chunk.length
        check(length <= 4096, 413)
        chunks.push(chunk)
    }
    return JSON.parse(Buffer.concat(chunks).toString('utf8'))
}

export function createSmartNotifications({ origin, directory, subject = origin }) {
    const base = new URL(origin)
    check(base.protocol === 'https:' && base.origin === origin)
    mkdirSync(directory, { recursive: true, mode: 0o700 })
    const path = resolve(directory, 'notifications.json')
    let state = existsSync(path) ? JSON.parse(readFileSync(path, 'utf8')) : null
    function save(updated) {
        const tmp = path + '.' + randomUUID()
        writeFileSync(tmp, JSON.stringify(updated), { mode: 0o600, flag: 'wx' })
        renameSync(tmp, path)
        state = updated
    }
    if (!state) save({ vapid: webpush.generateVAPIDKeys(), clients: [], messages: [] })
    const vapidDetails = { subject, ...state.vapid }
    const streams = new Set()
    const receipts = new Map()
    const config = { protocol: 'webtoapp-push/1', vapid: state.vapid.publicKey }
    function stream(req, res) {
        check(streams.size < 4096, 503)
        res.writeHead(200, {
            'Content-Type': 'text/event-stream; charset=utf-8',
            'Cache-Control': 'no-store, no-transform',
            'X-Accel-Buffering': 'no'
        })
        const last = req.headers['last-event-id']
        const start = state.messages.findIndex(item => item.id === last)
        if (!last) res.write('id: ' + (state.messages.at(-1)?.id || '0') + '\n\n')
        else for (const item of state.messages.slice(start + 1)) res.write(frame(item))
        res.write(': connected\n\n')
        streams.add(res)
        const keepalive = setInterval(() => {
            if (res.writableNeedDrain) res.destroy()
            else res.write(': heartbeat\n\n')
        }, 15000)
        res.once('close', () => {
            clearInterval(keepalive)
            streams.delete(res)
        })
    }

    async function route(req, res, name) {
        res.setHeader('Cache-Control', 'no-store')
        res.setHeader('X-Content-Type-Options', 'nosniff')
        res.setHeader('Referrer-Policy', 'same-origin')
        res.setHeader('Content-Security-Policy', "default-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'; style-src 'unsafe-inline'")
        const reply = (status, value) => {
            res.writeHead(status, { 'Content-Type': 'application/json' })
            res.end(JSON.stringify(value))
        }
        if (req.method === 'GET') {
            if (name === feed) {
                res.setHeader('X-WebToApp-Push', config.protocol)
                return reply(200, {
                    protocol: config.protocol,
                    cursor: state.messages.at(-1)?.id || '0',
                    notifications: state.messages.slice(-32).reverse()
                })
            }
            if (name === 'events') return stream(req, res)
            if (name === 'config.json') {
                res.setHeader('Cache-Control', 'public, max-age=3600')
                return reply(200, config)
            }
            const file = name || 'index.html'
            check(assets.has(file), 404)
            res.writeHead(200, { 'Content-Type': file === 'index.html' ? 'text/html; charset=utf-8' : 'text/javascript; charset=utf-8' })
            return res.end(assets.get(file))
        }
        check(req.method === 'POST', 405)
        const { ticket, browser, action, subscription, endpoint, owner, sound, links } = await body(req)
        check(typeof ticket === 'string' && /^[\w-]{43}$/.test(ticket))
        if (name === 'revoke') {
            check(typeof owner === 'string' && /^[\w-]{43}$/.test(owner))
            const hash = createHash('sha256').update(owner).digest('hex')
            const clients = state.clients.filter(client => client.owner !== hash)
            if (clients.length !== state.clients.length) save({ ...state, clients })
            for (const [id, pending] of receipts) if (pending.owner === hash) receipts.delete(id)
            res.setHeader('X-WebToApp-Receipt', ticket)
            return reply(204)
        }
        check(['Edge', 'Safari'].includes(browser) && ['subscribe', 'unsubscribe'].includes(action))
        const now = Date.now()
        for (const [id, item] of receipts) if (item.until <= now) receipts.delete(id)
        const id = [ticket, browser, action].join('.')
        if (name === 'begin') {
            check(typeof owner === 'string' && /^[\w-]{43}$/.test(owner))
            check(!receipts.has(id), 409)
            check(receipts.size < 4096, 429)
            receipts.set(id, {
                until: now + 150000,
                status: 202,
                owner: createHash('sha256').update(owner).digest('hex'),
                sound: sound !== false,
                links: links !== false
            })
            res.setHeader('X-WebToApp-Receipt', ticket)
            return reply(201)
        }
        const pending = receipts.get(id)
        check(pending, 410)
        if (name === 'receipt') {
            const status = pending.status
            if (status === 204) res.setHeader('X-WebToApp-Receipt', ticket)
            return reply(status)
        }
        check(req.headers.origin === origin, 403)
        check(name === action || name === 'cancel')
        check(pending.status === 202, 409)
        if (name === 'subscribe') {
            const address = target(subscription?.endpoint, browser)
            const keys = {
                auth: key(subscription?.keys?.auth, 16),
                p256dh: key(subscription?.keys?.p256dh, 65)
            }
            const clients = state.clients.filter(item => item.endpoint !== address && item.owner !== pending.owner)
            check(clients.length < 4096, 503)
            clients.push({ endpoint: address, keys, owner: pending.owner, sound: pending.sound, links: pending.links })
            save({ ...state, clients })
        } else if (name === 'unsubscribe') {
            const address = endpoint ? target(endpoint, browser) : null
            save({ ...state, clients: state.clients.filter(item => item.owner !== pending.owner && item.endpoint !== address) })
        }
        receipts.set(id, { until: now + 180000, status: name === 'cancel' ? 409 : 204 })
        return reply(204)
    }

    function handle(req, res, next = () => { res.writeHead(404); res.end() }) {
        const path = req.url.split('?')[0]
        if (!path.startsWith(root) && path !== feed) return next()
        return route(req, res, path === feed ? feed : path.slice(root.length)).catch(error => {
            if (res.headersSent) return res.destroy()
            res.writeHead(error.status ?? (error instanceof SyntaxError || error instanceof TypeError ? 400 : 500))
            res.end()
        })
    }

    async function publish({ id = randomUUID(), title, body = '', url = '/' }) {
        check(typeof id === 'string' && /^[\w.-]{1,128}$/.test(id) && id !== '0')
        check(typeof title === 'string' && title.trim() && typeof body === 'string')
        const destination = new URL(url, base)
        check(destination.origin === origin && !destination.username && !destination.password)
        const item = { type: 'notification', id, title, body, url: destination.href }
        const payload = JSON.stringify(item)
        check(Buffer.byteLength(payload) <= 3000)
        if (state.messages.some(message => message.id === id)) return { id, duplicate: true }
        save({ ...state, messages: [...state.messages.slice(-127), item] })
        for (const output of streams) {
            if (output.writableNeedDrain) output.destroy()
            else output.write(frame(item))
        }
        const expired = new Set()
        const clients = state.clients.values()
        const result = { id, streams: streams.size, accepted: 0, failed: 0, expired: 0 }
        async function deliver() {
            for (const client of clients) {
                try {
                    const message = JSON.stringify({ ...item, silent: !client.sound, links: client.links })
                    await webpush.sendNotification(client, message, { vapidDetails, TTL: 86400, timeout: 10000 })
                    result.accepted++
                } catch (error) {
                    if ([404, 410].includes(error.statusCode)) expired.add(client)
                    else result.failed++
                }
            }
        }
        await Promise.all(Array.from({ length: Math.min(8, state.clients.length) }, deliver))
        if (expired.size) save({ ...state, clients: state.clients.filter(client => !expired.has(client)) })
        result.expired = expired.size
        return result
    }
    return { handle, publish }
}
