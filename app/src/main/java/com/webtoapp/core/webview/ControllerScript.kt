package com.webtoapp.core.webview

internal object ControllerScript {
    fun start(config: com.webtoapp.data.model.VirtualControllerConfig): String =
        if (config.usesGamepad()) install + "window.__wtaController && window.__wtaController('connect');" else install

    const val install = """
(function(){
    if(window.__wtaController || window.top !== window) return;
    let pad, original, wrapper, cursor, held=0, x=0, y=0, hover;
    function editable(){
        const el=document.activeElement;
        return !!el && (el.isContentEditable || el.matches('input,textarea,select'));
    }
    const button=()=>({pressed:false,touched:false,value:0});
    function announce(type){
        const ev=new Event(type);
        Object.defineProperty(ev,'gamepad',{value:pad});
        window.dispatchEvent(ev);
    }
    function connect(){
        const read=navigator.getGamepads && navigator.getGamepads.bind(navigator);
        const devices=read ? Array.from(read()) : [];
        const free=devices.findIndex(v=>!v);
        const index=free<0?devices.length:free;
        pad={id:'WebToApp',index,connected:true,mapping:'standard',timestamp:performance.now(),
             axes:[0,0,0,0],buttons:Array.from({length:17},button)};
        original=Object.getOwnPropertyDescriptor(navigator,'getGamepads');
        wrapper=()=>{
            const list=read ? Array.from(read()) : [];
            if(!list[index] && pad) list[index]=pad;
            while(list.length<4) list.push(null);
            return list;
        };
        Object.defineProperty(navigator,'getGamepads',{configurable:true,value:wrapper});
        announce('gamepadconnected');
    }
    function mouse(type,b=0,delta=0,dx=0,dy=0){
        if(!cursor){
            x=innerWidth/2;y=innerHeight/2;
            cursor=document.createElement('div');
            cursor.style.cssText='position:fixed;pointer-events:none;z-index:2147483647;width:12px;height:12px;border-radius:50%;border:2px solid white;background:#186ee8;box-shadow:0 1px 4px black';
        }
        const parent=document.fullscreenElement || document.documentElement;
        if(cursor.parentNode!==parent) parent.appendChild(cursor);
        x=Math.max(0,Math.min(innerWidth-1,x+dx));
        y=Math.max(0,Math.min(innerHeight-1,y+dy));
        cursor.style.left=(x-8)+'px';cursor.style.top=(y-8)+'px';
        const el=document.elementFromPoint(x,y)||document.body;
        if(!el)return;
        const args={view:window,bubbles:true,cancelable:true,clientX:x,clientY:y,button:b,buttons:held,movementX:dx,movementY:dy,deltaY:delta};
        if(window.PointerEvent && ['mousemove','mousedown','mouseup'].includes(type)){
            el.dispatchEvent(new PointerEvent(type.replace('mouse','pointer'),{...args,pointerId:1,isPrimary:true,pointerType:'mouse'}));
        }
        if(hover!==el){
            if(hover)hover.dispatchEvent(new MouseEvent('mouseout',args));
            hover=el;
            el.dispatchEvent(new MouseEvent('mouseover',args));
        }
        if(type==='wheel'){
            if(el.dispatchEvent(new WheelEvent(type,args))){
                let scroll=el;
                while(scroll && scroll.scrollHeight<=scroll.clientHeight)scroll=scroll.parentElement;
                (scroll||window).scrollBy(0,delta);
            }
        }else el.dispatchEvent(new MouseEvent(type,args));
    }
    function clear(){
        if(pad){
            pad.buttons.forEach(b=>{b.pressed=b.touched=false;b.value=0});
            pad.axes.fill(0);pad.connected=false;
            announce('gamepaddisconnected');
            pad=null;
            if(navigator.getGamepads===wrapper){
                if(original)Object.defineProperty(navigator,'getGamepads',original);
                else delete navigator.getGamepads;
            }
        }
        if(held){
            const old=held;held=0;
            if(old&1)mouse('mouseup');
            if(old&2)mouse('mouseup',2);
        }
        if(cursor)cursor.remove();
        cursor=hover=null;
    }
    window.__wtaController=function(cmd,n=0,a=0,b=0){
        if(cmd==='clear'){clear();return}
        if(editable() || document.hidden)return;
        if(cmd==='connect'||cmd==='button'||cmd==='axis'){
            if(!pad)connect();
            pad.timestamp=performance.now();
            if(cmd==='axis'){pad.axes[n]=a;pad.axes[n+1]=b}
            if(cmd==='button'){
                const key=pad.buttons[n];
                key.pressed=key.touched=!!a;key.value=a;
            }
        }else if(cmd==='move')mouse('mousemove',0,0,a,b);
        else if(cmd==='wheel')mouse('wheel',0,n);
        else if(cmd==='click'){
            const mask=n===2?2:1;
            const down=held&mask;
            held=a?held|mask:held&~mask;
            mouse(a?'mousedown':'mouseup',n);
            if(!a && down)mouse(n===2?'contextmenu':'click',n);
        }
    };
    window.addEventListener('blur',clear);
    window.addEventListener('pagehide',clear);
    document.addEventListener('focusin',()=>{if(editable())clear()});
})();
"""
}
