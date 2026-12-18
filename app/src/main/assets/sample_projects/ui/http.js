const http = require('http')
const fs = require('fs')
const path = require('path')
const page = fs.readFileSync(path.join(__dirname, 'sample.html'), 'utf8')
const language = page.match(/<html lang="(\w+)"/)[1]
const local = (zh, en, ar) => ({ zh, en, ar })[language]
function storage(name, seed) {
  const file = path.join(__dirname, name + '.json')
  let records = fs.existsSync(file) ? JSON.parse(fs.readFileSync(file, 'utf8')) : seed
  function write(next) {
    fs.writeFileSync(file + '.tmp', JSON.stringify(next))
    fs.renameSync(file + '.tmp', file)
    records = next
  }
  return {
    list: () => records,
    insert: (fields) => {
      const entry = { ...fields, id: records.reduce((max, r) => Math.max(max, r.id), 0) + 1 }
      write([entry, ...records])
      return entry
    },
    change: (id, fields) => write(records.map((r) => (r.id === id ? { ...r, ...fields } : r))),
    remove: (predicate) => write(records.filter((r) => !predicate(r))),
  }
}
function serve(handler) {
  let requests = 0
  http
    .createServer(async (req, res) => {
      const path = req.url.split('?')[0]
      res.setHeader('Cache-Control', 'no-store')
      if (path === '/' && req.method === 'GET') {
        res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8' })
        return res.end(page)
      }
      function send(status, data) {
        res.writeHead(status, { 'Content-Type': 'application/json' })
        res.end(JSON.stringify(data))
      }
      if (req.method !== 'GET' && req.headers['content-type'] !== 'application/json')
        return send(415, { success: false })
      try {
        const { pathname, searchParams } = new URL(req.url, 'http://localhost')
        const chunks = []
        let size = 0
        for await (const part of req) {
          size += part.length
          if (size > 65536) return send(413, { success: false })
          chunks.push(part)
        }
        const body = size ? JSON.parse(Buffer.concat(chunks).toString()) : {}
        if (!body || typeof body !== 'object') return send(400, { success: false })
        const [status, payload] = handler(req.method, pathname, body, searchParams, ++requests)
        send(status, payload)
      } catch (error) {
        send(error instanceof SyntaxError || error.code === 'ERR_INVALID_URL' ? 400 : 500, {
          success: false,
        })
      }
    })
    .listen(Number(process.env.PORT || 3000), '127.0.0.1')
}
module.exports = { local, storage, serve }
