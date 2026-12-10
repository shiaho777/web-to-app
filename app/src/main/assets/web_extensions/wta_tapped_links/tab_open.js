function tappedTabOpen(openWindow, handoff, authHosts) {
    if (window !== window.top || !navigator.userActivation) return openWindow;
    const isAuth = url => authHosts.some(host => url.hostname === host || url.hostname.endsWith('.' + host)) ||
        /(?:^|[\/.#?_-])(?:auth|oauth2?|oidc|saml2?|sso|login|log-in|signin|sign-in|authorize|authorization|authenticate|authentication)(?:$|[\/.#?&=_-])/i.test(url.pathname + url.hash) ||
        ['client_id', 'redirect_uri', 'response_type', 'SAMLRequest', 'SAMLResponse'].some(key => url.searchParams.has(key));
    let tapped = false;
    window.addEventListener('click', event => {
        if (event.isTrusted) tapped = event.button === 0 && !event.ctrlKey && !event.metaKey && !event.shiftKey && !event.altKey;
    }, true);
    window.addEventListener('pointerdown', () => { tapped = false; }, true);
    window.addEventListener('keydown', () => { tapped = false; }, true);
    window.addEventListener('pagehide', () => { tapped = false; });
    return function open(url, target, features) {
        const fallback = () => Reflect.apply(openWindow, this, arguments);
        if (!tapped || !navigator.userActivation.isActive || typeof url !== 'string' || !url.trim() ||
            (target != null && target !== '' && (typeof target !== 'string' || target.toLowerCase() !== '_blank')) ||
            (features != null && features !== '')) return fallback();
        let destination;
        try { destination = new URL(url, document.baseURI); } catch { return fallback(); }
        const current = new URL(location.href);
        const loopback = u => u.protocol === 'file:' || ['localhost', '127.0.0.1', '[::1]'].includes(u.hostname);
        if (!['http:', 'https:'].includes(destination.protocol) || (loopback(current) && loopback(destination)) ||
            destination.href.split('#')[0] === current.href.split('#')[0] ||
            isAuth(destination) || isAuth(current)) return fallback();
        tapped = false;
        return handoff(destination.href, fallback);
    };
}
