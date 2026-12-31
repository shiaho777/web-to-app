function probe(settings, bootstrap, report) {
    const failures = []
    const loaded = new Set()
    addEventListener('message',event=>loaded.add(event.data))
    const until = async (test, label) => {
        for (let i=0;i<100;i++) {
            if (test()) return
            await new Promise(resolve=>setTimeout(resolve,100))
        }
        throw new Error(label)
    }
    const send = detail => {
        const image = new Image()
        window.result = image
        image.src = report + encodeURIComponent(detail)
    }
    addEventListener('error',event=>failures.push(event.message))
    addEventListener('unhandledrejection',event=>failures.push(String(event.reason)))
    const roots = []
    const attach = Element.prototype.attachShadow
    Element.prototype.attachShadow = function(options) {
        const root = attach.call(this,options)
        roots.push(root)
        return root
    }
    const error = console.error
    console.error = (...args) => {
        failures.push(args.join(' '))
        error(...args)
    }
    const assert = (value,label) => {
        if (!value) throw new Error(label)
    }
    const visible = node => node && node.clientWidth && node.clientHeight
    const check = async () => {
        const content = settings.content
        if (!content) {
            assert(document.body.textContent.includes('Sample'),'missing HTML')
            assert(document.documentElement.hasAttribute('data-wta-back-at-root'),'missing browser services')
            return
        }
        const main = roots.map(root=>root.querySelector('main')).find(Boolean)
        assert(!document.getElementById('wta-startup') && visible(main),'empty generated page')
        if (content.type==='MULTI_WEB') {
            if (content.mode==='FEED') {
                assert(main.querySelectorAll('iframe').length===2,'missing feed')
                main.querySelectorAll('iframe')[1].scrollIntoView()
            } else {
                const buttons = [...main.querySelectorAll('.sites button, .bar button')]
                const second = buttons.find(node=>node.title==='Second')
                assert(visible(second),'missing navigation')
                if (content.mode!=='CARDS') {
                    assert(document.title==='First' && visible(main.querySelector('iframe')),'missing first site')
                    await until(()=>loaded.has('first'),'remote site')
                }
                second.click()
                assert(document.title==='Second','site switch failed')
                assert(visible(main.querySelector('iframe:not([hidden])')),'empty site')
            }
            await until(()=>loaded.has('second'),'local site')
        } else if (content.type==='VIDEO') {
            const video = main.querySelector('video')
            assert(visible(video) && video.controls && video.src===content.src,'missing video player')
            video.muted = true
            video.load()
            await until(()=>video.videoWidth===48 && video.videoHeight===32,'video metadata')
        } else {
            if (content.type==='GALLERY') main.querySelector('.tile').click()
            const photo = main.querySelector('.stage img')
            await photo.decode()
            assert(visible(photo) && photo.naturalWidth,'missing image')
        }
    }
    try {
        bootstrap(settings)
        document.addEventListener('DOMContentLoaded',async()=>{
            try {
                await new Promise(resolve=>setTimeout(resolve,350))
                await check()
                send(failures.length ? failures.join(' | ') : 'ok')
            } catch (e) {
                send([String(e),...failures].join(' | '))
            }
        },{once:true})
    } catch(e) {
        send(String(e))
    }
}
