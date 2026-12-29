function installDownloadPolicy(options) {
    const mode = options.downloadLocation
    const custom = mode === 'CUSTOM'
    const ask = mode === 'ASK'
    if (options.downloads && !custom && !ask) return
    const {DownloadPaths} = ChromeUtils.importESModule('resource://gre/modules/DownloadPaths.sys.mjs')
    const {FileUtils} = ChromeUtils.importESModule('resource://gre/modules/FileUtils.sys.mjs')
    const picker = Ci.nsIFilePicker
    const choose = async name => {
        const dialog = Cc['@mozilla.org/filepicker;1'].createInstance(picker)
        dialog.init(window.browsingContext, options.downloadLabels[name ? 2 : 1], name ? picker.modeSave : picker.modeGetFolder)
        if (name) {
            dialog.defaultString = name
            dialog.appendFilters(picker.filterAll)
        }
        const result = await new Promise(resolve => dialog.open(resolve))
        return result === picker.returnOK || result === picker.returnReplace ? dialog.file : null
    }
    const preference = options.downloadPreference
    const writable = file => file && file.exists() && file.isDirectory() && file.isWritable()
    const folder = async change => {
        if (!change && await IOUtils.exists(preference)) {
            const saved = await IOUtils.readJSON(preference)
            const file = new FileUtils.File(saved)
            if (writable(file)) return file
        }
        const selected = await choose(null)
        if (!writable(selected)) return null
        await IOUtils.makeDirectory(PathUtils.parent(preference), {ignoreExisting:true})
        await IOUtils.writeJSON(preference, selected.path, {tmpPath:preference + '.tmp'})
        return selected
    }
    let queue = Promise.resolve()
    const enqueue = action => {
        const next = queue.then(action)
        queue = next.catch(error => console.error(error))
        return next
    }
    if (options.downloads && custom) {
        window.addEventListener('keydown', event => {
            if (!event.isTrusted || !event.shiftKey || !(event.ctrlKey || event.metaKey) ||
                event.altKey || event.repeat || event.code !== 'KeyJ') return
            event.preventDefault()
            enqueue(() => folder(true))
        }, true)
    }
    const destination = async (name, extension) => {
        if (!options.downloads || window.closed) return null
        const leaf = DownloadPaths.sanitize(name || 'download' + (extension || ''), {compressWhitespaces:true})
        if (ask) return choose(leaf || 'download')
        const file = await folder(false)
        if (!file) return null
        file.append(leaf || 'download')
        return DownloadPaths.createNiceUniqueFile(file)
    }
    const registrar = Components.manager.QueryInterface(Ci.nsIComponentRegistrar)
    const contract = '@mozilla.org/helperapplauncherdialog;1'
    const original = registrar.contractIDToCID(contract)
    const id = Services.uuid.generateUUID()
    const factory = {
        QueryInterface: ChromeUtils.generateQI(['nsIFactory']),
        createInstance(iid) {
            const dialog = {
                QueryInterface: ChromeUtils.generateQI(['nsIHelperAppLauncherDialog']),
                show(launcher) {
                    if (options.downloads) launcher.promptForSaveDestination()
                    else launcher.cancel(Cr.NS_ERROR_ABORT)
                },
                promptForSaveToFileAsync(launcher, context, name, extension) {
                    enqueue(() => destination(name,extension)).then(
                        file => launcher.saveDestinationAvailable(file, ask && !!file),
                        () => launcher.saveDestinationAvailable(null)
                    )
                }
            }
            return dialog.QueryInterface(iid)
        }
    }
    registrar.registerFactory(id, 'WebToApp', contract, factory)
    window.addEventListener('unload', () => {
        registrar.unregisterFactory(id, factory)
        registrar.registerFactory(original, '', contract, null)
    }, {once:true})
}

