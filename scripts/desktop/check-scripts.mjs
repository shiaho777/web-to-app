import assert from 'node:assert/strict'
import {readFileSync, readdirSync} from 'node:fs'
import {join} from 'node:path'
import {Script, runInNewContext} from 'node:vm'

const assets = 'app/src/main/assets/desktop'
const fixtures = 'app/build/desktop-fixtures'
const read = file => readFileSync(file,'utf8')
const files = readdirSync(assets,{recursive:true}).filter(file=>file.endsWith('.js'))
for (const file of files) new Script(read(join(assets,file)),{filename:file})
for (const file of readdirSync('desktop-shell/src').filter(name=>/\.c?js$/.test(name))) {
    new Script(read(join('desktop-shell/src',file)),{filename:file})
}
console.log('Parsed',files.length,'desktop scripts and the launcher scripts')

const combined = read(join(fixtures,'combined.js'))
new Script(combined,{filename:'combined.js'})
for (const file of files.filter(file=>!file.startsWith('gecko'))) {
    assert.ok(combined.includes(read(join(assets,file))), 'Missing desktop asset in combined bootstrap: '+file)
}
const ready = read(join(assets,'ready.js'))
for (const state of ['loading','interactive','complete']) {
    const doc = new EventTarget()
    const win = new EventTarget()
    doc.readyState=state
    const start = runInNewContext('('+ready+')',{window:win,document:doc,queueMicrotask})
    let content = 0, idle = 0
    start(()=>content++)
    start(()=>idle++,true)
    await Promise.resolve()
    assert.equal(content,state==='loading'?0:1)
    assert.equal(idle,state==='complete'?1:0)
    for (let i=0;i<2;i++) {
        doc.dispatchEvent(new Event('DOMContentLoaded'))
        win.dispatchEvent(new Event('load'))
    }
    assert.equal(content,1)
    assert.equal(idle,1)
}

for (const engine of ['system','gecko']) {
    const dir = join(fixtures,engine)
    for (const name of readdirSync(dir)) {
        const project = JSON.parse(read(join(dir,name,'config.json')))
        assert.equal(project.gecko,engine==='gecko')
        const script = '('+project.bootstrap+')('+JSON.stringify(project.page)+');'
        new Script(script,{filename:engine+'/'+name+'.js'})
        if (project.gecko) {
            new Script(read(join(dir,name,'prefs.js'))+read(join(assets,'gecko/chrome/main.js')))
        }
    }
    console.log(engine,readdirSync(dir).length,'assembled projects')
}
