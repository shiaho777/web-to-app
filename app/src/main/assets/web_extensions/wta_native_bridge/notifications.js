(async function() {
    if (window.top !== window || !window.wrappedJSObject || typeof exportFunction !== 'function') return
    const send = async payload => JSON.parse(String(await browser.runtime.sendNativeMessage('wta_native_bridge',JSON.stringify(payload))))
    try {
        const settings = await send({op:'notificationOptions'})
        if (!settings.script) return
        const install = settings.script
        delete settings.script
        let permission = settings.permission
        const notify = exportFunction(raw=>{
            if (typeof raw !== 'string' || raw.length > 16384 || permission !== 'granted') return false
            send({op:'notify',item:JSON.parse(raw)}).catch(error=>console.warn(error))
            return true
        },window)
        const allowed = exportFunction(()=>permission,window)
        async function refresh(op='notificationPermission') {
            const current=await send({op})
            permission=current.permission || 'denied'
        }
        const request = exportFunction(()=>{
            if (permission==='default' && window.navigator.userActivation?.isActive) {
                const deadline=Date.now()+30000
                const check=async op=>{
                    await refresh(op)
                    if (permission==='default' && Date.now()<deadline) {
                        setTimeout(()=>check().catch(error=>console.warn(error)),800)
                    }
                }
                check('requestNotificationPermission').catch(error=>console.warn(error))
            }
        },window)
        const discover = exportFunction(source=>{
            if (typeof source === 'string' && source.length<=2048) {
                send({op:'notificationSource',source}).catch(error=>console.warn(error))
            }
        },window)
        const setup = function(install,options,notify,allowed,request,discover) {
            install(options,item=>notify(JSON.stringify(item)),()=>allowed()==='granted',discover)
            class AppNotification extends EventTarget {
                static get permission() { return allowed() }
                static async requestPermission(callback) {
                    if (allowed()==='default' && navigator.userActivation?.isActive) {
                        request()
                        const deadline=Date.now()+30000
                        while (allowed()==='default' && Date.now()<deadline) {
                            await new Promise(resolve=>setTimeout(resolve,250))
                        }
                    }
                    const current=allowed()
                    callback?.(current)
                    return current
                }
                constructor(title,data={}) {
                    super()
                    this.title=String(title)
                    this.body=String(data.body || '')
                    this.data=data.data
                    this.tag=String(data.tag || '')
                    const type=window.WebToAppNotifications.show(this.title,data)?'show':'error'
                    queueMicrotask(()=>{
                        const event=new Event(type)
                        this.dispatchEvent(event)
                        this['on'+type]?.(event)
                    })
                }
                close() { this.dispatchEvent(new Event('close')) }
            }
            Object.defineProperty(window,'Notification',{configurable:true,value:AppNotification})
        }
        const apply = window.wrappedJSObject.eval('('+setup.toString()+')')
        const start = window.wrappedJSObject.eval('('+install+')')
        apply(start,cloneInto(settings,window),notify,allowed,request,discover)
        window.addEventListener('focus',()=>refresh().catch(error=>console.warn(error)))
        document.addEventListener('visibilitychange',()=>{
            if (!document.hidden) refresh().catch(error=>console.warn(error))
        })
    } catch (error) {
        console.debug('WebToApp notifications unavailable',error)
    }
})()
