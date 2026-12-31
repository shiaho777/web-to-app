package com.webtoapp.core.desktopbuilder

import com.webtoapp.ui.theme.tonalSurfaces
import com.webtoapp.core.announcement.palette
import com.webtoapp.data.model.unifyBrowserContent
import com.webtoapp.data.model.refreshIntervalSeconds
import com.webtoapp.core.host.ProjectProxyInput
import com.webtoapp.data.model.unifyNotifications
import com.webtoapp.data.model.desktopOfflinePolicy
import com.webtoapp.core.kernel.browserIdentity
import com.webtoapp.core.kernel.projectUserAgent
import com.webtoapp.data.model.notificationCapabilities
import com.webtoapp.data.model.readingPolicy
import com.webtoapp.data.model.resolvedBrowserSettings
import com.webtoapp.data.model.hasToolbarControls
import com.webtoapp.data.model.isBrowserToolbarVisible
import com.webtoapp.core.apkbuilder.SmartNotificationExport

import com.webtoapp.core.activation.ActivationCertPin
import com.webtoapp.core.apkbuilder.ApkBuilder
import com.webtoapp.data.model.RemoteActivationTrustMode
import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.decodeHex
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.i18n.AppLanguage
import com.webtoapp.core.shell.GodotAndroidRuntime
import com.webtoapp.data.model.pageScale
import com.webtoapp.data.model.fixedViewportWidth
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.CleartextPolicy
import com.webtoapp.data.model.CleartextMode
import com.webtoapp.data.model.DownloadLocationMode
import com.webtoapp.data.model.NetworkTrustConfig
import com.webtoapp.data.model.resolveCleartext
import com.webtoapp.data.model.JsOpenWindowsPolicy
import com.webtoapp.data.model.WebApp
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONArray
import org.json.JSONObject

internal val AppType.supportsDesktop: Boolean
    get() = when (this) {
        AppType.WEB, AppType.HTML, AppType.IMAGE, AppType.VIDEO, AppType.GALLERY, AppType.MULTI_WEB,
        AppType.NODEJS_APP, AppType.PHP_APP, AppType.PYTHON_APP, AppType.WORDPRESS, AppType.GO_APP,
        AppType.FRONTEND -> true
        else -> false
    }

internal val WebApp.supportsDesktop: Boolean
    get() = when (appType) {
        AppType.NODEJS_APP -> nodejsConfig != null
        AppType.PHP_APP -> phpAppConfig != null
        AppType.PYTHON_APP -> pythonAppConfig != null
        AppType.WORDPRESS -> wordpressConfig != null
        AppType.GO_APP -> goAppConfig != null
        AppType.FRONTEND -> htmlConfig != null
        else -> appType.supportsDesktop
    }

