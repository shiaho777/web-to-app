const assert = require('node:assert/strict')
const vm = require('node:vm')
const source = require('node:fs').readFileSync(process.argv[2], 'utf8')
const { File } = require('node:buffer')

function page(options = {}) {
  const info = { ok: true, granted: true, grantId: 'one', name: 'Backups', writable: true }
  const files = new Map()
  const requests = []
  const NativeBridge = {
    directoryInfo: () => JSON.stringify(info),
    pickDirectory(id) {
      requests.push(id)
      return JSON.stringify({ ok: true, pending: true })
    },
    directoryHandleEntry(id, path, directory, create) {
      assert.equal(id, info.grantId)
      if (!files.has(path) && create) files.set(path, directory ? null : Buffer.alloc(0))
      return JSON.stringify(files.has(path) ? { ok: true, type: 'application/json', lastModified: 123 } :
        { ok: false, error: 'NOT_FOUND' })
    },
    writeDirectoryHandleChunk(id, path, data, append) {
      assert.equal(id, info.grantId)
      const bytes = Buffer.from(data, 'base64')
      assert(bytes.length <= 192 * 1024)
      files.set(path, append ? Buffer.concat([files.get(path), bytes]) : bytes)
      return '{"ok":true}'
    },
    readDirectoryFile(path) {
      const data = files.get(path)
      return JSON.stringify({ok:true, data:data.toString('base64'), length:data.length, size:data.length, eof:true})
    },
    listDirectory() {
      return JSON.stringify({ok:true, entries:[{name:'nested',directory:true},{name:'a.json',directory:false}]})
    }
  }
  const ctx = {NativeBridge, File, Blob, DOMException, WritableStream, Uint8Array, ArrayBuffer,
    btoa, atob, navigator:{userActivation:{isActive:true}}, isSecureContext:true, ...options}
  ctx.window = ctx
  if (!options.top) ctx.top = ctx
  vm.runInNewContext(source, ctx)
  return {ctx, requests, files, info}
}

async function run() {
  const native = () => {}
  assert.equal(page({showDirectoryPicker:native}).ctx.showDirectoryPicker, native)
  assert.equal(page({top:{}}).ctx.showDirectoryPicker, undefined)
  assert.equal(page({isSecureContext:false}).ctx.showDirectoryPicker, undefined)
  const {ctx, requests, files, info} = page()
  ctx.navigator.userActivation.isActive = false
  await assert.rejects(ctx.showDirectoryPicker(), {name:'SecurityError'})
  ctx.navigator.userActivation.isActive = true
  assert.equal(requests.length, 0)
  const cancelled = ctx.showDirectoryPicker()
  await assert.rejects(ctx.showDirectoryPicker(), {name:'InvalidStateError'})
  ctx.NativeBridgeDirectoryResult(requests.shift(), {ok:false, error:'CANCELLED'})
  await assert.rejects(cancelled, {name:'AbortError'})
  const picked = ctx.showDirectoryPicker({mode:'readwrite'})
  ctx.NativeBridgeDirectoryResult(requests.shift(), info)
  const dir = await picked
  assert.equal(ctx.NativeBridgeDirectoryResult, undefined)
  assert.equal(dir.kind,'directory')
  assert.equal(await dir.queryPermission({mode:'readwrite'}),'granted')
  for (const bad of ['','..','.','a/b','a\\b','a\0b']) {
    await assert.rejects(dir.getFileHandle(bad,{create:true}),{name:'TypeError'})
  }
  await assert.rejects(dir.getFileHandle('missing'),{name:'NotFoundError'})
  const nested = await dir.getDirectoryHandle('nested',{create:true})
  const file = await nested.getFileHandle('a.json',{create:true})
  const path = 'nested/a.json'
  const writer = await file.createWritable()
  await writer.write('hello')
  await writer.write(new Blob([' 世界']))
  await writer.write(new Uint8Array([33]))
  assert.equal(files.get(path).length,0)
  await writer.close()
  assert.equal(await (await file.getFile()).text(),'hello 世界!')
  const aborted = await file.createWritable()
  await aborted.write('lost')
  await aborted.abort()
  assert.equal(files.get(path).toString(),'hello 世界!')
  const patch = await file.createWritable({keepExistingData:true})
  await patch.seek(1)
  await patch.write('a')
  await patch.truncate(5)
  await patch.close()
  assert.equal(files.get(path).toString(),'hallo')
  const items = []
  for await (const [name, handle] of dir) items.push([name,handle.kind])
  assert.deepEqual(items,[['nested','directory'],['a.json','file']])
  const large = 'x'.repeat(460000)
  const first = await file.createWritable()
  const last = await file.createWritable()
  await first.write(large)
  await last.write(large + 'end')
  await Promise.all([first.close(), last.close()])
  assert.equal(files.get(path).toString(),large+'end')
  const empty = await file.createWritable()
  await empty.close()
  assert.equal(files.get(path).length,0)
  assert.equal(await dir.isSameEntry(await ctx.WtaDirectory.restoreHandle()),true)
  info.writable = false
  assert.equal(await dir.requestPermission({mode:'readwrite'}),'denied')
  await assert.rejects(file.createWritable(),{name:'NotAllowedError'})
  info.writable = true
  const stale = await file.createWritable()
  await stale.write('wrong destination')
  info.grantId = 'two'
  await assert.rejects(stale.close(),{name:'NotAllowedError'})
  assert.equal(await dir.queryPermission(),'denied')
  assert.equal(files.get(path).length,0)
}

run().catch(e => { console.error(e); process.exitCode = 1 })
