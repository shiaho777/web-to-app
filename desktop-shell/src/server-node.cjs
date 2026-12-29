'use strict'
const { Server } = require('node:net')
const listen = Server.prototype.listen
const port = Number(process.env.WEBTOAPP_PORT)
const host = '127.0.0.1'
let bound = false
Server.prototype.listen = function (...args) {
    const first = args[0]
    if (!bound && first && typeof first === 'object' && 'port' in first && !first.path && !first.handle) {
        args[0] = { ...first, host, port, ipv6Only: false }
    } else if (!bound && (typeof first === 'number' || typeof first === 'string' && /^\d+$/.test(first))) {
        args[0] = port
        if (typeof args[1] === 'string') args[1] = host
        else args.splice(1, 0, host)
    } else {
        return listen.apply(this, args)
    }
    bound = true
    this.once('close', () => { bound = false })
    return listen.apply(this, args)
}
