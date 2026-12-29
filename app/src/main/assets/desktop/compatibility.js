function desktopCompatibility(settings) {
    'use strict'
    const options=settings.desktop
    const ready=fn=>document.readyState==='loading'?document.addEventListener('DOMContentLoaded',fn,{once:true}):fn()
    const define=(owner,key,value)=>{
        const descriptor=Object.getOwnPropertyDescriptor(owner,key)
        if (!descriptor || descriptor.configurable) Object.defineProperty(owner,key,{value,writable:true,configurable:true})
        else if (descriptor.writable) owner[key]=value
    }
    if (options.polyfills) {
        if (!window.requestIdleCallback) {
            define(window,'requestIdleCallback',(callback,options={})=>{
                const start=performance.now()
                return setTimeout(()=>{
                    const deadline=performance.now()+16
                    callback({didTimeout:performance.now()-start>=options.timeout,timeRemaining:()=>Math.max(0,deadline-performance.now())})
                },1)
            })
            define(window,'cancelIdleCallback',id=>clearTimeout(id))
        }
        if (!Object.hasOwn) define(Object,'hasOwn',(object,key)=>Object.prototype.hasOwnProperty.call(object,key))
        if (!Array.prototype.at) define(Array.prototype,'at',function(index) {
            const i=Math.trunc(Number(index))||0
            return i>=-this.length && i<this.length ? this[i<0?this.length+i:i] : undefined
        })
        if (!window.queueMicrotask) define(window,'queueMicrotask',fn=>Promise.resolve().then(fn).catch(error=>setTimeout(()=>{throw error},0)))
        if (!Promise.withResolvers) define(Promise,'withResolvers',function() {
            let resolve,reject
            const promise=new this((ok,fail)=>{ resolve=ok; reject=fail })
            return {promise,resolve,reject}
        })
    }
    if (options.preserveBack) {
        let guard=0
        const protect=()=>{guard=performance.now()+500}
        addEventListener('popstate',protect,true)
        addEventListener('pageshow',event=>{
            if (event.persisted || performance.getEntriesByType('navigation')[0]?.type==='back_forward') protect()
        },true)
        const go=history.go.bind(history)
        define(history,'go',function(delta=0) {
            if (Number(delta)===0 && performance.now()<guard) return
            return go(delta)
        })
    }
    if (options.hidePreview || options.zoomFallback && !window.CSS?.supports?.('zoom','1.25')) {
        const fallback=options.zoomFallback && !window.CSS?.supports?.('zoom','1.25')
        const previous=new WeakMap()
        const update=node=>{
            if (options.hidePreview && node.matches('a[title],area[title]')) node.removeAttribute('title')
            if (!fallback || !(node instanceof HTMLElement)) return
            const value=/(?:^|;)\s*zoom\s*:\s*([\d.]+)(%?)\s*(?:;|$)/i.exec(node.getAttribute('style')||'')
            const old=previous.get(node)
            if (!value && !old) return
            const scale=value ? Number(value[1])/(value[2]?100:1) : 1
            if (!Number.isFinite(scale) || scale<=0) return
            const transform=old?.applied===node.style.transform ? old.transform : node.style.transform
            const origin=old?.origin??node.style.transformOrigin
            const applied=scale===1 ? transform : ('scale('+scale+') '+(transform==='none'?'':transform)).trim()
            if (node.style.transform!==applied) node.style.transform=applied
            const next=scale===1?origin:'0px 0px'
            if (node.style.transformOrigin!==next) node.style.transformOrigin=next
            if (scale===1) previous.delete(node)
            else previous.set(node,{transform,origin,applied:node.style.transform})
        }
        ready(()=>{
            const selector=fallback?'a[title],area[title],[style]':'a[title],area[title]'
            document.querySelectorAll(selector).forEach(update)
            new MutationObserver(records=>{
                for (const record of records) {
                    if (record.type==='attributes') update(record.target)
                    for (const node of record.addedNodes) if (node.nodeType===1) {
                        update(node)
                        node.querySelectorAll(selector).forEach(update)
                    }
                }
            }).observe(document,{subtree:true,childList:true,attributeFilter:fallback?['title','style']:['title']})
        })
    }
    const devices=navigator.mediaDevices
    if (!options.camera || !options.microphone) {
        const denied=constraints=>!!((constraints?.video && !options.camera) || (constraints?.audio && !options.microphone))
        const error=()=>new DOMException(options.labels.failed,'NotAllowedError')
        if (devices?.getUserMedia) {
            const capture=devices.getUserMedia.bind(devices)
            define(devices,'getUserMedia',constraints=>denied(constraints)?Promise.reject(error()):capture(constraints))
        }
        if (devices?.enumerateDevices) {
            const enumerate=devices.enumerateDevices.bind(devices)
            define(devices,'enumerateDevices',async()=>(await enumerate()).filter(item=>
                (options.camera || item.kind!=='videoinput') && (options.microphone || item.kind!=='audioinput')))
        }
        for (const key of ['getUserMedia','webkitGetUserMedia','mozGetUserMedia']) {
            if (!navigator[key]) continue
            const capture=navigator[key].bind(navigator)
            define(navigator,key,(constraints,ok,fail)=>{
                if (!denied(constraints)) return capture(constraints,ok,fail)
                setTimeout(()=>fail?.(error()),0)
            })
        }
    }
    if (navigator.permissions?.query) {
        const query=navigator.permissions.query.bind(navigator.permissions)
        const policy={camera:options.camera,microphone:options.microphone,geolocation:options.geo}
        define(navigator.permissions,'query',descriptor=>{
            if (policy[descriptor?.name]!==false) return query(descriptor)
            const status=new EventTarget()
            Object.defineProperties(status,{name:{value:descriptor.name},state:{value:'denied'}})
            status.onchange=null
            return Promise.resolve(status)
        })
    }
    if (settings.downloads && Number.isFinite(options.blobThreshold) && URL.createObjectURL && URL.revokeObjectURL) {
        const create=URL.createObjectURL.bind(URL)
        const revoke=URL.revokeObjectURL.bind(URL)
        const held=new Map()
        define(URL,'createObjectURL',object=>{
            const url=create(object)
            if (object instanceof Blob && (options.blobThreshold===0 || object.size>options.blobThreshold)) held.set(url,0)
            return url
        })
        define(URL,'revokeObjectURL',value=>{
            const url=String(value)
            if (!held.has(url)) return revoke(url)
            const deadline=held.get(url)
            held.delete(url)
            if (deadline<=performance.now()) return revoke(url)
            setTimeout(()=>revoke(url),deadline-performance.now())
        })
        document.addEventListener('click',event=>{
            const link=event.composedPath().find(node=>node.matches?.('a[download][href]'))
            if (link && held.has(link.href)) held.set(link.href,performance.now()+60000)
        },true)
    }
}