internal class DesktopProject(val app: WebApp, val dependencyArchive: android.net.Uri? = null, val autoDependencies: Boolean = true,
    val inputs: DesktopInputs = DesktopInputs(),
    private val schemes: com.webtoapp.ui.appearance.AppearanceColors? = null,
    private val themeMode: String = "SYSTEM"
) {
    val notifications = SmartNotificationExport(app.unifyNotifications().apkExportConfig)
    val name = app.name.trim()
    val identifier = ApkBuilder.resolvePackageName(app).replace('_', '-')
    private val versionParts = app.apkExportConfig?.customVersionName?.trim()?.takeIf { it.isNotEmpty() }
        ?.split('.') ?: listOf("1", "0", "0")
    val version = versionParts.map { it.toUIntOrNull()?.toString() ?: it }.let {
        (it + List((3 - it.size).coerceAtLeast(0)) { "0" }).joinToString(".")
    }
    val code = app.apkExportConfig?.customVersionCode ?: 1
    val server = DesktopServer.forApp(app)
    val godot = app.appType == AppType.FRONTEND && app.apkExportConfig?.engineType == GodotAndroidRuntime.engineType
    val engine = if (godot) "godot" else server?.engine
    val generated = app.appType in setOf(AppType.IMAGE, AppType.VIDEO, AppType.GALLERY, AppType.MULTI_WEB)
    val webMedia = !generated || app.appType == AppType.MULTI_WEB
    private val local = app.htmlConfig.takeIf { app.appType == AppType.HTML || app.appType == AppType.FRONTEND }
    val sites = app.multiWebConfig?.sites.orEmpty().filter { it.enabled }.sortedBy { it.sortIndex }
    private val projectWeb = app.unifyBrowserContent().webViewConfig
    val javaScript = generated || !godot && projectWeb.javaScriptEnabled
    internal val web = projectWeb.copy(javaScriptEnabled = javaScript).resolvedBrowserSettings()
    val storage = web.domStorageEnabled
    val persistentNotification = !godot && web.notificationCapabilities(notifications.webApi, javaScript).notificationPersistent
    val google = javaScript && web.enableNativeBridge && web.nativeBridgeCapabilities.googleSignIn && !godot
    val camera = javaScript && !godot && app.apkExportConfig?.runtimePermissions?.camera == true
    val microphone = javaScript && !godot && app.apkExportConfig?.runtimePermissions?.microphone == true
    val location = javaScript && !godot && web.geolocationEnabled
    val systemFiles = javaScript && !godot && web.openWithEnabled
    val gecko = app.apkExportConfig?.engineType?.let { it == "GECKOVIEW" } ?: (web.dnsConfig.echEffective || web.dnsMode == "DOH")
    val fullscreen = web.hideToolbar
    val toolbar = javaScript && isBrowserToolbarVisible(web.browserToolbarEnabled, web.hasToolbarControls)
    val privateDownloads = web.downloadLocationMode == DownloadLocationMode.APP_PRIVATE
    private val trust = app.apkExportConfig?.networkTrustConfig ?: NetworkTrustConfig()
    val cleartext = trust.resolveCleartext(buildSet {
        addAll(CleartextPolicy.targets(app.appType.name, app.url, false))
        if (!godot) notifications.endpoints().forEach { addAll(CleartextPolicy.targets("WEB", it, false)) }
        if (app.appType == AppType.MULTI_WEB) {
            sites.forEach { addAll(CleartextPolicy.targets("WEB", it.url, false)) }
        }
        if (web.failoverEnabled) web.failoverUrls.forEach { addAll(CleartextPolicy.targets("WEB", it, false)) }
    })
    val remote = app.activationRemoteConfig?.takeIf { app.activationEnabled && it.enabled }
    val publicKey = remote?.publicKeyBase64?.replace("-----BEGIN PUBLIC KEY-----", "")
        ?.replace("-----END PUBLIC KEY-----", "")?.filterNot(Char::isWhitespace)
    val remotePin = remote?.takeIf { it.trustMode == RemoteActivationTrustMode.PINNED }?.let {
        ActivationCertPin.resolveFingerprint(it.pinnedCertificate)
    }
    private fun validRemote(): Boolean {
        val config = remote ?: return true
        val address = config.verifyUrl.toHttpUrlOrNull() ?: return false
        if (!address.isHttps || address.username.isNotEmpty() || address.password.isNotEmpty() || address.fragment != null) return false
        val key = publicKey?.decodeBase64() ?: return false
        if (key.size != 91 || !key.startsWith("3059301306072a8648ce3d020106082a8648ce3d03010703420004".decodeHex())) return false
        if (config.deliverUrl && app.appType != AppType.WEB) return false
        if (config.deliverUrl && config.encryptUrl && config.aesKeyBase64.trim().decodeBase64()?.size != 32) return false
        return config.trustMode != RemoteActivationTrustMode.PINNED ||
            remotePin != null && config.pinnedCertHost.equals(address.host, true)
    }
    private val dns = web.dnsConfig
    private val useDoh = web.dnsMode == "DOH" || dns.echEffective
    private val doh = dns.effectiveDohUrl.trim().toHttpUrlOrNull()?.takeIf {
        it.isHttps && it.username.isEmpty() && it.password.isEmpty() && it.fragment == null
    }
    private val hostEntries = web.hostsMappings.filter { web.hostsMappingEnabled && (it.host.isNotBlank() || it.ip.isNotBlank()) }
    private val hosts = hostEntries.mapNotNull { entry ->
        val host = CleartextPolicy.normalizeHost(entry.host.trim().trim('.')) ?: return@mapNotNull null
        val parts = entry.ip.trim().split('.')
        if (parts.size != 4 || parts.any { it.length !in 1..3 || it.any { c -> c !in '0'..'9' } || it.toInt() > 255 }) return@mapNotNull null
        host to parts.joinToString(".") { it.toInt().toString() }
    }
    private fun networkSettings() = JSONObject()
        .put("downloadLocation", web.downloadLocationMode.name)
        .put("downloadLabels", JSONArray(listOf(Strings.download, Strings.downloadLocationCustomPick, Strings.downloadSaveAs)))
        .put("hosts", JSONObject(hosts.toMap()))
        .put("doh", doh?.toString()?.takeIf { useDoh })
        .put("strict", dns.dohMode == "strict" || dns.bypassSystemDns)
        .put("ech", dns.echEffective)
        .put("http3", web.forceHttp3)
        .put("clientIdentity", if (web.clientCertificateAuthEnabled) JSONArray(listOf(
            Strings.clientCertificateAuthTitle, Strings.httpAuthPassword, Strings.confirm, Strings.btnCancel, Strings.invalidCertificate,
            systemIdentityTitle(), emptyIdentityList(), Strings.refresh, deviceIdentityError()
        )) else null)
        .put("isolate", web.enableCrossOriginIsolation)
        .put("database", web.databaseEnabled)
        .put("autofill", web.systemAutofillEnabled)
        .put("logins", web.geckoLoginsEnabled)
        .put("geo", location)
        .put("notifications", notifications.webApi)
        .put("optimize", web.performanceOptimization)
    private val routing = ProjectProxyInput(web, desktop = true)
    val pac = routing.pac
    val bypass = routing.bypass
    val proxy = routing.proxy
    val proxyTls = !godot && (proxy?.startsWith("https://") == true || pac != null)
    private val authenticated = !godot && routing.authenticated

    fun macNetworkRuntime(target: DesktopTarget): Boolean =
        target == DesktopTarget.MACOS_ARM64 && !godot && !gecko && (
            proxy != null || pac != null || hosts.isNotEmpty() || useDoh ||
                app.adBlockEnabled || web.clientCertificateAuthEnabled || web.forceHttp3 ||
                !trust.trustSystemCa || trust.customCaCertificates.isNotEmpty() ||
                offline.mode.bundled
            )

    fun bundlesBrowser(target: DesktopTarget): Boolean = gecko || macNetworkRuntime(target)

    val scripts = web.injectScripts.filter { javaScript && web.javaScriptEnabled && it.enabled && it.code.isNotBlank() }
    val blockPopups = web.jsOpenWindowsPolicy == JsOpenWindowsPolicy.BLOCK
    val downloads = web.downloadEnabled
    val floatingBack = javaScript && web.showFloatingBackButton
    val overscroll = !javaScript || web.overscrollEffectEnabled
    val freshSession = web.clearBrowsingDataOnLaunch
    val persistCookies = web.enableCookiePersistence
    val reading = web.readingPolicy(app.appType == AppType.WEB, desktop = true, scripts = javaScript, storage = storage)
    val resumeLastPage = reading.mode.onLaunch
    val refreshSeconds = web.refreshIntervalSeconds.takeIf { javaScript && web.autoRefreshEnabled }
    val showCountdown = refreshSeconds != null && web.autoRefreshShowCountdown
    private val backgroundColor = when (app.appType) {
        AppType.IMAGE, AppType.VIDEO -> app.mediaConfig?.backgroundColor
        AppType.GALLERY -> app.galleryConfig?.backgroundColor
        else -> local?.backgroundColor
    }
    val background = backgroundColor?.trim()?.removePrefix("#")
        ?.takeIf { it.length == 6 || it.length == 8 }
        ?.takeLast(6)?.takeIf { it.matches(Regex("[0-9a-fA-F]{6}")) }
        ?.chunked(2)?.map { it.toInt(16) }
    private val framedSites = app.appType == AppType.MULTI_WEB
    val zoom = if (framedSites) 10000 else web.pageScale
    val browser = web.browserIdentity(app.deviceDisguiseConfig, app.apkExportConfig?.isolationConfig.projectUserAgent())
    val userAgent = browser.identity.userAgent
    val url = if (app.appType == AppType.WEB) app.url.toHttpUrlOrNull() else null
    val mirrors = if (app.appType != AppType.WEB || !web.failoverEnabled || remote?.deliverUrl == true) emptyList()
        else web.failoverUrls.filter(String::isNotBlank).map { it.trim() }.distinct()
    private val validMirrors = mirrors.mapNotNull { raw ->
        raw.toHttpUrlOrNull()?.takeIf { it.username.isEmpty() && it.password.isEmpty() && cleartext.permits(it.toString()) }
    }
    private fun recovery(): JSONObject? {
        if (url == null || remote?.deliverUrl == true) return null
        val error = web.errorPageConfig
        val triggers = web.failoverTriggers
        return JSONObject()
            .put("entry", url.toString())
            .put("urls", JSONArray(validMirrors.filter { it != url }.distinct().map { it.toString() }))
            .put("network", triggers.networkError)
            .put("server", triggers.http5xx)
            .put("client", triggers.http4xx)
            .put("timeout", if (triggers.timeout && validMirrors.isNotEmpty()) web.failoverTimeoutSeconds.coerceIn(1, 300) else 0)
            .put("mode", error.mode.name)
            .put("style", error.builtInStyle.name)
            .put("custom", error.customHtml?.takeIf { error.mode.name == "CUSTOM_HTML" })
            .put("retry", error.retryButtonText.ifBlank { Strings.retry })
            .put("message", Strings.loadFailed)
            .put("seconds", error.autoRetrySeconds.coerceIn(0, 86400))
            .put("showClient", error.showHttp4xxErrorUi)
            .put("showServer", error.showHttp5xxErrorUi)
            .put("showNetwork", error.showNetworkErrorUi)
    }
    val entry = if (godot) null else if (generated || app.appType == AppType.NODEJS_APP && server == null) "index.html" else local?.getValidEntryFile()

    val encrypted = app.apkExportConfig?.encryptionConfig?.enabled == true
    val password = app.apkExportConfig?.encryptionConfig?.customPassword.orEmpty().takeIf { encrypted }.orEmpty()
    val locked = encrypted || app.activationEnabled
    val offline = web.desktopOfflinePolicy(app.appType == AppType.WEB, javaScript, gecko, locked, remote?.deliverUrl == true)

    fun problem(): String? = when {
        !godot && (!gecko || proxyTls) && !trust.trustSystemCa && trust.customCaCertificates.isEmpty() -> Strings.importCustomCa
        !app.supportsDesktop -> Strings.desktopUnavailable
        app.appType == AppType.MULTI_WEB && sites.isEmpty() -> Strings.desktopEntryError
        app.appType == AppType.GALLERY && app.galleryConfig?.hasContent != true -> Strings.desktopEntryError
        (app.appType == AppType.IMAGE || app.appType == AppType.VIDEO) &&
            app.mediaConfig?.mediaPath.isNullOrBlank() && app.url.isBlank() -> Strings.desktopEntryError
        validMirrors.size != mirrors.size -> Strings.desktopUrlError
        hostEntries.size != hosts.size -> Strings.hostsMappingHint
        useDoh && doh == null -> Strings.dnsCustomDohUrl
        remote != null && !validRemote() -> Strings.remoteActivationMisconfigured
        !godot && routing.invalid -> routing.problem()
        (authenticated || remote != null) && password.isBlank() -> Strings.desktopPasswordRequired
        app.activationEnabled && remote == null && (app.activationCodeList.isEmpty() ||
            app.activationCodeList.any { it.code.isBlank() || it.code.trim().length > 256 || it.code.contains('\u0000') } ||
            app.activationCodeList.distinctBy { it.code.trim() }.size != app.activationCodeList.size) -> Strings.desktopProtected
        encrypted && (password.isEmpty() && !app.activationEnabled || password.isNotEmpty() &&
            (password.isBlank() || password.length !in 8..512 || password.contains('\u0000'))) -> Strings.desktopProtected
        !godot && !javaScript && (app.pluginsEnabled || app.adBlockEnabled) -> Strings.enableJavaScript
        trust.trafficMode == CleartextMode.CUSTOM && CleartextPolicy.parseHosts(trust.trafficHosts) == null -> Strings.cleartextInvalid
        url != null && !cleartext.permits(url.toString()) -> Strings.cleartextBlocked
        !portableName(name) || name.equals("runtime", true) || name.toByteArray().size > 160 -> Strings.fileLibraryInvalidName
        versionParts.size !in 1..3 || versionParts.any { !it.matches(Regex("[0-9]{1,9}")) } || code < 1 -> Strings.desktopVersionError
        userAgent?.any { it.isISOControl() } == true -> Strings.desktopInvalidUa
        app.appType == AppType.WEB && remote?.deliverUrl != true && (url == null || url.username.isNotEmpty() || url.password.isNotEmpty()) -> Strings.desktopUrlError
        godot -> null
        server != null -> server.problem()
        app.appType != AppType.WEB && (entry.isNullOrBlank() || entry.split('/').any { !portableName(it) }) -> Strings.desktopEntryError
        else -> null
    }

    fun config(scriptCode: (String) -> String): JSONObject = JSONObject()
        .put("schema", SCHEMA)
        .put("gecko", gecko)
        .put("fullscreen", fullscreen)
        .put("zoomEnabled", web.zoomEnabled)
        .put("privateDownloads", privateDownloads)
        .put("cacheEnabled", web.cacheEnabled)
        .put("domStorage", storage)
        .put("thirdPartyCookies", web.acceptThirdPartyCookies)
        .put("autoplay", if (webMedia) web.mediaAutoplayEnabled else true)
        .put("proxy", proxy.takeUnless { godot })
        .put("routing", if (godot || web.proxyMode == "NONE") null else JSONObject()
            .put("pac", pac?.toString())
            .put("user", web.proxyUsername.takeIf { authenticated })
            .put("secret", web.proxyPassword.takeIf { authenticated })
            .put("bypass", JSONArray(bypass)))
        .put("cleartextHosts", if (cleartext.allowAll) null else JSONArray(cleartext.hosts.toList().sorted()))
        .put("page", if (godot) JSONObject() else pageSettings())
        .put("name", name)
        .put("identifier", identifier)
        .put("version", version)
        .put("javaScript", javaScript)
        .put("blockPopups", blockPopups)
        .put("downloads", downloads)
        .put("floatingBack", floatingBack)
        .put("overscroll", overscroll)
        .put("freshSession", freshSession)
        .put("persistCookies", persistCookies)
        .put("resumeLastPage", resumeLastPage)
        .put("background", background?.let { JSONArray(it) })
        .put("refreshSeconds", refreshSeconds)
        .put("showCountdown", showCountdown)
        .put("scripts", JSONArray(scripts.map { script ->
            JSONObject().put("code", scriptCode(script.code)).put("runAt", script.runAt.name)
        }))
        .put("userAgent", userAgent)
        .put("zoom", zoom)
        .put("url", url?.toString()?.takeUnless { remote?.deliverUrl == true })
        .put("entry", entry)

    private fun pageSettings(): JSONObject {
        val light = (schemes?.light ?: com.webtoapp.ui.theme.AppThemes.Default.lightColors).tonalSurfaces()
        val dark = (schemes?.dark ?: com.webtoapp.ui.theme.AppThemes.Default.darkColors).tonalSurfaces()
        val tones = com.webtoapp.ui.theme.RuntimeColors.capture(light, dark)
        val page = JSONObject()
            .put("themeColors", JSONObject().put("mode", themeMode).put("light", JSONObject(tones.light)).put("dark", JSONObject(tones.dark)))
            .put("network", networkSettings())
            .put("recovery", recovery())
            .put("viewportWidth", web.fixedViewportWidth.takeUnless { framedSites })
        if (!javaScript) return page
        val controls = if (toolbar) JSONObject()
            .put("title", web.toolbarShowTitle)
            .put("url", web.toolbarShowUrl)
            .put("back", web.toolbarShowBack)
            .put("forward", web.toolbarShowForward)
            .put("refresh", web.toolbarShowRefresh)
            .put("find", web.toolbarShowFind)
            .put("console", web.toolbarShowConsole) else null
        val announcement = app.announcement?.takeIf {
            app.announcementEnabled && it.enabled && (it.title.isNotBlank() || it.content.isNotBlank())
        }?.let {
            val art = it.template.palette(light)
            val night = it.template.palette(dark)
            JSONObject()
                .put("title", it.title)
                .put("content", it.content)
                .put("html", it.contentIsHtml)
                .put("url", it.linkUrl?.toHttpUrlOrNull()?.takeIf { link ->
                    link.username.isEmpty() && link.password.isEmpty() && cleartext.permits(link.toString())
                }?.toString())
                .put("linkText", it.linkText)
                .put("version", it.version)
                .put("template", it.template.name)
                .put("centered", art.centered)
                .put("serif", art.serif)
                .put("heavy", art.heavy)
                .put("rule", art.rule)
                .put("outlined", art.outlined)
                .put("size", art.size)
                .put("paper", "#" + art.paper)
                .put("ink", "#" + art.ink)
                .put("accent", "#" + art.accent)
                .put("buttonInk", "#" + art.buttonInk)
                .put("night", JSONObject().put("paper", "#" + night.paper).put("ink", "#" + night.ink)
                    .put("accent", "#" + night.accent).put("buttonInk", "#" + night.buttonInk))
                .put("showIcon", it.showIcon)
                .put("once", it.showOnce)
                .put("required", it.requireConfirmation)
                .put("allowNever", it.allowNeverShow)
                .put("launch", it.triggerOnLaunch)
                .put("offline", it.triggerOnNoNetwork)
                .put("minutes", it.triggerIntervalMinutes.coerceIn(0, 35791))
                .put("includeLaunch", it.triggerIntervalIncludeLaunch)
        }
        return page
            .put("offline", if (offline.mode.runtime) JSONObject()
                .put("id", identifier).put("version", version)
                .put("strategy", offline.strategy.name)
                .put("days", offline.maxDays)
                .put("megabytes", offline.megabytes) else null)
            .put("environment", app.apkExportConfig?.isolationConfig?.desktopEnvironment())
            .put("desktop", desktopOptions(app, web.copy(controlAccent = tones.resolve(web.controlAccent)), javaScript)
                .put("camera", camera)
                .put("microphone", microphone)
                .put("cleartext", if (cleartext.allowAll) null else JSONArray(cleartext.hosts.toList().sorted()))
                .put("app", JSONObject().put("appName", name).put("packageName", identifier)
                    .put("versionName", version).put("versionCode", code)))
            .put("controls", controls)
            .put("announcement", announcement)
            .put("domStorage", storage)
            .put("cache", web.cacheEnabled)
            .put("rememberScroll", reading.mode.onReturn)
            .put("swipe", web.swipeRefreshZone.name.takeIf { web.swipeRefreshEnabled })
            .put("textZoom", web.textZoomPercent.takeUnless { framedSites })
            .put("padding", if (fullscreen) JSONArray(listOf(web.fullscreenPadTop, web.fullscreenPadEnd,
                web.fullscreenPadBottom, web.fullscreenPadStart)) else null)
            .put("blockPopups", blockPopups)
            .put("downloads", downloads)
            .put("filters", if (app.adBlockEnabled) JSONArray(app.adBlockRules) else null)
    }

    companion object {
        const val SCHEMA = 9
        private val reserved = Regex("(?i)CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9]")
        fun portableName(name: String) = name.isNotBlank() && !name.endsWith('.') && !name.endsWith(' ') &&
            name.none { it.code < 32 || it in "/\\:*?\"<>|" } && !name.substringBefore('.').matches(reserved)
    }
}

