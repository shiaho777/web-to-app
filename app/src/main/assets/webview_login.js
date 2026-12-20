(function (bridge, token) {
    if (window !== window.top || !window.isSecureContext || location.protocol !== 'https:' || !bridge) return
    const send = bridge.postMessage.bind(bridge)
    const write = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set
    const parse = JSON.parse
    const InputEvent = Event
    let pending
    let sequence = 0

    function visible(field) {
        if (!field.isConnected || field.matches(':disabled') || field.readOnly || field.closest('[inert],[hidden]')) return false
        const rect = field.getBoundingClientRect()
        if (rect.width < 12 || rect.height < 8 || rect.right <= 0 || rect.left >= innerWidth) return false
        for (let node = field; node; node = node.parentElement) {
            const style = getComputedStyle(node)
            if (style.visibility !== 'visible' || Number(style.opacity) === 0) return false
        }
        return true
    }

    function fields(target) {
        if (!(target instanceof HTMLInputElement) || target !== document.activeElement ||
            target.getRootNode() !== document || document.visibilityState !== 'visible') return
        const form = target.form
        if (!form || !(form instanceof HTMLFormElement) || form.method !== 'post' ||
            form.autocomplete === 'off' || form.target && form.target.toLowerCase() !== '_self' ||
            document.querySelector('base[target]')) return
        let action
        try {
            action = new URL(form.action, document.baseURI)
        } catch {
            return
        }
        if (action.origin !== location.origin || action.protocol !== 'https:' || action.username || action.password) return
        let username
        let password
        for (const field of form.elements) {
            if (field.hasAttribute('formaction') || field.hasAttribute('formtarget') || field.hasAttribute('formmethod')) return
            if (field instanceof HTMLButtonElement || field instanceof HTMLFieldSetElement) continue
            if (!(field instanceof HTMLInputElement)) return
            if (['hidden', 'button', 'submit', 'reset', 'image', 'checkbox', 'radio'].includes(field.type)) continue
            if (!visible(field) || field.value || !form.contains(field)) return
            const hint = field.autocomplete.toLowerCase()
            if (field.type === 'password') {
                if (!username || password || !['', 'on', 'current-password'].includes(hint)) return
                password = field
            } else {
                if (username || !['email', 'text', 'tel'].includes(field.type) ||
                    !['', 'on', 'username', 'email'].includes(hint)) return
                if (hint !== 'username' && hint !== 'email' && field.type !== 'email' &&
                    !/(user|email|login|account|phone)/i.test(field.name + ' ' + field.id)) return
                username = field
            }
        }
        if (!username || !password || target !== username && target !== password) return
        return { form, username, password, action: action.href, href: location.href, target }
    }

    function clear() {
        pending = null
    }

    window.addEventListener('pagehide', clear, true)
    window.addEventListener('popstate', clear, true)
    window.addEventListener('hashchange', clear, true)
    document.addEventListener('input', clear, true)
    document.addEventListener('submit', clear, true)
    document.addEventListener('click', event => {
        clear()
        if (!event.isTrusted) return
        const match = fields(event.target)
        if (!match) return
        pending = match
        pending.id = String(++sequence)
        send(token + ':' + pending.id)
    }, true)

    bridge.onmessage = event => {
        const request = pending
        if (!request) return
        const reply = parse(event.data)
        if (reply.id !== request.id) return
        clear()
        const match = fields(request.target)
        if (!match || match.href !== request.href || match.form !== request.form ||
            match.username !== request.username || match.password !== request.password ||
            match.action !== request.action) return
        if (reply.check) {
            pending = request
            send(token + ':' + request.id + ':ready')
            return
        }
        if (!reply.username || !reply.password) return
        write.call(match.username, reply.username)
        write.call(match.password, reply.password)
        for (const input of [match.username, match.password]) {
            input.dispatchEvent(new InputEvent('input', { bubbles: true }))
            input.dispatchEvent(new InputEvent('change', { bubbles: true }))
        }
    }
})
