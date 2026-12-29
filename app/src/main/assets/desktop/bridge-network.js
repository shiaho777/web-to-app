function desktopNetwork(api, scope, webURL) {
    'use strict'
    const fetchPage=window.fetch.bind(window)
    const transfers=new Map()
    function encode(bytes) {
        let out=''
        for (let start=0;start<bytes.length;start+=8192) out+=String.fromCharCode(...bytes.subarray(start,start+8192))
        return btoa(out)
    }
    function local(host) {
        if (host==='localhost' || host.endsWith('.localhost') || host==='[::1]') return true
        if (host.startsWith('[')) return /^\[(?:f[cd][\da-f]{2}|fe[89ab][\da-f]):/i.test(host)
        if (!/^\d+\.\d+\.\d+\.\d+$/.test(host)) return false
        const [a,b]=host.split('.').map(Number)
        return a===10 || a===127 || (a===172 && b>=16 && b<=31) || (a===192 && b===168) || (a===169 && b===254)
    }
    function stop(id) {
        const item=transfers.get(id)
        if (!item) return
        transfers.delete(id)
        clearTimeout(item.timer)
        item.controller.abort()
    }
    function timeout(id,item) {
        clearTimeout(item.timer)
        item.timer=setTimeout(()=>stop(id),60000)
    }
    async function send(raw,id,stream) {
        if (transfers.size>=16 || transfers.has(id)) return {ok:false,error:'BUSY'}
        const item={controller:new AbortController()}
        transfers.set(id,item)
        timeout(id,item)
        try {
            const request=JSON.parse(raw)
            const url=webURL(request.url)
            if (!url || scope==='LOCAL_ONLY' && !local(url.hostname)) throw new DOMException('URL','NotAllowedError')
            const method=String(request.method||'GET').toUpperCase()
            const body=request.bodyBase64 && !['GET','HEAD'].includes(method) ?
                Uint8Array.from(atob(request.bodyBase64),c=>c.charCodeAt(0)):undefined
            const res=await fetchPage(url,{method,headers:new Headers(request.headers||{}),body,
                credentials:'same-origin',redirect:scope==='LOCAL_ONLY'?'error':'follow',signal:item.controller.signal})
            if (body && typeof id==='string') window.__wtaNativeHttpUploadProgress?.(id,body.length,body.length)
            const meta={ok:true,status:res.status,statusText:res.statusText,url:res.url,headers:Object.fromEntries(res.headers),
                contentLength:Number(res.headers.get('content-length')??-1)}
            if (stream && res.body && meta.contentLength!==0) {
                item.reader=res.body.getReader()
                timeout(id,item)
                return {...meta,bodyId:id}
            }
            const limit=8*1024*1024
            if (meta.contentLength>limit) throw new RangeError('RESPONSE_TOO_LARGE')
            const reader=res.body?.getReader()
            const parts=[]
            let size=0
            while (reader) {
                const {done,value}=await reader.read()
                if (done) break
                size+=value.byteLength
                if (size>limit) {
                    await reader.cancel()
                    throw new RangeError('RESPONSE_TOO_LARGE')
                }
                parts.push(value)
            }
            return {...meta,bodyBase64:encode(new Uint8Array(await new Blob(parts).arrayBuffer()))}
        } catch (e) {
            return {ok:false,error:e.name,message:e.message}
        } finally {
            if (!item.reader && transfers.get(id)===item) stop(id)
        }
    }
    function deliver(raw,id,stream) {
        send(raw,id,stream).then(result=>window.__wtaNativeHttpResponse?.(id,JSON.stringify(result)))
    }
    api.httpRequest=raw=>send(raw,Symbol(),false).then(JSON.stringify)
    api.httpRequestAsync=(raw,id)=>deliver(raw,id,false)
    api.httpRequestStreamAsync=(raw,id)=>deliver(raw,id,true)
    api.cancelHttpRequest=stop
    api.readHttpBody=id=>{
        const item=transfers.get(id)
        if (!item?.reader || item.busy) return false
        item.busy=true
        timeout(id,item)
        item.reader.read().then(({done,value})=>{
            if (transfers.get(id)!==item) return
            item.busy=false
            if (done) stop(id)
            window.__wtaNativeHttpChunk?.(id,done?'':encode(value))
        },()=>{
            if (transfers.get(id)!==item) return
            stop(id)
            window.__wtaNativeHttpChunk?.(id,null)
        })
        return true
    }
    addEventListener('pagehide',()=>{for (const id of transfers.keys()) stop(id)})
}
