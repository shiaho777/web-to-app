monitor(t('运行概况', 'Runtime', 'وقت التشغيل'), 'Go · Fiber', '/api/health', (d) => [
  [t('堆内存', 'Heap', 'ذاكرة الكومة'), Number(d.memory_mb.toFixed(2)), 'MB'],
  ['Goroutines', d.goroutines, ''],
  ['GC', d.gc, ''],
  [t('运行时间', 'Uptime', 'مدة التشغيل'), d.seconds, 's'],
])
