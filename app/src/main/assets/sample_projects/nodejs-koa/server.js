const { local, storage, serve } = require('./http')
const notes = storage('notes', [
  {
    id: 1,
    title: local('项目交接', 'Project handover', 'تسليم المشروع'),
    content: local(
      '## 入口\n- dist/index.html\n- **资源** 使用相对路径\n## 验证\n- 断网启动\n- 测试返回键',
      '## Entry\n- dist/index.html\n- **Assets** use relative paths\n## Tests\n- Start offline\n- Check the back button',
      '## نقطة الدخول\n- dist/index.html\n- **الموارد** بمسارات نسبية\n## الاختبارات\n- التشغيل دون اتصال\n- تحقق من زر الرجوع'
    ),
  },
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
