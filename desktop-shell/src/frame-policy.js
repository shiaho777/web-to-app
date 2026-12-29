function webToAppFramePolicy(policy) {
    'use strict'
    const matches=frame=>policy.origin==='tauri://localhost'
        ?frame.location.protocol==='tauri:' && frame.location.host==='localhost'
        :frame.origin===policy.origin && frame.location.origin===policy.origin
    const trusted=!policy.popup && top===self && matches(self)
    const sameFrame=()=>{
        if (policy.popup || !matches(self)) return false
        try { return matches(top) } catch { return false }
    }
    const local=trusted||sameFrame()
    const disabled={
        camera:!local||!policy.camera,
        microphone:!local||!policy.microphone,
        geolocation:!local||!policy.location,
        notifications:!local||!policy.notifications
    }
    const replace=(owner,name,value)=>{
        if (!owner) return
        const property=Object.getOwnPropertyDescriptor(owner,name)
        if (!property || property.configurable) Object.defineProperty(owner,name,{value,configurable:false,writable:false})
        else if (property.writable) owner[name]=value
    }
    const block=(owner,name,value)=>{
        const prototype=Object.getPrototypeOf(owner)
        if (prototype && Object.prototype.hasOwnProperty.call(prototype,name)) replace(prototype,name,value)
        replace(owner,name,value)
    }
    const failure=()=>new DOMException('Permission denied','NotAllowedError')
    const reject=()=>Promise.reject(failure())
    if (!local) {
        const media=navigator.mediaDevices
        if (media) {
            for (const name of ['getUserMedia','getDisplayMedia','selectAudioOutput']) {
                if (media[name]) block(media,name,reject)
            }
            block(media,'enumerateDevices',async()=>[])
        }
        for (const name of ['getUserMedia','webkitGetUserMedia','mozGetUserMedia']) {
            if (navigator[name]) block(navigator,name,(_,ok,deny)=>setTimeout(()=>deny?.(failure()),0))
        }
        if (window.Notification) {
            const blocked=class {
                constructor() { throw failure() }
                static get permission() { return 'denied' }
                static async requestPermission(done) { done?.('denied'); return 'denied' }
            }
            replace(window,'Notification',blocked)
        }
        if (window.Notification?.requestPermission && window.Notification.permission!=='denied') {
            replace(window.Notification,'requestPermission',async done=>{done?.('denied');return 'denied'})
        }
        if (navigator.clipboard) for (const key of ['read','readText']) block(navigator.clipboard,key,reject)
    }
    if (trusted) return
    if (local && navigator.mediaDevices) {
        const media=navigator.mediaDevices
        const capture=media.getUserMedia?.bind(media)
        if (capture) replace(media,'getUserMedia',options=>
            (options?.video && disabled.camera || options?.audio && disabled.microphone)?reject():capture(options))
    }
    if (navigator.geolocation) {
        const geo=navigator.geolocation
        for (const method of ['getCurrentPosition','watchPosition']) {
            const original=geo[method].bind(geo)
            block(geo,method,(ok,deny,args)=>{
                if (disabled.geolocation || policy.ask && (!document.hasFocus() || !confirm(policy.label+'\n'+location.origin))) {
                    setTimeout(()=>deny?.({code:1,message:'Permission denied',PERMISSION_DENIED:1}),0)
                    return method==='watchPosition'?0:undefined
                }
                if (!policy.coarse) return original(ok,deny,args)
                return original(pos=>ok({timestamp:pos.timestamp,coords:{
                    latitude:Math.round(pos.coords.latitude*100)/100,longitude:Math.round(pos.coords.longitude*100)/100,
                    accuracy:Math.max(1500,pos.coords.accuracy),altitude:null,altitudeAccuracy:null,heading:null,speed:null
                }}),deny,{...args,enableHighAccuracy:false})
            })
        }
    }
    if (navigator.permissions?.query) {
        const query=navigator.permissions.query.bind(navigator.permissions)
        replace(navigator.permissions,'query',desc=>{
            if (disabled[desc?.name]!==true) return query(desc)
            const status=new EventTarget()
            Object.defineProperties(status,{name:{value:desc.name},state:{value:'denied'}})
            return Promise.resolve(status)
        })
    }
}
