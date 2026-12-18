monitor(t('服务探针', 'Service probe', 'فحص الخدمة'), 'Go · Echo', '/api/services', (d) => [
  [t('往返耗时', 'Round trip', 'مدة الطلب'), d.roundTrip, 'ms'],
  [t('请求数', 'Requests', 'الطلبات'), d.requests, ''],
  [t('存活时间', 'Uptime', 'مدة التشغيل'), d.seconds, 's'],
  [t('累计响应', 'Data served', 'البيانات'), d.bytes, 'B'],
])
