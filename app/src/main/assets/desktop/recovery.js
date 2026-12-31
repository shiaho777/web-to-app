function desktopRecovery(config) {
    if (!config || location.href!==config.entry) return
    let done=false
    const navigation=()=>performance.getEntriesByType('navigation')[0]
    const failure=kind=>{
        if (done || location.href!==config.entry) return
        done=true
        if (config[kind] && config.urls?.length) {
            if (config.nativeNavigation) return
            location.replace(config.urls[0])
            return
        }
        if (config.mode==='DEFAULT' || !(kind==='client'?config.showClient:kind==='server'?config.showServer:config.showNetwork)) return
        const render=()=>{
            if (location.href!==config.entry || !document.body) return
            const host=document.createElement('div')
            host.style.cssText='all:initial;position:fixed;inset:0;z-index:2147483644;background:Canvas;color:CanvasText'
            const root=host.attachShadow({mode:'closed'})
            document.body.append(host)
            if (config.mode==='SUPPRESSED') return
            const bg=wtaTones.surface
            const fg=wtaTones.onSurface
            const layer=document.createElement('section')
            layer.style.cssText='height:100%;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:20px;font:500 17px system-ui;background:'+bg+';color:'+fg
            root.append(layer)
            if (config.mode==='CUSTOM_HTML' && config.custom) {
                const frame=document.createElement('iframe')
                frame.setAttribute('sandbox','')
                frame.style.cssText='flex:1;width:100%;border:0'
                frame.srcdoc='<meta http-equiv="Content-Security-Policy" content="default-src \'none\';img-src data:;style-src \'unsafe-inline\'">'+config.custom
                layer.append(frame)
            } else if (config.mode==='CUSTOM_MEDIA' && config.media) {
                const media=document.createElement(config.video?'video':'img')
                media.style.cssText='max-width:100%;max-height:70vh;object-fit:contain'
                if (config.video) media.autoplay=media.muted=media.loop=true
                media.src=config.media
                layer.append(media)
            } else {
                const message=document.createElement('strong')
                message.textContent=config.message
                message.style.cssText='max-width:min(82vw,430px);text-align:center;overflow-wrap:anywhere;font:600 23px/1.45 system-ui'
                const accent=wtaTones.primary
                const layouts={
                    SATELLITE:'text-align:start;padding-inline-start:18px;border-inline-start:3px solid '+accent,
                    FOREST:'font:600 28px/1.4 serif;padding:18px 0;text-align:start',
                    OCEAN:'background:'+wtaTones.surfaceContainerLow+';border-radius:24px;padding:32px',
                    MINIMAL:'font-size:19px;font-weight:500',
                    NEON:'text-align:start;font-weight:750;font-size:30px;color:'+accent
                }
                message.style.cssText+=';'+(layouts[config.style] || '')
                layer.append(message)
            }
            const retry=document.createElement('button')
            retry.style.cssText='font:inherit;color:'+wtaTones.onPrimary+';background:'+wtaTones.primary+';border-radius:28px;border:0;padding:12px 30px;cursor:pointer;margin-bottom:24px'
            retry.textContent=config.retry
            retry.onclick=()=>location.replace(config.entry)
            layer.append(retry)
            let timer
            const clear=()=>{clearInterval(timer);removeEventListener('online',resume)}
            const resume=()=>{
                if (host.isConnected && location.href===config.entry) location.replace(config.entry)
                clear()
            }
            if (config.seconds>0) {
                const deadline=Date.now()+config.seconds*1000
                timer=setInterval(()=>{
                    if (!host.isConnected || location.href!==config.entry) return clear()
                    const remaining=Math.ceil((deadline-Date.now())/1000)
                    if (remaining<=0) resume()
                    else retry.textContent=config.retry+'  ·  '+remaining
                },1000)
                if (!navigator.onLine) addEventListener('online',resume,{once:true})
                addEventListener('pagehide',clear,{once:true})
            }
        }
        if (document.body) render()
        else document.addEventListener('DOMContentLoaded',render,{once:true})
    }
    function status() {
        const code=navigation()?.responseStatus
        if (code>=500 && code<=599) failure('server')
        else if (code>=400 && code<=499) failure('client')
    }
    if (config.timeout>0 && !config.nativeNavigation) {
        const timer=setTimeout(()=>{if(document.readyState!=='complete') failure('timeout')},config.timeout*1000)
        addEventListener('load',()=>clearTimeout(timer),{once:true})
        addEventListener('pagehide',()=>clearTimeout(timer),{once:true})
    }
    document.addEventListener('DOMContentLoaded',status,{once:true})
    addEventListener('load',status,{once:true})
}
