function desktopStaticPack(pack,exchange,blocked) {
    'use strict'
    const index=new Map(pack.entries.map(item=>[item.url,item]))
    const network=window.fetch.bind(window)
    const pending=new Map()
    const fresh=()=>!pack.expires || Date.now()<pack.expires*1000
    const lookup=value=>{
        if (!fresh()) return
        try {
            const url=new URL(value,document.baseURI)
            url.hash=''
            return index.get(url.href)
        } catch (error) {
            if (!(error instanceof TypeError)) throw error
        }
    }
    async function read(item) {
        const bytes=new Uint8Array(item.size)
        for (let offset=0;offset<bytes.length;) {
            const block=atob(await exchange('asset',{id:item.hash,offset}))
            if (!block.length || block.length>bytes.length-offset) throw new Error('Invalid static asset length')
            for (let i=0;i<block.length;i++) bytes[offset++]=block.charCodeAt(i)
        }
        return bytes
    }
    function load(item) {
        if (!pending.has(item.hash)) pending.set(item.hash,read(item).finally(()=>pending.delete(item.hash)))
        return pending.get(item.hash)
    }
    window.fetch=async(input,init)=>{
        const url=input instanceof Request?input.url:input
        const item=lookup(url)
        if (!item || String(init?.method??input?.method??'GET').toUpperCase()!=='GET' || init?.body) return network(input,init)
        const request=new Request(input,init)
        if (request.cache!=='default' || request.integrity || request.credentials==='include' ||
            request.mode==='no-cors' || [...request.headers.keys()].some(key=>key!=='accept') ||
            (new URL(item.url).origin!==location.origin && request.mode!=='cors')) return network(request)
        if (request.signal.aborted) throw request.signal.reason || new DOMException('','AbortError')
        let data
        try { data=await load(item) } catch (error) {
            console.warn('WebToApp asset',error.name)
            return network(request)
        }
        if (request.signal.aborted) throw request.signal.reason || new DOMException('','AbortError')
        const result=new Response(data,{status:200,statusText:'OK',headers:{'Content-Type':item.type,
            'Content-Length':String(data.byteLength),'Cache-Control':'no-store'}})
        Object.defineProperty(result,'url',{value:item.url})
        return result
    }
    const refs=new Map()
    async function blob(item) {
        const key=item.hash+':'+item.type
        if (refs.has(key)) return refs.get(key)
        const data=await load(item)
        if (!refs.has(key)) refs.set(key,URL.createObjectURL(new Blob([data],{type:item.type})))
        return refs.get(key)
    }
    async function stylesheet(item) {
        const css=new TextDecoder().decode(await load(item))
        const pattern=/url\(\s*(["']?)([^"'()]+?)\1\s*\)/gi
        const replacements=new Map()
        for (const match of css.matchAll(pattern)) {
            const path=match[2].trim()
            if (path.startsWith('#') || path.startsWith('data:')) continue
            const absolute=new URL(path,item.url)
            if (!['http:','https:'].includes(absolute.protocol)) continue
            const asset=lookup(absolute)
            if (blocked(absolute,asset?.type.startsWith("font/")?"font":"image")) continue
            const src=asset && /^(image|font)\//.test(asset.type)?await blob(asset)+absolute.hash:absolute.href
            replacements.set(match[0],'url('+JSON.stringify(src)+')')
        }
        const content=css.replace(pattern,key=>replacements.get(key)??key).replace(/(@import\s+)(["'])([^"']+)\2/gi,
            (_,prefix,q,path)=>prefix+JSON.stringify(new URL(path,item.url).href))
        return URL.createObjectURL(new Blob([content],{type:'text/css'}))
    }
    const handled=new WeakSet()
    async function restore(node) {
        if (!node?.isConnected || handled.has(node) || node.integrity || node.nonce || node.crossOrigin==='use-credentials') return
        const image=node instanceof HTMLImageElement
        const style=node instanceof HTMLLinkElement && node.relList.contains('stylesheet')
        if (!image && !style) return
        const source=()=>image?node.currentSrc||node.src:node.href
        const address=source()
        const item=lookup(address)
        if (!item || blocked(address,image?'image':'stylesheet') ||
            !(image?item.type.startsWith('image/'):item.type==='text/css')) return
        handled.add(node)
        const url=image?await blob(item):await stylesheet(item)
        if (!node.isConnected || address!==source()) {
            if (style) URL.revokeObjectURL(url)
            return
        }
        if (image) {
            node.removeAttribute('srcset')
            node.src=url
        } else {
            node.addEventListener('load',()=>URL.revokeObjectURL(url),{once:true})
            node.href=url
        }
    }
    const recover=node=>restore(node).catch(error=>console.warn('WebToApp asset',error.name))
    async function script(node) {
        if (navigator.onLine || !node.isConnected || handled.has(node) || !node.src || node.noModule ||
            node.integrity || node.nonce || node.crossOrigin==='use-credentials' || node.onerror || node.onload ||
            !/^(?:(?:text|application)\/javascript)?$/i.test(node.type.trim())) return
        const address=node.src
        const item=lookup(address)
        if (!item || new URL(address).origin!==location.origin || blocked(address,'script') ||
            !['application/javascript','text/javascript','application/x-javascript'].includes(item.type)) return
        handled.add(node)
        const url=await blob(item)
        if (!node.isConnected || node.src!==address || node.integrity || node.nonce || !fresh()) return
        const replacement=document.createElement('script')
        for (const attribute of node.attributes) {
            if (attribute.name!=='src' && attribute.name!=='nonce' && !attribute.name.startsWith('on')) {
                replacement.setAttribute(attribute.name,attribute.value)
            }
        }
        replacement.async=node.async
        replacement.src=url
        handled.add(replacement)
        node.replaceWith(replacement)
    }
    let ordered=Promise.resolve()
    document.addEventListener('error',event=>{
        if (!event.isTrusted) return
        const node=event.target
        if (!(node instanceof HTMLScriptElement)) return recover(node)
        const run=()=>script(node).catch(error=>console.warn('WebToApp script',error.name))
        if (node.async) run()
        else ordered=ordered.then(run)
    },true)
    if (!navigator.onLine) {
        const visit=node=>{
            if (node.nodeType!==1) return
            recover(node)
            node.querySelectorAll('img,link[rel~="stylesheet"]').forEach(recover)
        }
        new MutationObserver(records=>{
            for (const record of records) for (const node of record.addedNodes) visit(node)
        }).observe(document,{childList:true,subtree:true})
    }
    addEventListener('pagehide',event=>{
        if (event.persisted) return
        for (const url of refs.values()) URL.revokeObjectURL(url)
        refs.clear()
    })
}
