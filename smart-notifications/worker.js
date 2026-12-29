self.addEventListener('push', event => {
    const message = event.data.json()
    const link = new URL(message.url, self.location.origin)
    event.waitUntil(self.registration.showNotification(message.title, {
        body: message.body,
        silent: message.silent === true,
        tag: 'webtoapp:' + message.id,
        data: message.links !== false && link.origin === self.location.origin ? link.href : null
    }))
})

self.addEventListener('notificationclick', event => {
    event.notification.close()
    if (!event.notification.data) return
    const target = new URL(event.notification.data, self.location.origin)
    if (target.origin === self.location.origin) event.waitUntil(self.clients.openWindow(target.href))
})
