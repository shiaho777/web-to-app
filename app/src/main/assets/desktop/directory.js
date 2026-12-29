function desktopDirectory(api, active) {
    'use strict'
    const pickHandle = window.showDirectoryPicker?.bind(window)
    const streams = new Set()
    const error = code => ({ok:false,error:code})
    const grant = () => state ? {ok:true,granted:true,grantId:state.id,name:state.name,writable:state.writable} : {ok:true,granted:false}
    let state, pending = false, generation = 0
    const valid = name => name && !/[\\/\0]/.test(name) && name!=='.' && name!=='..'
    const validPath = path => typeof path==='string' && path.split('/').every(valid)
    const join = (base,name) => base ? base+'/'+name : name
    function revoke(url) {
        if (streams.delete(url)) URL.revokeObjectURL(url)
    }
    function release() {
        generation++
        state=null
        for (const url of streams) revoke(url)
        return grant()
    }
    function index(tree,path,file=null) {
        if (!validPath(path)) throw new TypeError('BAD_PATH')
        if (tree.nodes.size>=100000) throw new RangeError('TOO_MANY_FILES')
        const name=path.split('/').pop()
        tree.nodes.set(path,{name,path,directory:!file,mime:file?.type || (file?'application/octet-stream':'inode/directory'),
            size:file?.size || 0,modified:Math.floor((file?.lastModified || 0)/1000),file})
    }
    async function scan(tree,handle,prefix='') {
        for await (const [name,item] of handle.entries()) {
            const path=join(prefix,name)
            index(tree,path,item.kind==='file'?await item.getFile():null)
            if (item.kind==='directory') await scan(tree,item,path)
        }
    }
    function selectFiles() {
        return new Promise((resolve,reject)=>{
            const input=document.createElement('input')
            input.type='file'
            input.multiple=true
            input.setAttribute('webkitdirectory','')
            input.onchange=()=>resolve(Array.from(input.files))
            input.oncancel=()=>reject(new DOMException('CANCELLED','AbortError'))
            input.click()
        })
    }
    async function pick({mode='readwrite'}={}) {
        if (!active()) return error('CALLER_NOT_ALLOWED')
        if (pending) return error('BUSY')
        pending=true
        const version=generation
        const tree={nodes:new Map(),writable:false}
        try {
            if (pickHandle) {
                const root=await pickHandle({mode})
                tree.root=root
                tree.name=root.name
                tree.writable=mode==='readwrite' && await root.queryPermission({mode})==='granted'
                await scan(tree,root)
            } else {
                const files=await selectFiles()
                if (!files.length) return error('CANCELLED')
                for (const file of files) {
                    const [base,...parts]=file.webkitRelativePath.split('/')
                    if (!parts.length || tree.name && tree.name!==base) return error('BAD_PATH')
                    tree.name=base
                    let path=''
                    for (const name of parts.slice(0,-1)) {
                        path=join(path,name)
                        if (!tree.nodes.has(path)) index(tree,path)
                    }
                    index(tree,parts.join('/'),file)
                }
            }
            if (version!==generation) return error('CANCELLED')
            release()
            tree.id='desktop-'+generation
            state=tree
            return grant()
        } catch (e) {
            return error(e.name==='AbortError'?'CANCELLED':e.name)
        } finally {
            pending=false
        }
    }
    function list(path='') {
        if (!state) return error('NO_GRANT')
        if (path && !state.nodes.get(path)?.directory) return error('NOT_A_DIRECTORY')
        const entries=[]
        for (const [key,entry] of state.nodes) {
            if (join(path,entry.name)!==key) continue
            const {file,...item}=entry
            entries.push(item)
        }
        return {ok:true,path,entries,truncated:false}
    }
    function resolve(path) {
        const file=state?.nodes.get(path)?.file
        if (!file) throw new DOMException('NOT_FOUND','NotFoundError')
        return file
    }
    function openUrl(path) {
        const url=URL.createObjectURL(resolve(path))
        streams.add(url)
        return url
    }
    async function modify(path,data,remove) {
        if (!state?.writable) return error(state?'READ_ONLY':'NO_GRANT')
        if (!validPath(path)) return error('BAD_PATH')
        const tree=state
        let dir=tree.root, prefix=''
        const parts=path.split('/'), name=parts.pop()
        try {
            for (const part of parts) {
                if (tree!==state) return error('NO_GRANT')
                dir=await dir.getDirectoryHandle(part,{create:!remove})
                prefix=join(prefix,part)
                if (!tree.nodes.has(prefix)) index(tree,prefix)
            }
            if (tree!==state) return error('NO_GRANT')
            if (remove) {
                await dir.removeEntry(name)
                tree.nodes.delete(path)
                return {ok:true}
            }
            const handle=await dir.getFileHandle(name,{create:true})
            const writer=await handle.createWritable()
            try {
                if (tree!==state) throw new DOMException('NO_GRANT','AbortError')
                await writer.write(data)
                await writer.close()
            } catch (failure) {
                await writer.abort()
                throw failure
            }
            const file=await handle.getFile()
            index(tree,path,file)
            return {ok:true,size:file.size}
        } catch (failure) { return error(failure.name) }
    }
    const directory=Object.freeze({info:grant,pick,release,list,openUrl,closeUrl:revoke,
        read:async path=>new Uint8Array(await resolve(path).arrayBuffer()),
        write:(path,data)=>modify(path,data,false),remove:path=>modify(path,null,true)})
    Object.defineProperty(window,'WtaDirectory',{value:directory})
    api.directoryInfo=()=>JSON.stringify(grant())
    api.pickDirectory=id=>{
        if (!active() || pending) return JSON.stringify(error(pending?'BUSY':'CALLER_NOT_ALLOWED'))
        pick().then(result=>window.NativeBridgeDirectoryResult?.(id,result))
        return JSON.stringify({ok:true,pending:true})
    }
    api.releaseDirectory=()=>JSON.stringify(release())
    api.listDirectory=path=>JSON.stringify(list(path))
    api.openDirectoryFileUrl=api.openDirectoryReadUrl=path=>{
        try { return JSON.stringify({ok:true,url:openUrl(path)}) }
        catch { return JSON.stringify(error('NOT_FOUND')) }
    }
    api.releaseStreamUrl=revoke
    window.addEventListener('pagehide',e=>{if(!e.persisted) release()})
}
