package com.webtoapp.core.errorpage

import com.webtoapp.core.logging.redactAuthParameters

class ErrorPageManager(
    private val config: ErrorPageConfig,
    private val palette: androidx.compose.material3.ColorScheme? = null
) {
    private val themeCss get() = ErrorPageStyles.palette(palette ?: com.webtoapp.ui.theme.RuntimeSurface.colors)

    private fun formatErrorCode(code: Int): String {
        return when (code) {
            -1 -> "ERR_UNKNOWN"
            -2 -> "ERR_HOST_LOOKUP"
            -6 -> "ERR_CONNECT"
            -7 -> "ERR_TIMEOUT"
            -8 -> "ERR_REDIRECT_LOOP"
            -10 -> "ERR_UNSUPPORTED_SCHEME"
            -11 -> "ERR_FAILED_SSL_HANDSHAKE"
            -14 -> "ERR_FILE_NOT_FOUND"
            -15 -> "ERR_TOO_MANY_REQUESTS"
            404 -> "ERR_404"
            500, 502, 503, 504 -> "ERR_$code"
            else -> "ERR · $code"
        }
    }

    fun generateHttpErrorPage(statusCode: Int, description: String, url: String?, method: String?): String? =
        generateErrorPage(statusCode, description, description, url, allowAutoRetry = method == "GET")

    fun generateErrorPage(errorCode: Int, description: String, failedUrl: String?): String? =
        generateErrorPage(errorCode, description, description, failedUrl)

    @Suppress("UNUSED_PARAMETER")
    fun generateErrorPage(
        errorCode: Int,
        description: String,
        rawDescription: String,
        failedUrl: String?,
        allowAutoRetry: Boolean = true
    ): String? {
        val diagnostic = NetworkErrorDiagnostics.diagnose(
            rawDescription = rawDescription,
            errorCode = errorCode,
            failedUrl = failedUrl,
            language = config.language,
        )
        val report = buildErrorPageReport(errorCode, description, rawDescription, failedUrl, diagnostic)
        return when (config.mode) {
            ErrorPageMode.DEFAULT -> diagnostic?.let { generateBuiltInPage(errorCode, failedUrl, it, report, allowAutoRetry = false) }
            ErrorPageMode.BUILTIN_STYLE -> generateBuiltInPage(errorCode, failedUrl, diagnostic, report, allowAutoRetry)
            ErrorPageMode.CUSTOM_HTML -> config.customHtml
            ErrorPageMode.CUSTOM_MEDIA -> generateMediaPage(failedUrl)
            ErrorPageMode.SUPPRESSED -> null
        }
    }

    private data class I18nStrings(
        val title: String,
        val subtitle: String,
        val retryButton: String,
        val autoRetryPrefix: String,
        val autoRetrySuffix: String,
        val gameLink: String,
        val gameLabel: String,
        val gameClose: String,
        val copyDetails: String,
        val showDetails: String,
        val hideDetails: String,
        val copied: String,
        val dir: String,
        val langCode: String
    )

    private fun getStrings(): I18nStrings {
        return when (config.language.uppercase()) {
            "CHINESE" -> I18nStrings(
                title = "无法访问此网站",
                subtitle = "请检查网络连接后重试",
                retryButton = "重试",
                autoRetryPrefix = "将在 ",
                autoRetrySuffix = " 秒后重试",
                gameLink = "等待时玩个小游戏",
                gameLabel = "小游戏",
                gameClose = "关闭",
                copyDetails = "复制详细信息",
                showDetails = "显示详细信息",
                hideDetails = "隐藏详细信息",
                copied = "已复制",
                dir = "ltr",
                langCode = "zh"
            )
            "ARABIC" -> I18nStrings(
                title = "تعذّر الوصول إلى الموقع",
                subtitle = "يُرجى التحقّق من اتصالك بالإنترنت والمحاولة مرة أخرى",
                retryButton = "إعادة المحاولة",
                autoRetryPrefix = "إعادة المحاولة خلال ",
                autoRetrySuffix = " ثوانٍ",
                gameLink = "جرّب لعبة أثناء الانتظار",
                gameLabel = "لعبة",
                gameClose = "إغلاق",
                copyDetails = "نسخ التفاصيل",
                showDetails = "عرض التفاصيل",
                hideDetails = "إخفاء التفاصيل",
                copied = "تم النسخ",
                dir = "rtl",
                langCode = "ar"
            )

            else -> I18nStrings(
                title = "This site can\u2019t be reached",
                subtitle = "Check your internet connection and try again",
                retryButton = "Retry",
                autoRetryPrefix = "Retrying in ",
                autoRetrySuffix = "s",
                gameLink = "Play a game while you wait",
                gameLabel = "Game",
                gameClose = "Close",
                copyDetails = "Copy details",
                showDetails = "Show details",
                hideDetails = "Hide details",
                copied = "Copied",
                dir = "ltr",
                langCode = "en"
            )
        }
    }

    private fun generateBuiltInPage(
        errorCode: Int,
        failedUrl: String?,
        diagnostic: NetworkErrorDiagnostics.Diagnostic?,
        report: String,
        allowAutoRetry: Boolean
    ): String {
        val fallback = config.mode == ErrorPageMode.DEFAULT
        val style = if (fallback) ErrorPageStyle.SATELLITE else config.builtInStyle
        val label = diagnostic?.key ?: formatErrorCode(errorCode)
        val strings = getStrings()
        val retryBtnText = config.retryButtonText.ifBlank { strings.retryButton }
        val showGame = !fallback && config.showMiniGame
        val gameType = config.miniGameType
        val autoRetry = if (!allowAutoRetry || diagnostic?.key == "ERR_CONTENT_LENGTH_MISMATCH" ||
            HttpErrorPolicy.isAuthorizationCallback(failedUrl)
        ) 0 else config.autoRetrySeconds

        return """
<!DOCTYPE html>
<html lang="${strings.langCode}" dir="${strings.dir}">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<style>
$themeCss
${ErrorPageStyles.layout(style)}
</style>
</head>
<body>
<main>
<div class="error-code">${escapeHtml(label)}</div>
<h1>${escapeHtml(diagnostic?.title ?: strings.title)}</h1>
<p class="subtitle">${escapeHtml(diagnostic?.cause ?: strings.subtitle)}</p>

${if (diagnostic != null) renderDiagnosticCard(diagnostic) else ""}

<button class="retry-btn" onclick="retryLoad()">${escapeHtml(retryBtnText)}</button>

${if (autoRetry > 0) """<div class="auto-retry" id="autoRetry">${strings.autoRetryPrefix}<span id="countdown">$autoRetry</span>${strings.autoRetrySuffix}</div>""" else ""}

${if (showGame) """<button class="game-link" onclick="showGame()">${strings.gameLink}</button>""" else ""}



${errorDetailsHtml(report, strings)}
</main>

${if (showGame) """
<div class="game-overlay" id="gameOverlay">
    <div class="game-header">
        <span>${strings.gameLabel}</span>
        <button class="game-close" onclick="hideGame()">${strings.gameClose}</button>
    </div>
    <canvas id="gameCanvas" width="300" height="380"></canvas>
</div>
""" else ""}

${retryScript(failedUrl, autoRetry, showGame, gameType)}
</body>
</html>
        """.trimIndent()
    }

    private fun retryScript(failedUrl: String?, autoRetry: Int, showGame: Boolean, gameType: MiniGameType): String {
        val safeUrl = failedUrl
            ?.let { com.webtoapp.util.JsStrings.escape(it) }
            ?.replace("</", "<\\/")
            ?: ""
        val gameJs = if (showGame) ErrorPageGames.getGameJs(gameType) else ""
        return """
<script>
var __retryUrl='$safeUrl';
function retryLoad(){
    if(__retryUrl)location.href=__retryUrl;
    else location.reload();
}
${if (autoRetry > 0) """
var __autoRetryTimer=null;
function __stopAutoRetry(){if(__autoRetryTimer){clearInterval(__autoRetryTimer);__autoRetryTimer=null;}}
function __startAutoRetry(){
    if(__autoRetryTimer)return;
    var sec=$autoRetry,el=document.getElementById('countdown');
    __autoRetryTimer=setInterval(function(){
        sec--;if(el)el.textContent=sec;
        if(sec<=0){__stopAutoRetry();retryLoad();}
    },1000);
}
__startAutoRetry();
""" else ""}

${if (showGame) """
var __gameStarted=false;
function showGame(){
    ${if (autoRetry > 0) "__stopAutoRetry();" else ""}
    document.getElementById('gameOverlay').classList.add('active');
    if(!__gameStarted){__gameStarted=true;startGame();}
}
function hideGame(){document.getElementById('gameOverlay').classList.remove('active');${if (autoRetry > 0) "__startAutoRetry();" else ""}}
function startGame(){
    $gameJs
}
""" else ""}
</script>
"""
    }

    private fun generateMediaPage(failedUrl: String?): String {
        val strings = getStrings()
        val mediaPath = config.customMediaPath ?: ""
        val retryBtnText = config.retryButtonText.ifBlank { strings.retryButton }
        val isVideo = mediaPath.endsWith(".mp4") || mediaPath.endsWith(".webm")
        val safeUrl = failedUrl
            ?.let { com.webtoapp.util.JsStrings.escape(it) }
            ?.replace("</", "<\\/")
            ?: ""
        val attrSafeUrl = safeUrl.replace("\\\"", "&quot;")

        val mediaSrc = resolveMediaSrc(mediaPath, isVideo)

        val mediaHtml = if (mediaSrc != null) {
            if (isVideo) {
                """<div class="video-wrapper"><video id="v" src="$mediaSrc" loop playsinline preload="metadata"></video><div class="video-overlay" id="overlay"><div class="play-btn" id="playBtn"></div></div><div class="video-controls" id="controls"><button class="ctrl-btn" id="ctrlPlay"></button><input type="range" class="seek-bar" id="seekBar" min="0" max="100" value="0" step="0.1"><span class="time-label" id="timeLabel">0:00 / 0:00</span></div></div>"""
            } else {
                """<img src="$mediaSrc" style="max-width:80%;max-height:50vh;border-radius:12px;object-fit:contain;" alt=""/>"""
            }
        } else {
            """<div style="color:var(--muted);font-size:14px;padding:40px;">${escapeHtml(strings.title)}</div>"""
        }

        return """
<!DOCTYPE html>
<html lang="${strings.langCode}" dir="${strings.dir}">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no">
<style>
$themeCss
*{margin:0;padding:0;box-sizing:border-box;}
body{
    font-family:'Google Sans','Roboto',-apple-system,BlinkMacSystemFont,'Segoe UI',system-ui,sans-serif;
    display:flex;flex-direction:column;align-items:center;justify-content:center;
    min-height:100vh;padding:24px;text-align:center;
    background:var(--page);color:var(--ink);
}
.media-container{margin-bottom:24px;}
.retry-btn{
    display:inline-flex;align-items:center;justify-content:center;
    min-height:48px;padding:0 28px;border-radius:24px;
    border:none;
    background:var(--action);color:var(--label);font-size:14px;font-weight:500;cursor:pointer;
    font-family:inherit;
}
.retry-btn:active{opacity:.86;}
.video-wrapper{position:relative;display:inline-block;max-width:80%;max-height:50vh;border-radius:12px;overflow:hidden;background:var(--card);}
.video-wrapper video{display:block;max-width:100%;max-height:50vh;object-fit:contain;}
.video-overlay{position:absolute;inset:0;display:flex;align-items:center;justify-content:center;cursor:pointer;transition:opacity .2s;}
.video-overlay.hidden{opacity:0;pointer-events:none;}
.play-btn{width:64px;height:64px;border-radius:50%;background:var(--soft);display:flex;align-items:center;justify-content:center;}
.play-btn::before{content:'';border-style:solid;border-width:13px 0 13px 22px;border-color:transparent transparent transparent var(--strong);margin-left:5px;}
.play-btn.playing::before{border:none;width:20px;height:24px;border-left:7px solid var(--strong);border-right:7px solid var(--strong);margin-left:0;}
.video-controls{position:absolute;bottom:0;left:0;right:0;display:flex;align-items:center;gap:8px;padding:6px 10px;background:var(--card);opacity:0;transition:opacity .2s;}
.video-wrapper:hover .video-controls,.video-wrapper.show-controls .video-controls{opacity:1;}
.ctrl-btn{flex-shrink:0;width:28px;height:28px;border:none;background:transparent;cursor:pointer;padding:0;position:relative;}
.ctrl-btn::before{content:'';position:absolute;top:50%;left:50%;transform:translate(-50%,-50%);border-style:solid;border-width:10px 0 10px 16px;border-color:transparent transparent transparent var(--ink);}
.ctrl-btn.playing::before{border:none;width:14px;height:18px;border-left:5px solid var(--ink);border-right:5px solid var(--ink);}
.seek-bar{flex:1;-webkit-appearance:none;appearance:none;height:4px;border-radius:2px;background:var(--panel);cursor:pointer;outline:none;}
.seek-bar::-webkit-slider-thumb{-webkit-appearance:none;appearance:none;width:14px;height:14px;border-radius:50%;background:var(--action);cursor:pointer;}
.seek-bar::-moz-range-thumb{width:14px;height:14px;border-radius:50%;background:var(--action);cursor:pointer;border:none;}
.seek-bar:active::-webkit-slider-thumb{width:18px;height:18px;}
.time-label{flex-shrink:0;color:var(--ink);font-size:11px;font-family:monospace;white-space:nowrap;}
</style>
</head>
<body>
<div class="media-container">$mediaHtml</div>
<button class="retry-btn" onclick="var u='$attrSafeUrl';if(u)location.href=u;else location.reload();">${escapeHtml(retryBtnText)}</button>
<script>
(function(){
    var v=document.getElementById('v');if(!v)return;
    var overlay=document.getElementById('overlay');
    var playBtn=document.getElementById('playBtn');
    var ctrlPlay=document.getElementById('ctrlPlay');
    var seekBar=document.getElementById('seekBar');
    var timeLabel=document.getElementById('timeLabel');
    var wrapper=v.closest('.video-wrapper');
    function fmt(s){if(!isFinite(s))return'0:00';var m=Math.floor(s/60),sec=Math.floor(s%60);return m+':'+(sec<10?'0':'')+sec;}
    function togglePlay(){if(v.paused){v.play();}else{v.pause();}}
    function updatePlayState(){var p=!v.paused;playBtn.classList.toggle('playing',p);ctrlPlay.classList.toggle('playing',p);overlay.classList.toggle('hidden',p);}
    if(playBtn)playBtn.addEventListener('click',function(e){e.stopPropagation();togglePlay();});
    if(overlay)overlay.addEventListener('click',togglePlay);
    if(ctrlPlay)ctrlPlay.addEventListener('click',function(e){e.stopPropagation();togglePlay();});
    if(seekBar){seekBar.addEventListener('input',function(){if(v.duration){v.currentTime=(seekBar.value/100)*v.duration;}});}
    v.addEventListener('timeupdate',function(){if(v.duration&&!seekBar.dragging){seekBar.value=(v.currentTime/v.duration)*100;}timeLabel.textContent=fmt(v.currentTime)+' / '+fmt(v.duration);});
    v.addEventListener('loadedmetadata',function(){timeLabel.textContent=fmt(v.currentTime)+' / '+fmt(v.duration);});
    if(seekBar){seekBar.addEventListener('touchstart',function(){seekBar.dragging=true;});seekBar.addEventListener('mousedown',function(){seekBar.dragging=true;});seekBar.addEventListener('touchend',function(){seekBar.dragging=false;});seekBar.addEventListener('mouseup',function(){seekBar.dragging=false;});}
    v.addEventListener('play',updatePlayState);
    v.addEventListener('pause',updatePlayState);
    v.addEventListener('ended',updatePlayState);
    v.addEventListener('click',togglePlay);
    var hideTimer;function showControls(){wrapper.classList.add('show-controls');clearTimeout(hideTimer);hideTimer=setTimeout(function(){wrapper.classList.remove('show-controls');},3000);}
    if(wrapper){wrapper.addEventListener('touchstart',showControls,{passive:true});wrapper.addEventListener('mousemove',showControls);}
    v.play().catch(function(){});
    showControls();
})();
</script>
</body>
</html>
        """.trimIndent()
    }

    private fun resolveMediaSrc(mediaPath: String, isVideo: Boolean): String? {
        if (mediaPath.isBlank()) return null

        if (mediaPath.startsWith("data:") || mediaPath.startsWith("http://") ||
            mediaPath.startsWith("https://") || mediaPath.startsWith("file://")) {
            return mediaPath
        }

        return try {
            val file = java.io.File(mediaPath)
            if (!file.exists() || !file.canRead()) return null

            val fileLen = file.length()
            if (!isVideo && fileLen in 1..MAX_BASE64_MEDIA_SIZE) {
                val mime = "image/png"
                val base64 = encodeFileToBase64(file)
                if (base64 != null) {
                    "data:$mime;base64,$base64"
                } else {
                    "file://${file.absolutePath}"
                }
            } else {
                "file://${file.absolutePath}"
            }
        } catch (e: Throwable) {
            null
        }
    }

    private fun encodeFileToBase64(file: java.io.File): String? {
        return try {
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            val output = java.io.ByteArrayOutputStream()
            file.inputStream().use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    output.write(buffer, 0, read)
                }
            }
            android.util.Base64.encodeToString(output.toByteArray(), android.util.Base64.NO_WRAP)
        } catch (e: OutOfMemoryError) {
            null
        }
    }

    private companion object {
        private const val MAX_BASE64_MEDIA_SIZE = 2L * 1024 * 1024
    }

    private fun renderDiagnosticCard(diag: NetworkErrorDiagnostics.Diagnostic): String {
        val severityClass = when (diag.severity) {
            NetworkErrorDiagnostics.Severity.ERROR -> "diag-error"
            NetworkErrorDiagnostics.Severity.WARNING -> "diag-warning"
            NetworkErrorDiagnostics.Severity.INFO -> "diag-info"
        }
        val strings = getStrings()
        val head = when (strings.langCode) {
            "en" -> "What to try"
            "ar" -> "حلول مقترحة"
            else -> "建议排查"
        }
        val items = diag.suggestions.joinToString("") { "<li>${escapeHtml(it)}</li>" }
        return """<div class="diag-card $severityClass"><div class="diag-head">$head</div><ul class="diag-list">$items</ul></div>"""
    }

    private fun buildErrorPageReport(
        errorCode: Int,
        description: String,
        rawDescription: String,
        failedUrl: String?,
        diagnostic: NetworkErrorDiagnostics.Diagnostic?
    ): String {
        val sb = StringBuilder()
        sb.appendLine("===== WebToApp Page Error =====")
        sb.appendLine("url: ${failedUrl ?: "-"}")
        sb.appendLine("errorCode: $errorCode (${formatErrorCode(errorCode)})")
        sb.appendLine("description: $description")
        if (rawDescription != description) sb.appendLine("rawDescription: $rawDescription")
        if (diagnostic != null) {
            sb.appendLine("diagnosticKey: ${diagnostic.key}")
            sb.appendLine("diagnosticTitle: ${diagnostic.title}")
            sb.appendLine("diagnosticCause: ${diagnostic.cause}")
            if (diagnostic.suggestions.isNotEmpty()) {
                sb.appendLine("suggestions:")
                diagnostic.suggestions.forEach { sb.appendLine("  - $it") }
            }
        }
        sb.appendLine("androidSdk: ${android.os.Build.VERSION.SDK_INT}")
        sb.appendLine("device: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
        sb.appendLine("time: ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date())}")
        sb.append("===============================")
        return redactAuthParameters(sb.toString())
    }

    private fun jsEscape(raw: String): String = raw
        .replace("\\", "\\\\")
        .replace("`", "\\`")
        .replace("$", "\\$")

    private fun errorDetailsHtml(report: String, strings: I18nStrings): String {
        val reportJs = jsEscape(report)
        return """
<div class="wta-err-actions">
    <button class="wta-err-btn" onclick="wtaCopyDetails()" id="wtaCopyBtn">${escapeHtml(strings.copyDetails)}</button>
    <button class="wta-err-btn" onclick="wtaToggleDetails()" id="wtaToggleBtn" aria-expanded="false" aria-controls="wtaErrDetails">${escapeHtml(strings.showDetails)}</button>
</div>
<pre class="wta-err-details" id="wtaErrDetails">${escapeHtml(report)}</pre>
<script>
var __wtaReport=`$reportJs`;
var __wtaShow='${jsEscape(strings.showDetails)}';
var __wtaHide='${jsEscape(strings.hideDetails)}';
var __wtaCopied='${jsEscape(strings.copied)}';
var __wtaCopyLabel='${jsEscape(strings.copyDetails)}';
function wtaToggleDetails(){
    var d=document.getElementById('wtaErrDetails');
    var b=document.getElementById('wtaToggleBtn');
    b.setAttribute('aria-expanded',d.style.display!=='block');
    if(d.style.display==='block'){d.style.display='none';b.textContent=__wtaShow;}
    else{d.style.display='block';b.textContent=__wtaHide;}
}
function wtaCopyDetails(){
    var ok=false;
    try{
        var ta=document.createElement('textarea');
        ta.value=__wtaReport;ta.style.position='fixed';ta.style.left='-9999px';
        document.body.appendChild(ta);ta.focus();ta.select();
        ok=document.execCommand('copy');document.body.removeChild(ta);
    }catch(e){ok=false;}
    if(!ok&&navigator.clipboard){try{navigator.clipboard.writeText(__wtaReport);ok=true;}catch(e){}}
    var b=document.getElementById('wtaCopyBtn');
    if(b){b.textContent=__wtaCopied;setTimeout(function(){b.textContent=__wtaCopyLabel;},1500);}
}
</script>
"""
    }

    private fun escapeHtml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")
}
