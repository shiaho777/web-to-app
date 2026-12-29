function webToAppPage(settings, moduleScripts, installServices) {
    'use strict'
    const {controls, announcement} = settings
    const storage = kind => {
        if (!settings.domStorage) return null
        try {
            return window[kind]
        } catch (error) {
            if (error.name !== 'SecurityError') throw error
            return null
        }
    }
    const session = storage('sessionStorage')
    const persistent = storage('localStorage')
    const log = []
    let consoleText
    if (controls?.console) {
        for (const level of ['log', 'info', 'warn', 'error']) {
            const original = console[level]
            console[level] = function(...args) {
                const result = Reflect.apply(original, this, args)
                const line = args.map(value => typeof value === 'object' && value !== null ? '[object]' : String(value)).join(' ')
                log.push(level + '  ' + line.slice(0, 2048))
                if (log.length > 100) log.shift()
                if (consoleText) consoleText.textContent = log.join('\n')
                return result
            }
        }
    }
    if (settings.blockPopups) {
        const open=window.open.bind(window)
        window.open=(url,target,features)=>['_self','_parent','_top'].includes(String(target).toLowerCase())
            ? open(url,target,features) : null
    }
    if (!settings.downloads || settings.blockPopups) {
        document.addEventListener('click', event => {
            const link = event.target.closest?.('a')
            if (!link) return
            if ((!settings.downloads && link.hasAttribute('download')) ||
                (settings.blockPopups && link.target === '_blank')) event.preventDefault()
        }, true)
    }
    let reconcilePrivacy = () => {}
    const actions = []
    const modules = settings.modules || []
    const matches = rule => {
        if (rule.pattern === '*' || rule.pattern === '<all_urls>') return true
        if (rule.regex) return new RegExp(rule.pattern).test(location.href)
        const pattern = rule.pattern.split('*').map(s => s.replace(/[.*+?^$<>(){}|[\]\\]/g, '\\$&')).join('.*')
        return new RegExp('^' + pattern + '$','i').test(location.href)
    }
    const addStyle = css => {
        const style = document.createElement('style')
        style.textContent = css
        const append = () => (document.head || document.documentElement).append(style)
        if (document.documentElement) append()
        else document.addEventListener('DOMContentLoaded',append,{once:true})
        return style
    }
    const createFind = () => {
        let query = '', ranges = [], current = -1, selection, style
        const registry = window.CSS?.highlights
        const collect = value => {
            const matches = []
            if (!value || !document.body) return matches
            const literal = value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
            const pattern = new RegExp(literal, 'giu')
            let text = '', nodes = []
            const flush = () => {
                let first = 0, last = 0
                for (const hit of text.matchAll(pattern)) {
                    const end = hit.index + hit[0].length
                    while (nodes[first].end <= hit.index) first++
                    last = Math.max(last, first)
                    while (nodes[last].end < end) last++
                    const range = document.createRange()
                    range.setStart(nodes[first].node, hit.index - nodes[first].start)
                    range.setEnd(nodes[last].node, end - nodes[last].start)
                    if (range.getClientRects().length) matches.push(range)
                }
                text = ''
                nodes = []
            }
            const visit = element => {
                if (element.matches('script,style,noscript,template,input,textarea,select,iframe,dialog,#wta-extensions,[inert]')) return
                const css = getComputedStyle(element)
                if (css.display === 'none' || css.contentVisibility === 'hidden' || css.opacity === '0') return
                const boundary = element.tagName === 'BR' || !['contents','inline'].includes(css.display)
                if (boundary && text) flush()
                for (const node of element.childNodes) {
                    if (node.nodeType === Node.ELEMENT_NODE) visit(node)
                    else if (node.nodeType === Node.TEXT_NODE && node.length && css.visibility === 'visible') {
                        nodes.push({node, start:text.length, end:text.length + node.length})
                        text += node.data
                    }
                }
                if (boundary && text) flush()
            }
            visit(document.body)
            if (text) flush()
            return matches
        }
        const update = (value, direction = 0) => {
            const next = String(value || '').trim().slice(0,200)
            if (selection && getSelection()?.containsNode(selection.startContainer, true)) getSelection().removeAllRanges()
            selection = null
            if (!direction || next !== query || !ranges.length || !ranges[current]?.startContainer.isConnected) {
                query = next
                ranges = collect(query)
                current = ranges.length ? 0 : -1
                registry?.delete('wta-matches')
                if (ranges.length && registry) {
                    if (!style) style = addStyle('::highlight(wta-matches){color:#1e2925;background:#ffe584}::highlight(wta-current){color:#fff;background:#aa4100}')
                    const all = new Highlight()
                    for (const range of ranges) all.add(range)
                    registry.set('wta-matches', all)
                }
            } else current = (current + direction + ranges.length) % ranges.length
            registry?.delete('wta-current')
            const range = ranges[current]
            if (range) {
                if (registry) {
                    const active = new Highlight(range)
                    active.priority = 1
                    registry.set('wta-current',active)
                } else {
                    selection = range
                    getSelection().removeAllRanges()
                    getSelection().addRange(range)
                }
                const rect = range.getBoundingClientRect()
                if (rect.top < 60 || rect.bottom > innerHeight || rect.left < 0 || rect.right > innerWidth) {
                    range.startContainer.parentElement.scrollIntoView({block:'center',inline:'nearest'})
                    const after = range.getBoundingClientRect()
                    if (after.top < 60 || after.bottom > innerHeight) window.scrollBy(0,after.top - innerHeight/2)
                }
            }
            return {supported:true, doneCounting:true, query, displayIndex:current+1, numberOfMatches:ranges.length, found:!!range}
        }
        return {
            update,
            findInPage:value => JSON.stringify(update(value)),
            clearFindInPage:() => JSON.stringify(update('')),
            findNextInPage:forward => JSON.stringify(update(query,forward ? 1 : -1))
        }
    }
    const finder = createFind()
    const services = installServices?.(settings, finder, persistent, session)
    let openFind
    addEventListener('keydown', event => {
        if (!openFind || !(event.ctrlKey || event.metaKey) || event.altKey || event.shiftKey || event.key.toLowerCase() !== 'f') return
        event.preventDefault()
        openFind()
    },true)
    const runModule = (module,index) => {
        const includes = module.matches.filter(rule => !rule.exclude)
        if ((includes.length && !includes.some(matches)) || module.matches.some(rule => rule.exclude && matches(rule))) return
        if (module.css) addStyle(module.css)
        const prefix = 'wta:plugin:' + module.id + ':'
        const memory = new Map()
        const listeners = new Map()
        let listenerId = 0
        const notify = (key,before,after,remote=false) => {
            for (const entry of listeners.values()) {
                if (entry.key===key) entry.callback(key,before,after,remote)
            }
        }
        addEventListener('storage',event=>{
            if (!event.key?.startsWith(prefix)) return
            const parse = raw => {
                if (raw==null) return undefined
                try {return JSON.parse(raw)} catch(e) {if (e instanceof SyntaxError) return undefined;throw e}
            }
            notify(event.key.slice(prefix.length),parse(event.oldValue),parse(event.newValue),true)
        })
        const values = {
            get(key, initial) {
                const data = persistent?.getItem(prefix + key) ?? memory.get(key)
                if (data == null) return initial
                try {return JSON.parse(data)} catch (e) {if (e instanceof SyntaxError) return initial; throw e}
            },
            set(key, value) {
                const previous = values.get(key)
                const raw = JSON.stringify(value)
                if (persistent) persistent.setItem(prefix+key,raw)
                else memory.set(key,raw)
                notify(key,previous,value)
            },
            remove(key) {
                const previous=values.get(key)
                persistent?.removeItem(prefix+key)
                memory.delete(key)
                notify(key,previous,undefined)
            },
            all() {return Object.fromEntries(this.keys().map(k=>[k,this.get(k)]))},
            keys() {return persistent ? Object.keys(persistent).filter(k=>k.startsWith(prefix)).map(k=>k.slice(prefix.length)) : [...memory.keys()]}
        }
        const events = new Map()
        let receiver,frame,pending,badge=''
        const findBridge = module.id === 'builtin-find-in-page' ? finder : null
        const showPanel = () => {
            if (frame?.isConnected) {frame.focus();return}
            const box = document.createElement('dialog')
            box.style.cssText = 'width:min(460px,92vw);border:0;border-radius:18px;padding:14px;box-shadow:0 4px 40px #0003'
            const close = document.createElement('button')
            close.textContent = '×'
            close.style.cssText='float:right;cursor:pointer;border:none;background:transparent;font-size:22px'
            close.onclick=()=>box.close()
            frame=document.createElement('iframe')
            frame.sandbox='allow-scripts'
            frame.style.cssText='border:0;width:100%;height:min(520px,70vh)'
            if (findBridge) {
                box.style.cssText += ';position:fixed;inset:60px 16px auto auto;margin:0;width:min(350px,82vw);z-index:2147483646'
                frame.style.height = 'min(190px,60vh)'
                frame.tabIndex = 0
            }
            const bridge = '<script>window.hcjPanel={send:value=>parent.postMessage({type:"plugin",value},"*"),onMessage:f=>addEventListener("message",e=>{if(e.source===parent)f(e.data)})}<\/script>'
            frame.srcdoc = bridge + module.panel
            const forward = event => {
                if (!frame?.isConnected || event.source !== frame.contentWindow || event.data?.type !== 'plugin') return
                reconcilePrivacy()
                receiver?.(event.data.value)
            }
            addEventListener('message',forward)
            frame.onload=()=>{reconcilePrivacy();receiver?.({cmd:'init'});if(pending!==undefined)frame.contentWindow.postMessage(pending,'*')}
            box.onclose=()=>{
                removeEventListener('message',forward)
                if (findBridge) receiver?.({cmd:'clear'})
                box.remove()
                frame=null
                reconcilePrivacy()
            }
            box.append(close,frame)
            document.body.append(box)
            if (findBridge) box.show()
            else box.showModal()
        }
        const permits = permission => module.permissions?.includes(permission)
        const pageAction = (permission,action) => {
            if (module.id !== 'builtin-page-menu' || !settings.menuKey || !permits(permission)) return false
            if (!navigator.userActivation?.isActive) return false
            if (window.__TAURI_INTERNALS__?.invoke) {
                window.__TAURI_INTERNALS__.invoke('page_action',{token:settings.menuKey,action}).catch(console.error)
            } else {
                document.dispatchEvent(new CustomEvent('webtoapp-'+settings.menuKey,{detail:action}))
            }
            return true
        }
        const address = value => {
            const url = new URL(value,location.href)
            if (!['https:','http:'].includes(url.protocol) || url.username || url.password) throw new TypeError('Invalid URL')
            return url
        }
        const download = (url,filename,headers) => {
            if (!settings.downloads || (!permits('DOWNLOAD') && module.id!=='builtin-media-downloader')) return false
            const report=()=>hcj.panel.send({notice:'failed'})
            const started=services.download(address(url),filename,headers,report)
            if (!started) report()
            return started
        }
        const mediaBridge = module.id === 'builtin-media-downloader' && settings.downloads ?
            Object.freeze({downloadAudio:download,downloadVideo:download,downloadWithHeaders:download}) : undefined
        const fetchResource = async (url,options={}) => {
            if (!permits('FETCH')) throw new DOMException('FETCH','NotAllowedError')
            const method=String(options.method || 'GET').toUpperCase()
            const headers=new Headers(options.headers)
            if (options.contentType) headers.set('Content-Type',options.contentType)
            const response=await fetch(address(url).href,{method,headers,body:['GET','HEAD'].includes(method)?undefined:options.body})
            const reader=response.body?.getReader()
            const chunks=[]
            let length=0,truncated=false
            const limit=8*1024*1024
            while (reader) {
                const {done,value}=await reader.read()
                if (done) break
                const chunk=value.subarray(0,limit-length)
                chunks.push(chunk)
                length+=chunk.byteLength
                if (value.byteLength>chunk.byteLength) {
                    truncated=true
                    await reader.cancel()
                    break
                }
            }
            const blob=new Blob(chunks)
            const binary=options.responseType==='base64'
            const body=binary?await new Promise((resolve,reject)=>{
                const converter=new FileReader()
                converter.onload=()=>resolve(converter.result.split(',')[1])
                converter.onerror=()=>reject(converter.error)
                converter.readAsDataURL(blob)
            }):await blob.text()
            return {status:response.status,statusText:response.statusText,headers:Object.fromEntries(response.headers),
                body,encoding:binary?'base64':'utf8',truncated}
        }
        const hcj = {
            fetch:fetchResource,download,addStyle,
            clearData:()=>pageAction('CLEAR_DATA','clear'),
            exitApp:()=>pageAction('EXIT_APP','exit'),
            notify:(title,body='')=>{
                if (!settings.desktop?.smart || !permits('NOTIFY')) return
                if (window.Notification?.permission==='granted') new Notification(String(title),{body:String(body),silent:!settings.desktop.smart.sound})
                else hcj.toast([title,body].filter(Boolean).join(' · '))
            },
            lang: navigator.language.split('-')[0],config:values,
            on:(name,handler)=>events.set(name,handler),
            badge:value=>{badge=String(value||'')},
            panel:{close:()=>frame?.closest('dialog')?.close(),onMessage:f=>{receiver=f},send:value=>{pending=value;frame?.contentWindow.postMessage(value,'*')}},
            toast:text=>{
                const notice=document.createElement('output')
                notice.textContent=String(text)
                notice.style.cssText='all:initial;position:fixed;bottom:84px;right:16px;max-width:70vw;z-index:2147483646;padding:12px 18px;background:#193631;color:white;border-radius:14px;font:14px system-ui'
                ;(document.body || document.documentElement).append(notice)
                setTimeout(()=>notice.remove(),3000)
            },
            share:(title,text,url)=>{
                if (!permits('SHARE')) return
                const data={title:String(title||''),text:String(text||'')}
                if (url) data.url=address(url).href
                return services.share(data)
            },
            openExternal:url=>services.external(address(url)),
            openUrl:url=>window.open(address(url).href,'_blank','noopener')
        }
        const register = (name,run) => {
            const entry={name,run}
            actions.push(entry)
            return entry
        }
        const unregister = entry => {
            const at=actions.indexOf(entry)
            if (at>=0) actions.splice(at,1)
        }
        const resource = name => module.resources[name]
        const resourceText = name => {
            const url=resource(name)
            if (!url?.startsWith('data:')) return undefined
            const comma=url.indexOf(',')
            const data=url.slice(comma+1)
            if (!url.slice(0,comma).includes(';base64')) return decodeURIComponent(data)
            return new TextDecoder().decode(Uint8Array.from(atob(data),char=>char.charCodeAt(0)))
        }
        const listen=(key,callback)=>{
            listeners.set(++listenerId,{key,callback})
            return listenerId
        }
        const unlisten=id=>listeners.delete(id)
        const info={script:{name:module.name,grant:module.grants}}
        const gm={
            info,getValue:values.get,setValue:values.set,deleteValue:values.remove,listValues:values.keys,
            addStyle,getResourceUrl:resource,getResourceURL:resource,getResourceText:resourceText,
            registerMenuCommand:register,unregisterMenuCommand:unregister,
            addValueChangeListener:listen,removeValueChangeListener:unlisten,
            setClipboard:text=>services.copy(String(text)),openInTab:hcj.openUrl,
            notification:details=>hcj.toast(details?.text??details)
        }
        moduleScripts[index].call(window,hcj,values.get,values.set,values.remove,values.keys,addStyle,resource,resourceText,register,gm,window,info,unregister,listen,unlisten,gm.setClipboard,gm.openInTab,gm.notification,findBridge || mediaBridge)
        if (events.has('navigate')) {
            let previous=location.href
            const check=()=>{
                if (previous===location.href) return
                previous=location.href
                events.get('navigate')(previous)
            }
            addEventListener('popstate',check)
            addEventListener('hashchange',check)
            for (const name of ['pushState','replaceState']) {
                const base=history[name]
                history[name]=function(...args) {
                    const result=base.apply(this,args)
                    queueMicrotask(check)
                    return result
                }
            }
        }
        if(events.has('action') || module.panel) {
            const action = {name:module.name,run:events.get('action')||showPanel,mark:()=>badge}
            if (findBridge) {
                openFind = showPanel
                actions.unshift(action)
            } else actions.push(action)
            if(module.panel && events.has('action')) register(module.name+'  ⚙',showPanel)
        }
    }
    modules.forEach((module,i)=>{
        const run=()=>{
            try {runModule(module,i)} catch(e) {console.error(module.name,e)}
        }
        if(module.runAt==='DOCUMENT_START')run()
        else if(module.runAt==='DOCUMENT_END')document.addEventListener('DOMContentLoaded',run,{once:true})
        else addEventListener('load',()=>setTimeout(run,200),{once:true})
    })
    if (modules.length) document.addEventListener('DOMContentLoaded',()=>{
        const host=document.createElement('div')
        host.id='wta-extensions'
        host.style.cssText='all:initial;position:fixed;right:16px;bottom:18px;z-index:2147483646'
        const shadow=host.attachShadow({mode:'closed'})
        const style=document.createElement('style')
        style.textContent='button{font:14px system-ui;cursor:pointer;display:block;text-align:start;color:#1e413a;border:0;padding:12px 16px;border-radius:12px;background:white}button:hover{background:#e7f2ef}section{position:absolute;right:0;bottom:54px;width:max-content;max-width:80vw;max-height:56vh;overflow:auto;border-radius:14px;box-shadow:0 5px 32px #0003;background:white;padding:6px}button#open{padding:0;width:44px;height:44px;text-align:center;font-size:23px;background:#194e46;color:white;border:1px solid #ffffff59;box-shadow:0 3px 9px #0002}'
        const open=document.createElement('button')
        open.id='open'
        open.textContent='⊞'
        open.title=settings.modulesTitle
        const menu=document.createElement('section')
        menu.hidden=true
        open.onclick=()=>{
            menu.hidden=!menu.hidden
            menu.replaceChildren()
            for (const action of actions) {
                const button=document.createElement('button')
                button.textContent=action.name+' '+(action.mark?.()||'')
                button.onclick=()=>{menu.hidden=true;action.run()}
                menu.append(button)
            }
            if (!actions.length) menu.textContent=modules.map(m=>m.name).join(' · ')
        }
        shadow.append(style,menu,open)
        document.documentElement.append(host)
    },{once:true})
    const paths = []
    const domains = new Set()
    const exceptions = new Set()
    const hidden = new Set()
    const visible = new Set()
    const includesHost = (host, suffix) => host === suffix || host.endsWith('.' + suffix)
    for (const raw of settings.filters || []) {
        const rule = raw.trim()
        if (!rule || /^[![]/.test(rule)) continue
        const hostsLine = /^(?:0\.0\.0\.0|127\.0\.0\.1|::)\s+([\w.-]+)/.exec(rule)
        if (hostsLine) {
            domains.add(hostsLine[1].toLowerCase())
            continue
        }
        const parsed = /^(@@)?(\|\||\|)?([^#$\s]+)(?:\$(.*))?$/.exec(rule)
        if (parsed) {
            const options = parsed[4]?.split(',') || []
            if (options.some(opt => !/^(?:~?(?:third-party|script|image|stylesheet|xmlhttprequest|media|subdocument|font|ping|websocket)|domain=.+)$/.test(opt))) continue
            const plain = parsed[3].replace(/\^$/, '')
            if (!options.length && /^[\w.-]+\.[\w-]+$/.test(plain) && parsed[2] !== '|') {
                (parsed[1] ? exceptions : domains).add(plain.toLowerCase())
                continue
            }
            if (parsed[3].length>512 || parsed[3].startsWith('/') && parsed[3].endsWith('/') || (parsed[3].match(/\*/g)||[]).length>4) continue
            const domain = options.find(v=>v.startsWith('domain='))?.slice(7).split('|') || []
            const included = domain.filter(h=>!h.startsWith('~'))
            if (included.length && !included.some(h=>includesHost(location.hostname,h))) continue
            if (domain.some(h=>h.startsWith('~') && includesHost(location.hostname,h.slice(1)))) continue
            const types = options.filter(v=>!v.startsWith('domain=') && !v.endsWith('third-party'))
            const prefix = parsed[2]==='||' ? '^https?://(?:[^/?#]*\\.)?' : parsed[2]==='|' ? '^' : ''
            const source = parsed[3].replace(/[.+?(){}|[\]\\]/g,'\\$&').replace(/\\\|$/,'$').replace(/\*+/g,'.*').replace(/\^/g,'(?:[^a-z0-9_.%-]|$)')
            paths.push({allow:!!parsed[1],pattern:new RegExp(prefix+source,'i'),options,types})
            continue
        }
        const style = /^([^#]*)(#@?#)(.+)$/.exec(rule)
        if (!style || style[3].includes('{') || style[3].includes('}')) continue
        const hosts = style[1].toLowerCase().split(',').filter(Boolean)
        const positive = hosts.filter(h => h[0] !== '~')
        if (hosts.some(h => h[0] === '~' && includesHost(location.hostname, h.slice(1)))) continue
        if (positive.length && !positive.some(h => includesHost(location.hostname, h))) continue
        if (CSS.supports('selector(' + style[3] + ')')) (style[2] === '##' ? hidden : visible).add(style[3])
    }
    const blocked = (input,kind='xmlhttprequest') => {
        let target
        try {target = new URL(String(input),location.href)} catch(e) {if (e instanceof TypeError) return false;throw e}
        if (!['http:','https:','ws:','wss:'].includes(target.protocol)) return false
        let deny = false
        let host = target.hostname
        const external=!includesHost(host,location.hostname) && !includesHost(location.hostname,host)
        while (host) {
            if (exceptions.has(host)) return false
            if (domains.has(host)) deny = true
            const dot = host.indexOf('.')
            if (dot < 0) break
            host = host.slice(dot + 1)
        }
        for (const rule of paths) {
            if (rule.options.includes(external?'~third-party':'third-party')) continue
            if (rule.types.includes('~'+kind)) continue
            if (rule.types.some(t=>!t.startsWith('~')) && !rule.types.includes(kind)) continue
            if (!rule.pattern.test(target.href)) continue
            if (rule.allow) return false
            deny=true
        }
        return deny
    }
    services?.installAssets?.(blocked)
    if (domains.size || paths.length) {
        if (navigator.sendBeacon) {
            const beacon=navigator.sendBeacon.bind(navigator)
            navigator.sendBeacon=(url,data)=>blocked(url,'ping') ? false : beacon(url,data)
        }
        for (const [key,type] of [['WebSocket','websocket'],['EventSource','xmlhttprequest']]) {
            if (!window[key]) continue
            window[key]=new Proxy(window[key],{
                construct(target,args,ctor){
                    if (blocked(args[0],type)) throw new DOMException('Blocked','NetworkError')
                    return Reflect.construct(target,args,ctor)
                }
            })
        }
        const assignments = [[HTMLImageElement,'src','image'],[HTMLScriptElement,'src','script'],[HTMLIFrameElement,'src','subdocument'],[HTMLMediaElement,'src','media'],[HTMLLinkElement,'href','stylesheet']]
        for(const [type,key,kind] of assignments) {
            const descriptor=Object.getOwnPropertyDescriptor(type.prototype,key)
            if (!descriptor?.configurable || !descriptor.set) continue
            Object.defineProperty(type.prototype,key,{...descriptor,set(value){
                if (!blocked(value,kind)) return descriptor.set.call(this,value)
                queueMicrotask(()=>this.dispatchEvent(new Event('error')))
            }})
        }
        const setAttribute=Element.prototype.setAttribute
        Element.prototype.setAttribute=function(name,value) {
            if (typeof name==='string') {
                const entry=assignments.find(([type,key])=>name.toLowerCase()===key && this instanceof type)
                if (entry && blocked(value,entry[2])) return
            }
            return setAttribute.call(this,name,value)
        }
    }

    if (!settings.cache || domains.size || paths.length) {
        const fetch = window.fetch.bind(window)
        window.fetch = (input, init) => {
            if (blocked(input instanceof Request ? input.url : input)) return Promise.reject(new TypeError('Blocked'))
            return fetch(input, settings.cache ? init : {...init, cache:'no-store'})
        }
        const open = XMLHttpRequest.prototype.open
        XMLHttpRequest.prototype.open = function(method, url, ...args) {
            if (blocked(url)) throw new DOMException('Blocked', 'NetworkError')
            return Reflect.apply(open, this, [method, url, ...args])
        }
    }
    if (settings.rememberScroll && session) {
        const pageKey = () => location.search || location.hash ? null : 'webtoapp:scroll:' + location.pathname
        let current = pageKey()
        let timer
        const stop = () => clearTimeout(timer)
        const save = () => {
            stop()
            if (!current) return
            try {
                session.setItem(current, String(scrollY))
            } catch (error) {
                if (error.name !== 'QuotaExceededError' && error.name !== 'SecurityError') throw error
            }
        }
        const restore = () => {
            stop()
            current = pageKey()
            if (!current) return
            let y
            try {
                y = Number(session.getItem(current))
            } catch (error) {
                if (error.name !== 'SecurityError') throw error
                return
            }
            if (!Number.isFinite(y) || y <= 0) return
            let attempts = 40
            const apply = () => {
                if (current !== pageKey() || scrollY > 0) return
                if (document.documentElement.scrollHeight < y + innerHeight && --attempts > 0) {
                    timer = setTimeout(apply, 100)
                } else scrollTo(0, y)
            }
            timer = setTimeout(apply, 0)
        }
        for (const event of ['pointerdown','touchstart','wheel','keydown']) {
            addEventListener(event, stop, {capture:true, passive:true})
        }
        addEventListener('pagehide', save)
        addEventListener('pageshow', event => {
            if (!event.persisted) restore()
        })
        for (const method of ['pushState','replaceState']) {
            const original = history[method]
            history[method] = function(...args) {
                const result = Reflect.apply(original, this, args)
                if (pageKey() !== current) {
                    save()
                    current = pageKey()
                }
                return result
            }
        }
        addEventListener('popstate', () => {
            if (current !== pageKey()) {
                save()
                restore()
            }
        })
        addEventListener('hashchange', () => {
            if (current !== pageKey()) current = pageKey()
        })
    }
    if (settings.swipe) {
        let start
        addEventListener('touchstart', event => {
            const point = event.touches[0]
            start = event.touches.length === 1 && scrollY <= 0 &&
                (settings.swipe === 'ANYWHERE' || point.clientY < 72) ? point : null
        }, {passive:true})
        addEventListener('touchend', event => {
            const end = event.changedTouches[0]
            if (start && scrollY <= 0 && end.clientY - start.clientY >= 105 &&
                Math.abs(end.clientX - start.clientX) < 50 && !event.defaultPrevented) location.reload()
            start = null
        }, {passive:true})
        addEventListener('touchcancel', () => { start = null })
    }
    document.addEventListener('DOMContentLoaded', () => {
        const root = document.documentElement
        if (settings.viewportWidth && !settings.nativeViewport) {
            const meta = document.querySelector('meta[name=viewport]') || document.createElement('meta')
            meta.name = 'viewport'
            meta.content = 'width=' + settings.viewportWidth
            if (!meta.parentNode) document.head.append(meta)
        }
        if (settings.textZoom && settings.textZoom !== 100) {
            const size = parseFloat(getComputedStyle(root).fontSize)
            root.style.setProperty('font-size', size * settings.textZoom / 100 + 'px', 'important')
        }
        if (hidden.size) {
            const style = document.createElement('style')
            style.textContent = [...hidden].filter(s => !visible.has(s)).map(s => s + '{display:none!important}').join('\n')
            document.head.append(style)
        }
        const [top, right, bottom, left] = settings.padding || [0,0,0,0]
        const bar = controls && Object.values(controls).some(Boolean)
        for (const [side, value] of Object.entries({top:top + (bar ? 60 : 0), right, bottom, left})) {
            if (value) root.style.setProperty('padding-' + side, 'calc(' + getComputedStyle(root).getPropertyValue('padding-' + side) + ' + ' + value + 'px)', 'important')
        }
        if (!bar && !announcement) return
        const host = document.createElement('div')
        host.style.cssText = 'all:initial;position:fixed;inset:0;pointer-events:none;z-index:2147483646'
        const shadow = host.attachShadow({mode:'closed'})
        root.append(host)
        function element(parent, tag, text) {
            const node = document.createElement(tag)
            if (text != null) node.textContent = text
            parent.append(node)
            return node
        }
        element(shadow, 'style', `
            :host {color-scheme:light dark}
            * {box-sizing:border-box;font:14px/1.5 system-ui;color:CanvasText}
            nav,section,dialog {pointer-events:auto;background:Canvas}
            nav {display:flex;align-items:center;gap:4px;height:60px;padding:6px 128px 6px 68px;border-bottom:1px solid #8885}
            nav div {flex:1;min-width:0}
            strong,small {display:block;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
            strong {font-weight:600}
            small {font-size:11px;opacity:.8}
            button {cursor:pointer;border:0;background:transparent;min-width:34px;padding:4px 8px;font-size:17px;border-radius:8px}
            button:hover {background:#8883}
            section {width:min(480px,95vw);margin-left:auto;padding:10px;box-shadow:0 3px 12px #0002}
            pre {max-height:40vh;overflow:auto;white-space:pre-wrap;font:12px monospace}
            dialog {width:min(420px,90vw);border:0;border-radius:18px;padding:24px;box-shadow:0 12px 36px #0003}
            dialog::backdrop {background:#0006}
            h2 {font-size:20px;font-weight:600;margin:0 0 10px}
            p {white-space:pre-wrap;overflow-wrap:anywhere}
            iframe {border:0;width:100%;max-height:45vh}
            footer {display:flex;align-items:center;justify-content:flex-end;gap:12px;margin-top:18px}
            footer button {background:Highlight;color:HighlightText;font-size:14px;padding:8px 16px}
        `)
        const lang = navigator.language.split('-')[0]
        const labels = ({
            zh:['返回','前进','刷新','查找','控制台','确认','不再显示'],
            ar:['رجوع','تقدم','تحديث','بحث','وحدة التحكم','تأكيد','عدم العرض مجددًا'],
            pt:['Voltar','Avançar','Recarregar','Localizar','Console','Confirmar','Não mostrar novamente'],
            es:['Atrás','Adelante','Recargar','Buscar','Consola','Confirmar','No volver a mostrar'],
            fr:['Retour','Suivant','Actualiser','Rechercher','Console','Confirmer','Ne plus afficher'],
            de:['Zurück','Vor','Neu laden','Suchen','Konsole','Bestätigen','Nicht mehr anzeigen'],
            ru:['Назад','Вперёд','Обновить','Найти','Консоль','Подтвердить','Больше не показывать'],
            ja:['戻る','進む','再読み込み','検索','コンソール','確認','次回から表示しない'],
            ko:['뒤로','앞으로','새로고침','찾기','콘솔','확인','다시 표시하지 않기']
        })[lang] || ['Back','Forward','Reload','Find','Console','Confirm','Do not show again']
        const button = (parent, text, index, action) => {
            const b = element(parent, 'button', text)
            b.title = labels[index]
            b.setAttribute('aria-label', b.title)
            b.onclick = action
            return b
        }
        if (bar) {
            const nav = element(shadow, 'nav')
            if (controls.back) button(nav, '←', 0, () => services.back())
            if (controls.forward) button(nav, '→', 1, () => history.forward())
            if (controls.refresh) button(nav, '↻', 2, () => location.reload())
            const info = element(nav, 'div')
            const title = controls.title && element(info, 'strong')
            const url = controls.url && element(info, 'small')
            const update = () => {
                if (title) title.textContent = document.title
                if (url) url.textContent = (location.origin === 'null' ? location.protocol + '//' + location.host : location.origin) + location.pathname
            }
            update()
            new MutationObserver(update).observe(document.head, {subtree:true, childList:true, characterData:true})
            for (const method of ['pushState', 'replaceState']) {
                const original = history[method]
                history[method] = function(...args) {
                    const result = Reflect.apply(original, this, args)
                    update()
                    return result
                }
            }
            addEventListener('popstate', update)
            const panel = element(shadow, 'section')
            panel.hidden = true
            const toggle = key => {
                if (panel.dataset.key === 'find') finder.update('')
                panel.hidden = !panel.hidden && panel.dataset.key === key
                panel.dataset.key = key
                panel.replaceChildren()
                consoleText = null
                return !panel.hidden
            }
            if (controls.find) {
                const showFind = () => {
                    if (!panel.hidden && panel.dataset.key === 'find') {
                        panel.querySelector('input').select()
                        return
                    }
                    toggle('find')
                    const input = element(panel, 'input')
                    input.type = 'search'
                    input.maxLength = 200
                    input.placeholder = labels[3]
                    const count = element(panel, 'output')
                    const search = direction => {
                        const result = finder.update(input.value, direction)
                        count.textContent = result.query ? result.displayIndex + ' / ' + result.numberOfMatches : ''
                    }
                    input.oninput = e => { if (!e.isComposing) search(0) }
                    input.onkeydown = e => {
                        if (e.isComposing) return
                        if (e.key === 'Enter') search(e.shiftKey ? -1 : 1)
                        if (e.key === 'Escape') toggle('find')
                    }
                    button(panel, '↑', 0, () => search(-1))
                    button(panel, '↓', 1, () => search(1))
                    input.focus()
                }
                if (!openFind) openFind = showFind
                button(nav, '⌕', 3, () => {
                    if (!panel.hidden && panel.dataset.key === 'find') toggle('find')
                    else openFind()
                })
            }
            if (controls.console) button(nav, '›_', 4, () => {
                if (toggle('console')) consoleText = element(panel, 'pre', log.join('\n'))
            })
        }
        if (!announcement) return
        const note = announcement
        const key = 'webtoapp:notice:' + note.version
        const show = () => {
            if (settings.splashPending) {
                settings.splashPending.then(show)
                return
            }
            if (shadow.querySelector('dialog') || persistent?.getItem(key) === 'dismissed') return
            const dialog = element(shadow, 'dialog')
            const theme = {
                DARK:['#172625','#edf6f2','#97ddc1'], NEON:['#17162b','#eeedff','#78f8ec'],
                CUTE:['#fff0f5','#5c3142','#b32a6b'], ELEGANT:['#f9f7f2','#443526','#925d2d'],
                FESTIVE:['#fff1dd','#641514','#a12117'], GRADIENT:['linear-gradient(135deg,#daf5e8,#dfe9ff)','#123532','#15566e'],
                GLASSMORPHISM:['#ffffffeb','#193938','#107269'], XIAOHONGSHU:['#fff','#222','#db2649']
            }[note.template]
            if (theme) {
                dialog.style.background = theme[0]
                dialog.style.color = theme[1]
                dialog.style.borderTop = '5px solid ' + theme[2]
            }
            if (note.showIcon && note.icon) {
                const icon = element(dialog, 'img')
                icon.src = note.icon
                icon.alt = ''
                icon.style.cssText = 'width:48px;height:48px;border-radius:14px;object-fit:cover'
            }
            element(dialog, 'h2', note.title)
            if (note.html) {
                const frame = element(dialog, 'iframe')
                frame.setAttribute('sandbox','')
                frame.srcdoc = '<meta http-equiv="Content-Security-Policy" content="default-src \'none\'; style-src \'unsafe-inline\'; img-src data:">' + note.content
            } else element(dialog, 'p', note.content)
            if (note.url) element(dialog, 'a', note.linkText || note.url).href = note.url
            const footer = element(dialog, 'footer')
            let never
            if (note.allowNever && !note.once && persistent) {
                const label = element(footer, 'label')
                never = element(label, 'input')
                never.type = 'checkbox'
                label.append(labels[6])
            }
            button(footer, labels[5], 5, () => dialog.close())
            dialog.oncancel = e => { if (note.required) e.preventDefault() }
            dialog.onclose = () => {
                dialog.remove()
                session?.setItem(key, 'seen')
                if (note.once || never?.checked) persistent?.setItem(key, 'dismissed')
            }
            dialog.showModal()
        }
        if ((note.launch || (note.minutes && note.includeLaunch)) && !session?.getItem(key)) show()
        if (note.offline) {
            if (!navigator.onLine) show()
            addEventListener('offline', show)
        }
        if (note.minutes) setInterval(show, note.minutes * 60000)
    }, {once:true})
}
