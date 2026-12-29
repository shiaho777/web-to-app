function desktopInbox(config,toast,failed,exchange) {
    'use strict'
    const entries=new Map()
    const pickers=new WeakSet()
    const listeners=new Set()
    const events=config.mode!=='FILE_CHOOSER_PREFILL'
    const chooser=config.mode!=='JS_EVENT'
    const ask=window.confirm.bind(window)
    const matches=(file,types)=>types.some(raw=>{
        const rule=raw.trim().toLowerCase()
        if (!rule) return false
        if (rule==='*/*') return true
        if (rule.startsWith('.')) return file.name.toLowerCase().endsWith(rule)
        return rule.endsWith('/*') ? file.type.startsWith(rule.slice(0,-1)) : file.type===rule
    })
    const allowed=file=>config.images && file.type.startsWith('image/') ||
        matches(file,config.types) || file.name.includes('.') && config.extensions.includes(file.name.split('.').pop().toLowerCase())
    const encode=file=>new Promise((resolve,reject)=>{
        const reader=new FileReader()
        reader.onload=()=>resolve(reader.result)
        reader.onerror=()=>reject(reader.error)
        reader.readAsDataURL(file)
    })
    function expire(id) {
        const entry=entries.get(id)
        if (!entry) return
        if (entry.url) URL.revokeObjectURL(entry.url)
        entries.delete(id)
    }
    function pending() {
        const now=Date.now()
        for (const [id,entry] of entries) if (now-entry.item.receivedAt>=config.ttl) expire(id)
        return [...entries.values()].filter(value=>!value.used)
    }
    function consume(ids) {
        for (const value of [].concat(ids)) {
            const entry=entries.get(value?.id??value)
            if (entry) entry.used=true
        }
    }
    const peek=()=>pending().filter(entry=>entry.visible).map(entry=>entry.item)
    const readBlob=async id=>{
        pending()
        const entry=entries.get(id)
        if (!entry || entry.item.kind!=='file') throw new Error('Missing shared file')
        return entry.file
    }
    const readDataUrl=async id=>encode(await readBlob(id))
    if (events) window.WTAShareInbox=Object.freeze({
        __wta__:true,version:2,peek,consume,readBlob,readDataUrl,
        take(){const items=peek();consume(items);return items},
        clear(){for (const entry of entries.values()) entry.visible=false},
        onShare(fn){
            if (typeof fn!=='function') return ()=>{}
            listeners.add(fn)
            return ()=>listeners.delete(fn)
        }
    })
    async function receive(files,text,confirmed=false) {
        pending()
        const batch=[]
        if (text) files.push(new File([text],'shared.txt',{type:'text/plain'}))
        for (const file of files.slice(0,config.limit)) {
            if (file.size>config.maxFile || batch.reduce((sum,item)=>sum+item.size,0)+file.size>config.total) {
                failed(new RangeError(file.name))
                continue
            }
            const id=Array.from(crypto.getRandomValues(new Uint8Array(16)),n=>n.toString(16).padStart(2,'0')).join('')
            const item={id,kind:text?'text':'file',type:text?'text':file.type.startsWith('image/')?'image':'file',
                mimeType:file.type||'application/octet-stream',size:file.size,name:file.name,receivedAt:Date.now()}
            if (text) Object.assign(item,{text,inline:true})
            else if (events) {
                item.inline=file.size<=config.inline
                if (item.inline) item.dataUrl=await encode(file)
                item.fileUrl=URL.createObjectURL(file)
                item.readBlob=()=>readBlob(id)
                item.readDataUrl=()=>readDataUrl(id)
            }
            while (entries.size>=config.limit || [...entries.values()].reduce((n,e)=>n+e.file.size,file.size)>config.total) {
                expire(entries.keys().next().value)
            }
            entries.set(id,{item:Object.freeze(item),file,visible:events,used:false,confirmed,url:item.fileUrl})
            setTimeout(()=>expire(id),config.ttl)
            batch.push(item)
        }
        if (!batch.length) return
        if (config.notice) toast(config.notice)
        if (!events) return
        for (const target of [window,document]) target.dispatchEvent(new CustomEvent('wta:share',{detail:{items:batch.slice()}}))
        for (const fn of listeners) Promise.resolve().then(()=>fn(batch.slice())).catch(failed)
    }
    const editing=e=>e.target?.isContentEditable || e.target?.closest?.('input,textarea,[role=textbox]')
    let chain=Promise.resolve()
    if (config.system) {
        let processing=false
        async function collect() {
            if (processing || document.hidden || !document.hasFocus()) return
            processing=true
            try {
                while (!document.hidden && document.hasFocus()) {
                    const item=await exchange('next')
                    if (!item) return
                    if (!config.prompt || ask(config.openAsk+'\n'+item.name)) {
                        const parts=[]
                        let offset=0
                        while (offset<item.size) {
                            const data=atob(await exchange('read',{id:item.id,offset}))
                            if (!data.length || data.length+offset>item.size) throw new Error('File transfer failed')
                            parts.push(Uint8Array.from(data,c=>c.charCodeAt(0)))
                            offset+=data.length
                        }
                        const file=new File(parts,item.name,{type:item.type})
                        chain=chain.then(()=>receive([file],'',config.prompt))
                        await chain
                    }
                    await exchange('done',{id:item.id})
                }
            } catch (error) {
                chain=Promise.resolve()
                failed(error)
                clearInterval(timer)
            } finally { processing=false }
        }
        const timer=setInterval(collect,2000)
        addEventListener('focus',collect)
        addEventListener('load',collect,{once:true})
        addEventListener('pagehide',()=>clearInterval(timer),{once:true})
    }
    function incoming(e) {
        if (!e.isTrusted || e.defaultPrevented || editing(e)) return
        const data=e.dataTransfer||e.clipboardData
        if (!data) return
        const files=Array.from(data.files).filter(allowed)
        const text=!data.files.length && config.text ? data.getData('text/plain').slice(0,config.maxText) : ''
        if (!files.length && !text) return
        e.preventDefault()
        chain=chain.then(()=>receive(files,text)).catch(failed)
    }
    addEventListener('dragover',e=>{
        if (!editing(e) && (e.dataTransfer.types.includes('Files') || config.text && e.dataTransfer.types.includes('text/plain'))) e.preventDefault()
    })
    addEventListener('drop',incoming)
    addEventListener('paste',incoming)
    if (config.extensions.length) addEventListener('keydown',e=>{
        if (!e.isTrusted || e.defaultPrevented || !(e.ctrlKey||e.metaKey) || e.altKey || e.key.toLowerCase()!=='o') return
        e.preventDefault()
        const input=document.createElement('input')
        input.type='file'
        pickers.add(input)
        input.multiple=true
        input.accept=config.extensions.map(ext=>'.'+ext).concat(config.types).join(',')
        input.onchange=()=>{chain=chain.then(()=>receive(Array.from(input.files).filter(allowed),'')).catch(failed)}
        input.click()
    })
    if (chooser) addEventListener('click',e=>{
        const input=e.target
        if (!(input instanceof HTMLInputElement) || pickers.has(input) || input.type!=='file' || input.disabled || input.webkitdirectory || input.hasAttribute('capture') ||
            e.defaultPrevented || !navigator.userActivation?.isActive || typeof DataTransfer!=='function') return
        const items=pending().filter(entry=>!input.accept || matches(entry.file,input.accept.split(',')))
        if (!items.length) return
        const chosen=input.multiple?items:items.slice(-1)
        const unconfirmed=chosen.filter(entry=>!entry.confirmed)
        if (config.prompt && unconfirmed.length && !ask(config.ask+'\n'+unconfirmed.map(entry=>entry.file.name).join('\n'))) return
        const data=new DataTransfer()
        for (const entry of chosen) data.items.add(entry.file)
        input.files=data.files
        e.preventDefault()
        consume(chosen.map(entry=>entry.item))
        for (const type of ['input','change']) input.dispatchEvent(new Event(type,{bubbles:true}))
    },true)
}
