const { local, storage, serve } = require('./http')
const tasks = storage('todos', [
  { id: 1, text: local('挑选应用图标', 'Choose an app icon', 'اختر أيقونة التطبيق'), done: false },
  { id: 2, text: local('测试离线启动', 'Test offline launch', 'اختبر التشغيل دون اتصال'), done: false },
  { id: 3, text: local('导出签名 APK', 'Export a signed APK', 'تصدير APK موقّع'), done: false },
  { id: 4, text: local('安装并验证返回键', 'Install and test Back', 'ثبّت التطبيق واختبر الرجوع'), done: false },
  { id: 5, text: local('覆盖安装并检查本地数据', 'Update and verify local data', 'حدّث التطبيق وتحقق من البيانات'), done: false },
])
serve((method, path, body) => {
  const ok = (data) => [200, { success: true, data }]
  const value = typeof body.text === 'string' ? body.text.trim() : ''
  if (path === '/api/todos') {
    if (method === 'GET') return ok(tasks.list())
    if (method === 'POST' && value && value.length <= 160)
      return ok(tasks.insert({ text: value, done: false }))
    return [400, { success: false }]
  }
  if (path === '/api/todos/completed/all' && method === 'DELETE') {
    tasks.remove((item) => item.done)
    return ok(null)
  }
  const match = path.match(/^\/api\/todos\/(\d+)(\/toggle)?$/)
  const task = match && tasks.list().find((item) => item.id === Number(match[1]))
  if (!task) return [404, { success: false }]
  if (method === 'PATCH' && match[2]) tasks.change(task.id, { done: !task.done })
  else if (method === 'PATCH' && value && value.length <= 160) tasks.change(task.id, { text: value })
  else if (method === 'DELETE' && !match[2]) tasks.remove((item) => item.id === task.id)
  else return [400, { success: false }]
  return ok(tasks.list().find((item) => item.id === task.id) || null)
})