private fun systemIdentityTitle(): String = when (Strings.lang) {
    AppLanguage.CHINESE -> "系统证书和智能卡"
    AppLanguage.ENGLISH -> "System certificates and smart cards"
    AppLanguage.ARABIC -> "شهادات النظام والبطاقات الذكية"
    AppLanguage.PORTUGUESE -> "Certificados do sistema e cartões inteligentes"
    AppLanguage.SPANISH -> "Certificados del sistema y tarjetas inteligentes"
    AppLanguage.FRENCH -> "Certificats système et cartes à puce"
    AppLanguage.GERMAN -> "Systemzertifikate und Smartcards"
    AppLanguage.RUSSIAN -> "Системные сертификаты и смарт-карты"
    AppLanguage.JAPANESE -> "システム証明書とスマートカード"
    AppLanguage.KOREAN -> "시스템 인증서 및 스마트 카드"
}

private fun emptyIdentityList(): String = when (Strings.lang) {
    AppLanguage.CHINESE -> "未找到匹配的证书。请检查卡或令牌是否已连接，再刷新列表。"
    AppLanguage.ENGLISH -> "No matching certificate. Check your card or token and refresh the list."
    AppLanguage.ARABIC -> "لم يتم العثور على شهادة مطابقة. تحقق من توصيل البطاقة أو الرمز ثم حدّث القائمة."
    AppLanguage.PORTUGUESE -> "Nenhum certificado compatível. Verifique o cartão ou token e atualize a lista."
    AppLanguage.SPANISH -> "No hay certificados compatibles. Comprueba la tarjeta o el token y actualiza la lista."
    AppLanguage.FRENCH -> "Aucun certificat compatible. Vérifiez la carte ou le jeton et actualisez la liste."
    AppLanguage.GERMAN -> "Kein passendes Zertifikat. Karte oder Token prüfen und Liste aktualisieren."
    AppLanguage.RUSSIAN -> "Нет подходящих сертификатов. Проверьте карту или токен и обновите список."
    AppLanguage.JAPANESE -> "一致する証明書がありません。カードやトークンの接続を確認して更新してください。"
    AppLanguage.KOREAN -> "일치하는 인증서가 없습니다. 카드나 토큰 연결을 확인하고 새로고침하세요."
}

