monitor(t('Go 内存监控', 'Go memory monitor', 'مراقب ذاكرة Go'), 'Go · Fiber', '/api/health', (d) => [
  [t('堆内存', 'Heap', 'ذاكرة الكومة'), d.memory_mb == null ? null : Number(d.memory_mb.toFixed(2)), 'MB'],
  ['Goroutines', d.goroutines, ''],
  ['GC', d.gc, ''],
  [t('运行时间', 'Uptime', 'مدة التشغيل'), d.seconds, 's'],
])
