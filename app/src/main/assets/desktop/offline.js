function desktopOffline(config) {
    if (!config || !window.isSecureContext || !('caches' in window) || window.__wtaOfflineInstalled) return
    window.__wtaOfflineInstalled=true
    const fetch=window.fetch.bind(window)
    const prefix='webtoapp:'+config.id+':static:'
    const name=prefix+[config.version,config.strategy,config.days,config.megabytes].join(':')
    const ttl=config.days>0 ? config.days*86400000 : Infinity
    const budget=config.megabytes*1048576
    const pending=new Set()
    let serial=Promise.resolve()
    const background=task=>{
        serial=serial.then(task).catch(error=>console.warn('CacheStorage',error.name))
    }
    background(async()=>{
        for (const key of await caches.keys()) if (key.startsWith(prefix) && key!==name) await caches.delete(key)
    })
    const valid=request=>{
        if (request.method!=='GET' || request.signal.aborted || request.cache!=='default' ||
            request.integrity || request.headers.has('range') || request.headers.has('authorization') ||
            request.headers.has('cache-control') || request.headers.has('if-none-match') ||
            request.headers.has('if-modified-since')) return false
        const url=new URL(request.url)
        return url.origin===location.origin && !url.search && !url.username && !url.password &&
            /\.(?:js|mjs|css|woff2?|ttf|otf|wasm|png|avif|gif|ico|jpe?g|webp|svg)$/i.test(url.pathname)
    }
    const expiry=response=>{
        const header=response.headers.get('cache-control') || ''
        if (!/(?:^|,)\s*public\s*(?:,|$)/i.test(header) || /(?:private|no-store|no-cache|must-revalidate)/i.test(header)) return 0
        const seconds=Number(/(?:^|,)\s*max-age\s*=\s*(\d+)/i.exec(header)?.[1])
        const start=Date.parse(response.headers.get('date') || '')
        return Number.isFinite(start)&&seconds>0 ? start+Math.min(ttl,seconds*1000) : 0
    }
    const bytes=response=>Number(response.headers.get('content-length'))
    async function store(request,response) {
        const cache=await caches.open(name)
        const keep=[]
        let total=bytes(response)
        for (const key of await cache.keys()) {
            if (key.url===request.url) continue
            const saved=await cache.match(key)
            if (!saved || expiry(saved)<Date.now() || !bytes(saved)) await cache.delete(key)
            else {
                total+=bytes(saved)
                keep.push([key,bytes(saved)])
            }
        }
        for (const [key,size] of keep) {
            if (total<=budget) break
            if (await cache.delete(key)) total-=size
        }
        await cache.put(request,response)
    }
    async function network(request) {
        const response=await fetch(request)
        if (response.status===200 && response.type==='basic' && !response.redirected &&
            !response.headers.has('vary') && !response.headers.has('content-encoding') &&
            bytes(response)>0 && bytes(response)<=Math.min(budget,16*1048576) && expiry(response)>Date.now()) {
            const clone=response.clone()
            background(()=>store(request,clone))
        } else if (response.status<500) background(async()=>{await (await caches.open(name)).delete(request)})
        return response
    }
    async function cached(request) {
        try {
            const value=await caches.match(request,{cacheName:name})
            if (value && expiry(value)>Date.now() && !request.signal.aborted) return value
        } catch (error) {
            console.warn('CacheStorage',error.name)
        }
        return null
    }
    window.fetch=async (input,init)=>{
        const method=init?.method || input?.method || 'GET'
        if (String(method).toUpperCase()!=='GET' || init?.body) return fetch(input,init)
        const request=new Request(input,init)
        if (!valid(request)) return fetch(request)
        if (config.strategy==='NETWORK_FIRST') {
            try {
                const result=await network(request)
                if (result.status<500) return result
                return await cached(request) || result
            } catch (error) {
                if (error.name==='AbortError') throw error
                const saved=await cached(request)
                if (saved) return saved
                throw error
            }
        }
        const saved=await cached(request)
        if (!saved) return network(request)
        if (config.strategy==='STALE_WHILE_REVALIDATE' && !pending.has(request.url)) {
            pending.add(request.url)
            network(request).catch(error=>console.warn('CacheStorage',error.name)).finally(()=>pending.delete(request.url))
        }
        return saved
    }
}
