function desktopServices(settings, finder, persistent, session, adapters={}) {
    'use strict'
    const options=settings.desktop || {}
    const labels=options.labels || {}
    const active=()=>navigator.userActivation?.isActive && document.hasFocus()
    const nativeOpen=window.open.bind(window)
    const confirm=window.confirm.bind(window)
    const invoke=window.__TAURI_INTERNALS__?.invoke?.bind(window.__TAURI_INTERNALS__)
    const dispatch=document.dispatchEvent.bind(document)
    const webURL=value=>{
        try {
            const url=new URL(value,document.baseURI)
            if (!['https:','http:'].includes(url.protocol) || url.username || url.password || url.href.length>16384) return null
            if (url.protocol==='http:' && options.cleartext && !options.cleartext.includes(url.hostname.replace(/^\[|\]$|\.$/g,'')) && url.origin!==location.origin) return null
            return url
        } catch (error) {
            if (error instanceof TypeError) return null
            throw error
        }
    }
    function toast(message,duration='short') {
        const box=document.createElement('output')
        box.textContent=String(message).slice(0,512)
        box.style.cssText='all:initial;position:fixed;inset:auto auto 68px 50%;transform:translateX(-50%);padding:12px 18px;max-width:74vw;overflow-wrap:anywhere;background:'+wtaTones.primary+';color:'+wtaTones.onPrimary+';box-shadow:0 4px 24px #0003;border-radius:20px;z-index:2147483647;font:14px system-ui;pointer-events:none'
        ;(document.body||document.documentElement).append(box)
        setTimeout(()=>box.remove(),duration==='long'?4000:2000)
        return box
    }
    function failed(error) {
        if (error?.name==='AbortError') return
        console.error(error)
        toast(labels.failed)
    }
    function native(action,url) {
        if (!active() || !settings.desktopKey) return false
        const token=settings.desktopKey
        if (invoke) invoke('desktop_action',{token,action,url}).catch(failed)
        else dispatch(new CustomEvent('webtoapp-desktop-'+token,{detail:JSON.stringify({action,url})}))
        return true
    }
    function external(value) {
        const url=webURL(value)
        if (!url || !active()) return false
        if (native('open',url.href)) return true
        if (!settings.blockPopups) {
            nativeOpen(url.href,'_blank','noopener,noreferrer')
            return true
        }
        return false
    }
    document.addEventListener('wta:confirm-back',()=>{
        if (labels.pressAgain) toast(labels.pressAgain)
    })
    function back() {
        if (options.back==='JS' && !dispatch(new CustomEvent('wta:back',{bubbles:true,cancelable:true}))) return
        if (options.nativeBack && native('back')) return
        const canGoBack=window.navigation?.canGoBack ?? history.length>1
        if (options.back==='EXIT' || (!canGoBack && options.back==='GO_BACK_EXIT')) {
            if (!native('exit')) window.close()
        } else history.back()
    }
    document.addEventListener('wta:navigate-back',event=>{
        if (!active()) return
        event.preventDefault()
        back()
    })
    if (['EXIT','GO_BACK_EXIT','JS'].includes(options.back)) {
        document.addEventListener('DOMContentLoaded',()=>document.documentElement.setAttribute('data-wta-back-at-root',''),{once:true})
    }
    if (options.videoFullscreen===false) {
        function stopFullscreenVideo() {
            const element=document.fullscreenElement || document.webkitFullscreenElement
            if (!element || !(element.matches('video') || element.querySelector('video'))) return
            if (document.exitFullscreen) document.exitFullscreen().catch(failed)
            else document.webkitExitFullscreen?.()
        }
        document.addEventListener('fullscreenchange',stopFullscreenVideo,true)
        document.addEventListener('webkitfullscreenchange',stopFullscreenVideo,true)
        document.addEventListener('webkitbeginfullscreen',event=>{
            if (event.target instanceof HTMLVideoElement) event.target.webkitExitFullscreen?.()
        },true)
    } else if (['AUTO_SENSOR_LANDSCAPE','FORCE_LANDSCAPE'].includes(options.videoOrientation)) {
        const device=screen.orientation
        const lock=device?.lock?.bind(device)
        const unlock=device?.unlock?.bind(device)
        if (lock && unlock) {
            const mode=options.videoOrientation==='FORCE_LANDSCAPE'?'landscape-primary':'landscape'
            let owner=null
            let locked=false
            let pending=Promise.resolve()
            const change=target=>{
                if (target===owner) return
                owner=target
                pending=pending.then(async()=>{
                    if (owner!==target) return
                    if (target && !locked) {
                        await lock(mode)
                        locked=true
                    } else if (!target && locked) {
                        unlock()
                        locked=false
                    }
                }).catch(error=>console.warn('screen.orientation',error.name))
            }
            const update=()=>{
                const element=document.fullscreenElement || document.webkitFullscreenElement
                change(element?.matches('video')?element:element?.querySelector('video') || null)
            }
            document.addEventListener('fullscreenchange',update,true)
            document.addEventListener('webkitfullscreenchange',update,true)
            document.addEventListener('webkitbeginfullscreen',event=>{
                if (event.target instanceof HTMLVideoElement) change(event.target)
            },true)
            document.addEventListener('webkitendfullscreen',event=>{
                if (event.target===owner) change(null)
            },true)
            window.addEventListener('pagehide',()=>change(null))
        }
    }
    function loginPopup(url) {
        return options.loginHosts?.some(host=>url.hostname===host || url.hostname.endsWith('.'+host))
    }
    function allowPopup(url) {
        if (settings.blockPopups || options.popupPolicy==='BLOCK' || options.popup==='BLOCK') return false
        if (options.popupFilters && url.origin!==location.origin && !loginPopup(url)) {
            const address=url.href.toLowerCase()
            if (options.popupFilters.some(pattern=>address.includes(pattern))) return false
        }
        if (options.popupPolicy!=='PROMPT') return true
        return active() && confirm(labels.confirm+'\n'+url.href)
    }
    if (!settings.blockPopups && (options.popup!=='POPUP_WINDOW' || options.popupPolicy==='PROMPT' || options.popupFilters)) {
        window.open=function(value,target,features) {
            const same=['_self','_parent','_top'].includes(String(target).toLowerCase())
            if (same) return nativeOpen(value,target,features)
            const blank=!value || value==='about:blank'
            const url=blank ? new URL('about:blank') : webURL(value)
            if (!url || !allowPopup(url)) return null
            if (loginPopup(url)) return nativeOpen(url.href,target,features)
            if (options.popup==='EXTERNAL_BROWSER') {
                if (!blank) external(url)
                return null
            }
            if (options.popup==='SAME_WINDOW' && !blank) {
                location.assign(url.href)
                return null
            }
            return nativeOpen(url.href,target,features)
        }
    }
    function linkClick(event) {
        if (event.defaultPrevented || event.button>1) return
        const link=event.composedPath().find(node=>node?.matches?.('a[href],area[href]'))
        if (!link || link.hasAttribute('download')) return
        const url=webURL(link.href)
        if (!url) return
        const target=link.target || document.querySelector('base[target]')?.target || ''
        const popup=event.button===1 || event.ctrlKey || event.metaKey || event.shiftKey ||
            !!target && !['_self','_parent','_top'].includes(target.toLowerCase())
        if (popup && !allowPopup(url)) {
            event.preventDefault()
            return
        }
        if (popup && loginPopup(url)) return
        if ((options.openTapped || (options.openExternal && url.origin!==location.origin) || (popup && options.popup==='EXTERNAL_BROWSER')) && event.isTrusted) {
            if (external(url)) event.preventDefault()
        } else if (popup && options.popup==='SAME_WINDOW') {
            event.preventDefault()
            location.assign(url.href)
        }
    }
    document.addEventListener('click',linkClick)
    document.addEventListener('auxclick',linkClick)
    document.addEventListener('submit',event=>{
        const target=(event.submitter?.formTarget||event.target.target||'').toLowerCase()
        if (event.defaultPrevented || !target || ['_self','_parent','_top'].includes(target)) return
        const url=webURL(event.submitter?.formAction||event.target.action)
        if (!url || !allowPopup(url)) return event.preventDefault()
        if (options.popup==='SAME_WINDOW' && !loginPopup(url)) {
            const owner=event.submitter||event.target
            const attr=event.submitter?'formtarget':'target'
            const previous=owner.getAttribute(attr)
            owner.setAttribute(attr,'_self')
            setTimeout(()=>previous===null?owner.removeAttribute(attr):owner.setAttribute(attr,previous),0)
        }
    })
    function legacyCopy(text) {
        const previous=document.activeElement
        const selection=getSelection()
        const range=selection?.rangeCount ? selection.getRangeAt(0).cloneRange() : null
        const field=document.createElement('textarea')
        field.value=String(text)
        field.style.cssText='position:fixed;opacity:0;top:0;left:0;pointer-events:none'
        document.body.append(field)
        field.select()
        try {
            return document.execCommand('copy')
        } finally {
            field.remove()
            previous?.focus({preventScroll:true})
            if (range) {
                selection.removeAllRanges()
                selection.addRange(range)
            }
        }
    }
    const writeText=navigator.clipboard?.writeText?.bind(navigator.clipboard)
    async function copy(value) {
        if (!active()) throw new DOMException('clipboard','NotAllowedError')
        if (writeText) await writeText(String(value))
        else if (!legacyCopy(value)) throw new DOMException('clipboard','NotAllowedError')
    }
    if (options.clipboard && !writeText) {
        const clipboard=navigator.clipboard
        if (clipboard && !('writeText' in clipboard) && Object.isExtensible(clipboard)) {
            Object.defineProperty(clipboard,'writeText',{configurable:true,value:copy})
        } else if (!('clipboard' in navigator) && Object.isExtensible(navigator)) {
            Object.defineProperty(navigator,'clipboard',{configurable:true,value:Object.freeze({writeText:copy})})
        }
    }
    const nativeShare=navigator.share?.bind(navigator)
    async function share(data={}) {
        if (!active()) throw new DOMException('share','NotAllowedError')
        if (nativeShare) return nativeShare(data)
        if (data.files?.length || (data.url && !webURL(data.url))) throw new TypeError('share')
        await copy([data.title,data.text,data.url].filter(Boolean).join('\n'))
        toast(labels.copied)
    }
    if (options.share && !nativeShare) Object.defineProperty(navigator,'share',{configurable:true,value:share})
    const save=(url,name)=>{
        const link=document.createElement('a')
        link.href=url
        link.download=String(name||'').replace(/[\\/:*?"<>|\u0000-\u001f]/g,'_').slice(0,180)
        link.rel='noopener'
        link.hidden=true
        document.body.append(link)
        link.click()
        link.remove()
    }
    function saveBlob(blob,name) {
        const url=URL.createObjectURL(blob)
        try { save(url,name) } finally { setTimeout(()=>URL.revokeObjectURL(url),60000) }
    }
    function download(value,name,raw,report=failed) {
        if (!settings.downloads || !active()) return false
        if (Number.isFinite(options.blobThreshold) && typeof value==='string' && value.startsWith('blob:')) {
            let blobURL
            try { blobURL=new URL(value) } catch { return false }
            if (blobURL.origin!==location.origin || location.origin==='null') return false
            save(blobURL.href,name)
            return true
        }
        const url=webURL(value)
        if (!url) return false
        const headers=new Headers()
        if (raw) {
            let input
            try { input=typeof raw==='string'?JSON.parse(raw):raw }
            catch (error) { report(error);return false }
            for (const [key,val] of Object.entries(input||{})) {
                if (/^(accept|accept-language|range)$/i.test(key) && typeof val==='string' && !/[\r\n]/.test(val)) headers.set(key,val)
            }
        }
        const same=url.origin===location.origin
        if (same && ![...headers].length) save(url.href,name)
        else fetch(url.href,{headers,mode:'cors',credentials:same?'same-origin':'omit',referrerPolicy:'strict-origin-when-cross-origin'})
            .then(response=>{
                if (!response.ok) throw new Error(String(response.status))
                return response.blob()
            }).then(blob=>saveBlob(blob,name)).catch(report)
        return true
    }
    let wake=null, requesting=false, enabled=Number.isInteger(options.awake)
    async function updateWake() {
        if (document.hidden || !enabled) {
            const old=wake
            wake=null
            if (old) await old.release()
        } else if (navigator.wakeLock && !requesting && !wake) {
            requesting=true
            try {
                const lock=await navigator.wakeLock.request('screen')
                if (document.hidden || !enabled) await lock.release()
                else {
                    wake=lock
                    lock.addEventListener('release',()=>{if (wake===lock) wake=null},{once:true})
                }
            } catch(error) {
                if (error.name!=='NotAllowedError') throw error
            } finally {requesting=false}
        }
    }
    let wakeTimer
    function setWake(value) {
        enabled=!!value
        clearTimeout(wakeTimer)
        updateWake().catch(failed)
    }
    if (enabled) {
        updateWake().catch(failed)
        if (options.awake>0) wakeTimer=setTimeout(()=>setWake(false),options.awake*60000)
    }
    document.addEventListener('visibilitychange',()=>updateWake().catch(failed))
    window.addEventListener('pageshow',()=>updateWake().catch(failed))
    const mediaPaused=new Set()
    if (options.playback!=='BACKGROUND') {
        document.addEventListener('visibilitychange',()=>{
            if (document.hidden) {
                for (const el of document.querySelectorAll('video,audio')) if(!el.paused&&!el.ended) {
                    mediaPaused.add(el)
                    el.pause()
                }
            } else {
                for (const el of mediaPaused) if(el.isConnected) el.play().catch(error=>{
                    if(error.name!=='NotAllowedError') failed(error)
                })
                mediaPaused.clear()
            }
        })
    }
    if (options.playback!=='PAGE' && navigator.mediaSession) {
        document.addEventListener('play',event=>{
            const target=event.target
            if (!(target instanceof HTMLMediaElement)) return
            if (window.MediaMetadata) navigator.mediaSession.metadata=new MediaMetadata({title:target.title||document.title})
            const handlers={
                play:()=>target.play().catch(failed), pause:()=>target.pause(),
                seekbackward:({seekOffset=10})=>{target.currentTime=Math.max(0,target.currentTime-seekOffset)},
                seekforward:({seekOffset=10})=>{target.currentTime=Math.min(target.duration,target.currentTime+seekOffset)},
                seekto:({seekTime})=>{target.currentTime=seekTime}
            }
            for (const [name,handler] of Object.entries(handlers)) {
                try { navigator.mediaSession.setActionHandler(name,handler) }
                catch(error) { if(error.name!=='NotSupportedError') throw error }
            }
        },true)
    }
    if (!settings.domStorage) {
        for (const name of ['localStorage','sessionStorage']) {
            if (Object.getOwnPropertyDescriptor(window,name)?.configurable===false) continue
            Object.defineProperty(window,name,{configurable:true,get(){
                throw new DOMException(name,'SecurityError')
            }})
        }
    }
    if (options.database===false && Object.getOwnPropertyDescriptor(window,'indexedDB')?.configurable!==false) {
        Object.defineProperty(window,'indexedDB',{configurable:true,value:undefined})
    }
    let dimmer
    function brightness(value) {
        if (!Number.isFinite(value)) return
        if (!document.documentElement) {
            document.addEventListener('DOMContentLoaded',()=>brightness(value),{once:true})
            return
        }
        if (value<0 || value>=1) {
            dimmer?.remove()
            return
        }
        if (!dimmer) {
            dimmer=document.createElement('div')
            dimmer.style.cssText='all:initial;position:fixed;inset:0;background:black;pointer-events:none;z-index:2147483647'
            document.addEventListener('fullscreenchange',()=>{
                if (dimmer.isConnected) (document.fullscreenElement||document.documentElement).append(dimmer)
            })
        }
        dimmer.style.opacity=1-Math.max(.08,value)
        ;(document.fullscreenElement||document.documentElement).append(dimmer)
    }
    if (Number.isInteger(options.brightness)) brightness(options.brightness/100)
    const systemNotice=window.Notification
    const smart=options.smart
    const nativeNotices=smart?.native && settings.desktopKey && adapters.smart
    const notices=new Map()
    let notificationSource=''
    let pushSubscription=''
    let sourceReady=smart?.scheduledSource===true
    function scheduleNotifications(manual=false) {
        if (!nativeNotices || !smart.schedule || (!manual && (!sourceReady || notificationState()!=='granted'))) return
        exchange('notificationSettings',{source:notificationSource,manual,subscription:pushSubscription}).catch(failed)
    }
    let setDecision
    if (smart && (nativeNotices || !systemNotice)) {
        const permissionKey='wta:notice:'+location.origin
        let permission=systemNotice?.permission || 'default'
        try {
            const prior=persistent?.getItem(permissionKey)
            if (permission==='default' && ['granted','denied'].includes(prior)) permission=prior
        } catch {}

        setDecision=allowed=>{
            permission=allowed?'granted':'denied'
            try { persistent?.setItem(permissionKey,permission) } catch {}
            if (allowed) scheduleNotifications()
        }
        class PageNotification extends EventTarget {
            static get permission() { return permission }
            static async requestPermission(callback) {
                if (active() && permission==='default') {
                    setDecision(confirm(labels.notice+'\n'+location.origin))
                }
                callback?.(permission)
                return permission
            }
            constructor(title,data={}) {
                super()
                this.title=String(title)
                this.body=String(data.body||'')
                this.tag=String(data.tag||'')
                if (permission!=='granted') {
                    queueMicrotask(()=>this.emit('error'))
                    return
                }
                this.data=data.data
                if (nativeNotices && window.WebToAppNotifications) {
                    this.key=Array.from(crypto.getRandomValues(new Uint32Array(4))).join('-')
                    notices.set(this.key,this)
                    if (notices.size>64) notices.delete(notices.keys().next().value)
                    window.WebToAppNotifications.show(this.title,{...data,event:this.key})
                    this.timer=setTimeout(()=>this.close(),60000)
                    return
                }
                this.element=toast([this.title,this.body].filter(Boolean).join(' · '),'long')
                this.element.style.pointerEvents='auto'
                this.element.onclick=()=>{this.emit('click');this.close()}
                queueMicrotask(()=>this.emit('show'))
                this.timer=setTimeout(()=>this.close(),4000)
            }
            emit(type) {
                const event=new Event(type)
                this.dispatchEvent(event)
                this['on'+type]?.(event)
            }
            close() {
                if (this.key) {
                    notices.delete(this.key)
                    this.key=null
                    clearTimeout(this.timer)
                    this.emit('close')
                    return
                }
                if (!this.element) return
                clearTimeout(this.timer)
                this.element.remove()
                this.element=null
                this.emit('close')
            }
        }
        Object.defineProperty(window,'Notification',{configurable:true,value:PageNotification})
    }
    const notificationState=()=>window.Notification?.permission || 'denied'
    function exchange(op,fields={}) {
        const token=settings.desktopKey
        if (!token) return Promise.reject(new Error('Desktop integration disabled'))
        const data={op,token,...fields}
        if (invoke) return invoke('desktop_exchange',{data})
        return new Promise((resolve,reject)=>{
            const request=Array.from(crypto.getRandomValues(new Uint32Array(4)),n=>n.toString(16)).join('-')
            const event='wta-reply-'+request
            const timeout=setTimeout(()=>{
                document.removeEventListener(event,finish)
                reject(new Error('TIMEOUT'))
            },op==='google'?225000:15000)
            function finish(reply) {
                clearTimeout(timeout)
                const result=JSON.parse(reply.detail)
                if (result.error) reject(new Error(result.error))
                else resolve(result.value)
            }
            document.addEventListener(event,finish,{once:true})
            dispatch(new CustomEvent('wta-exchange-'+token,{detail:JSON.stringify({request,...data})}))
        })
    }
    if (smart && adapters.smart) {
        adapters.smart(smart,item=>{
            if (!nativeNotices) {
                const note=new Notification(item.title,{body:item.body,tag:item.tag,silent:!smart.sound})
                note.onclick=()=>follow(item)
                return true
            }
            exchange('notify',{item}).then(ok=>{
                const note=notices.get(item.event)
                if (ok) note?.emit('show')
                else {
                    note?.emit('error')
                    toast([item.title,item.body].filter(Boolean).join(' · '),'long')
                }
            }).catch(failed)
            return true
        },()=>notificationState()==='granted',source=>{
            if (source.startsWith('push:')) {
                pushSubscription=source.slice(5)
                if (smart.scheduledSource) scheduleNotifications()
                return
            }
            if (smart.scheduledSource) return
            notificationSource=source
            sourceReady=true
            scheduleNotifications()
        })
        if (nativeNotices && smart.schedule) {
            addEventListener('keydown',event=>{
                if (event.isTrusted && event.ctrlKey && event.altKey && event.code==='KeyN' && !event.repeat) {
                    event.preventDefault()
                    scheduleNotifications(true)
                }
            },true)
            if (document.readyState==='loading') document.addEventListener('DOMContentLoaded',()=>scheduleNotifications(),{once:true})
            else scheduleNotifications()
        }
        function follow(item) {
            window.focus()
            const note=notices.get(item.event)
            if (note) {
                note.emit('click')
                note.close()
            }
            if (!smart.openLinks || !item.url) return
            try {
                const url=new URL(item.url,location.href)
                if (url.origin===location.origin && url.protocol===location.protocol &&
                    !url.username && !url.password && ['https:','http:','tauri:'].includes(url.protocol)) {
                    location.assign(url.href)
                }
            } catch {}
        }
        if (nativeNotices) {
            let running=false
            const drain=async()=>{
                if (running) return
                running=true
                try {
                    for (let n=0;n<16;n++) {
                        const click=await exchange('notificationClick')
                        if (!click) break
                        follow(click)
                        if (click.url) break
                    }
                } catch (error) { console.error(error) }
                finally { running=false }
            }
            addEventListener('focus',drain)
            if (invoke) addEventListener("wta-notification-click",drain)
            else setInterval(drain,3000)
            drain()
            if (notificationState()==='default') {
                const ask=()=>{
                    if (notificationState()!=='default' || !document.body) return
                    const bar=document.createElement('aside')
                    bar.style.cssText='all:initial;position:fixed;top:14px;left:50%;transform:translateX(-50%);z-index:2147483647;display:flex;align-items:center;gap:12px;padding:12px 16px;background:'+wtaTones.primary+';color:'+wtaTones.onPrimary+';border-radius:16px;box-shadow:0 4px 24px #0003;font:14px system-ui'
                    bar.textContent=labels.notice+' · '+location.host
                    for (const yes of [true,false]) {
                        const button=document.createElement('button')
                        button.textContent=yes?labels.confirm:labels.cancel
                        button.style.cssText='all:initial;font:600 14px system-ui;padding:6px 10px;border-radius:10px;background:'+wtaTones.primaryContainer+';color:'+wtaTones.onPrimaryContainer+';cursor:pointer'
                        button.onclick=event=>{
                            if (!event.isTrusted) return
                            setDecision(yes)
                            bar.remove()
                        }
                        bar.append(button)
                    }
                    document.body.append(bar)
                }
                if (document.readyState==='loading') document.addEventListener('DOMContentLoaded',ask,{once:true})
                else ask()
            }
        }
    }
    if (options.inbox) adapters.inbox(options.inbox,toast,failed,exchange)
    const caps=options.bridge
    if (caps && !window.NativeBridge) {
        const api=Object.create(null)
        if (caps.geolocation && options.geo && navigator.geolocation) {
            api.getCurrentPosition=(ok,fail,args)=>navigator.geolocation.getCurrentPosition(ok,fail,args)
            api.watchPosition=(ok,fail,args)=>navigator.geolocation.watchPosition(ok,fail,args)
            api.clearWatch=id=>navigator.geolocation.clearWatch(id)
        }
        if (caps.securityInfo) api.getSecurityInfo=()=>JSON.stringify({
            isSecureContext:window.isSecureContext,origin:location.origin,
            crossOriginIsolated:window.crossOriginIsolated===true,
            isolationEnabled:!!settings.environment,storageEnabled:settings.domStorage===true
        })
        if (caps.googleSignIn) api.googleSignIn=requestId=>{
            const caller=location.origin
            const send=payload=>{
                if (location.origin===caller && typeof window.NativeBridgeGoogleSignInResult==='function') {
                    window.NativeBridgeGoogleSignInResult(String(requestId),payload)
                }
            }
            if (!active()) return send({ok:false,error:'CALLER_NOT_ALLOWED',message:labels.failed})
            exchange('google').then(send,()=>send({ok:false,error:'UNAVAILABLE',message:labels.failed}))
        }
        if (caps.clipboard && navigator.clipboard?.readText) api.getClipboardText=async()=>{
            if (!active()) return ''
            return navigator.clipboard.readText()
        }
        if (caps.clipboard) api.copyToClipboard=value=>{
            if (!active()) return false
            if (!writeText) return legacyCopy(value)
            copy(value).catch(failed)
            return true
        }
        if (caps.openExternal) api.openUrl=external
        if (caps.toast) api.showToast=(value,duration)=>{toast(value,duration)}
        if (caps.download) {
            api.downloadVideo=api.downloadAudio=api.saveImageToGallery=api.saveVideoToGallery=(url,name)=>download(url,name)
            api.downloadWithHeaders=(url,name,headers)=>download(url,name,headers)
            api.saveToFile=(content,name,type='text/plain')=>{
                if (!settings.downloads || !active()) return false
                saveBlob(new Blob([String(content)],{type:String(type)}),name)
                return true
            }
        }
        if (smart) {
            api.getNotificationPermissionState=notificationState
            api.areNotificationsEnabled=()=>notificationState()==='granted'
            api.requestNotificationPermission=()=>{
                if (active() && notificationState()==='default') Notification.requestPermission().catch(failed)
                return notificationState()
            }
        }
        if (caps.vibration) {
            let sequence=0
            const vibrate=values=>{
                if (!active()) return false
                const pattern=values.slice(0,32).map(v=>Math.min(10000,Math.max(0,Number(v)||0)))
                if (navigator.vibrate?.(pattern)) return true
                const motor=Array.from(navigator.getGamepads?.()||[]).find(p=>p?.vibrationActuator?.playEffect)?.vibrationActuator
                if (!motor) return false
                const current=++sequence
                if (!pattern.length || pattern.length===1 && !pattern[0]) {
                    motor.reset?.()
                    return true
                }
                const run=async()=>{
                    for (let i=0;i<pattern.length && current===sequence && document.hasFocus();i++) {
                        if (i%2) await new Promise(resolve=>setTimeout(resolve,pattern[i]))
                        else await motor.playEffect('dual-rumble',{duration:pattern[i],startDelay:0,strongMagnitude:.8,weakMagnitude:.5})
                    }
                }
                run().catch(failed)
                return true
            }
            api.vibrate=(ms=100)=>vibrate([ms])
            api.vibratePattern=raw=>{
                try {return vibrate(JSON.parse(raw))}
                catch {return false}
            }
        }
        if (caps.brightness) api.setScreenBrightness=value=>{if (active()) brightness(Number(value))}
        if (caps.screenWake) api.setKeepScreenOn=value=>{if (!value || active()) setWake(value)}
        if (caps.deviceInfo) {
            api.getDeviceInfo=()=>JSON.stringify({platform:navigator.platform,model:navigator.userAgentData?.platform || navigator.platform,
                manufacturer:navigator.vendor,language:navigator.language,hardwareConcurrency:navigator.hardwareConcurrency,
                screenWidth:screen.width,screenHeight:screen.height,density:devicePixelRatio,userAgent:navigator.userAgent})
            api.getAppInfo=()=>JSON.stringify(options.app)
        }
        if (caps.deviceInfo || caps.networkInfo) {
            api.isAppInForeground=()=>document.visibilityState==='visible' && document.hasFocus()
            api.getAppState=()=>api.isAppInForeground()?'foreground':'background'
        }
        if (caps.networkInfo) {
            api.isNetworkAvailable=()=>navigator.onLine
            api.getNetworkType=()=>!navigator.onLine?'none':navigator.connection?.type || navigator.connection?.effectiveType || 'unknown'
        }
        if (caps.fullscreen) {
            api.isFullscreen=()=>!!document.fullscreenElement
            api.enterFullscreen=()=>{if (active()) document.documentElement.requestFullscreen?.().catch(failed)}
            api.exitFullscreen=()=>{if (document.fullscreenElement) document.exitFullscreen().catch(failed)}
        }
        if (caps.orientation) {
            const orientation=screen.orientation
            const lock=orientation?.lock?.bind(orientation)
            const unlock=orientation?.unlock?.bind(orientation)
            const resize=value=>{
                if (!['portrait','landscape','auto'].includes(value)) return false
                return !!settings.power && native(value)
            }
            api.getOrientation=()=>innerWidth>innerHeight?'landscape':'portrait'
            api.setOrientation=value=>{
                if (!active() || !['portrait','landscape','auto'].includes(value)) return false
                if (resize(value)) return true
                if (value==='auto') {
                    if (!unlock) return false
                    unlock()
                    return true
                }
                if (!lock) return false
                lock(value).catch(failed)
                return true
            }
            api.lockOrientation=()=>api.setOrientation(api.getOrientation())
            api.unlockOrientation=()=>api.setOrientation('auto')
            const canDefine=(owner,key)=>Object.getOwnPropertyDescriptor(owner,key)?.configurable ?? Object.isExtensible(owner)
            if (options.orientationFallback && settings.desktopKey && settings.power &&
                (orientation || canDefine(screen,'orientation'))) {
                const target=orientation||new EventTarget()
                if (!orientation) {
                    Object.defineProperties(target,{
                        type:{get:()=>api.getOrientation()+'-primary'},
                        angle:{get:()=>innerWidth>innerHeight?90:0}
                    })
                    Object.defineProperty(screen,'orientation',{configurable:true,value:target})
                    const media=matchMedia('(orientation: portrait)')
                    media.addEventListener('change',()=>{
                        const event=new Event('change')
                        target.dispatchEvent(event)
                        target.onchange?.(event)
                    })
                }
                if (canDefine(target,'lock') && canDefine(target,'unlock')) {
                    Object.defineProperty(target,'lock',{configurable:true,value:async value=>{
                        const mode=String(value)
                        if (!/^(?:portrait|landscape)(?:-primary|-secondary)?$|^(?:natural|any)$/.test(mode)) throw new TypeError(mode)
                        if (lock) {
                            try { return await lock(mode) } catch (error) {
                                if (!['NotSupportedError','SecurityError','NotAllowedError'].includes(error.name)) throw error
                            }
                        }
                        const request=mode==='any'?'auto':mode==='natural'?api.getOrientation():mode.split('-')[0]
                        if (!resize(request)) throw new DOMException(labels.failed,'NotAllowedError')
                    }})
                    Object.defineProperty(target,'unlock',{configurable:true,value:()=>{
                        try { unlock?.() } finally { resize('auto') }
                    }})
                }
            }
        }
        if (caps.logging) api.log=value=>console.log(String(value))
        if (caps.print && options.print) api.printDocument=()=>{if (active()) window.print()}
        if (options.share) api.share=(title,text,url)=>share({title,text,...(url?{url}:{})}).catch(failed)
        if (options.share) api.shareImage=async(value,title='')=>{
            if (!active()) return false
            const url=webURL(value)
            if (!url) return false
            if (nativeShare && navigator.canShare) {
                const response=await fetch(url,{credentials:'same-origin'})
                if (response.ok) {
                    const blob=await response.blob()
                    const extension=({'image/png':'png','image/jpeg':'jpg','image/webp':'webp','image/gif':'gif'})[blob.type]
                    if (extension) {
                        const files=[new File([blob],'image.'+extension,{type:blob.type})]
                        if (navigator.canShare({files}) && active()) {
                            await nativeShare({title,files})
                            return true
                        }
                    }
                }
            }
            await share({title,url:url.href})
            return true
        }
        if (caps.find) {
            api.findInPage=finder.findInPage
            api.clearFindInPage=finder.clearFindInPage
            api.findNextInPage=finder.findNextInPage
        }
        if (caps.directory) adapters.directory?.(api,active)
        if (caps.networkScope) adapters.network?.(api,caps.networkScope,webURL)
        adapters.reminders?.(api,options,persistent,webURL,settings.power,native)
        Object.defineProperty(window,'NativeBridge',{value:Object.freeze(api),configurable:false})
    }
    const geo=navigator.geolocation
    if (geo && (options.geo===false || options.accuracy==='COARSE' || options.askGeo)) {
        const projectPosition=pos=>{
            if (options.accuracy!=='COARSE') return pos
            const round=n=>Math.round(n*100)/100
            const coords=Object.freeze({latitude:round(pos.coords.latitude),longitude:round(pos.coords.longitude),
                accuracy:Math.max(1500,pos.coords.accuracy),altitude:null,altitudeAccuracy:null,speed:null,heading:null})
            return Object.freeze({coords,timestamp:pos.timestamp})
        }
        for (const method of ['getCurrentPosition','watchPosition']) {
            const original=geo[method].bind(geo)
            Object.defineProperty(geo,method,{configurable:true,value:(ok,deny,args)=>{
                if (!options.geo || (options.askGeo && (!document.hasFocus() || !confirm(labels.location+'\n'+location.origin)))) {
                    setTimeout(()=>deny?.({code:1,message:labels.failed,PERMISSION_DENIED:1,POSITION_UNAVAILABLE:2,TIMEOUT:3}),0)
                    return method==='watchPosition'?0:undefined
                }
                return original(pos=>ok(projectPosition(pos)),deny,options.accuracy==='COARSE'?{...args,enableHighAccuracy:false}:args)
            }})
        }
    }
    if (options.imageRepair) {
        const attempted=new WeakMap()
        document.addEventListener('error',event=>{
            const img=event.target
            if (!(img instanceof HTMLImageElement) || !img.isConnected || img.srcset) return
            const url=webURL(img.currentSrc||img.src)
            if (!url || url.origin!==location.origin || attempted.get(img)===url.href) return
            attempted.set(img,url.href)
            const retry=()=>{
                if (img.isConnected && !img.naturalWidth && img.src===url.href && img.style.display!=='none') img.src=url.href
            }
            if (!navigator.onLine) addEventListener('online',retry,{once:true})
            else setTimeout(retry,1500)
        },true)
    }
    if (options.optimization) {
        const optimize=node=>{
            if (node.nodeType!==1) return
            if (node.tagName==='IMG' && !node.hasAttribute('decoding')) node.decoding='async'
            for (const img of node.querySelectorAll('img:not([decoding])')) img.decoding='async'
        }
        new MutationObserver(changes=>{
            for (const change of changes) for (const node of change.addedNodes) optimize(node)
        }).observe(document,{childList:true,subtree:true})
    }
    const rgba=color=>'rgba('+[(color>>>16)&255,(color>>>8)&255,color&255,(color>>>24)/255].join(',')+')'
    document.addEventListener('DOMContentLoaded',()=>{
        const root=document.documentElement
        const css=document.createElement('style')
        if (options.dark && !document.querySelector('meta[name="color-scheme"]') && getComputedStyle(root).colorScheme==='normal') {
            css.textContent+=':root{color-scheme:light dark}'
        }
        if (options.accent) {
            css.textContent+=':root{accent-color:'+rgba(options.accent[0])+'!important}'
            css.textContent+='@media(prefers-color-scheme:dark){:root{accent-color:'+rgba(options.accent[1])+'!important}}'
        }
        if (Number.isInteger(options.selection)) css.textContent+='::selection{background:'+rgba(options.selection)+'!important}'
        if (css.textContent) (document.head||root).append(css)
    },{once:true})
    document.addEventListener('keydown',event=>{
        if (!event.isTrusted || event.defaultPrevented || event.repeat) return
        if (options.volume) {
            const key={AudioVolumeUp:'VolumeUp',AudioVolumeDown:'VolumeDown',AudioVolumeMute:'VolumeMute'}[event.key]
            if (key) {
                dispatch(new CustomEvent('wta:volume',{detail:{key},bubbles:true,cancelable:true}))
                if (options.consumeVolume) event.preventDefault()
            }
        }
        if (event.key==='BrowserBack'||event.altKey && event.key==='ArrowLeft'||event.metaKey && event.key==='[') {
            event.preventDefault()
            back()
        } else if (options.print && (event.ctrlKey||event.metaKey) && event.key.toLowerCase()==='p') {
            event.preventDefault()
            window.print()
        }
    })
    if (options.menu && options.menu!=='DISABLED') {
        let current
        document.addEventListener('contextmenu',event=>{
            if (!event.isTrusted || event.defaultPrevented || event.shiftKey || !document.body) return
            const target=event.composedPath()[0]
            if (target.isContentEditable || target.closest?.('input,textarea,select,[contenteditable],video,audio')) return
            const link=target.closest?.('a[href]')
            const image=target.closest?.('img')
            const url=webURL(link?.href || image?.currentSrc || location.href)
            const selected=getSelection()?.toString()
            const simple=options.menu==='SIMPLE'
            if (simple && !selected && !link && !image) return
            event.preventDefault()
            current?.close()
            const host=document.createElement('aside')
            host.style.cssText='all:initial'
            document.body.append(host)
            const root=host.attachShadow({mode:'closed'})
            const dialog=document.createElement('dialog')
            current=dialog
            root.append(dialog)
            const horizontal=options.menu==='FLOATING'
            dialog.className=options.menu
            dialog.style.cssText='position:fixed;inset:0 auto auto 0;margin:0;padding:6px;border:0;border-radius:22px;box-shadow:0 12px 38px #0003;background:'+wtaTones.surface+';color:'+wtaTones.onSurface+';color-scheme:light dark;max-width:calc(100vw - 30px);max-height:calc(100vh - 30px);overflow:auto'
            const style=document.createElement('style')
            style.textContent=`
                dialog::backdrop{background:transparent}
                dialog[open]{display:flex;flex-direction:column;gap:2px;min-width:min(208px,80vw);font:14px/1.45 system-ui}
                dialog.FLOATING[open]{flex-flow:row wrap;max-width:min(560px,90vw);border-radius:25px!important}
                dialog.FULL[open]{min-width:min(272px,80vw)}
                strong{padding:11px 14px;margin-bottom:3px;color:inherit;background:${wtaTones.surfaceContainerLow};border-radius:16px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;max-width:min(288px,80vw)}
                button{font:inherit;color:inherit;background:transparent;border:0;padding:10px 14px;border-radius:11px;text-align:start;cursor:pointer;flex-shrink:0}
                .FLOATING button{border-radius:22px}
                .FULL button:first-of-type{background:${wtaTones.primary};color:${wtaTones.onPrimary};font-weight:600}
                .IOS button{border-radius:0;padding:12px 18px}
                .IOS button+button{border-top:1px solid #8996a233}
                .CONTEXT button{padding:8px 12px}
                button:is(:hover,:focus-visible){background:${wtaTones.primaryContainer};color:${wtaTones.onPrimaryContainer}}
            `
            root.append(style)
            if (!simple && !horizontal && url) {
                const title=document.createElement('strong')
                title.textContent=selected?.slice(0,100) || image?.alt || link?.innerText?.trim().slice(0,100) || url.hostname
                dialog.append(title)
            }
            const button=(text,run)=>{
                const node=document.createElement('button')
                node.textContent=text
                node.onclick=e=>{
                    if(!e.isTrusted) return
                    dialog.close()
                    run()
                }
                dialog.append(node)
            }
            if (selected||url) button(labels.copy,()=>copy(selected||url.href).then(()=>toast(labels.copied)).catch(failed))
            if (url && (image||link)) {
                button(labels.open,()=>external(url))
                if(settings.downloads) button(labels.download,()=>download((image && webURL(image.currentSrc || image.src)) || url,image?.alt || link?.download))
            }
            if (options.share && (selected||url)) button(labels.share,()=>share(selected?{text:selected}:{url:url.href}).catch(failed))
            if (!simple) {
                button(labels.back,back)
                button(labels.refresh,()=>location.reload())
                button(labels.select,()=>{
                    const range=document.createRange()
                    range.selectNodeContents(document.body)
                    getSelection().removeAllRanges()
                    getSelection().addRange(range)
                })
                if (options.print) button(labels.print,()=>window.print())
            }
            if (!dialog.querySelector('button')) { host.remove();current=null;return }
            dialog.onclose=()=>{host.remove();if(current===dialog) current=null}
            dialog.onpointerdown=e=>{if (e.target===dialog) dialog.close()}
            dialog.showModal()
            const rect=dialog.getBoundingClientRect()
            dialog.style.left=Math.max(6,Math.min(innerWidth-rect.width-6,event.clientX))+'px'
            dialog.style.top=Math.max(6,Math.min(innerHeight-rect.height-6,event.clientY))+'px'
        })
    }
    return {external,copy,back,download,share,installAssets(blocked) {
        if (settings.staticPack) adapters.assets(settings.staticPack,exchange,blocked)
    }}
}
