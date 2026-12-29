package com.webtoapp.core.webview

import com.webtoapp.data.model.ViewportMode
import com.webtoapp.data.model.WebViewConfig
import com.webtoapp.data.model.activeViewport
import com.webtoapp.data.model.fixedViewportWidth
import com.webtoapp.data.model.pageScale

internal fun viewportDocumentScript(web: WebViewConfig, desktop: Boolean = false): String? {
    if (!web.javaScriptEnabled) return null
    val fit = web.activeViewport == ViewportMode.FIT_SCREEN
    if (desktop) return FIT_CANVAS.takeIf { fit }
    val width = web.fixedViewportWidth
    if (!fit && width == null && web.zoomEnabled) return null
    val layout = when {
        fit -> "width=device-width,initial-scale=1"
        width != null -> "width=$width"
        else -> ""
    }
    val manual = when {
        web.zoomEnabled -> "user-scalable=yes"
        web.pageScale != 10000 -> {
            val scale = web.pageScale / 10000.0
            "user-scalable=no,minimum-scale=$scale,maximum-scale=$scale"
        }
        else -> "user-scalable=no"
    }
    val script = """
        (function(){
            if(window!==top)return;
            function apply(){
                if(!document.head)return;
                var meta=document.querySelector('meta[name="viewport" i]')||document.createElement('meta');
                var layout='$layout';
                var parts=(meta.content||'').split(/[,;]/).filter(function(item){
                    var key=item.split('=')[0].trim().toLowerCase();
                    if(key==='width'||key==='initial-scale')return !layout;
                    return key&&key!=='maximum-scale'&&key!=='minimum-scale'&&key!=='user-scalable';
                });
                if(layout)parts.push(layout);
                parts.push('$manual');
                meta.name='viewport';
                meta.content=parts.join(',');
                if(!meta.parentNode)document.head.appendChild(meta);
            }
            if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',apply,{once:true});
            else apply();
        })();
    """.trimIndent()
    return if (fit) script + FIT_CANVAS else script
}

private const val FIT_CANVAS = """
(function(){
    if(window!==top)return;
    if(typeof window.__wtaFitCanvas==='function'){window.__wtaFitCanvas();return;}
    var current, saved, frame;
    var keys=['transform-origin','transform','position','left','top'];
    function clear(){
        if(!current)return;
        keys.forEach(function(key,index){
            var old=saved[index];
            if(old[0])current.style.setProperty(key,old[0],old[1]);
            else current.style.removeProperty(key);
        });
        current=null;
    }
    function fit(){
        clear();
        var w=window.innerWidth,h=window.innerHeight;
        if(!w||!h||!document.body)return;
        var targets=['#unity-container','#unity-canvas','#gameContainer','#game-container','#canvas','canvas'];
        for(var i=0;i<targets.length;i++){
            var el=document.querySelector(targets[i]);
            if(!el||!el.offsetWidth||!el.offsetHeight)continue;
            var width=el.offsetWidth,height=el.offsetHeight;
            var scale=Math.min(w/width,h/height);
            if(scale>=1)continue;
            current=el;
            saved=keys.map(function(key){return [el.style.getPropertyValue(key),el.style.getPropertyPriority(key)];});
            el.style.transformOrigin='0 0';
            el.style.transform='scale('+scale+')';
            el.style.position='absolute';
            el.style.left=((w-width*scale)/2)+'px';
            el.style.top=((h-height*scale)/2)+'px';
            break;
        }
    }
    function schedule(){
        cancelAnimationFrame(frame);
        frame=requestAnimationFrame(fit);
    }
    window.__wtaFitCanvas=schedule;
    window.addEventListener('resize',schedule);
    window.addEventListener('pageshow',schedule);
    function start(){
        schedule();
        setTimeout(schedule,300);
        setTimeout(schedule,1000);
        setTimeout(schedule,3000);
    }
    if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',start,{once:true});
    else start();
})();
"""