window.addEventListener('load', async () => {
    const file = Services.env.get('WEBTOAPP_LAUNCH')
    if (!file) throw new Error('Missing desktop launch data')
    const options = await IOUtils.readJSON(file)
    await IOUtils.remove(file)
    Services.env.set('WEBTOAPP_LAUNCH', '')
    installDownloadPolicy(options)
    const entry = new URL(options.url)
    if (!['http:', 'https:'].includes(entry.protocol) || entry.username || entry.password) throw new Error('Invalid origin')
    const view = document.getElementById('view')
    const principal = options.local ?
        Services.scriptSecurityManager.createContentPrincipal(Services.io.newURI(entry.href), {}) :
        Services.scriptSecurityManager.createNullPrincipal({})
    const allowed = uri => uri.schemeIs('https') || (uri.schemeIs('http') &&
        (options.cleartextHosts === null || options.cleartextHosts.includes(uri.asciiHost) ||
        (options.local && uri.prePath === entry.origin)))
    const recovery=options.recovery
    if (recovery?.urls?.length && entry.href===recovery.entry) {
        const addresses=[entry.href,...recovery.urls]
        let index=0
        let timer
        let current
        let finished=false
        const progress=Ci.nsIWebProgressListener
        const release=()=>{
            clearTimeout(timer)
            if (finished) return
            finished=true
            view.removeProgressListener(listener)
        }
        const retry=()=>{
            clearTimeout(timer)
            if (finished || index+1>=addresses.length) return release()
            const uri=Services.io.newURI(addresses[++index])
            if (!allowed(uri) || uri.userPass) return release()
            current=null
            view.loadURI(uri,{triggeringPrincipal:principal,loadFlags:Ci.nsIWebNavigation.LOAD_FLAGS_REPLACE_HISTORY})
        }
        const listener={
            QueryInterface:ChromeUtils.generateQI(['nsIWebProgressListener','nsISupportsWeakReference']),
            onStateChange(webProgress,request,flags,status) {
                if (finished || !webProgress.isTopLevel || !(flags&progress.STATE_IS_DOCUMENT) || !request) return
                if (flags&progress.STATE_START) {
                    if (request.name==='about:blank') return
                    if (request.name!==addresses[index]) return release()
                    current=request.name
                    clearTimeout(timer)
                    if (recovery.timeout) timer=setTimeout(retry,recovery.timeout*1000)
                }
                if (!(flags&progress.STATE_STOP) || current!==request.name) return
                clearTimeout(timer)
                if (!Components.isSuccessCode(status)) {
                    const networkFailure=[Cr.NS_ERROR_UNKNOWN_HOST,Cr.NS_ERROR_CONNECTION_REFUSED,Cr.NS_ERROR_NET_RESET,
                        Cr.NS_ERROR_NET_INTERRUPT,Cr.NS_ERROR_OFFLINE,Cr.NS_ERROR_PROXY_CONNECTION_REFUSED].includes(status)
                    if (networkFailure && recovery.network || status===Cr.NS_ERROR_NET_TIMEOUT && recovery.timeout) retry()
                    else release()
                    return
                }
                if (request instanceof Ci.nsIHttpChannel) {
                    const code=request.responseStatus
                    if ((code>=500 && code<=599 && recovery.server) || (code>=400 && code<=499 && recovery.client)) return retry()
                }
                release()
            },
            onLocationChange(){},
            onProgressChange(){},
            onStatusChange(){},
            onSecurityChange(){},
            onContentBlockingEvent(){}
        }
        view.addProgressListener(listener,Ci.nsIWebProgress.NOTIFY_STATE_DOCUMENT)
        window.addEventListener('unload',release,{once:true})
    }
    const guard = {
        QueryInterface: ChromeUtils.generateQI(['nsIObserver']),
        observe(channel) {
            channel.QueryInterface(Ci.nsIHttpChannel)
            if (channel.loadInfo.browsingContext && !allowed(channel.URI)) channel.cancel(Cr.NS_ERROR_ABORT)
            if (!options.downloads && channel.loadInfo.browsingContext) {
                try {
                    if (channel.contentDisposition === Ci.nsIChannel.DISPOSITION_ATTACHMENT) channel.cancel(Cr.NS_ERROR_ABORT)
                } catch (err) {
                    if (err.result !== Cr.NS_ERROR_NOT_AVAILABLE) throw err
                }
            }
        }
    }
    Services.obs.addObserver(guard, 'http-on-modify-request')
    Services.obs.addObserver(guard, 'http-on-examine-response')
    window.addEventListener('unload', () => {
        Services.obs.removeObserver(guard, 'http-on-modify-request')
        Services.obs.removeObserver(guard, 'http-on-examine-response')
    }, {once:true})
    document.title = options.name
    if (options.background) view.style.backgroundColor = 'rgb(' + options.background.join(',') + ')'
    if (options.desktopKey) {
        let previousBounds
        let confirmUntil=0
        const command=message=>{
            if (message.target!==view || view.currentURI.prePath!==(options.trusted||entry.origin) || message.data.key!==options.desktopKey ||
                Services.focus.activeWindow!==window) return
            if (options.orientation && ['portrait','landscape','auto'].includes(message.data.action)) {
                if (message.data.action==='auto') {
                    if (previousBounds) window.resizeTo(...previousBounds)
                    previousBounds=null
                    return
                }
                const portrait=message.data.action==='portrait'
                if (portrait===(outerWidth<outerHeight) && outerWidth!==outerHeight) return
                previousBounds ||= [outerWidth,outerHeight]
                const long=Math.max(outerWidth,outerHeight)
                const short=Math.min(outerWidth,outerHeight,long*.8)
                const [w,h]=portrait?[short,long]:[long,short]
                const scale=Math.min(1,screen.availWidth*.9/w,screen.availHeight*.9/h)
                window.resizeTo(Math.floor(w*scale),Math.floor(h*scale))
                return
            }
            if (options.powerFile && ['background-start','background-stop'].includes(message.data.action)) {
                IOUtils.writeUTF8(options.powerFile,message.data.action==='background-start'?'1':'0',
                    {tmpPath:options.powerFile+'.part'}).catch(error=>console.error(error))
                return
            }
            if (message.data.action==='back' && ['GO_BACK','GO_BACK_EXIT','EXIT','JS'].includes(options.back)) {
                if (options.back!=='EXIT' && view.canGoBack) {
                    confirmUntil=0
                    view.goBack()
                } else if (options.back==='EXIT' || options.back==='GO_BACK_EXIT' || performance.now()<confirmUntil) {
                    window.close()
                } else {
                    confirmUntil=performance.now()+2500
                    view.messageManager.sendAsyncMessage('WebToAppConfirmBack')
                }
                return
            }
            if (message.data.action==='exit'  && ['EXIT','GO_BACK_EXIT'].includes(options.back)) {
                window.close()
                return
            }
            const value=message.data.url
            if (message.data.action!=='open' || typeof value!=='string' || value.length>16384) return
            const uri=Services.io.newURI(value)
            if (!allowed(uri) || uri.userPass || (options.local && uri.prePath===entry.origin)) return
            Cc['@mozilla.org/uriloader/external-protocol-service;1'].getService(Ci.nsIExternalProtocolService)
                .loadURI(uri,view.contentPrincipal,null,view.browsingContext,false,true)
        }
        Services.mm.addMessageListener('WebToAppDesktop',command)
        window.addEventListener('unload',()=>Services.mm.removeMessageListener('WebToAppDesktop',command),{once:true})
    }
    if (options.menuKey) {
        const menu = message => {
            if (message.target !== view || view.currentURI.prePath !== entry.origin ||
                message.data.key !== options.menuKey) return
            if (message.data.action === 'exit') window.close()
            if (message.data.action === 'clear') {
                const flags = Ci.nsIClearDataService.CLEAR_COOKIES | Ci.nsIClearDataService.CLEAR_DOM_STORAGES |
                    Ci.nsIClearDataService.CLEAR_NETWORK_CACHE | Ci.nsIClearDataService.CLEAR_IMAGE_CACHE
                Services.clearData.deleteDataFromPrincipal(view.contentPrincipal, true, flags, failed => {
                    if (failed) console.error('WebToApp clear data', failed)
                })
            }
        }
        Services.mm.addMessageListener('WebToAppMenu', menu)
        window.addEventListener('unload', () => Services.mm.removeMessageListener('WebToAppMenu', menu), {once:true})
    }
    if (options.exchange) {
        const exchange=async message=>{
            const {data,request}=message.data
            if (message.target!==view || view.currentURI.prePath!==options.trusted || data.token!==options.desktopKey ||
                (data.op==='google' && Services.focus.activeWindow!==window)) return
            let result
            try {
                const response=await fetch(options.exchange.address,{method:'POST',redirect:'error',credentials:'omit',
                    headers:{Authorization:options.exchange.secret},body:JSON.stringify(data)})
                if (!response.ok) throw new Error('Desktop request failed')
                result={value:await response.json()}
            } catch (error) { result={error:String(error)} }
            if (view.currentURI?.prePath===options.trusted) view.messageManager.sendAsyncMessage('WebToAppReply',{request,...result})
        }
        view.messageManager.addMessageListener('WebToAppExchange',exchange)
        window.addEventListener('unload',()=>view.messageManager.removeMessageListener('WebToAppExchange',exchange),{once:true})
    }
    Services.ppmm.sharedData.set('webtoapp', {origin:options.trusted||entry.origin,desktopKey:options.desktopKey,menuKey:options.menuKey, scripts:options.scripts, blockPopups:options.blockPopups, downloads:options.downloads})
    Services.ppmm.sharedData.flush()
    await new Promise(resolve => {
        const ready = () => {
            view.messageManager.removeMessageListener("WebToAppReady", ready)
            resolve()
        }
        view.messageManager.addMessageListener("WebToAppReady", ready)
        const source = '(' + installPageHooks.toString() + ')()'
        Services.mm.loadFrameScript("data:application/javascript;charset=utf-8," + encodeURIComponent(source), true)
    })
    view.addEventListener('pagetitlechanged', () => {
        document.title = view.contentTitle ? options.name + ' — ' + view.contentTitle : options.name
    })
    const pageScale = () => options.viewportWidth && view.clientWidth
        ? Math.min(5, Math.max(.25, view.clientWidth / options.viewportWidth))
        : options.zoom / 10000
    const zoom = step => {
        view.fullZoom = step === 0 ? pageScale() : Math.min(5, Math.max(.25, view.fullZoom + step * .1))
    }
    window.addEventListener('keydown', event => {
        if (event.isComposing || event.defaultPrevented) return
        const key = event.key.toLowerCase()
        const command = event.ctrlKey || event.metaKey
        if (key === 'f11') window.fullScreen = !window.fullScreen
        else if (key === 'escape' && window.fullScreen) window.fullScreen = false
        else if (((event.altKey && key === 'arrowleft') || (event.metaKey && key === '[')) && view.canGoBack && (!options.back || view.currentURI.prePath!==(options.trusted||entry.origin))) view.goBack()
        else if (((event.altKey && key === 'arrowright') || (event.metaKey && key === ']')) && view.canGoForward) view.goForward()
        else if (key === 'f5' || (command && key === 'r')) {
            if (event.shiftKey || (event.ctrlKey && key === 'f5')) {
                view.reloadWithFlags(Ci.nsIWebNavigation.LOAD_FLAGS_BYPASS_CACHE)
            } else view.reload()
        } else if (command && key === 'w') window.close()
        else if (command && options.zoomEnabled && ['+','=','-','0'].includes(key)) zoom(key === '0' ? 0 : key === '-' ? -1 : 1)
        else return
        event.preventDefault()
    },true)
    if (options.fullscreen) window.fullScreen = true
    view.fullZoom = pageScale()
    if (options.viewportWidth) {
        let width = view.clientWidth
        const resize = new ResizeObserver(() => {
            if (!view.clientWidth || width === view.clientWidth) return
            width = view.clientWidth
            view.fullZoom = pageScale()
        })
        resize.observe(view)
        window.addEventListener('unload', () => resize.disconnect(), {once:true})
    }
    view.loadURI(Services.io.newURI(entry.href), {triggeringPrincipal:principal})
}, {once:true})
