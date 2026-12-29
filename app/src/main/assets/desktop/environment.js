function desktopEnvironment(settings) {
    'use strict'
    const config=settings.environment
    if (!config) return
    let seed=config.seed>>>0
    if (config.rotate) {
        let entropy
        if (settings.domStorage) {
            try {
                const key='wta:environment:'+settings.desktop.app.packageName
                entropy=sessionStorage.getItem(key)
                if (!entropy) {
                    entropy=String(crypto.getRandomValues(new Uint32Array(1))[0])
                    sessionStorage.setItem(key,entropy)
                }
            } catch (error) {
                console.warn('sessionStorage',error.name)
            }
        }
        seed^=entropy===undefined || entropy===null ? crypto.getRandomValues(new Uint32Array(1))[0] : Number(entropy)
    }
    const bits=index=>{
        let n=Math.imul(index^seed,0x45d9f3b)
        n=Math.imul(n^(n>>>16),0x45d9f3b)
        return (n^(n>>>16))>>>0
    }
    const expose=(owner,key,value)=>{
        if (value==null || !owner) return
        const old=Object.getOwnPropertyDescriptor(owner,key)
        if (old && !old.configurable) return
        Object.defineProperty(owner,key,{get:()=>value,configurable:true,enumerable:old?.enumerable??true})
    }
    if (config.random) {
        expose(navigator,'hardwareConcurrency',config.threads??[4,8,12,16][bits(1)%4])
        if ('deviceMemory' in navigator) expose(navigator,'deviceMemory',config.memory??[4,8][bits(2)%2])
        expose(navigator,'platform',config.platform)
        expose(navigator,'vendor',config.vendor)
    }
    if (config.screen) {
        const {width,height,ratio}=config.screen
        for (const [key,value] of Object.entries({width,height,availWidth:width,availHeight:height})) expose(screen,key,value)
        expose(window,'devicePixelRatio',ratio)
    }
    if (config.timezone || config.language) {
        let locale,zone
        if (config.language) {
            try {
                locale=Intl.getCanonicalLocales(config.language)[0]
                expose(navigator,'language',locale)
                expose(navigator,'languages',Object.freeze([...new Set([locale,locale.split('-')[0]])]))
            } catch (error) { console.warn('Intl.Locale',error.name) }
        }
        if (config.timezone) {
            try {
                zone=new Intl.DateTimeFormat('en',{timeZone:config.timezone}).resolvedOptions().timeZone
            } catch (error) { console.warn('Intl.DateTimeFormat',error.name) }
        }
        const format=(locales,options)=>[locales??locale,zone && options?.timeZone===undefined ? {...options,timeZone:zone} : options]
        const original=Intl.DateTimeFormat
        Intl.DateTimeFormat=new Proxy(original,{
            construct:(target,args,ctor)=>Reflect.construct(target,format(...args),ctor),
            apply:(target,receiver,args)=>Reflect.apply(target,receiver,format(...args))
        })
        for (const key of ['toLocaleString','toLocaleDateString','toLocaleTimeString']) {
            const method=Date.prototype[key]
            Date.prototype[key]=function(...args) { return Reflect.apply(method,this,format(...args)) }
        }
        if (zone) {
            const clock=new original('en-US',{timeZone:zone,hourCycle:'h23',year:'numeric',month:'numeric',day:'numeric',
                hour:'numeric',minute:'numeric',second:'numeric'})
            Date.prototype.getTimezoneOffset=function() {
                const time=this.getTime()
                if (!Number.isFinite(time)) return NaN
                const parts=Object.fromEntries(clock.formatToParts(time).map(p=>[p.type,Number(p.value)]))
                return Math.round((time-Date.UTC(parts.year,parts.month-1,parts.day,parts.hour,parts.minute,parts.second))/60000)
            }
        }
    }
    if (config.relay) {
        const wrapped=new Map()
        for (const key of ['RTCPeerConnection','webkitRTCPeerConnection','mozRTCPeerConnection']) {
            const ctor=window[key]
            if (!ctor) continue
            if (!wrapped.has(ctor)) {
                const relay=options=>({...options,iceTransportPolicy:'relay'})
                const set=ctor.prototype.setConfiguration
                if (set) ctor.prototype.setConfiguration=function(options) { return set.call(this,relay(options)) }
                wrapped.set(ctor,new Proxy(ctor,{
                    construct:(target,[options,...args],type)=>Reflect.construct(target,[relay(options),...args],type)
                }))
            }
            expose(window,key,wrapped.get(ctor))
        }
    }
    if (config.canvas && window.CanvasRenderingContext2D) {
        const ctx=CanvasRenderingContext2D.prototype
        const read=ctx.getImageData
        const noise=image=>{
            const data=image.data
            for (let i=bits(3)%17*4;i<data.length;i+=68) {
                if (data[i+3]) data[i+bits(i)%3]^=1
            }
            return image
        }
        ctx.getImageData=function(...args) { return noise(Reflect.apply(read,this,args)) }
        for (const key of ['toDataURL','toBlob']) {
            const original=HTMLCanvasElement.prototype[key]
            if (!original) continue
            HTMLCanvasElement.prototype[key]=function(...args) {
                const {width,height}=this
                if (!width || !height || width*height>4194304) return Reflect.apply(original,this,args)
                const copy=document.createElement('canvas')
                copy.width=width
                copy.height=height
                const target=copy.getContext('2d')
                if (!target) return Reflect.apply(original,this,args)
                target.drawImage(this,0,0)
                target.putImageData(noise(read.call(target,0,0,width,height)),0,0)
                return Reflect.apply(original,copy,args)
            }
        }
    }
    if (config.webgl) {
        for (const type of [window.WebGLRenderingContext,window.WebGL2RenderingContext]) {
            if (!type) continue
            const {getExtension,getSupportedExtensions}=type.prototype
            type.prototype.getExtension=function(name) {
                return String(name).toLowerCase()==='webgl_debug_renderer_info' ? null : getExtension.call(this,name)
            }
            type.prototype.getSupportedExtensions=function() {
                return getSupportedExtensions.call(this)?.filter(name=>name.toLowerCase()!=='webgl_debug_renderer_info')??null
            }
        }
    }
    if (config.audio && window.AnalyserNode) {
        for (const key of ['getFloatFrequencyData','getFloatTimeDomainData']) {
            const original=AnalyserNode.prototype[key]
            if (!original) continue
            AnalyserNode.prototype[key]=function(array) {
                original.call(this,array)
                const count=Math.min(array.length,key==='getFloatFrequencyData'?this.frequencyBinCount:this.fftSize)
                for (let i=0;i<count;i+=11) if (array[i]) array[i]+=(bits(i)%3-1)*1e-6
            }
        }
        if (window.OfflineAudioContext) {
            const render=OfflineAudioContext.prototype.startRendering
            OfflineAudioContext.prototype.startRendering=async function() {
                const output=await render.call(this)
                for (let channel=0;channel<output.numberOfChannels;channel++) {
                    const data=output.getChannelData(channel)
                    for (let i=0;i<data.length;i+=29) if (data[i]) data[i]+=(bits(i+channel)%3-1)*1e-7
                }
                return output
            }
        }
    }
    if (config.fonts && document.fonts) {
        const check=document.fonts.check.bind(document.fonts)
        document.fonts.check=function(spec,text) {
            if (!check(spec,text)) return false
            if (/(?:^|[\s,])(?:serif|sans-serif|monospace|cursive|fantasy|system-ui)$/i.test(spec)) return true
            return Array.from(document.fonts).some(face=>String(spec).includes(face.family))
        }
        if ('queryLocalFonts' in window) expose(window,'queryLocalFonts',()=>Promise.reject(new DOMException('','NotAllowedError')))
    }
}
