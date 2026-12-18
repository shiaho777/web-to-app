const { serve } = require('./http')
const os = require('os')
let previous = process.cpuUsage()
let since = process.hrtime.bigint()
serve((method, path, body, params, count) => {
  if (method !== 'GET' || path !== '/api/stats') return [404, {}]
  const now = process.hrtime.bigint()
  const cpu = process.cpuUsage()
  const elapsed = Number(now - since) / 1000
  const busy = cpu.user + cpu.system - previous.user - previous.system
  previous = cpu
  since = now
  return [
    200,
    {
      cpu: Math.round((busy * 1000) / Math.max(1, elapsed)) / 10,
      memory: Math.round(process.memoryUsage().rss / 104857.6) / 10,
      uptime: Math.floor(process.uptime()),
      requests: count,
      platform: os.platform(),
      version: process.version,
    },
  ]
})
