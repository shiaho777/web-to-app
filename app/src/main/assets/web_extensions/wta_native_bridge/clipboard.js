(async function() {
    if (window.top !== window || !window.wrappedJSObject || typeof exportFunction !== 'function') return
    function prepare() {
        const clipboard = navigator.clipboard
        const pending = []
        if (clipboard && !window.__webtoapp_clipboard_polyfill__) {
            for (const method of ['writeText', 'write']) {
                let target = clipboard[method]
                if (typeof target !== 'function') continue
                const descriptor = Object.getOwnPropertyDescriptor(clipboard, method)
                if (descriptor && !descriptor.configurable) continue
                const forward = (...args) => target.apply(clipboard, args)
                Object.defineProperty(clipboard, method, {configurable:true, writable:true, value:forward})
                pending.push(() => {
                    if (clipboard[method] !== forward) return
                    if (descriptor) Object.defineProperty(clipboard, method, descriptor)
                    else delete clipboard[method]
                    return () => { target = clipboard[method] }
                })
            }
        }
        return (install, send) => {
            const captured = pending.map(restore => restore())
            if (!install) return
            install(text => new Promise(resolve => send(text, resolve)))
            for (const update of captured) if (update) update()
        }
    }
    const send = async payload => JSON.parse(String(await browser.runtime.sendNativeMessage('wta_native_bridge', JSON.stringify(payload))))
    let finish
    try {
        const page = window.wrappedJSObject
        finish = page.eval('(' + prepare.toString() + ')')()
        const {script} = await send({op: 'clipboardOptions'})
        if (!script) return
        const install = page.eval('(' + script + ')')
        let until = 0
        function remember(event) {
            if (event.isTrusted && !document.hidden) until = performance.now() + 10000
        }
        for (const type of ['click', 'pointerup', 'keydown']) window.addEventListener(type, remember, true)
        window.addEventListener('pagehide', () => { until = 0 }, true)
        document.addEventListener('visibilitychange', () => { until = 0 }, true)
        const write = exportFunction((text, done) => {
            if (typeof text !== 'string' || document.hidden || performance.now() >= until) return done(false)
            until = 0
            send({op: 'clipboardWrite', text}).then(result => done(result.ok === true), error => {
                console.warn('WebToApp clipboard write failed', error)
                done(false)
            })
        }, window)
        finish(install, write)
        finish = null
    } catch (error) {
        console.debug('WebToApp clipboard unavailable', error)
    } finally {
        if (finish) finish()
    }
})()
