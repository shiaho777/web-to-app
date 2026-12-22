monitor(t('进程监控', 'Process monitor', 'مراقبة العملية'), 'Node.js · WebToApp', '/api/stats', (d) => [
  ['CPU', d.cpu, '%'],
  [t('常驻内存', 'Resident memory', 'الذاكرة'), d.memory, 'MB'],
  [t('运行时间', 'Uptime', 'مدة التشغيل'), d.uptime, 's'],
  [t('请求', 'Requests', 'الطلبات'), d.requests, ''],
])
