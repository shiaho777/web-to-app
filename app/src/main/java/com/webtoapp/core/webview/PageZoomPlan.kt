package com.webtoapp.core.webview

import android.webkit.WebView
import java.math.BigDecimal
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

internal val pageZoomRange = 2500..50000

internal fun pageZoomValue(percent: Int, basisPoints: Int?): Int =
    basisPoints?.takeIf { it in pageZoomRange }
        ?: (percent.takeIf { it > 0 } ?: 100).coerceAtMost(Int.MAX_VALUE / 100) * 100

internal fun formatPageZoom(basisPoints: Int): String =
    BigDecimal.valueOf(basisPoints.toLong(), 2).stripTrailingZeros().toPlainString()

internal data class PageZoomPlan(
    val zoomActive: Boolean,
    val initialScalePercent: Int,
    val preciseZoom: Int? = null
)

internal fun planPageZoom(pageZoomPercent: Int, initialScaleField: Int, basisPoints: Int? = null): PageZoomPlan {
    val value = pageZoomValue(pageZoomPercent, basisPoints)
    if (value == 10000) return PageZoomPlan(false, initialScaleField.coerceAtLeast(0))
    return PageZoomPlan(true, (value / 100.0).roundToInt(), basisPoints?.takeIf { it in pageZoomRange })
}

internal fun WebView.applySystemPageZoom(zoomPercent: Int, preciseZoom: Int? = null) {
    settings.useWideViewPort = false
    settings.loadWithOverviewMode = false
    settings.textZoom = 100
    val density = resources.displayMetrics.density
    val initial = if (preciseZoom == null) {
        (zoomPercent * density).roundToInt()
    } else {
        val targetScale = preciseZoom / 10000.0 * density
        val widthPx = width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        val layoutWidthWithHeadroom = ceil(widthPx / targetScale) + 1
        floor(100.0 * widthPx / layoutWidthWithHeadroom).toInt()
    }
    setInitialScale(initial.coerceAtLeast(1))
}

internal class PageZoomCorrection(private val basisPoints: Int) {
    private var pending = true

    fun onVisible(view: WtaWebView) {
        if (!pending) return
        pending = false
        view.postVisualStateCallback(0, object : WebView.VisualStateCallback() {
            @Suppress("DEPRECATION")
            override fun onComplete(requestId: Long) {
                if (view.pageZoomCorrection !== this@PageZoomCorrection) return
                view.pageZoomCorrection = null
                val target = basisPoints / 10000f * view.resources.displayMetrics.density
                val factor = target / view.scale
                if (factor > 1f && factor <= 100f) view.zoomBy(factor)
            }
        })
    }
}

internal fun pageZoomDocumentScript(pageZoomPercent: Int, basisPoints: Int? = null): String? {
    val value = pageZoomValue(pageZoomPercent, basisPoints)
    if (value == 10000) return null
    return PAGE_ZOOM_JS.replace("PCT_PLACEHOLDER", formatPageZoom(value))
}

private const val PAGE_ZOOM_JS = """(function(){
'use strict';
try{if(window.top!==window)return;}catch(e){return;}
var PCT=PCT_PLACEHOLDER;
var Z=PCT/100;
var value=String(Z);
var KEY='__wtaPageZoomBudget';
var gaveUp=false;
function meta(){return document.querySelector('meta[name="viewport" i]');}
function scaleOf(m){
var parts=((m&&m.getAttribute('content'))||'').split(',');
for(var i=0;i<parts.length;i++){
var kv=parts[i].split('=');
if((kv[0]||'').trim().toLowerCase()==='initial-scale')return parseFloat((kv[1]||'').trim());
}
return NaN;
}
function stop(){
gaveUp=true;
if(window.__wtaPageZoomMo){window.__wtaPageZoomMo.disconnect();window.__wtaPageZoomMo=null;}
}
function budgetOk(){
try{
var s=window.sessionStorage;
if(!s)return true;
var now=Date.now();
var raw=s.getItem(KEY);
var n=0,t=now;
if(raw){var p=raw.split(':');n=parseInt(p[0],10)||0;t=parseInt(p[1],10)||now;}
if(now-t>10000){n=0;t=now;}
if(n>=8){stop();return false;}
s.setItem(KEY,(n+1)+':'+t);
return true;
}catch(e){return true;}
}
function patch(m){
var parts=(m.getAttribute('content')||'').split(',');
var out=[];
var scale=false,max=false,min=false;
for(var i=0;i<parts.length;i++){
var raw=parts[i];
var kv=raw.split('=');
var key=(kv[0]||'').trim().toLowerCase();
if(!key)continue;
var val=(kv[1]||'').trim();
if(key==='initial-scale'){out.push('initial-scale='+value);scale=true;}
else if(key==='maximum-scale'){var mx=parseFloat(val);out.push('maximum-scale='+((isFinite(mx)&&mx>Z)?val:value));max=true;}
else if(key==='minimum-scale'){var mn=parseFloat(val);out.push('minimum-scale='+((isFinite(mn)&&mn<Z)?val:value));min=true;}
else out.push(raw.trim());
}
if(!scale)out.push('initial-scale='+value);
if(!max)out.push('maximum-scale=5');
if(!min)out.push('minimum-scale=0.25');
m.setAttribute('content',out.join(','));
}
function apply(){
if(gaveUp)return;
var el=meta();
if(!el){
if(!document.head)return;
if(!budgetOk())return;
el=document.createElement('meta');
el.setAttribute('name','viewport');
el.setAttribute('content','width=device-width, initial-scale='+value);
document.head.appendChild(el);
return;
}
if(scaleOf(el)===Z)return;
if(!budgetOk())return;
patch(el);
}
function watch(){
if(window.__wtaPageZoomWatched)return;
window.__wtaPageZoomWatched=true;
var root=document.documentElement||document;
if(typeof MutationObserver==='function'&&root){
window.__wtaPageZoomMo=new MutationObserver(function(){apply();});
window.__wtaPageZoomMo.observe(root,{childList:true,subtree:true,attributes:true,attributeFilter:['content']});
}
}
if(window.__wtaPageZoomPercent===PCT){apply();return;}
window.__wtaPageZoomPercent=PCT;
if(document.readyState==='loading'){
watch();
document.addEventListener('DOMContentLoaded',function(){watch();apply();});
}else{
apply();
watch();
}
})();"""
