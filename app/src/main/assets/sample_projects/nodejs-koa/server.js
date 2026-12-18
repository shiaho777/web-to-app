const { local, storage, serve } = require('./http')
const notes = storage('notes', [
  {
    id: 1,
    title: local('周末散步', 'Weekend walk', 'جولة نهاية الأسبوع'),
    content: local(
      '## 河边小径\n- 早起拍日出\n- 带一本书\n\n**记得** 带水',
      '## Riverside trail\n- Photograph sunrise\n- Pack a book\n\n**Remember** water',
      '## مسار النهر\n- تصوير الشروق\n- أحضر كتابًا\n\n**تذكر** الماء'
    ),
  },
  { id: 2, title: 'Markdown', content: '## WebToApp\n**Node.js** · `localhost`' },
])
serve((method, path, body, params) => {
  const match = path.match(/^\/api\/notes(?:\/(\d+))?$/)
  const ok = (data) => [200, { success: true, data }]
  if (!match) return [404, { success: false }]
  const id = Number(match[1])
  if (match[1] && !notes.list().some((n) => n.id === id)) return [404, { success: false }]
  if (method === 'GET') {
    const q = (params.get('q') || '').toLowerCase()
    return ok(
      notes
        .list()
        .filter((n) => (!id || n.id === id) && (n.title + ' ' + n.content).toLowerCase().includes(q))
    )
  }
  if (method === 'DELETE' && id) {
    notes.remove((n) => n.id === id)
    return ok(null)
  }
  if (
    typeof body.title !== 'string' ||
    !body.title.trim() ||
    body.title.length > 120 ||
    typeof body.content !== 'string' ||
    body.content.length > 8000
  )
    return [400, { success: false }]
  const fields = { title: body.title.trim(), content: body.content, updated: Date.now() }
  if (method === 'POST' && !id) return ok(notes.insert(fields))
  if (method === 'PUT' && id) {
    notes.change(id, fields)
    return ok(notes.list().find((n) => n.id === id))
  }
  return [405, { success: false }]
})
