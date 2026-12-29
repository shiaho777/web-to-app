function desktopReminders(api, options, storage, webURL, power, native) {
    'use strict'
    const caps=options.bridge
    if (!options.smart || !caps) return
    const key='wta:reminders:'+options.app.packageName
    const shown=new Map()
    let current=[], timer
    const permitted=()=>window.Notification?.permission==='granted'
    function read() {
        if (!storage) return current
        try {
            const value=JSON.parse(storage.getItem(key)||'[]')
            return Array.isArray(value)?value.filter(n=>n && typeof n.tag==='string' && Number.isFinite(n.at)).slice(0,128):[]
        } catch { return [] }
    }
    function arm() {
        clearTimeout(timer)
        const next=read().reduce((n,r)=>Math.min(n,r.at),Infinity)
        if (Number.isFinite(next)) timer=setTimeout(run,Math.min(2147483000,Math.max(0,next-Date.now())))
    }
    function save(items) {
        try {
            if (storage) {
                if (items.length) storage.setItem(key,JSON.stringify(items))
                else storage.removeItem(key)
            }
            current=items
            arm()
            return true
        } catch { return false }
    }
    function display(item) {
        if (!permitted()) return false
        try {
            const tag=String(item.tag||'')
            const note=new Notification(String(item.title||options.app.appName),{
                body:String(item.body||''),tag,silent:!options.smart.sound || item.playSound===false,requireInteraction:!!item.ongoing})
            const id=tag||Symbol()
            shown.get(id)?.close()
            shown.set(id,note)
            note.onclose=()=>{if (shown.get(id)===note) shown.delete(id)}
            note.onclick=()=>{
                window.focus()
                const url=item.deepLink && webURL(item.deepLink)
                if (url && url.origin===location.origin) location.assign(url.href)
                note.close()
            }
            return true
        } catch { return false }
    }
    function due() {
        const items=read(), now=Date.now()
        const ready=items.filter(r=>r.at<=now)
        if (!ready.length) {arm();return}
        if (save(items.filter(r=>r.at>now))) ready.forEach(display)
    }
    function run() {
        if (storage && navigator.locks) navigator.locks.request(key,due)
        else due()
    }
    api.showWebNotification=(title,body,tag)=>display({title,body,tag})
    api.cancelNotification=tag=>{
        shown.get(tag)?.close()
        shown.delete(tag)
        return !caps.notificationScheduled || save(read().filter(item=>item.tag!==tag))
    }
    api.cancelAllNotifications=()=>{
        for (const note of shown.values()) note.close()
        shown.clear()
        return !caps.notificationScheduled || save([])
    }
    if (caps.notificationScheduled) {
        api.scheduleNotification=raw=>{
            if (!permitted()) return false
            try {
                const item=JSON.parse(raw)
                const tag=String(item.tag||('bridge_'+Date.now())).slice(0,160)
                const at=Number(item.triggerAt)>0?Number(item.triggerAt)*(Number(item.triggerAt)>1e10?1:1000):
                    Date.now()+Math.max(1,Number(item.delaySec||0))*1000
                if (!Number.isFinite(at)) return false
                const items=read().filter(r=>r.tag!==tag)
                if (items.length>=128) return false
                items.push({at,tag,title:String(item.title||'').slice(0,256),body:String(item.body||'').slice(0,4096),
                    deepLink:String(item.deepLink||'').slice(0,2048),playSound:item.playSound!==false})
                return save(items)
            } catch { return false }
        }
        api.canScheduleExactAlarms=()=>false
        addEventListener('storage',event=>{if(event.key===key) arm()})
        addEventListener('pageshow',arm)
        addEventListener('pagehide',()=>clearTimeout(timer))
        arm()
    }
    if (caps.notificationPersistent && power) {
        const tag='wta-background'
        let running=!!power.enabled
        function show(payload) {
            if (payload.title || payload.body) display({title:payload.title,body:payload.body,ongoing:true,playSound:false,tag})
        }
        if (running) show(power)
        api.startBackgroundService=raw=>{
            let data
            try { data=JSON.parse(raw||'{}') } catch { return false }
            if (!data || !native('background-start')) return false
            running=true
            show(data)
            return true
        }
        api.stopBackgroundService=()=>{
            if (!native('background-stop')) return false
            running=false
            shown.get(tag)?.close()
            shown.delete(tag)
            return true
        }
        api.isBackgroundServiceRunning=()=>running
    }
    if (caps.notificationPersistent) {
        api.updateNotificationProgress=(tag,progress,max)=>{
            if (!tag || !(max>0) || !Number.isFinite(progress)) return false
            const pct=Math.round(Math.min(1,Math.max(0,progress/max))*100)
            return display({tag,body:pct+'%',playSound:false,ongoing:pct<100})
        }
    }
}
