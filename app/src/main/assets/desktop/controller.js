function desktopController(config) {
    if (!config?.controls?.length || window.top !== window || !window.__wtaController) return
    const send = window.__wtaController
    const keys = {
        ESCAPE:['Escape',27], DEL:['Backspace',8], FORWARD_DEL:['Delete',46], SPACE:['Space',32,' '],
        SHIFT_LEFT:['ShiftLeft',16,'Shift'], SHIFT_RIGHT:['ShiftRight',16,'Shift'],
        CTRL_LEFT:['ControlLeft',17,'Control'], CTRL_RIGHT:['ControlRight',17,'Control'],
        ALT_LEFT:['AltLeft',18,'Alt'], ALT_RIGHT:['AltRight',18,'Alt'], CAPS_LOCK:['CapsLock',20],
        DPAD_UP:['ArrowUp',38], DPAD_DOWN:['ArrowDown',40], DPAD_LEFT:['ArrowLeft',37], DPAD_RIGHT:['ArrowRight',39],
        TAB:['Tab',9], ENTER:['Enter',13], INSERT:['Insert',45], MOVE_HOME:['Home',36], MOVE_END:['End',35],
        PAGE_UP:['PageUp',33], PAGE_DOWN:['PageDown',34], GRAVE:['Backquote',192,'\x60','~'],
        MINUS:['Minus',189,'-','_'], EQUALS:['Equal',187,'=','+'], LEFT_BRACKET:['BracketLeft',219,'[','{'],
        RIGHT_BRACKET:['BracketRight',221,']','}'], BACKSLASH:['Backslash',220,'\\','|'],
        SEMICOLON:['Semicolon',186,';',':'], APOSTROPHE:['Quote',222,"'",'"'],
        COMMA:['Comma',188,',','<'], PERIOD:['Period',190,'.','>'], SLASH:['Slash',191,'/','?']
    }
    const held = new Map()
    const modifier = key => held.has(key+'_LEFT') || held.has(key+'_RIGHT')
    function input(binding, down, repeat=false) {
        if (!repeat) {
            const count = held.get(binding) || 0
            if (down) held.set(binding,count+1)
            else if (count>1) held.set(binding,count-1)
            else held.delete(binding)
            if (down ? count>0 : count!==1) return
        }
        if (binding.startsWith('PAD')) return send('button',Number(binding.slice(3)),+down)
        if (binding==='M1'||binding==='M2') return send('click',binding==='M1'?0:2,+down)
        if (binding==='WU'||binding==='WD') return down && send('wheel',binding==='WU'?-96:96)
        const shiftKey = modifier('SHIFT')
        const [code,id,plain=code,shifted=plain] = keys[binding] || (/^F\d+$/.test(binding) ?
            [binding,111+Number(binding.slice(1))] : /^\d$/.test(binding) ?
            ['Digit'+binding,binding.charCodeAt(0),binding,')!@#$%^&*('[binding]] :
            ['Key'+binding,binding.charCodeAt(0),binding.toLowerCase(),binding])
        const event = new KeyboardEvent(down?'keydown':'keyup',{
            key:shiftKey?shifted:plain, code, bubbles:true, composed:true, cancelable:true,
            shiftKey, ctrlKey:modifier('CTRL'), altKey:modifier('ALT'), repeat,
            location:binding.endsWith('_RIGHT')&&id<=18?2:binding.endsWith('_LEFT')&&id<=18?1:0
        })
        Object.defineProperties(event,{keyCode:{value:id},which:{value:id}})
        ;(document.activeElement||document.body).dispatchEvent(event)
    }
    document.addEventListener('DOMContentLoaded',()=>{
        const host=document.createElement('div')
        host.style.cssText='all:initial;position:fixed;inset:0;z-index:2147483645;pointer-events:none'
        const root=host.attachShadow({mode:'closed'})
        const controls=[]
        const t=wtaTones
        const colors=[[t.primary,t.onPrimary],[t.primaryContainer,t.onPrimaryContainer],[t.secondary,t.onSecondary],
            [t.secondaryContainer,t.onSecondaryContainer],[t.onSurfaceVariant,t.surface],[t.surfaceContainerHighest,t.onSurface]]
        for (const item of config.controls) {
            const node=document.createElement('div')
            const binding=item.binding
            const key=item.kind==='key'
            const analog=binding==='LEFT'||binding==='RIGHT'
            const mouse=item.kind==='mouse'
            const axis=binding==='RIGHT'?2:0
            const parts=binding.split('+')
            const directions={WASD:['W','S','A','D'],DPAD:['DPAD_UP','DPAD_DOWN','DPAD_LEFT','DPAD_RIGHT'],PAD:['PAD12','PAD13','PAD14','PAD15']}[binding]
            node.style.cssText='position:absolute;pointer-events:auto;touch-action:none;user-select:none;display:grid;place-items:center;box-sizing:border-box;border:0;box-shadow:0 2px 8px #0004;cursor:pointer;font:600 14px system-ui;text-align:center;overflow:hidden;transform:translate(-50%,-50%)'
            const [paper,ink]=colors[item.color] || colors[0]
            node.style.background=paper
            node.style.color=ink
            node.style.borderRadius=item.square?'16%':'50%'
            node.style.opacity=config.opacity*item.opacity/10000
            node.textContent=key?item.label:mouse?'↖':item.kind==='pad'?'✚':''
            node.title=item.label
            root.append(node)
            const knob=document.createElement('span')
            if (!key && !mouse) {
                knob.style.cssText='position:absolute;width:42%;height:42%;background:currentColor;opacity:.48;border-radius:50%;pointer-events:none'
                node.append(knob)
            }
            let pointer=null, timer, active=false, previous, selected=new Set()
            function move(event) {
                if (key || event.pointerId!==pointer) return
                if (mouse) {
                    if (previous) send('move',0,event.clientX-previous.x,event.clientY-previous.y)
                    previous={x:event.clientX,y:event.clientY}
                    return
                }
                const rect=node.getBoundingClientRect()
                let x=(event.clientX-rect.left)*2/rect.width-1, y=(event.clientY-rect.top)*2/rect.height-1
                const radius=Math.max(1,Math.hypot(x,y))
                x/=radius
                y/=radius
                knob.style.transform='translate('+x*68+'%,'+y*68+'%)'
                if (analog) return send('axis',axis,x,y)
                const next=new Set(directions.filter((_,i)=>[-y,y,-x,x][i]>.32))
                for(const k of selected) if(!next.has(k)) input(k,false)
                for(const k of next) if(!selected.has(k)) input(k,true)
                selected=next
            }
            function release() {
                pointer=null
                previous=null
                if(!active) return
                active=false
                clearInterval(timer)
                node.style.filter=''
                knob.style.transform=''
                if(key) for(const k of parts.slice().reverse()) input(k,false)
                if(analog) send('axis',axis,0,0)
                for(const k of selected) input(k,false)
                selected.clear()
            }
            node.onpointerdown=event=>{
                if(!event.isTrusted || pointer!==null || (event.pointerType==='mouse' && event.button!==0)) return
                event.preventDefault()
                event.stopPropagation()
                if(active) return release()
                pointer=event.pointerId
                node.setPointerCapture(pointer)
                if(config.haptics) navigator.vibrate?.(12)
                active=true
                node.style.filter='brightness(1.6)'
                if(!key) return move(event)
                for(const k of parts) input(k,true)
                if(item.behavior===1) timer=setInterval(()=>{
                    for(const k of parts.slice().reverse()) input(k,false)
                    for(const k of parts) input(k,true)
                },90)
            }
            node.onpointermove=move
            node.onpointerup=event=>{
                if(event.pointerId!==pointer) return
                if(key&&item.behavior===2) pointer=null
                else release()
            }
            node.onlostpointercapture=node.onpointercancel=event=>{if(event.pointerId===pointer) release()}
            node.oncontextmenu=event=>event.preventDefault()
            controls.push({node,item,release})
        }
        function reset() {
            for(const control of controls) control.release()
            send('clear')
        }
        function resize() {
            const wide=innerWidth>innerHeight
            for(const {node,item} of controls) {
                const size=Math.min(item.size,innerWidth,innerHeight)
                const place=(value,length)=>Math.max(size/2,Math.min(length-size/2,value*length))+'px'
                node.style.width=node.style.height=size+'px'
                node.style.left=place(wide?item.wideX:item.x,innerWidth)
                node.style.top=place(wide?item.wideY:item.y,innerHeight)
            }
        }
        function mount() {
            ;(document.fullscreenElement||document.body).append(host)
            resize()
        }
        window.addEventListener('resize',resize)
        window.addEventListener('blur',reset)
        window.addEventListener('pagehide',reset)
        document.addEventListener('visibilitychange',()=>{if(document.hidden) reset()})
        document.addEventListener('focusin',()=>{if(document.activeElement?.matches('input,textarea,select,[contenteditable]')) reset()})
        document.addEventListener('fullscreenchange',mount)
        mount()
    },{once:true})
}
