function desktopReady(run, idle) {
    const event = idle ? 'load' : 'DOMContentLoaded'
    if (idle ? document.readyState === 'complete' : document.readyState !== 'loading') {
        queueMicrotask(run)
    } else {
        const target = idle ? window : document
        target.addEventListener(event, () => run(), {once:true})
    }
}