private fun deviceIdentityError(): String = when (Strings.lang) {
    AppLanguage.CHINESE -> "无法使用此证书。请检查设备、访问权限和 PIN 后刷新。反复输入错误 PIN 可能锁卡。"
    AppLanguage.ENGLISH -> "Cannot use this certificate. Check the device, access and PIN before refreshing. Repeated incorrect PINs can lock the card."
    AppLanguage.ARABIC -> "تعذر استخدام الشهادة. تحقق من الجهاز والأذونات ورمز PIN قبل التحديث. قد يؤدي تكرار إدخال رمز خاطئ إلى قفل البطاقة."
    AppLanguage.PORTUGUESE -> "Não foi possível usar o certificado. Verifique o dispositivo, o acesso e o PIN antes de atualizar. Erros repetidos de PIN podem bloquear o cartão."
    AppLanguage.SPANISH -> "No se pudo usar el certificado. Comprueba el dispositivo, los permisos y el PIN antes de actualizar. Varios PIN incorrectos pueden bloquear la tarjeta."
    AppLanguage.FRENCH -> "Certificat indisponible. Vérifiez le périphérique, les droits et le code PIN avant d’actualiser. Des erreurs répétées de code PIN peuvent bloquer la carte."
    AppLanguage.GERMAN -> "Zertifikat nicht verfügbar. Vor dem Aktualisieren Gerät, Zugriff und PIN prüfen. Mehrere falsche Eingaben können die Karte sperren."
    AppLanguage.RUSSIAN -> "Сертификат недоступен. Перед обновлением проверьте устройство, права и ПИН-код. Повторные ошибки могут заблокировать карту."
    AppLanguage.JAPANESE -> "証明書を使用できません。機器、アクセス権、PIN を確認してから更新してください。PIN を繰り返し間違えるとカードがロックされる場合があります。"
    AppLanguage.KOREAN -> "인증서를 사용할 수 없습니다. 기기, 권한 및 PIN을 확인한 후 새로고침하세요. PIN을 반복해서 틀리면 카드가 잠길 수 있습니다."
}
