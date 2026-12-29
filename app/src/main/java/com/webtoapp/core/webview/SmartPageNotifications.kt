package com.webtoapp.core.webview

internal object SmartPageNotifications {
    val script = """
        function smartNotifications(options, send, permitted, discover) {
            if (window.top !== window || window.WebToAppNotifications) return
            const entries = []
            const seen = new Map()
            let detailed = 0
            let unreadTimer
            let count = null
            let lastBadge = null
            const value = raw => typeof raw === 'string' || typeof raw === 'number' ? String(raw).trim() : ''
            const post = raw => {
                if (!raw || !permitted()) return false
                if (options.background === false && document.hidden) return true
                const info = raw.data || {}
                const title = value(raw.title || raw.subject || info.title).slice(0,200)
                const body = value(raw.body || raw.message || raw.content || info.body || info.message).slice(0,2048)
                if (!title && !body) return false
                const now = Date.now()
                const id = value(raw.messageId || raw.message_id || raw.id || info.messageId || info.id).slice(0,256)
                const tag = value(raw.tag).slice(0,160)
                const url = options.openLinks === false ? '' : value(raw.openUrl || raw.clickUrl || raw.url || raw.link ||
                    info.openUrl || info.clickUrl || info.url || info.link || options.click).slice(0,4096)
                const unread = raw.unread === true
                if (unread && now - detailed < 5000) return true
                if (!unread) {
                    detailed = now
                    clearTimeout(unreadTimer)
                }
                const key = JSON.stringify([id,title,body,url])
                if (now - (seen.get(key) || 0) < (id ? 86400000 : 4000)) return true
                const item = {title,body,tag,id,url,unread,time:now,event:value(raw.event).slice(0,80)}
                const result = send(item)
                if (result === false) return false
                seen.set(key,now)
                if (seen.size > 128) seen.delete(seen.keys().next().value)
                entries.unshift(item)
                if (entries.length > 50) entries.pop()
                return true
            }
            window.WebToAppNotifications = {
                show: (title,options={}) => post({...options,title}),
                history: () => entries.map(entry => ({...entry})),
                clear: () => {entries.length=0}
            }
            let liveSource = ''
            const publicUpdates = () => {
                for (const link of document.querySelectorAll('a[href]')) {
                    const raw = link.getAttribute('href')
                    if (!raw || !/(?:^|\/)(?:feed|rss|atom)(?:[.](?:rss|atom|xml|json))?\/?$/i.test(raw)) continue
                    let url
                    try {url = new URL(link.href)} catch {continue}
                    if (url.origin === location.origin && !url.username && !url.password && !url.search && !url.hash &&
                        url.href.length <= 2048 && url.pathname !== location.pathname) return url.href
                }
                if (location.search || location.username || location.password) return ''
                const items = new Set()
                for (const article of document.querySelectorAll('article, .h-entry, .hentry')) {
                    const link = article.querySelector('h1 a[href], h2 a[href], h3 a[href], .entry-title a[href], a.u-url[href], a[rel~="bookmark"][href]')
                    if (!link || !link.textContent.trim() || link.origin !== location.origin || link.search ||
                        link.username || link.password || link.pathname === location.pathname) continue
                    items.add(link.pathname)
                    if (items.size >= 2) return 'page:'+location.origin+location.pathname
                }
                return ''
            }
            const notificationPath = /^\/(?:api\/)?(?:v[0-9]{1,2}\/)?(?:(?:ws|sse|events)\/)?(?:notifications?|alerts|announcements)(?:\/(?:ws|sse|events|stream))?\/?$/i
            const observe = (name,events) => {
                const Original = window[name]
                if (!Original || typeof Proxy !== 'function') return
                window[name] = new Proxy(Original, {
                    construct(target,args,constructor) {
                        const socket = Reflect.construct(target,args,constructor)
                        const url = new URL(socket.url)
                        if (!location.host || url.host !== location.host) return socket
                        const dedicated = notificationPath.test(url.pathname)
                        const eligible = () => !liveSource && discover && options.background && !options.scheduledSource &&
                            location.protocol === 'https:' && url.protocol === (events ? 'https:' : 'wss:') &&
                            !url.search && !url.hash && !url.username && !url.password && url.href.length <= 2044 &&
                            !socket.protocol && !socket.withCredentials && dedicated
                        const promote = () => {
                            if (!eligible()) return
                            liveSource = (events ? 'sse:' : '') + url.href
                            discover(liveSource)
                        }
                        if (events && eligible()) socket.addEventListener('open', async event => {
                            if (!event.isTrusted || !eligible() || !window.AbortController || !window.fetch) return
                            const controller = new AbortController()
                            const timeout = setTimeout(() => controller.abort(), 4500)
                            try {
                                const response = await fetch(url.href, {credentials:'omit', redirect:'error',
                                    cache:'no-store', headers:{Accept:'text/event-stream'}, signal:controller.signal})
                                const type = (response.headers.get('Content-Type') || '').split(';')[0].trim().toLowerCase()
                                if (response.ok && type === 'text/event-stream') promote()
                            } catch {
                                return
                            } finally {
                                clearTimeout(timeout)
                                controller.abort()
                            }
                        },{once:true})
                        const message = event => {
                            if (!event.isTrusted || typeof event.data !== 'string' || event.data.length > 262144) return
                            let data
                            try { data = JSON.parse(event.data) } catch { return }
                            if (Array.isArray(data?.notifications)) data.notifications.slice(0,16).forEach(post)
                            else if (data?.notification && typeof data.notification === 'object') post({...data,...data.notification})
                            else if (data?.type === 'notification' || event.type === 'notification' ||
                                (dedicated && data?.title && (data?.body || data?.message || data?.content))) {
                                post({...data,id:data?.id || event.lastEventId})
                            } else return
                            if (permitted()) promote()
                        }
                        socket.addEventListener('message',message)
                        if (events) socket.addEventListener('notification',message)
                        return socket
                    }
                })
            }
            observe('WebSocket',false)
            observe('EventSource',true)
            if (discover && options.background && location.protocol === 'https:') {
                const pushRoot = new URL('/.well-known/webtoapp-push/', location.origin)
                const builtIn = async () => {
                    if (!window.fetch || !window.AbortController) return false
                    const controller = new AbortController()
                    const timer = setTimeout(() => controller.abort(), 3500)
                    try {
                        const response = await fetch(new URL('config.json',pushRoot).href, {
                            credentials:'omit',redirect:'error',signal:controller.signal
                        })
                        const type = (response.headers.get('Content-Type') || '').split(';')[0].trim().toLowerCase()
                        if (!response.ok || type !== 'application/json') return false
                        const reader = response.body.getReader()
                        const decoder = new TextDecoder()
                        let text = ''
                        for (;;) {
                            const {done,value} = await reader.read()
                            if (done) break
                            if (value.length > 4096 || (text += decoder.decode(value,{stream:true})).length > 4096) return false
                        }
                        return JSON.parse(text+decoder.decode()).protocol === 'webtoapp-push/1'
                    } catch {
                        return false
                    } finally {
                        clearTimeout(timer)
                        controller.abort()
                    }
                }
                const findSource = async () => {
                    const registration = document.querySelector('link[rel~="webtoapp-push"][href]')
                    const bundled = registration?.hasAttribute('data-webpush') && registration.href === new URL('subscribe',pushRoot).href
                    if (registration && !bundled) {
                        let url
                        try {url = new URL(registration.href)} catch {}
                        const vapid = registration.getAttribute('data-vapid') || ''
                        if (url && url.origin === location.origin && url.protocol === 'https:' && !url.username &&
                            !url.password && !url.search && !url.hash && url.href.length < 1700 && vapid.length <= 87) {
                            discover('push:'+JSON.stringify({url:url.href,vapid}))
                        }
                    }
                    const links = document.querySelectorAll('link[rel~="webtoapp-notifications"],link[rel~="alternate"][type]')
                    const streamHint = link => {
                        if (link.type.toLowerCase() !== 'text/event-stream') return false
                        try {return notificationPath.test(new URL(link.href).pathname)} catch {return false}
                    }
                    const hints = Array.from(links).filter(link=>link.relList.contains('webtoapp-notifications') ||
                        streamHint(link) || ['application/rss+xml','application/atom+xml','application/feed+json'].includes(link.type.toLowerCase()))
                    const rank = link => link.relList.contains('webtoapp-notifications') ? 2 : Number(streamHint(link))
                    hints.sort((a,b)=>rank(b)-rank(a))
                    const automatic = !liveSource && !options.scheduledSource && !registration &&
                        !hints.some(link=>link.relList.contains('webtoapp-notifications') || streamHint(link))
                    const available = bundled || (automatic && await builtIn())
                    if (available && !liveSource && !options.scheduledSource) {
                        liveSource = 'sse:'+new URL('events',pushRoot).href
                        discover(liveSource)
                        return
                    }
                    for (const link of hints) {
                        let url
                        try {url = new URL(link.href)} catch {continue}
                        const dedicated = link.relList.contains('webtoapp-notifications')
                        const socket = dedicated && url.protocol === 'wss:' && url.host === location.host
                        const events = streamHint(link) || (dedicated && link.type.toLowerCase() === 'text/event-stream')
                        if (!link.getAttribute('href') || (!socket && url.origin !== location.origin) || url.username || url.password ||
                            url.search || url.hash || url.href.length > 2044) continue
                        if (socket || events) liveSource = !socket && events ? 'sse:'+url.href : url.href
                        discover(liveSource || url.href)
                        return
                    }
                    if (!liveSource && !options.scheduledSource) {
                        const updates = registration ? '' : publicUpdates()
                        discover(updates || new URL('/.well-known/webtoapp-notifications.json',location.origin).href)
                    }
                }
                if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded',findSource,{once:true})
                else findSource()
            }
            if (!options.detectUnread) return
            const update = () => {
                const marker = document.querySelector('[data-unread-count]')
                const match = document.title.match(/^\s*[\[(（【]\s*(\d{1,6})\+?\s*[\])）】]/)
                const text = marker?.getAttribute('data-unread-count')
                const current = Number(text && /^\d{1,6}$/.test(text) ? text : match?.[1] || 0)
                if (options.badge && lastBadge !== current && permitted()) {
                    if (current) navigator.setAppBadge?.(current)?.catch(()=>{})
                    else if (lastBadge) navigator.clearAppBadge?.()?.catch(()=>{})
                    lastBadge = current
                }
                if (count !== null && current > count && document.hidden && options.background !== false) {
                    clearTimeout(unreadTimer)
                    unreadTimer = setTimeout(()=>{
                        if (document.hidden && count === current) post({title:options.unreadLabel,body:String(current),
                            tag:'wta-unread',unread:true,url:location.pathname+location.search+location.hash})
                    },1800)
                }
                count = current
            }
            const watch = () => {
                update()
                let scheduled
                const observer = new MutationObserver(records=>{
                    if (scheduled || !records.some(record=>record.type==='attributes' ||
                        record.target.nodeName==='TITLE' || record.target.parentElement?.nodeName==='TITLE' ||
                        Array.from(record.addedNodes).some(node=>node.nodeName==='TITLE' || node.hasAttribute?.('data-unread-count')))) return
                    scheduled = setTimeout(()=>{scheduled=null;update()},350)
                })
                if (document.head) observer.observe(document.head,{subtree:true,childList:true,characterData:true})
                if (document.body) observer.observe(document.body,{subtree:true,childList:true,attributes:true,attributeFilter:['data-unread-count']})
                document.addEventListener('visibilitychange',update)
            }
            if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded',watch,{once:true})
            else watch()
        }
    """.trimIndent()
}
