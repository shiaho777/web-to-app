function isPlainHostName(host) { return !host.includes('.') }
function dnsDomainIs(host, domain) { return host.toLowerCase().endsWith(domain.toLowerCase()) }
function localHostOrDomainIs(host, name) { return host === name || isPlainHostName(host) && name.startsWith(host+'.') }
function dnsDomainLevels(host) { return host.split('.').length - 1 }
function shExpMatch(value, glob) {
    const expression = String(glob).replace(/[.+(){}|^$[\]\\]/g,'\\$&').replace(/\*/g,'.*').replace(/\?/g,'.')
    return new RegExp('^'+expression+'$').test(value)
}
function dnsResolveEx(host) { return __pacLookup(String(host)) }
function dnsResolve(host) {
    return dnsResolveEx(host).split(';').find(ip => ip.includes('.') && !ip.includes(':')) || null
}
function isResolvable(host) { return dnsResolve(host) !== null }
function isResolvableEx(host) { return dnsResolveEx(host) !== '' }
function isInNet(host, pattern, mask) {
    const ip = value => {
        if (typeof value !== 'string' || !/^\d{1,3}(?:\.\d{1,3}){3}$/.test(value)) return null
        const parts = value.split('.').map(Number)
        if (parts.length !== 4 || !parts.every(n=>Number.isInteger(n)&&n>=0&&n<=255)) return null
        return parts.reduce((a,b)=>(a<<8)|b,0)
    }
    const address = ip(host) ?? ip(dnsResolve(host)), subnet = ip(pattern), bits = ip(mask)
    return address !== null && subnet !== null && bits !== null && (address & bits) === (subnet & bits)
}
function weekdayRange(a,b,zone) {
    const now = new Date()
    const day = zone === 'GMT' || b === 'GMT' ? now.getUTCDay() : now.getDay()
    const names = ['SUN','MON','TUE','WED','THU','FRI','SAT']
    const start = names.indexOf(a), end = names.indexOf(b && b !== 'GMT' ? b : a)
    return start<=end ? day>=start && day<=end : day>=start || day<=end
}
