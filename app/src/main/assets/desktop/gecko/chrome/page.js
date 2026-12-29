function installPageHooks() {
    addMessageListener('WebToAppConfirmBack',()=>{
        const config=Services.cpmm.sharedData.get('webtoapp')
        if (config?.desktopKey && content.location.origin===config.origin) {
            content.document.dispatchEvent(new content.Event('wta:confirm-back'))
        }
    })
    const inject = doc => {
        if (doc !== content.document || doc.nodePrincipal.isSystemPrincipal) return
        const config = Services.cpmm.sharedData.get('webtoapp')
        if (!config || doc.location.origin !== config.origin) return
        if (config.desktopKey) {
            doc.addEventListener('wta-exchange-'+config.desktopKey,event=>{
                if (doc!==content.document || doc.location.origin!==config.origin ||
                    typeof event.detail!=='string' || event.detail.length>16384) return
                const data=JSON.parse(event.detail)
                if (data.op==='google' && !content.navigator.userActivation.isActive) return
                if (!['google','next','read','done','notify','notificationClick','asset'].includes(data.op)) return
                const request=data.request
                const reply=message=>{
                    if (message.data.request!==request) return
                    removeMessageListener('WebToAppReply',reply)
                    if (doc===content.document && doc.location.origin===config.origin) {
                        doc.dispatchEvent(new content.CustomEvent('wta-reply-'+request,{detail:JSON.stringify(message.data)}))
                    }
                }
                addMessageListener('WebToAppReply',reply)
                sendAsyncMessage('WebToAppExchange',{request,data})
            },true,true)
            doc.addEventListener('webtoapp-desktop-' + config.desktopKey,event=>{
                if (doc!==content.document || doc.location.origin!==config.origin || !content.navigator.userActivation.isActive ||
                    typeof event.detail!=='string' || event.detail.length>20000) return
                const data=JSON.parse(event.detail)
                if (!['open','exit','back','background-start','background-stop','landscape','portrait','auto'].includes(data.action)) return
                sendAsyncMessage('WebToAppDesktop',{key:config.desktopKey,action:data.action,url:data.url})
            },true,true)
        }
        if (config.menuKey) {
            doc.addEventListener('webtoapp-' + config.menuKey, event => {
                if (doc !== content.document || !content.navigator.userActivation.isActive ||
                    !['clear','exit'].includes(event.detail)) return
                sendAsyncMessage('WebToAppMenu', {key:config.menuKey, action:event.detail})
            }, true, true)
        }
        if (config.blockPopups || !config.downloads) {
            doc.addEventListener('click', event => {
                const link = event.target.closest?.('a')
                if (!link) return
                if ((!config.downloads && link.hasAttribute('download')) ||
                    (config.blockPopups && link.target === '_blank')) event.preventDefault()
            }, true)
        }
        for (const source of config.scripts) {
            const script = doc.createElement('script')
            script.textContent = source
            doc.documentElement.appendChild(script)
            script.remove()
        }
    }
    Services.obs.addObserver(inject, "document-element-inserted")
    addEventListener("unload", event => {
        if (event.target === globalThis) Services.obs.removeObserver(inject, "document-element-inserted")
    })
    sendAsyncMessage("WebToAppReady")
}
