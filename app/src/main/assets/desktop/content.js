function desktopContent(settings) {
    'use strict'
    const {content, player, splash, desktop} = settings
    const labels = desktop.labels
    const create = (parent, tag, css, value) => {
        const element = document.createElement(tag)
        if (css) element.className = css
        if (value != null) element.textContent = value
        parent.append(element)
        return element
    }
    const button = (parent, text, name, run) => {
        const control = create(parent,'button','',text)
        control.type = 'button'
        control.title = name
        control.setAttribute('aria-label', name)
        control.onclick = run
        return control
    }
    const storage = name => {
        if (!settings.domStorage) return null
        try { return window[name] }
        catch (error) {
            if (error.name !== 'SecurityError') throw error
            return null
        }
    }
    const session = storage('sessionStorage')
    const saved = storage('localStorage')
    const tones = wtaTones
    const sheet = [
        `:host{font:15px/1.45 system-ui,sans-serif;color:${tones.onSurface};--canvas:${tones.background};--panel:${tones.surfaceContainer};--inset:${tones.surfaceContainerLow};--raised:${tones.surfaceContainerHigh};--active:${tones.primary};--accent:${tones.onPrimary};--ink:${tones.onSurface};color-scheme:${tones.night?'dark':'light'}}`,
        'main{color:var(--ink)}.bar>button{border-radius:999px}.bar>button:not([aria-pressed=true]){background:transparent}.bar>button:not([aria-pressed=true]):hover{background:var(--raised)}',
        '@media(prefers-reduced-motion:no-preference){button,a{transition:background-color 150ms,color 150ms,transform 150ms}button:enabled:active{transform:scale(.97)}}',
        '*{box-sizing:border-box} [hidden]{display:none!important}',
        'button,a{border:0;cursor:pointer;color:inherit;text-decoration:none;font:inherit;border-radius:16px;padding:9px 14px;background:var(--panel);min-height:38px;white-space:nowrap}',
        'button:hover,a:hover{background:var(--raised)}button:disabled{opacity:.5;cursor:default}button[aria-pressed=true]{background:var(--active);color:var(--accent)}',
        'button:focus-visible,a:focus-visible{outline:2px solid var(--active);outline-offset:-2px}',
        'button:dir(rtl){direction:rtl}.row,.bar{display:flex;gap:8px;align-items:center}.row{flex-wrap:wrap}.bar{padding:10px 16px;background:var(--panel);overflow:auto;flex:none}',
        'main{display:flex;flex-direction:column;height:100%;min-width:0;overflow:hidden}',
        'img,video,iframe{display:block;width:100%;height:100%;object-fit:contain;border:0}',
        '.stage{position:relative;display:grid;grid-template:100% / 100%;flex:1;min-height:0;overflow:hidden}.stage>*{grid-area:1/1;min-width:0;min-height:0}',
        '.warning{place-self:center;z-index:1;padding:12px;background:var(--panel);border-radius:12px;max-width:90%;overflow-wrap:anywhere}',
        '.counter{margin-inline-start:auto;font-variant-numeric:tabular-nums;white-space:nowrap}.filename{overflow:hidden;text-overflow:ellipsis;white-space:nowrap;flex:1;min-width:0}',
        '.cards{display:grid;gap:14px;padding:16px;overflow:auto;align-content:start;grid-template-columns:repeat(var(--count,3),minmax(0,1fr))}',
        '.tile{display:flex;overflow:hidden;flex-direction:column;align-items:stretch;text-align:start;gap:8px;padding:8px;min-height:0;white-space:normal;overflow-wrap:anywhere}',
        '.tile img,.tile video{aspect-ratio:var(--ratio,1.4);object-fit:cover;border-radius:8px;height:auto}.tile strong{margin:4px 8px;font-weight:550}.tile span{margin-inline:8px;color:inherit;opacity:.7}',
        '.list{grid-template-columns:minmax(0,1fr)}.list .tile{flex-direction:row;align-items:center}.list .tile img,.list .tile video{width:88px;flex:none;aspect-ratio:1.5}',
        '.thumb{flex:none;padding:3px;width:70px;height:46px}.thumb>*{object-fit:cover;border-radius:7px}.thumbs{padding-block:6px}',
        '.sites{flex:1;display:flex;min-height:0;min-width:0}.sites .stage{background:var(--canvas)}.drawer{flex:0 0 min(35%,340px);background:var(--panel)}',
        '.siteLink{display:flex;flex-direction:column;align-items:flex-start;gap:6px;white-space:normal;overflow-wrap:anywhere;justify-content:center;padding:16px;text-align:start;aspect-ratio:var(--ratio,auto)}',
        '.feed{flex:1;overflow:auto;scroll-snap-type:y proximity}.feed section{height:90%;scroll-snap-align:start;display:flex;flex-direction:column;min-height:340px}',
        `.audio{position:fixed;bottom:18px;left:16px;width:min(384px,calc(100vw - 32px));padding:16px;border-radius:20px;color-scheme:${tones.night?'dark':'light'};background:${tones.surfaceContainerHigh};box-shadow:0 6px 24px #0002;color:${tones.onSurface};pointer-events:auto}`,
        `.audio .row{flex-wrap:nowrap}.audio img{width:46px;height:46px;object-fit:cover;border-radius:14px}.audio input{min-width:0;flex:1;accent-color:${tones.primary}}.audio .filename{font-weight:600}.audio button{background:${tones.primaryContainer};color:${tones.onPrimaryContainer};border-radius:50%;padding:0;min-width:38px}.audio button:hover{filter:brightness(.94)}.audio .toggle{background:${tones.primary};color:${tones.onPrimary};font-size:17px;min-width:44px;height:44px}.audio .timeline{font:12px system-ui;font-variant-numeric:tabular-nums;opacity:.76;margin-top:12px}`,
        `.lyric{position:fixed;left:50%;transform:translate(-50%,var(--lift,0%));max-width:min(82vw,760px);padding:12px 18px;border-radius:18px;background:${tones.primaryContainer};text-align:center;color:${tones.onPrimaryContainer};pointer-events:none;font-size:18px;font-weight:600;overflow-wrap:anywhere;white-space:pre-wrap}.lyric:empty{display:none}.lyric small{display:block;margin-top:4px;font-size:.78em;font-weight:400;opacity:.82}`,
        `.splash{position:fixed;inset:0;width:100%;height:100%;padding:0;max-width:none;max-height:none;border:0;background:${tones.surfaceContainerLow};color:${tones.onSurface}}`,
        `.splash .row{position:absolute;inset-inline-end:16px;top:16px;gap:10px;background:${tones.primary};color:${tones.onPrimary};padding:0 16px;min-height:44px;border-radius:24px;font-weight:600;font-variant-numeric:tabular-nums}`,
        `.splash button{background:transparent;color:inherit;padding:0}.splash span:not(:empty)+button{padding-inline-start:6px;border-radius:0;min-height:18px}.splash span:empty{display:none}`,
        '@media(max-width:560px){.cards{grid-template-columns:repeat(min(2,var(--count)),minmax(0,1fr));padding:8px;gap:8px}.list{grid-template-columns:minmax(0,1fr)}.bar{padding:6px}}'
    ].join('')
    const activate = async (media, retry) => {
        try {
            await media.play()
        } catch (error) {
            if (error.name === 'AbortError') return
            retry(error)
        }
    }
    const showSplash = root => new Promise(resolve => {
        if (!splash || session?.getItem('webtoapp:splash')) return resolve()
        const box = create(root,'dialog','splash')
        const element = create(box,splash.video ? 'video' : 'img')
        element.style.objectFit = splash.fill ? 'cover' : 'contain'
        const actions = create(box,'div','row')
        const counter = create(actions,'span')
        if (!splash.skip) {
            actions.style.backgroundColor = tones.primaryContainer
            actions.style.color = tones.onPrimaryContainer
        }
        let timer, done = false
        const finish = () => {
            if (done) return
            done = true
            clearInterval(timer)
            if (splash.video) element.pause()
            box.close()
            box.remove()
            session?.setItem('webtoapp:splash','1')
            resolve()
        }
        if (splash.skip) {
            button(actions,labels.skip,labels.skip,finish)
            element.onclick = finish
        }
        box.oncancel = event => {
            event.preventDefault()
            if (splash.skip) finish()
        }
        box.showModal()
        const until = performance.now() + splash.duration * 1000
        const tick = () => {
            const remaining = Math.ceil((until - performance.now()) / 1000)
            if (remaining <= 0) finish()
            else if (splash.countdown) counter.textContent = String(remaining)
        }
        actions.hidden = !splash.skip && !splash.countdown
        element.onerror = finish
        if (splash.video) {
            element.playsInline = true
            element.muted = !splash.audio
            element.onloadedmetadata = () => {
                if (splash.from > 0 && splash.from < element.duration * 1000) element.currentTime = splash.from / 1000
                activate(element, error => {
                    if (error.name !== 'NotAllowedError' || element.muted) return finish()
                    element.muted = true
                    activate(element,finish)
                })
            }
            element.onended = finish
            if (splash.to > splash.from) element.ontimeupdate = () => {
                if (element.currentTime * 1000 >= splash.to) finish()
            }
        }
        timer = setInterval(tick,200)
        tick()
        element.src = splash.src
    })
    const showPlayer = root => {
        const {tracks} = player
        const audio = new Audio()
        audio.volume = player.volume
        const panel = create(root,'section','audio')
        const controls = create(panel,'div','row')
        const cover = create(controls,'img')
        cover.alt = ''
        const title = create(controls,'span','filename')
        const timeline = create(panel,'div','row timeline')
        const elapsed = create(timeline,'span','','0:00')
        const slider = create(timeline,'input')
        const duration = create(timeline,'span','','0:00')
        const clock = seconds => Math.floor(seconds / 60) + ':' + String(Math.floor(seconds % 60)).padStart(2,'0')
        slider.type = 'range'
        slider.setAttribute('aria-label', labels.play)
        slider.min = '0'
        slider.max = '1000'
        slider.value = '0'
        const theme = {...player.theme}
        if (theme.followsTheme && theme.id !== 'minimal') {
            const reversed = ['dark','karaoke'].includes(theme.id)
            theme.accent = reversed ? tones.onPrimary : tones.primary
            theme.background = reversed ? tones.primary : ['classic','neon'].includes(theme.id) ? tones.surfaceContainerLowest : tones.primaryContainer
            theme.color = theme.accent
            theme.shadow = false
            theme.stroke = null
        }
        const color = raw => /^#[a-f0-9]{8}$/i.test(raw) ? '#'+raw.slice(3)+raw.slice(1,3) : raw
        const lyric = create(root,'div','lyric')
        const css = lyric.style
        if (theme.position === 'TOP') css.top = '18px'
        else if (theme.position === 'CENTER') {css.top='50%';css.setProperty('--lift','-50%')}
        else css.bottom = '18px'
        const offset = () => {
            if (theme.position !== 'TOP' && theme.position !== 'CENTER')
                css.bottom = panel.hidden || panel.getBoundingClientRect().right + 390 < innerWidth / 2 ? '18px' : panel.offsetHeight + 32 + 'px'
        }
        new ResizeObserver(offset).observe(panel)
        if (theme.background) css.backgroundColor = color(theme.background)
        if (theme.color) css.color = color(theme.color)
        if (theme.size) css.fontSize = theme.size+'px'
        if (theme.family && theme.family !== 'default') css.fontFamily = theme.family
        if (theme.shadow !== false) css.textShadow = '0 1px 6px #000a'
        if (theme.stroke && theme.width) {
            css.webkitTextStroke = theme.width*2 + 'px ' + color(theme.stroke)
            css.paintOrder = 'stroke fill'
        }
        let activeLine, parts, played, remaining
        const segmenter = typeof Intl.Segmenter === 'function' ? new Intl.Segmenter(undefined,{granularity:'grapheme'}) : null
        function renderLyrics(line,time) {
            const motion = theme.motion || 'FADE'
            if (line !== activeLine) {
                activeLine = line
                lyric.replaceChildren()
                if (!line) return
                parts = segmenter ? Array.from(segmenter.segment(line[2]),part=>part.segment) : Array.from(line[2])
                played = create(lyric,'span','',line[2])
                remaining = create(lyric,'span')
                if (motion === 'KARAOKE') {
                    played.style.color = color(theme.accent)
                    if (theme.followsTheme) remaining.style.opacity = '.64'
                }
                if (line[3] && theme.translation !== false) create(lyric,'small','',line[3])
                if (!matchMedia('(prefers-reduced-motion: reduce)').matches && ['FADE','SLIDE_UP','SLIDE_LEFT','SCALE'].includes(motion)) {
                    const transform = {SLIDE_UP:'translateY(14px)',SLIDE_LEFT:'translateX(24px)',SCALE:'scale(.84)'}[motion]
                    const base = getComputedStyle(lyric).transform
                    lyric.animate([{opacity:0,transform:base+' '+(transform || '')},{opacity:1,transform:base}],{duration:220,easing:'ease-out'})
                }
            }
            if (line && (motion === 'KARAOKE' || motion === 'TYPEWRITER')) {
                const n = Math.ceil(parts.length * (time-line[0]) / Math.max(1,line[1]-line[0]))
                played.textContent = parts.slice(0,n).join('')
                remaining.textContent = motion === 'KARAOKE' ? parts.slice(n).join('') : ''
            }
        }
        let index = 0
        const key = 'webtoapp:music'
        const remember = () => session?.setItem(key,JSON.stringify([index,audio.currentTime,!audio.paused]))
        const play = () => activate(audio,error => {
            if (error.name !== 'NotAllowedError') title.textContent = labels.failed
            panel.hidden = false
        })
        function select(value, start = true, offset = 0) {
            index = (value + tracks.length) % tracks.length
            const track = tracks[index]
            title.textContent = title.title = track.name
            renderLyrics(undefined,0)
            duration.textContent = elapsed.textContent = '0:00'
            cover.hidden = !track.cover
            if (track.cover) cover.src = track.cover
            audio.src = track.src
            slider.value = '0'
            if (offset > 0) audio.currentTime = offset
            if (player.session && desktop.playback!=='PAGE' && navigator.mediaSession && window.MediaMetadata) {
                navigator.mediaSession.metadata = new MediaMetadata({title:track.name})
            }
            if (start) play()
        }
        const previous = () => select(index - 1)
        const next = () => select(player.mode === 'SHUFFLE' && tracks.length > 1
            ? index + 1 + Math.floor(Math.random() * (tracks.length - 1)) : index + 1)
        button(controls,'⏮',labels.previous,previous)
        const toggle = button(controls,'▶',labels.play,() => audio.paused ? play() : audio.pause())
        toggle.className = 'toggle'
        button(controls,'⏭',labels.next,next)
        const state = () => {
            toggle.textContent = audio.paused ? '▶' : 'Ⅱ'
            toggle.title = audio.paused ? labels.play : labels.pause
            toggle.setAttribute('aria-label',toggle.title)
            if (!player.floating && !audio.paused) panel.hidden = true
        }
        audio.onpause = audio.onplay = state
        audio.onended = () => {
            if (player.mode !== 'SEQUENTIAL' || index < tracks.length - 1) next()
            else panel.hidden = false
        }
        audio.onerror = () => {
            panel.hidden = false
            title.textContent = labels.failed
        }
        audio.onloadedmetadata = audio.ontimeupdate = () => {
            elapsed.textContent = clock(audio.currentTime)
            if (Number.isFinite(audio.duration)) duration.textContent = clock(audio.duration)
            if (Number.isFinite(audio.duration) && audio.duration > 0) slider.value = String(audio.currentTime * 1000 / audio.duration)
            const time = audio.currentTime * 1000
            const line = tracks[index].lyrics?.find(([from,to]) => time >= from && time < to)
            renderLyrics(line,time)
        }
        slider.oninput = () => {
            if (Number.isFinite(audio.duration)) audio.currentTime = audio.duration * slider.valueAsNumber / 1000
        }
        if (player.session && desktop.playback!=='PAGE' && navigator.mediaSession) {
            for (const [action,run] of Object.entries({play,pause:()=>audio.pause(),previoustrack:previous,nexttrack:next})) {
                try {navigator.mediaSession.setActionHandler(action,run)}
                catch (error) { if (error.name !== 'NotSupportedError') throw error }
            }
        }
        let resume
        if (desktop.playback!=='BACKGROUND') document.addEventListener('visibilitychange', () => {
            if (document.hidden) {
                resume = !audio.paused
                audio.pause()
            } else if (resume) play()
        })
        addEventListener('pagehide',remember)
        let savedState
        try {savedState = JSON.parse(session?.getItem(key) || 'null')}
        catch (error) {if (!(error instanceof SyntaxError)) throw error}
        if (!Array.isArray(savedState) || !Number.isInteger(savedState[0]) || !tracks[savedState[0]]) savedState = [0,0,player.autoplay]
        select(savedState[0],savedState[2],Number.isFinite(savedState[1]) ? savedState[1] : 0)
    }
    const display = (host,item,options,ended) => {
        host.replaceChildren()
        const video = item.type === 'video'
        const view = create(host,video ? 'video' : 'img')
        view.style.objectFit = options.fill ? 'cover' : 'contain'
        const error = create(host,'output','warning',labels.failed)
        error.hidden = true
        view.onerror = () => { error.hidden = false }
        if (video) {
            view.controls = true
            view.playsInline = true
            view.muted = !options.audio
            view.loop = options.loop
            if (ended) view.onended = ended
        } else view.alt = item.name
        view.src = item.src
        if (video && options.autoplay) activate(view,e => {error.hidden = e.name === 'NotAllowedError'})
        return view
    }
    const renderGallery = (main,content,scope='') => {
        const bar = create(main,'div','bar')
        const grid = create(main,'section','cards')
        const view = create(main,'section','stage')
        const footer = create(main,'div','bar')
        const thumbs = create(main,'div','bar thumbs')
        const urls = []
        let items = [], queue = [], position = -1, timer, running = content.autoplay, category
        const key = 'webtoapp:gallery:'+scope
        const clear = () => {
            clearTimeout(timer)
            view.querySelector('video')?.pause()
            view.replaceChildren()
        }
        const shuffle = list => {
            for (let i=list.length-1;i>0;i--) {
                const j = Math.floor(Math.random() * (i+1))
                const value = list[i]
                list[i] = list[j]
                list[j] = value
            }
        }
        const thumbnail = (parent,item) => {
            const video = item.type === 'video' && !item.thumbnail
            const media = create(parent,video ? 'video' : 'img')
            if (video) {
                media.muted = true
                media.preload = 'metadata'
            } else {
                media.alt = ''
                media.loading = 'lazy'
            }
            media.src = item.thumbnail || item.src
        }
        function move(delta, auto = false) {
            if (position < 0 || !queue.length) return
            let next = position + delta
            if (auto && content.mode === 'SINGLE_LOOP') next = position
            if (next >= queue.length && !content.loop && auto) {
                running = false
                sync()
                return
            }
            if (next >= queue.length && (content.shuffle || content.mode === 'SHUFFLE')) shuffle(queue)
            open((next + queue.length) % queue.length)
        }
        const previous = button(footer,'←',labels.previous,()=>move(-1))
        const play = button(footer,'▶',labels.play,()=>{
            running = !running
            const video = view.querySelector('video')
            if (video) {
                if (running) activate(video,()=>{running=false;sync()})
                else video.pause()
            }
            sync()
        })
        const next = button(footer,'→',labels.next,()=>move(1))
        const filename = create(footer,'span','filename')
        const count = create(footer,'span','counter')
        button(footer,'⛶',labels.fullscreen,()=>document.fullscreenElement ? document.exitFullscreen() : main.requestFullscreen())
        button(footer,'×',labels.close,()=>list(category))
        function sync() {
            clearTimeout(timer)
            play.textContent = running ? 'Ⅱ' : '▶'
            play.title = running ? labels.pause : labels.play
            play.setAttribute('aria-label',play.title)
            if (!main.hidden && running && position >= 0 && queue[position].type === 'image' && !document.hidden) {
                timer = setTimeout(()=>move(1,true),content.interval*1000)
            }
        }
        function open(index) {
            if (!queue[index]) return
            clear()
            position = index
            const item = queue[index]
            grid.hidden = bar.hidden = true
            view.hidden = footer.hidden = false
            filename.textContent = content.info ? item.name : ''
            count.textContent = (index+1) + ' / ' + queue.length
            previous.disabled = next.disabled = queue.length < 2
            if (content.remember) saved?.setItem(key,item.id)
            const media = display(view,item,{audio:content.audio,autoplay:running,loop:content.mode==='SINGLE_LOOP'},()=>{
                if (content.autoNext) move(1,true)
                else {running = false;sync()}
            })
            if (item.type === 'video') {
                media.onplay = () => {if (queue[position] === item) {running = true;sync()}}
                media.onpause = () => {if (media.isConnected && queue[position] === item && !media.ended) {running = false;sync()}}
            }
            thumbs.hidden = !content.thumbs
            thumbs.replaceChildren()
            if (content.thumbs) {
                for (let offset=-5;offset<=5;offset++) {
                    const i = position + offset
                    if (!queue[i]) continue
                    const thumb = button(thumbs,'',queue[i].name,()=>open(i))
                    thumb.className = 'thumb'
                    thumb.setAttribute('aria-pressed',String(offset===0))
                    thumbnail(thumb,queue[i])
                }
            }
            sync()
        }
        const pick = create(main,'input')
        pick.type = 'file'
        pick.accept = 'image/*,video/*'
        pick.multiple = true
        pick.hidden = true
        if ('webkitdirectory' in pick) pick.webkitdirectory = true
        pick.onchange = () => {
            const files = [...pick.files].filter(file=>/^(image|video)\//.test(file.type))
            if (!files.length) return
            urls.splice(0).forEach(url=>URL.revokeObjectURL(url))
            items = files.map(file=>{
                const src = URL.createObjectURL(file)
                urls.push(src)
                return {id:file.webkitRelativePath||file.name,name:file.name,type:file.type.split('/')[0],src,date:file.lastModified}
            })
            const direction = content.sort.endsWith('_DESC') ? -1 : 1
            if (content.sort.startsWith('DATE')) items.sort((a,b)=>direction*(a.date-b.date))
            if (content.sort.startsWith('NAME')) items.sort((a,b)=>direction*a.name.localeCompare(b.name))
            if (content.sort === 'TYPE') items.sort((a,b)=>a.type.localeCompare(b.type))
            start()
        }
        function list(value) {
            clear()
            position = -1
            category = value
            queue = value == null ? items.slice() : items.filter(item=>item.category===value)
            if (content.mode === 'SHUFFLE') shuffle(queue)
            bar.replaceChildren()
            grid.replaceChildren()
            view.hidden = footer.hidden = thumbs.hidden = true
            bar.hidden = grid.hidden = false
            if (content.device) button(bar,labels.choose,labels.choose,()=>pick.click())
            for (const entry of [{name:labels.all},...content.categories]) {
                const control = button(bar,entry.name,entry.name,()=>list(entry.id))
                control.setAttribute('aria-pressed',String(category === entry.id))
            }
            if (queue.length) button(bar,'▶',labels.play,()=>{running=true;open(0)})
            grid.style.setProperty('--count',String(content.columns))
            grid.classList.toggle('list',content.view === 'LIST')
            let date
            const indices = new Map(queue.map((item,index)=>[item,index]))
            for (const item of items) {
                const index = indices.get(item)
                if (index === undefined) continue
                const day = new Date(item.date).toLocaleDateString()
                if (content.view === 'TIMELINE' && day !== date) {
                    date = day
                    create(grid,'strong','',day).style.gridColumn = '1 / -1'
                }
                const tile = button(grid,'',item.name,()=>open(index))
                tile.className = 'tile'
                thumbnail(tile,item)
                if (content.info) {
                    create(tile,'strong','',item.name)
                    if (item.duration) create(tile,'span','',item.duration)
                }
            }
        }
        const start = () => {
            list()
            const index = content.remember ? queue.findIndex(item=>item.id===saved?.getItem(key)) : -1
            if (index >= 0 || running) open(Math.max(0,index))
        }
        main.addEventListener('wta:visible',sync)
        document.addEventListener('visibilitychange',sync)
        addEventListener('keydown',event=>{
            if (main.hidden || !main.isConnected || position<0 || event.defaultPrevented || event.isComposing || event.target.matches?.('input,textarea')) return
            if (event.key==='ArrowRight') move(1)
            else if (event.key==='ArrowLeft') move(-1)
            else if (event.key==='Escape') list(category)
            else return
            event.preventDefault()
        })
        items = content.items
        start()
    }
    const renderSites = main => {
        const sites = content.items
        const style = content.style
        const color = value => /^#[a-f0-9]{6}$/i.test(value) ? value :
            /^#[a-f0-9]{8}$/i.test(value) ? '#'+value.slice(3)+value.slice(1,3) : ''
        const picture = (parent,info,icon=false) => {
            if (!info) return
            const image=create(parent,'img')
            image.alt=''
            image.loading='lazy'
            image.src=info.src
            image.style.cssText=icon ? 'width:23px;height:23px;object-fit:contain;border-radius:5px;flex:none' :
                'position:absolute;inset:0;width:100%;pointer-events:none;z-index:-1'
            if (!icon) {
                image.style.objectFit=style.scale==='FIT'?'contain':'cover'
                image.style.height=style.cover+'%'
            }
            image.style.objectPosition=(info.x*100)+'% '+(info.y*100)+'%'
            return image
        }
        if (color(style.background)) main.style.backgroundColor=color(style.background)
        if (style.picture) {
            main.style.backgroundImage='url("'+style.picture.src+'")'
            main.style.backgroundSize='cover'
            main.style.backgroundPosition=(style.picture.x*100)+'% '+(style.picture.y*100)+'%'
        }
        let current
        const favorites=new Set(sites.filter(site=>saved?.getItem('webtoapp:star:'+site.id)==='1'))
        const refresh=site=>{
            const child=frames.get(site)
            if (!child) return
            if (child.tagName==='IFRAME') child.src=site.src
            else if (child.querySelector('video')) child.querySelector('video').currentTime=0
        }
        const tabs = ['TABS','TOP_TABS'].includes(content.mode)
        const drawer = content.mode === 'DRAWER'
        const feed = content.mode === 'FEED'
        const key = 'webtoapp:active-site'
        const frames = new Map()
        const buttons = new Map()
        const top = create(main,'div','bar')
        const layout = create(main,'section','sites')
        const list = create(tabs ? main : layout,'div',tabs ? 'bar' : 'cards')
        if (tabs && content.mode === 'TOP_TABS') layout.before(list)
        list.classList.toggle('drawer',drawer)
        list.style.setProperty('--count',String(drawer ? content.drawerColumns : content.columns))
        list.style.setProperty('--ratio',drawer ? 'auto' : String(content.ratio))
        if (!drawer && !tabs) list.style.width = '100%'
        const stage = create(layout,'div',feed ? 'feed' : 'stage')
        if (!tabs) list.style.gap=style.gap+'px'
        if (drawer) {
            if (style.end) list.style.order=1
            if (style.width) list.style.flexBasis='min(88%, '+style.width+'px)'
        }
        const title = site => [site.icon?'':site.emoji,site.name].filter(Boolean).join(' ')
        const setVisibility=(element,visible)=>{
            element.hidden=!visible
            if (!visible && element.tagName!=='IFRAME') {
                for (const video of element.querySelectorAll('video')) video.pause()
            }
            element.dispatchEvent(new Event('wta:visible'))
        }
        const direct = (row,site) => {
            if (site.embedded || !site.src || site.src.startsWith('/')) return
            const link = create(row,'a','','↗')
            link.title = labels.open
            link.setAttribute('aria-label',labels.open)
            link.href = site.src
            link.referrerPolicy = 'no-referrer'
            return link
        }
        const frame = (container,site) => {
            if (site.embedded) {
                const body=create(container,'main')
                body.style.background=tones.background
                const media=site.embedded
                if (media.type==='GALLERY') renderGallery(body,media,site.id)
                else display(create(body,'div','stage'),{...media,name:site.name,type:media.type.toLowerCase()},media)
                frames.set(site,body)
                return body
            }
            const item = create(container,'iframe')
            item.title = site.name
            item.referrerPolicy = 'no-referrer'
            const policy = ['allow-forms','allow-modals','allow-presentation']
            if (site.script) policy.push('allow-scripts')
            if (settings.downloads && site.download) policy.push('allow-downloads')
            if (!settings.blockPopups && site.popup) policy.push('allow-popups')
            const local = site.src.startsWith('/')
            if (site.storage && (!content.isolated || 'credentialless' in item) && (!local || !site.script)) policy.push('allow-same-origin')
            if (content.isolated && 'credentialless' in item) item.credentialless = true
            item.sandbox = policy.join(' ')
            item.allowFullscreen = true
            if (feed) item.loading = 'lazy'
            if (site.viewportWidth || site.zoom!==100) {
                const fitFrame = () => {
                    const width = container.clientWidth
                    if (!width) return
                    const scale = site.viewportWidth
                        ? Math.max(.25, Math.min(5, width / site.viewportWidth))
                        : site.zoom / 100
                    item.style.transform='scale('+scale+')'
                    item.style.transformOrigin='top left'
                    item.style.width=item.style.height=(100/scale)+'%'
                }
                fitFrame()
                if (site.viewportWidth) new ResizeObserver(fitFrame).observe(container)
                item.addEventListener('wta:visible',fitFrame)
            }
            item.onload=()=>{
                const doc=item.contentDocument
                if (!doc?.documentElement) return
                if (site.text && site.text!==100) {
                    const root=doc.documentElement
                    const size=parseFloat(doc.defaultView.getComputedStyle(root).fontSize)
                    root.style.setProperty('font-size', size*site.text/100+'px', 'important')
                }
            }
            item.src = site.src
            frames.set(site,item)
            return item
        }
        if (feed) {
            list.hidden = top.hidden = true
            for (const site of sites) {
                const block = create(stage,'section')
                const header = create(block,'div','bar')
                create(header,'strong','filename',title(site))
                if(!site.embedded) button(header,'↻',labels.refresh,()=>refresh(site))
                direct(header,site)
                frame(create(block,'div','stage'),site)
            }
            if (content.refresh > 0) setInterval(()=>{
                if (document.hidden) return
                for (const [site,element] of frames) {
                    const bounds = element.getBoundingClientRect()
                    if (!site.embedded && bounds.top < innerHeight && bounds.bottom > 0) refresh(site)
                }
            },content.refresh*1000)
            return
        }
        const home = () => {
            current=null
            for (const element of frames.values()) setVisibility(element,false)
            stage.hidden = top.hidden = true
            list.hidden = false
            document.title = content.name
        }
        const switchTo = site => {
            if (!site) return home()
            if (current===site && tabs) {
                if (['RELOAD','HOME'].includes(style.reselect)) refresh(site)
                if (style.reselect==='TOP') {
                    const child=frames.get(site)
                    if (child.contentDocument) child.contentDocument.documentElement.scrollTop=0
                    else child.querySelector('.cards')?.scrollTo(0,0)
                }
                return
            }
            current=site
            for (const [key,element] of frames) setVisibility(element,key===site)
            for (const [key,control] of buttons) control.setAttribute('aria-pressed',String(key===site))
            top.replaceChildren()
            stage.hidden = top.hidden = false
            if (!tabs) {
                list.hidden = !drawer || innerWidth<680
                button(top,drawer ? '☰' : '←',labels.back,()=>{
                    if (drawer) list.hidden = !list.hidden
                    else home()
                })
            }
            const item = frames.get(site) || frame(stage,site)
            if (style.animation!=='NONE' && item.animate) {
                const effect=style.animation==='FADE'?[{opacity:.2},{opacity:1}]:[{translate:'18px',opacity:.4},{translate:'0px',opacity:1}]
                item.animate(effect,{duration:170,easing:'ease-out'})
            }
            if (style.pageColor) top.style.backgroundColor=list.style.backgroundColor=color(site.accent)
            picture(top,site.icon,true)
            create(top,'strong','filename',title(site))
            if (drawer && style.favorites) {
                const star=button(top,favorites.has(site)?'★':'☆',site.name,()=>{
                    if (favorites.has(site)) {
                        favorites.delete(site)
                        saved?.removeItem('webtoapp:star:'+site.id)
                    } else {
                        favorites.add(site)
                        saved?.setItem('webtoapp:star:'+site.id,'1')
                    }
                    star.textContent=favorites.has(site)?'★':'☆'
                    buttons.get(site).style.order=favorites.has(site)?'-1':'0'
                })
            }
            if (!site.embedded) button(top,'↻',labels.refresh,()=>refresh(site))
            direct(top,site)
            document.title = site.name
            saved?.setItem(key,site.id)
        }
        if (drawer && style.search) {
            const search=create(list,'input')
            search.type='search'
            search.placeholder=labels.search
            search.style.cssText='order:-2;grid-column:1/-1;min-width:0;padding:12px 18px;border-radius:24px;border:0;background:var(--inset);color:var(--ink);font:inherit'
            search.oninput=()=>{
                const needle=search.value.trim().toLowerCase()
                for(const [site,control] of buttons) control.hidden=![site.name,site.category,site.src].join(' ').toLowerCase().includes(needle)
            }
        }
        for (const site of sites) {
            const control = button(list,'',site.name,()=>switchTo(site))
            if (tabs) {
                control.style.cssText='display:flex;gap:7px;align-items:center;justify-content:center;min-width:38px;overflow:hidden;flex:none'
                if (style.tabWidth==='EQUAL') control.style.flex='1 1 0'
                if (style.content!=='TEXT') picture(control,site.icon,true)
                const icon=site.icon?'':site.emoji
                const label=style.content==='ICONS'?(icon||(!site.icon?site.name.slice(0,1):'')):
                    style.content==='TEXT'?site.name:title(site)
                if (label) create(control,'span','filename',label)
            } else {
                control.className='siteLink'
                control.style.position='relative'
                control.style.isolation='isolate'
                control.style.borderRadius=style.radius+'px'
                control.style.opacity=style.opacity/100
                control.style.backgroundColor=color(site.accent) || tones.surfaceContainer
                if (style.border) control.style.border='1px solid '+tones.outlineVariant
                if (style.shadow) control.style.boxShadow='0 4px '+style.shadow+'px #0005'
                if (drawer && style.favorites && favorites.has(site)) control.style.order='-1'
                if (!drawer && site.cover) {
                    picture(control,site.cover)
                    control.style.justifyContent=style.cardTitle==='TOP'?'flex-start':style.cardTitle==='CENTER'?'center':'flex-end'
                    control.style.color='white'
                    control.style.textShadow='0 1px 4px #000'
                }
                picture(control,site.icon,true)
                if (style.cardTitle!=='HIDDEN' || drawer || !site.cover) create(control,'strong','',title(site))
                if (site.category) create(control,'small','',site.category)
                if (style.domains && /^https?:/.test(site.src)) create(control,'small','',new URL(site.src).host)
            }
            buttons.set(site,control)
        }
        if (tabs && style.indicator!=='FILL') {
            const css=create(list,'style')
            css.textContent='.bar>button[aria-pressed=true]{background:transparent;color:var(--active);'+
                (style.indicator==='LINE'?'box-shadow:inset 0 -3px currentColor':'text-decoration:underline dotted 4px;text-underline-offset:6px')+'}'
        }
        const step=offset=>{
            if (!current || !tabs) return
            const next=sites.indexOf(current)+offset
            const target=sites[style.loop?(next+sites.length)%sites.length:next]
            if (target) {
                switchTo(target)
                buttons.get(target).scrollIntoView({block:'nearest',inline:'nearest'})
            }
        }
        if ((tabs && style.swipe) || (drawer && style.gesture!=='OFF')) {
            let start
            main.addEventListener('touchstart',event=>{start=event.touches.length===1?event.touches[0]:null},{passive:true})
            main.addEventListener('touchend',event=>{
                if (!start) return
                const end=event.changedTouches[0]
                const x=end.clientX-start.clientX,y=end.clientY-start.clientY
                const edge=style.end ? innerWidth-start.clientX : start.clientX
                start=null
                if (Math.abs(x)<70 || Math.abs(y)>Math.abs(x)*.5) return
                if (tabs) step(x<0?1:-1)
                if (drawer && (style.gesture==='FULL'||edge<48||!list.hidden)) list.hidden=style.end?x>0:x<0
            },{passive:true})
        }
        const first = content.start === 'SITE' ? content.selected : saved?.getItem(key)
        const selected = sites.find(site=>site.id===first)
        switchTo(selected || ((tabs || drawer || content.start==='SITE') ? sites[0] : null))
        addEventListener('keydown',event=>{
            if (!event.ctrlKey && !event.metaKey) return
            if (tabs && ['PageUp','PageDown'].includes(event.key)) {
                event.preventDefault()
                step(event.key==='PageUp'?-1:1)
                return
            }
            const index = Number(event.key)-1
            if (!sites[index]) return
            event.preventDefault()
            switchTo(sites[index])
        })
    }
    wtaReady(async()=>{
        const host = create(document.body,'div')
        host.style.cssText = content ? 'height:100%;width:100%;display:block' : 'all:initial'
        const root = host.attachShadow({mode:'closed'})
        create(root,'style','',sheet)
        if (content) {
            document.title = content.name
            document.documentElement.style.cssText += ';height:100%;box-sizing:border-box'
            document.body.style.cssText = 'margin:0;height:100%;overflow:hidden'
            const main = create(root,'main')
            main.style.backgroundColor = content.background || tones.background
            const failure = document.getElementById('wta-startup')
            try {
                if (content.type==='GALLERY') renderGallery(main,content)
                else if (content.type==='MULTI_WEB') renderSites(main)
                else display(create(main,'div','stage'),{...content,type:content.type.toLowerCase()},content)
                failure?.remove()
            } catch (error) {
                host.remove()
                failure?.getAnimations().forEach(animation=>animation.finish())
                throw error
            }
        }
        settings.splashPending=showSplash(root)
        try {
            await settings.splashPending
        } finally {
            delete settings.splashPending
        }
        if (player) showPlayer(root)
    })
}
