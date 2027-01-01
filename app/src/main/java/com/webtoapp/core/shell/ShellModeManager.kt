package com.webtoapp.core.shell

import android.content.Context
import com.google.gson.annotations.SerializedName
import com.webtoapp.core.crypto.AssetDecryptor
import com.webtoapp.core.logging.AppLogger

private fun String.escapeForJsSingleQuote(): String =
    this.replace("\\", "\\\\")
        .replace("'", "\\'")
        .replace("\n", "\\n")
        .replace("\r", "\\r")
        .replace("\u2028", "\\u2028")
        .replace("\u2029", "\\u2029")

private fun String.escapeForJsTemplate(): String =
    this.replace("\\", "\\\\")
        .replace("`", "\\`")
        .replace("\${", "\\\${")
        .replace("\n", "\\n")
        .replace("\r", "\\r")

class ShellModeManager(private val context: Context) {

    companion object {
        private const val TAG = "ShellModeManager"
        private const val CONFIG_FILE = "app_config.json"
    }

    private val gson get() = com.webtoapp.util.GsonProvider.gson
    @Volatile
    private var cachedConfig: ShellConfig? = null
    @Volatile
    private var configLoaded = false
    private val assetDecryptor = AssetDecryptor(context)

    fun isShellMode(): Boolean = loadConfig() != null

    fun getConfig(): ShellConfig? = loadConfig()

    fun hasEncryptedConfig(): Boolean = assetDecryptor.isEncrypted(CONFIG_FILE)

    private fun loadConfig(): ShellConfig? {
        if (configLoaded) return cachedConfig

        synchronized(this) {
            if (configLoaded) return cachedConfig

            cachedConfig = computeShellConfig()
            configLoaded = true
            return cachedConfig
        }
    }

    private fun computeShellConfig(): ShellConfig? {
        return try {
            AppLogger.d(TAG, "尝试加载配置文件: $CONFIG_FILE")

            val jsonStr = try {
                assetDecryptor.loadAssetAsString(CONFIG_FILE)
            } catch (e: Exception) {

                try {
                    context.assets.open(CONFIG_FILE).bufferedReader().use { it.readText() }
                } catch (e2: java.io.FileNotFoundException) {
                    AppLogger.d(TAG, "未找到 $CONFIG_FILE，按主 app 模式运行")
                    return null
                } catch (e2: Exception) {
                    AppLogger.e(TAG, "读取 $CONFIG_FILE 失败", e2)
                    throw e2
                }
            }

            AppLogger.d(TAG, "配置文件内容长度: ${jsonStr.length}")
            val config = gson.fromJson(jsonStr, ShellConfig::class.java)
            val normalizedAppType = config?.appType?.trim()?.uppercase() ?: ""
            AppLogger.d(TAG, "解析结果: appType=${config?.appType} (normalized=$normalizedAppType)")
            val isDebuggable = (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
            if (isDebuggable) {
                AppLogger.d(TAG, "WebView UA配置: userAgentMode=${config?.webViewConfig?.userAgentMode}")
                AppLogger.d(TAG, "注入脚本: ${config?.webViewConfig?.injectScripts?.size ?: 0} 个")
                AppLogger.d(TAG, "插件: pluginIds=${config?.pluginIds?.size ?: 0}, embeddedPlugins=${config?.embeddedPlugins?.size ?: 0}")
            }
            val isValid = when {
                normalizedAppType == "HTML" || normalizedAppType == "FRONTEND" -> {
                    val entryFile = config.htmlConfig.entryFile
                    entryFile.isNotBlank() && entryFile.substringBeforeLast(".").isNotBlank()
                }
                normalizedAppType in listOf("IMAGE", "VIDEO", "GALLERY", "WORDPRESS", "NODEJS_APP", "PHP_APP", "PYTHON_APP", "GO_APP", "MULTI_WEB") -> true
                else -> !config?.targetUrl.isNullOrBlank() ||
                    (config?.activationRemoteEnabled == true && config.activationRemoteDeliverUrl)
            }
            if (!isValid) {
                AppLogger.w(TAG, "配置无效: appType=${config?.appType}, targetUrl=${config?.targetUrl}")
                null
            } else {
                AppLogger.d(TAG, "配置有效，进入 Shell 模式, appType=${config?.appType}")
                if (com.webtoapp.BuildConfig.SHELL_RUNTIME_ONLY && config?.appDocuments?.enabled != true) {
                    AppDocumentsProvider.clearDisabledScope(context)
                }
                config?.forDevice(config.androidTvMode && com.webtoapp.util.TvUtils.isTv(context))
            }
        } catch (e: Exception) {
            AppLogger.e(TAG, "加载配置文件失败", e)
            null
        } catch (e: Error) {
            AppLogger.e(TAG, "加载配置文件时发生严重错误", e)
            null
        }
    }

    fun reload() {
        synchronized(this) {
            configLoaded = false
            cachedConfig = null
            assetDecryptor.clearCache()
        }
    }

    fun setCustomPassword(password: String?) {
        assetDecryptor.setCustomPassword(password)

        synchronized(this) {
            configLoaded = false
            cachedConfig = null
        }
    }

    fun requiresCustomPassword(): Boolean {
        return assetDecryptor.requiresCustomPassword()
    }
}

data class ShellConfig(
    @SerializedName("appName")
    val appName: String = "",

    @SerializedName("packageName")
    val packageName: String = "",

    @SerializedName("targetUrl")
    val targetUrl: String = "",

    @SerializedName("localMediaKinds")
    val localMediaKinds: List<String> = emptyList(),

    @SerializedName("htmlUsesFileScheme")
    val htmlUsesFileScheme: Boolean = false,

    @SerializedName("resourceOptimizationEnabled")
    val resourceOptimizationEnabled: Boolean = false,
    @SerializedName("resourceOptimizationConfig")
    val resourceOptimizationConfig: com.webtoapp.data.model.PerformanceOptimizationConfig? = null,
    @SerializedName("appDocuments")
    val appDocuments: com.webtoapp.data.model.AppDocumentsConfig? = null,
    @SerializedName("androidTvMode")
    val androidTvMode: Boolean = false,
    @SerializedName("tvCursor")
    val tvCursor: EmbeddedShellPlugin? = null,
    @SerializedName("loggingEnabled")
    val loggingEnabled: Boolean = false,

    @SerializedName("versionCode")
    val versionCode: Int = 1,

    @SerializedName("versionName")
    val versionName: String = "1.0.0",

    @SerializedName("activationEnabled")
    val activationEnabled: Boolean = false,

    @SerializedName("activationCodes")
    val activationCodes: List<String> = emptyList(),

    @SerializedName("activationRequireEveryTime")
    val activationRequireEveryTime: Boolean = false,

    @SerializedName("activationDialogTitle")
    val activationDialogTitle: String = "",

    @SerializedName("activationDialogSubtitle")
    val activationDialogSubtitle: String = "",

    @SerializedName("activationDialogInputLabel")
    val activationDialogInputLabel: String = "",

    @SerializedName("activationDialogButtonText")
    val activationDialogButtonText: String = "",

    @SerializedName("activationRemoteEnabled")
    val activationRemoteEnabled: Boolean = false,

    @SerializedName("activationRemoteVerifyUrl")
    val activationRemoteVerifyUrl: String = "",

    @SerializedName("activationRemotePublicKey")
    val activationRemotePublicKey: String = "",

    @SerializedName("activationRemoteOfflinePolicy")
    val activationRemoteOfflinePolicy: String = "ALLOW_CACHED",

    @SerializedName("activationRemoteDeliverUrl")
    val activationRemoteDeliverUrl: Boolean = false,

    @SerializedName("activationRemoteEncryptUrl")
    val activationRemoteEncryptUrl: Boolean = false,

    @SerializedName("activationRemoteAesKey")
    val activationRemoteAesKey: String = "",

    @SerializedName("activationRemoteDeviceBound")
    val activationRemoteDeviceBound: Boolean = false,

    @SerializedName("activationRemoteTrustMode")
    val activationRemoteTrustMode: String = "SYSTEM",

    @SerializedName("activationRemotePinnedCertificate")
    val activationRemotePinnedCertificate: String = "",

    @SerializedName("activationRemotePinnedCertHost")
    val activationRemotePinnedCertHost: String = "",

    @SerializedName("adBlockEnabled")
    val adBlockEnabled: Boolean = false,

    @SerializedName("adBlockRules")
    val adBlockRules: List<String> = emptyList(),

    @SerializedName("adBlockSubscriptions")
    val adBlockSubscriptions: List<String> = emptyList(),

    @SerializedName("announcementEnabled")
    val announcementEnabled: Boolean = false,

    @SerializedName("announcementTitle")
    val announcementTitle: String = "",

    @SerializedName("announcementContent")
    val announcementContent: String = "",

    @SerializedName("announcementContentIsHtml")
    val announcementContentIsHtml: Boolean = false,

    @SerializedName("announcementLink")
    val announcementLink: String = "",

    @SerializedName("announcementLinkText")
    val announcementLinkText: String = "",

    @SerializedName("announcementTemplate")
    val announcementTemplate: String = "XIAOHONGSHU",

    @SerializedName("announcementShowEmoji")
    val announcementShowEmoji: Boolean = true,

    @SerializedName("announcementAnimationEnabled")
    val announcementAnimationEnabled: Boolean = true,

    @SerializedName("announcementShowOnce")
    val announcementShowOnce: Boolean = true,

    @SerializedName("announcementRequireConfirmation")
    val announcementRequireConfirmation: Boolean = false,

    @SerializedName("announcementAllowNeverShow")
    val announcementAllowNeverShow: Boolean = false,

    @SerializedName("announcementTriggerOnLaunch")
    val announcementTriggerOnLaunch: Boolean = true,

    @SerializedName("announcementTriggerOnNoNetwork")
    val announcementTriggerOnNoNetwork: Boolean = false,

    @SerializedName("announcementTriggerIntervalMinutes")
    val announcementTriggerIntervalMinutes: Int = 0,

    @SerializedName("announcementVersion")
    val announcementVersion: Int = 1,

    @SerializedName("announcementTriggerIntervalIncludeLaunch")
    val announcementTriggerIntervalIncludeLaunch: Boolean = false,

    @SerializedName("announcementShowIcon")
    val announcementShowIcon: Boolean = true,

    @SerializedName("announcementHasCustomIcon")
    val announcementHasCustomIcon: Boolean = false,

    @SerializedName("webViewConfig")
    val webViewConfig: WebViewShellConfig = WebViewShellConfig(),

    @SerializedName("splashEnabled")
    val splashEnabled: Boolean = false,

    @SerializedName("splashType")
    val splashType: String = "IMAGE",

    @SerializedName("splashDuration")
    val splashDuration: Int = 3,

    @SerializedName("splashClickToSkip")
    val splashClickToSkip: Boolean = true,

    @SerializedName("splashShowCountdown")
    val splashShowCountdown: Boolean = true,

    @SerializedName("splashLottie")
    val splashLottie: com.webtoapp.data.model.LottieSplashOptions = com.webtoapp.data.model.LottieSplashOptions(),


    @SerializedName("splashVideoStartMs")
    val splashVideoStartMs: Long = 0,

    @SerializedName("splashVideoEndMs")
    val splashVideoEndMs: Long = 5000,

    @SerializedName("splashLandscape")
    val splashLandscape: Boolean = false,

    @SerializedName("splashFillScreen")
    val splashFillScreen: Boolean = true,

    @SerializedName("splashEnableAudio")
    val splashEnableAudio: Boolean = false,

    @SerializedName("splashMediaPath")
    val splashMediaPath: String? = null,

    @SerializedName("appType")
    val appType: String = "WEB",

    @SerializedName("nativeLaunchScenesEnabled")
    val nativeLaunchScenesEnabled: Boolean = false,

    @SerializedName("mediaConfig")
    val mediaConfig: MediaShellConfig = MediaShellConfig(),

    @SerializedName("htmlConfig")
    val htmlConfig: HtmlShellConfig = HtmlShellConfig(),

    @SerializedName("bgmEnabled")
    val bgmEnabled: Boolean = false,

    @SerializedName("bgmPlaylist")
    val bgmPlaylist: List<BgmShellItem> = emptyList(),

    @SerializedName("bgmPlayMode")
    val bgmPlayMode: String = "LOOP",

    @SerializedName("bgmVolume")
    val bgmVolume: Float = 0.5f,

    @SerializedName("bgmAutoPlay")
    val bgmAutoPlay: Boolean = true,

    @SerializedName("bgmShowLyrics")
    val bgmShowLyrics: Boolean = true,

    @SerializedName("bgmLrcTheme")
    val bgmLrcTheme: LrcShellTheme? = null,

    @SerializedName("bgmShowFloatingPlayer")
    val bgmShowFloatingPlayer: Boolean? = null,

    @SerializedName("bgmShowNotificationPlayer")
    val bgmShowNotificationPlayer: Boolean? = null,

    @SerializedName("themeType")
    val themeType: String = "AURORA",

    @SerializedName("runtimeColors")
    val runtimeColors: com.webtoapp.ui.theme.RuntimeColors? = null,

    @SerializedName("darkMode")
    val darkMode: String = "SYSTEM",

    @SerializedName("translateEnabled")
    val translateEnabled: Boolean = false,

    @SerializedName("translateTargetLanguage")
    val translateTargetLanguage: String = "zh-CN",

    @SerializedName("translateShowButton")
    val translateShowButton: Boolean = true,

    @SerializedName("translateAutoOnLoad")
    val translateAutoOnLoad: Boolean = true,

    @SerializedName("translatePreferredEngine")
    val translatePreferredEngine: String = "AUTO",

    @SerializedName("pluginsEnabled")
    val pluginsEnabled: Boolean = false,

    @SerializedName("pluginIds")
    val pluginIds: List<String> = emptyList(),

    @SerializedName("embeddedPlugins")
    val embeddedPlugins: List<EmbeddedShellPlugin> = emptyList(),

    @SerializedName("pluginEntryStyle")
    val pluginEntryStyle: String = "TOOLBAR",

    @SerializedName("pluginPanelStyle")
    val pluginPanelStyle: String = "BOTTOM_SHEET",

    @SerializedName("autoStartConfig")
    val autoStartConfig: AutoStartShellConfig? = null,

    @SerializedName("isolationEnabled")
    val isolationEnabled: Boolean = false,

    @SerializedName("isolationConfig")
    val isolationConfig: IsolationShellConfig? = null,

    @SerializedName("backgroundRunEnabled")
    val backgroundRunEnabled: Boolean = false,

    @SerializedName("backgroundRunConfig")
    val backgroundRunConfig: BackgroundRunShellConfig? = null,

    @SerializedName("notificationEnabled")
    val notificationEnabled: Boolean = false,

    @SerializedName("notificationConfig")
    val notificationConfig: NotificationShellConfig? = null,

    @SerializedName("hardeningEnabled")
    val hardeningEnabled: Boolean = false,

    @SerializedName("hardeningThreatResponse")
    val hardeningThreatResponse: String = "LOG_ONLY",

    @SerializedName("browserDisguiseConfig")
    val browserDisguiseConfig: com.webtoapp.core.appearance.BrowserDisguiseConfig? = null,

    @SerializedName("deviceDisguiseConfig")
    val deviceDisguiseConfig: com.webtoapp.core.appearance.DeviceDisguiseConfig? = null,

    @SerializedName("language")
    val language: String = "CHINESE",

    @SerializedName("engineType")
    val engineType: String = "SYSTEM_WEBVIEW",

    @SerializedName("networkTrustConfig")
    val networkTrustConfig: com.webtoapp.data.model.NetworkTrustConfig =
        com.webtoapp.data.model.NetworkTrustConfig(),

    @SerializedName("galleryConfig")
    val galleryConfig: GalleryShellConfig = GalleryShellConfig(),

    @SerializedName("wordpressConfig")
    val wordpressConfig: WordPressShellConfig = WordPressShellConfig(),

    @SerializedName("nodejsConfig")
    val nodejsConfig: NodeJsShellConfig = NodeJsShellConfig(),

    @SerializedName("deepLinkEnabled")
    val deepLinkEnabled: Boolean = false,

    @SerializedName("deepLinkHosts")
    val deepLinkHosts: List<String> = emptyList(),

    @SerializedName("deepLinkSchemes")
    val deepLinkSchemes: List<String> = emptyList(),

    @SerializedName("phpAppConfig")
    val phpAppConfig: PhpAppShellConfig = PhpAppShellConfig(),

    @SerializedName("pythonAppConfig")
    val pythonAppConfig: PythonAppShellConfig = PythonAppShellConfig(),

    @SerializedName("goAppConfig")
    val goAppConfig: GoAppShellConfig = GoAppShellConfig(),

    @SerializedName("multiWebConfig")
    val multiWebConfig: MultiWebShellConfig = MultiWebShellConfig(),

    @SerializedName("siteId")
    val siteId: String = "",

    @SerializedName("siteDirName")
    val siteDirName: String = "",

    @SerializedName("siteAssetBase")
    val siteAssetBase: String = "",

    @SerializedName("previewMediaPath")
    val previewMediaPath: String? = null
)

internal fun ShellConfig.forDevice(isTv: Boolean): ShellConfig {
    if (!androidTvMode) return this
    if (!isTv) return copy(androidTvMode = false, tvCursor = null)
    val cursor = tvCursor
    val plugins = if (cursor == null || embeddedPlugins.any { it.id == cursor.id }) embeddedPlugins else embeddedPlugins + cursor
    return copy(
        tvCursor = null,
        engineType = "SYSTEM_WEBVIEW",
        pluginsEnabled = pluginsEnabled || cursor != null,
        pluginIds = if (cursor == null || cursor.id in pluginIds) pluginIds else pluginIds + cursor.id,
        embeddedPlugins = plugins,
        webViewConfig = webViewConfig.forAndroidTv()
    )
}

internal fun WebViewShellConfig.forAndroidTv() = copy(
    javaScriptEnabled = true,
    landscapeMode = true,
    orientationMode = "LANDSCAPE",
    fullscreenEnabled = true,
    hideToolbar = true,
    browserToolbarEnabled = false,
    showToolbarInFullscreen = false,
    showNavigationBarInFullscreen = false,
    showStatusBarInFullscreen = false,
    showFloatingBackButton = false,
    swipeRefreshEnabled = false,
    longPressMenuEnabled = false,
    dnsConfig = dnsConfig.copy(echEnabled = false),
    floatingWindowConfig = floatingWindowConfig.copy(enabled = false)
)

data class EmbeddedShellPlugin(
    @SerializedName("id")
    val id: String = "",

    @SerializedName("name")
    val name: String = "",

    @SerializedName("kind")
    val kind: String = "HCJ",

    @SerializedName("description")
    val description: String = "",

    @SerializedName("icon")
    val icon: String = "",

    @SerializedName("versionName")
    val versionName: String = "1.0.0",

    @SerializedName("authorName")
    val authorName: String = "",

    @SerializedName("matches")
    val matches: List<EmbeddedMatchPattern> = emptyList(),

    @SerializedName("runAt")
    val runAt: String = "DOCUMENT_END",

    @SerializedName("permissions")
    val permissions: List<String> = emptyList(),

    @SerializedName("toolbar")
    val toolbar: Boolean = true,

    @SerializedName("hasPanel")
    val hasPanel: Boolean = false,

    @SerializedName("entryStyle")
    val entryStyle: String = "",

    @SerializedName("panelStyle")
    val panelStyle: String = "",

    @SerializedName("mainJs")
    val mainJs: String = "",

    @SerializedName("css")
    val css: String = "",

    @SerializedName("panelHtml")
    val panelHtml: String = "",

    @SerializedName("gmGrants")
    val gmGrants: List<String> = emptyList(),

    @SerializedName("requireUrls")
    val requireUrls: List<String> = emptyList(),

    @SerializedName("requireContents")
    val requireContents: Map<String, String> = emptyMap(),

    @SerializedName("resources")
    val resources: Map<String, String> = emptyMap(),

    @SerializedName("chromeExtId")
    val chromeExtId: String = "",

    @SerializedName("manifestJson")
    val manifestJson: String = "",

    @SerializedName("backgroundScript")
    val backgroundScript: String = "",

    @SerializedName("popupPath")
    val popupPath: String = "",

    @SerializedName("optionsPagePath")
    val optionsPagePath: String = "",

    @SerializedName("legacyCompat")
    val legacyCompat: Boolean = false
) {
    companion object {
        fun fromResolved(resolved: com.webtoapp.core.plugin.PluginSession.Resolved): EmbeddedShellPlugin {
            val p = resolved.plugin
            return EmbeddedShellPlugin(
                id = p.id,
                name = p.name,
                kind = p.kind.name,
                description = p.description,
                icon = p.icon,
                versionName = p.versionName,
                authorName = p.authorName,
                matches = p.matches.map {
                    EmbeddedMatchPattern(
                        pattern = it.pattern,
                        regex = it.isRegex,
                        exclude = it.exclude
                    )
                },
                runAt = p.runAt.name,
                permissions = p.permissions.map { it.name },
                toolbar = p.showInToolbar,
                entryStyle = p.entryStyle.name,
                panelStyle = p.panelStyle.name,
                hasPanel = com.webtoapp.core.plugin.hasPanelMarkup(resolved.panelHtml) ||
                    p.hasPanel,
                mainJs = resolved.mainJs,
                css = resolved.css,
                panelHtml = resolved.panelHtml,
                gmGrants = p.gmGrants,
                requireUrls = p.requireUrls,
                requireContents = resolved.requireContents,
                resources = p.resources,
                chromeExtId = p.chromeExtId,
                manifestJson = p.manifestJson,
                backgroundScript = p.backgroundScript,
                popupPath = p.popupPath,
                optionsPagePath = p.optionsPagePath,
                legacyCompat = p.legacyCompat
            )
        }
    }

    fun toResolved(): com.webtoapp.core.plugin.PluginSession.Resolved =
        com.webtoapp.core.plugin.PluginSession.Resolved(
            plugin = toPlugin(),
            mainJs = mainJs,
            css = css,
            panelHtml = panelHtml,
            requireContents = requireContents,
            attached = true
        )

    fun toPlugin(): com.webtoapp.core.plugin.Plugin = com.webtoapp.core.plugin.Plugin(
        id = id,
        name = name,
        kind = runCatching {
            com.webtoapp.core.plugin.PluginKind.valueOf(kind)
        }.getOrDefault(com.webtoapp.core.plugin.PluginKind.HCJ),
        description = description,
        icon = icon,
        versionName = versionName,
        authorName = authorName,
        matches = matches.map {
            com.webtoapp.core.plugin.PluginMatchRule(
                pattern = it.pattern,
                exclude = it.exclude,
                isRegex = it.regex
            )
        },
        runAt = runCatching {
            com.webtoapp.core.plugin.PluginRunAt.valueOf(runAt)
        }.getOrDefault(com.webtoapp.core.plugin.PluginRunAt.DOCUMENT_END),
        permissions = permissions.mapNotNull { name ->
            com.webtoapp.core.plugin.PluginPermission.parse(name)
        },
        showInToolbar = toolbar,
        entryStyle = com.webtoapp.core.plugin.PluginEntryStyle.parse(entryStyle),
        panelStyle = com.webtoapp.core.plugin.PluginPanelStyle.parse(panelStyle),
        hasPanel = hasPanel || com.webtoapp.core.plugin.hasPanelMarkup(panelHtml),
        gmGrants = gmGrants,
        requireUrls = requireUrls,
        resources = resources,
        chromeExtId = chromeExtId,
        manifestJson = manifestJson,
        backgroundScript = backgroundScript,
        popupPath = popupPath,
        optionsPagePath = optionsPagePath,
        legacyCompat = legacyCompat
    )
}

data class EmbeddedMatchPattern(
    @SerializedName("pattern")
    val pattern: String = "",

    @SerializedName("regex")
    val regex: Boolean = false,

    @SerializedName("exclude")
    val exclude: Boolean = false
)

data class GalleryShellConfig(
    @SerializedName("items")
    val items: List<GalleryShellItem> = emptyList(),

    @SerializedName("launchCatalogSize")
    val launchCatalogSize: Int = 0,

    @SerializedName("playMode")
    val playMode: String = "SEQUENTIAL",

    @SerializedName("imageInterval")
    val imageInterval: Int = 3,

    @SerializedName("loop")
    val loop: Boolean = true,

    @SerializedName("autoPlay")
    val autoPlay: Boolean = false,

    @SerializedName("backgroundColor")
    val backgroundColor: String = "#000000",

    @SerializedName("showThumbnailBar")
    val showThumbnailBar: Boolean = true,

    @SerializedName("showMediaInfo")
    val showMediaInfo: Boolean = true,

    @SerializedName("orientation")
    val orientation: String = "PORTRAIT",

    @SerializedName("enableAudio")
    val enableAudio: Boolean = true,

    @SerializedName("videoAutoNext")
    val videoAutoNext: Boolean = true,

    @SerializedName("shuffleOnLoop")
    val shuffleOnLoop: Boolean = false,

    @SerializedName("defaultView")
    val defaultView: String = "GRID",

    @SerializedName("gridColumns")
    val gridColumns: Int = 3,

    @SerializedName("sortOrder")
    val sortOrder: String = "CUSTOM",

    @SerializedName("rememberPosition")
    val rememberPosition: Boolean = true,

    @SerializedName("useDeviceFolder")
    val useDeviceFolder: Boolean = false,

    @SerializedName("categories")
    val categories: List<com.webtoapp.data.model.GalleryCategory> = emptyList()
)

data class GalleryShellItem(
    @SerializedName("id")
    val id: String = "",

    @SerializedName("assetPath")
    val assetPath: String = "",

    @SerializedName("type")
    val type: String = "IMAGE",

    @SerializedName("name")
    val name: String = "",

    @SerializedName("duration")
    val duration: Long = 0,

    @SerializedName("thumbnailPath")
    val thumbnailPath: String? = null,

    @SerializedName("sortIndex")
    val sortIndex: Int = 0,

    @SerializedName("createdAt")
    val createdAt: Long = 0,

    @SerializedName("categoryId")
    val categoryId: String? = null
)

data class MediaShellConfig(
    @SerializedName("enableAudio")
    val enableAudio: Boolean = true,

    @SerializedName("loop")
    val loop: Boolean = true,

    @SerializedName("autoPlay")
    val autoPlay: Boolean = true,

    @SerializedName("fillScreen")
    val fillScreen: Boolean = true,

    @SerializedName("landscape")
    val landscape: Boolean = false,

    @SerializedName("keepScreenOn")
    val keepScreenOn: Boolean = true,

    @SerializedName("backgroundColor")
    val backgroundColor: String = "#000000"
)

data class WordPressShellConfig(
    @SerializedName("siteTitle")
    val siteTitle: String = "My Site",

    @SerializedName("adminUser")
    val adminUser: String = "admin",

    @SerializedName("adminEmail")
    val adminEmail: String = "",

    @SerializedName("adminPassword")
    val adminPassword: String = "admin",

    @SerializedName("themeName")
    val themeName: String = "",

    @SerializedName("plugins")
    val plugins: List<String> = emptyList(),

    @SerializedName("activePlugins")
    val activePlugins: List<String> = emptyList(),

    @SerializedName("permalinkStructure")
    val permalinkStructure: String = "/%postname%/",

    @SerializedName("siteLanguage")
    val siteLanguage: String = "zh_CN",

    @SerializedName("autoInstall")
    val autoInstall: Boolean = true,

    @SerializedName("phpPort")
    val phpPort: Int = 0,

    @SerializedName("portConflictMode")
    val portConflictMode: String = "AUTO_KILL",

    @SerializedName("customPhpExtensions")
    val customPhpExtensions: List<com.webtoapp.data.model.CustomPhpExtension> = emptyList()
)

data class NodeJsShellConfig(
    @SerializedName("mode")
    val mode: String = "STATIC",

    @SerializedName("port")
    val port: Int = 0,

    @SerializedName("portConflictMode")
    val portConflictMode: String = "AUTO_KILL",

    @SerializedName("entryFile")
    val entryFile: String = "",

    @SerializedName("envVars")
    val envVars: Map<String, String> = emptyMap(),

    @SerializedName("customNodeExtensions")
    val customNodeExtensions: List<com.webtoapp.data.model.CustomNodeExtension> = emptyList()
)

data class PhpAppShellConfig(
    @SerializedName("framework")
    val framework: String = "",

    @SerializedName("documentRoot")
    val documentRoot: String = "",

    @SerializedName("entryFile")
    val entryFile: String = "index.php",

    @SerializedName("port")
    val port: Int = 0,

    @SerializedName("portConflictMode")
    val portConflictMode: String = "AUTO_KILL",

    @SerializedName("envVars")
    val envVars: Map<String, String> = emptyMap(),

    @SerializedName("phpExtensions")
    val phpExtensions: Map<String, Boolean> = emptyMap(),

    @SerializedName("customPhpExtensions")
    val customPhpExtensions: List<com.webtoapp.data.model.CustomPhpExtension> = emptyList()
)

data class PythonAppShellConfig(
    @SerializedName("framework")
    val framework: String = "",

    @SerializedName("entryFile")
    val entryFile: String = "app.py",

    @SerializedName("entryModule")
    val entryModule: String = "",

    @SerializedName("serverType")
    val serverType: String = "builtin",

    @SerializedName("port")
    val port: Int = 0,

    @SerializedName("portConflictMode")
    val portConflictMode: String = "AUTO_KILL",

    @SerializedName("envVars")
    val envVars: Map<String, String> = emptyMap(),

    @SerializedName("customPythonExtensions")
    val customPythonExtensions: List<com.webtoapp.data.model.CustomPythonExtension> = emptyList()
)

data class GoAppShellConfig(
    @SerializedName("framework")
    val framework: String = "",

    @SerializedName("binaryName")
    val binaryName: String = "",

    @SerializedName("targetArch")
    val targetArch: String = "arm64-v8a",

    @SerializedName("port")
    val port: Int = 0,

    @SerializedName("portConflictMode")
    val portConflictMode: String = "AUTO_KILL",

    @SerializedName("staticDir")
    val staticDir: String = "",

    @SerializedName("envVars")
    val envVars: Map<String, String> = emptyMap()
)

data class MultiWebShellConfig(
    @SerializedName("sites")
    val sites: List<MultiWebSiteShellConfig> = emptyList(),

    @SerializedName("displayMode")
    val displayMode: String = "TABS",

    @SerializedName("refreshInterval")
    val refreshInterval: Int = 30,

    @SerializedName("showSiteIcons")
    val showSiteIcons: Boolean = true,

    @SerializedName("cardColumns")
    val cardColumns: Int = 2,

    @SerializedName("drawerColumns")
    val drawerColumns: Int = 1,

    @SerializedName("drawerEntry")
    val drawerEntry: String = "FLOATING",

    @SerializedName("drawerFabAnchor")
    val drawerFabAnchor: String = "TOP_END",

    @SerializedName("cardAspectRatio")
    val cardAspectRatio: Float = 1.2f,

    @SerializedName("sitesUseOwnConfig")
    val sitesUseOwnConfig: Boolean = false,

    @SerializedName("projectId")
    val projectId: String = "",

    @SerializedName("startTab")
    val startTab: String = "LAST",

    @SerializedName("startSiteId")
    val startSiteId: String = "",

    @SerializedName("independentSessions")
    val independentSessions: Boolean = false,
    @SerializedName("appearance")
    val appearance: com.webtoapp.data.model.MultiWebAppearance? = null
)

data class MultiWebSiteShellConfig(
    @SerializedName("id")
    val id: String = "",

    @SerializedName("name")
    val name: String = "",

    @SerializedName("url")
    val url: String = "",

    @SerializedName("type")
    val type: String = "URL",

    @SerializedName("localFilePath")
    val localFilePath: String = "",

    @SerializedName("iconEmoji")
    val iconEmoji: String = "",

    @SerializedName("category")
    val category: String = "",

    @SerializedName("cssSelector")
    val cssSelector: String = "",

    @SerializedName("linkSelector")
    val linkSelector: String = "",

    @SerializedName("enabled")
    val enabled: Boolean = true,

    @SerializedName("sourceAppId")
    val sourceAppId: Long = 0,

    @SerializedName("sourceProjectId")
    val sourceProjectId: String = "",

    @SerializedName("faviconUrl")
    val faviconUrl: String = "",

    @SerializedName("themeColor")
    val themeColor: String = "",

    @SerializedName("sortIndex")
    val sortIndex: Int = 0,

    @SerializedName("appType")
    val appType: String = "WEB",

    @SerializedName("siteProjectId")
    val siteProjectId: String = "",

    @SerializedName("siteShellConfig")
    val siteShellConfig: ShellConfig? = null,
    @SerializedName("artwork")
    val artwork: com.webtoapp.data.model.MultiWebSiteArtwork? = null
) {
    fun getEffectiveUrl(localBaseUrl: String = ""): String {
        return if ((type == "LOCAL" || type == "INLINE_HTML" || (type == "EXISTING" && localFilePath.isNotBlank())) && localFilePath.isNotBlank()) {
            val base = localBaseUrl.trimEnd('/')
            val path = localFilePath.trimStart('/')
            "$base/$path"
        } else {
            url
        }
    }
}

data class HtmlShellConfig(
    @SerializedName("entryFile")
    val entryFile: String = "index.html",

    @SerializedName("enableJavaScript")
    val enableJavaScript: Boolean = true,

    @SerializedName("enableLocalStorage")
    val enableLocalStorage: Boolean = true,

    @SerializedName("backgroundColor")
    val backgroundColor: String = "#FFFFFF",

    @SerializedName("loadMode")
    val loadMode: String = "AUTO",

    @SerializedName("port")
    val port: Int = 0,

    @SerializedName("portConflictMode")
    val portConflictMode: String = "AUTO_KILL"
) {

    fun getValidEntryFile(): String {
        return entryFile.takeIf {
            it.isNotBlank() && it.substringBeforeLast(".").isNotBlank()
        } ?: "index.html"
    }
}

data class DnsShellConfig(
    @SerializedName("provider")
    val provider: String = "cloudflare",

    @SerializedName("customDohUrl")
    val customDohUrl: String = "",

    @SerializedName("dohMode")
    val dohMode: String = "automatic",

    @SerializedName("bypassSystemDns")
    val bypassSystemDns: Boolean = false,

    @SerializedName("echEnabled")
    val echEnabled: Boolean = false
)

data class HostMappingShellEntry(
    @SerializedName("host")
    val host: String = "",

    @SerializedName("ip")
    val ip: String = ""
)

data class WebViewShellConfig(
    @SerializedName("javaScriptEnabled")
    val javaScriptEnabled: Boolean = true,

    @SerializedName("domStorageEnabled")
    val domStorageEnabled: Boolean = true,

    @SerializedName("allowFileAccess")
    val allowFileAccess: Boolean = false,

    @SerializedName("allowFileAccessFromFileURLs")
    val allowFileAccessFromFileURLs: Boolean = false,

    @SerializedName("allowUniversalAccessFromFileURLs")
    val allowUniversalAccessFromFileURLs: Boolean = false,

    @SerializedName("allowContentAccess")
    val allowContentAccess: Boolean = true,

    @SerializedName("cacheEnabled")
    val cacheEnabled: Boolean = true,

    @SerializedName("clearBrowsingDataOnLaunch")
    val clearBrowsingDataOnLaunch: Boolean = false,

    @SerializedName("webViewLoginsEnabled")
    val webViewLoginsEnabled: Boolean = false,
    @SerializedName("geckoLoginsEnabled")
    val geckoLoginsEnabled: Boolean = false,
    @SerializedName("browserLaunch")
    val browserLaunch: com.webtoapp.data.model.BrowserLaunchConfig = com.webtoapp.data.model.BrowserLaunchConfig(),
    @SerializedName("systemAutofillEnabled")
    val systemAutofillEnabled: Boolean = false,
    @SerializedName("clientCertificateAuthEnabled")
    val clientCertificateAuthEnabled: Boolean = false,

    @SerializedName("zoomEnabled")
    val zoomEnabled: Boolean = true,

    @SerializedName("desktopMode")
    val desktopMode: Boolean = false,

    @SerializedName("userAgent")
    val userAgent: String? = null,

    @SerializedName("userAgentMode")
    val userAgentMode: String = "DEFAULT",

    @SerializedName("customUserAgent")
    val customUserAgent: String? = null,

    @SerializedName("hideToolbar")
    val hideToolbar: Boolean = false,

    @SerializedName("browserToolbarEnabled")
    val browserToolbarEnabled: Boolean = false,

    @SerializedName("toolbarShowTitle")
    val toolbarShowTitle: Boolean = true,

    @SerializedName("toolbarShowUrl")
    val toolbarShowUrl: Boolean = true,

    @SerializedName("toolbarShowBack")
    val toolbarShowBack: Boolean = true,

    @SerializedName("toolbarShowForward")
    val toolbarShowForward: Boolean = true,

    @SerializedName("toolbarShowRefresh")
    val toolbarShowRefresh: Boolean = true,
        @SerializedName("toolbarShowConsole")
        val toolbarShowConsole: Boolean = true,
        @SerializedName("toolbarShowFind")
        val toolbarShowFind: Boolean = true,
        @SerializedName("hidePluginFloatingButton")
        val hidePluginFloatingButton: Boolean = false,

    @SerializedName("showStatusBarInFullscreen")
    val showStatusBarInFullscreen: Boolean = false,

    @SerializedName("hideStatusBarInVideoFullscreen")
    val hideStatusBarInVideoFullscreen: Boolean = true,

    @SerializedName("showNavigationBarInFullscreen")
    val showNavigationBarInFullscreen: Boolean = false,

    @SerializedName("showToolbarInFullscreen")
    val showToolbarInFullscreen: Boolean = false,

    @SerializedName("displayCutoutMode")
    val displayCutoutMode: String = "SHORT_EDGES",

    @SerializedName("fullscreenContentPaddingDp")
    val fullscreenContentPaddingDp: Int = 0,

    @SerializedName("fullscreenContentPaddingTopDp")
    val fullscreenContentPaddingTopDp: Int? = null,

    @SerializedName("fullscreenContentPaddingBottomDp")
    val fullscreenContentPaddingBottomDp: Int? = null,

    @SerializedName("fullscreenContentPaddingStartDp")
    val fullscreenContentPaddingStartDp: Int? = null,

    @SerializedName("fullscreenContentPaddingEndDp")
    val fullscreenContentPaddingEndDp: Int? = null,

    @SerializedName("landscapeMode")
    val landscapeMode: Boolean = false,

    @SerializedName("orientationMode")
    val orientationMode: String = "PORTRAIT",

    @SerializedName("injectScripts")
    val injectScripts: List<ShellUserScript> = emptyList(),

    @SerializedName("statusBarColorMode")
    val statusBarColorMode: String = "TRANSPARENT",

    @SerializedName("statusBarColor")
    val statusBarColor: String? = null,

    @SerializedName("statusBarDarkIcons")
    val statusBarDarkIcons: Boolean? = null,

    @SerializedName("statusBarBackgroundType")
    val statusBarBackgroundType: String = "COLOR",

    @SerializedName("statusBarBackgroundImage")
    val statusBarBackgroundImage: String? = null,

    @SerializedName("statusBarBackgroundAlpha")
    val statusBarBackgroundAlpha: Float = 1.0f,

    @SerializedName("statusBarHeightDp")
    val statusBarHeightDp: Int = -1,

    @SerializedName("statusBarColorModeDark")
    val statusBarColorModeDark: String = "TRANSPARENT",

    @SerializedName("statusBarColorDark")
    val statusBarColorDark: String? = null,

    @SerializedName("statusBarDarkIconsDark")
    val statusBarDarkIconsDark: Boolean? = null,

    @SerializedName("statusBarBackgroundTypeDark")
    val statusBarBackgroundTypeDark: String = "COLOR",

    @SerializedName("statusBarBackgroundImageDark")
    val statusBarBackgroundImageDark: String? = null,

    @SerializedName("statusBarBackgroundAlphaDark")
    val statusBarBackgroundAlphaDark: Float = 1.0f,

    @SerializedName("longPressMenuEnabled")
    val longPressMenuEnabled: Boolean = false,

    @SerializedName("longPressMenuStyle")
    val longPressMenuStyle: String = "DISABLED",

    @SerializedName("longPressHapticOnActionOnly")
    val longPressHapticOnActionOnly: Boolean = false,



    @SerializedName("popupBlockerEnabled")
    val popupBlockerEnabled: Boolean = false,

    @SerializedName("openExternalLinks")
    val openExternalLinks: Boolean = false,

    @SerializedName("openTappedLinksInBrowser")
    val openTappedLinksInBrowser: Boolean = false,

    @SerializedName("initialScale")
    val initialScale: Int = 0,

    @SerializedName("pageZoomPercent")
    val pageZoomPercent: Int = 100,

    @SerializedName("pageZoomBasisPoints")
    val pageZoomBasisPoints: Int? = null,

    @SerializedName("textZoomPercent")
    val textZoomPercent: Int? = null,

    @SerializedName("viewportMode")
    val viewportMode: String = "DEFAULT",

    @SerializedName("customViewportWidth")
    val customViewportWidth: Int = 0,

    @SerializedName("newWindowBehavior")
    val newWindowBehavior: String = "SAME_WINDOW",

    @SerializedName("enablePaymentSchemes")
    val enablePaymentSchemes: Boolean = true,

    @SerializedName("enableShareBridge")
    val enableShareBridge: Boolean = true,

    @SerializedName("receiveShareImages")
    val receiveShareImages: Boolean = false,

    @SerializedName("receiveShareText")
    val receiveShareText: Boolean = false,

    @SerializedName("shareDeliveryMode")
    val shareDeliveryMode: String = "BOTH",

    @SerializedName("sharePromptBeforeUse")
    val sharePromptBeforeUse: Boolean = true,

    @SerializedName("shareShowReceivedToast")
    val shareShowReceivedToast: Boolean = true,

    @SerializedName("openWithEnabled")
    val openWithEnabled: Boolean = false,

    @SerializedName("enableZoomPolyfill")
    val enableZoomPolyfill: Boolean = true,

    @SerializedName("enableCrossOriginIsolation")
    val enableCrossOriginIsolation: Boolean = false,

    @SerializedName("hideUrlPreview")
    val hideUrlPreview: Boolean = false,

    @SerializedName("decodeBase64DeepLinks")
    val decodeBase64DeepLinks: Boolean = true,

    @SerializedName("decodeBase64Mode")
    val decodeBase64Mode: String = "GESTURE_ONLY",

    @SerializedName("mediaAutoplayEnabled")
    val mediaAutoplayEnabled: Boolean = false,

    @SerializedName("mediaAutoplayScope")
    val mediaAutoplayScope: String = "VIDEO_ONLY",

    @SerializedName("acceptThirdPartyCookies")
    val acceptThirdPartyCookies: Boolean = false,

    @SerializedName("thirdPartyCookieMode")
    val thirdPartyCookieMode: String = "SAME_SITE_LAX",

    @SerializedName("enableKernelDisguise")
    val enableKernelDisguise: Boolean = false,

    @SerializedName("kernelDisguiseLevel")
    val kernelDisguiseLevel: String = "STANDARD",

    @SerializedName("kernelFlavor")
    val kernelFlavor: String = "SYSTEM_DEFAULT",

    @SerializedName("enableImageRepair")
    val enableImageRepair: Boolean = true,

    @SerializedName("enableScrollMemory")
    val enableScrollMemory: Boolean = true,

    @SerializedName("enableBackStatePreservation")
    val enableBackStatePreservation: Boolean = true,

    @SerializedName("resumeLastPageOnLaunch")
    val resumeLastPageOnLaunch: Boolean = false,

    @SerializedName("followSystemDarkMode")
    val followSystemDarkMode: Boolean = false,

    @SerializedName("enableClipboardPolyfill")
    val enableClipboardPolyfill: Boolean = true,

    @SerializedName("enableNotificationPolyfill")
    val enableNotificationPolyfill: Boolean = false,

    @SerializedName("geolocationEnabled")
    val geolocationEnabled: Boolean = false,

    @SerializedName("geolocationAccuracy")
    val geolocationAccuracy: String = "FINE",

    @SerializedName("geolocationPolicy")
    val geolocationPolicy: String = "ALWAYS_ASK",

    @SerializedName("enableOrientationPolyfill")
    val enableOrientationPolyfill: Boolean = true,

    @SerializedName("enableCompatPolyfills")
    val enableCompatPolyfills: Boolean = true,

    @SerializedName("enableNativeBridge")
    val enableNativeBridge: Boolean = true,

    @SerializedName("nativeBridgeClipboard")
    val nativeBridgeClipboard: Boolean = true,

    @SerializedName("nativeBridgeVibration")
    val nativeBridgeVibration: Boolean = true,

    @SerializedName("nativeBridgeGeolocation")
    val nativeBridgeGeolocation: Boolean = true,

    @SerializedName("nativeBridgeBrightness")
    val nativeBridgeBrightness: Boolean = true,

    @SerializedName("nativeBridgeNotification")
    val nativeBridgeNotification: Boolean = false,

    @SerializedName("nativeBridgeNotificationScheduled")
    val nativeBridgeNotificationScheduled: Boolean = true,

    @SerializedName("nativeBridgeNotificationPersistent")
    val nativeBridgeNotificationPersistent: Boolean = true,

    @SerializedName("nativeBridgeDownload")
    val nativeBridgeDownload: Boolean = true,

    @SerializedName("nativeBridgePrivateNetwork")
    val nativeBridgePrivateNetwork: Boolean = true,

    @SerializedName("nativeBridgeScreenWake")
    val nativeBridgeScreenWake: Boolean = true,

    @SerializedName("nativeBridgeOpenExternal")
    val nativeBridgeOpenExternal: Boolean = true,

    @SerializedName("nativeBridgeDeviceInfo")
    val nativeBridgeDeviceInfo: Boolean = true,

    @SerializedName("nativeBridgeSecurityInfo")
    val nativeBridgeSecurityInfo: Boolean = true,

    @SerializedName("nativeBridgeNetworkInfo")
    val nativeBridgeNetworkInfo: Boolean = true,

    @SerializedName("nativeBridgeToast")
    val nativeBridgeToast: Boolean = true,

    @SerializedName("nativeBridgeLogging")
    val nativeBridgeLogging: Boolean = true,

    @SerializedName("nativeBridgeFindInPage")
    val nativeBridgeFindInPage: Boolean = true,

    @SerializedName("nativeBridgeOrientation")
    val nativeBridgeOrientation: Boolean = true,

    @SerializedName("nativeBridgeFullscreen")
    val nativeBridgeFullscreen: Boolean = true,

    @SerializedName("nativeBridgePrint")
    val nativeBridgePrint: Boolean = true,

    @SerializedName("nativeBridgeGoogleSignIn")
    val nativeBridgeGoogleSignIn: Boolean = false,

    @SerializedName("nativeBridgeGoogleSignInClientId")
    val nativeBridgeGoogleSignInClientId: String = "",

    @SerializedName("nativeBridgeDirectory")
    val nativeBridgeDirectory: Boolean = false,

    @SerializedName("javaScriptCanOpenWindows")
    val javaScriptCanOpenWindows: Boolean = true,

    @SerializedName("jsOpenWindowsPolicy")
    val jsOpenWindowsPolicy: String = "ALLOW",

    @SerializedName("databaseEnabled")
    val databaseEnabled: Boolean = true,

    @SerializedName("enableCookiePersistence")
    val enableCookiePersistence: Boolean = true,

    @SerializedName("enablePrivateNetworkBridge")
    val enablePrivateNetworkBridge: Boolean = true,

    @SerializedName("privateNetworkScope")
    val privateNetworkScope: String = "LOCAL_ONLY",

    @SerializedName("enableCorsBypass")
    val enableCorsBypass: Boolean = true,

    @SerializedName("allowMixedContent")
    val allowMixedContent: Boolean = false,

    @SerializedName("mixedContentMode")
    val mixedContentMode: String = "COMPATIBILITY",

    @SerializedName("enableBlobDownloadInterception")
    val enableBlobDownloadInterception: Boolean = true,

    @SerializedName("blobInterceptScope")
    val blobInterceptScope: String = "ALL",

    @SerializedName("blobInterceptThresholdMb")
    val blobInterceptThresholdMb: Int = 5,

    @SerializedName("enablePrintBridge")
    val enablePrintBridge: Boolean = true,

    @SerializedName("enableMediaSession")
    val enableMediaSession: Boolean = true,

    @SerializedName("backgroundMediaPlayback")
    val backgroundMediaPlayback: Boolean = false,

    @SerializedName("enableCloudflareCompat")
    val enableCloudflareCompat: Boolean = true,

    @SerializedName("cloudflareCompatMode")
    val cloudflareCompatMode: String = "AUTO_DETECT",

    @SerializedName("primeUserActivation")
    val primeUserActivation: Boolean = false,

    @SerializedName("primeUserActivationMode")
    val primeUserActivationMode: String = "SYNTHETIC_TAP",

    @SerializedName("primeUserActivationTiming")
    val primeUserActivationTiming: String = "ON_PAGE_FINISHED",

    @SerializedName("fullscreenVideoOrientation")
    val fullscreenVideoOrientation: String = "AUTO_SENSOR_LANDSCAPE",

    @SerializedName("failoverEnabled")
    val failoverEnabled: Boolean = false,

    @SerializedName("failoverUrls")
    val failoverUrls: List<String> = emptyList(),

    @SerializedName("failoverTriggerNetworkError")
    val failoverTriggerNetworkError: Boolean = true,

    @SerializedName("failoverTriggerHttp5xx")
    val failoverTriggerHttp5xx: Boolean = true,

    @SerializedName("failoverTriggerHttp4xx")
    val failoverTriggerHttp4xx: Boolean = false,

    @SerializedName("failoverTriggerTimeout")
    val failoverTriggerTimeout: Boolean = false,

    @SerializedName("failoverTimeoutSeconds")
    val failoverTimeoutSeconds: Int = 15,

    @SerializedName("autoRefreshEnabled")
    val autoRefreshEnabled: Boolean = false,

    @SerializedName("autoRefreshIntervalSec")
    val autoRefreshIntervalSec: Int = 60,

    @SerializedName("autoRefreshShowCountdown")
    val autoRefreshShowCountdown: Boolean = true,

    @SerializedName("keepScreenOn")
    val keepScreenOn: Boolean = false,

    @SerializedName("screenAwakeMode")
    val screenAwakeMode: String = "OFF",

    @SerializedName("screenAwakeTimeoutMinutes")
    val screenAwakeTimeoutMinutes: Int = 30,

    @SerializedName("screenBrightness")
    val screenBrightness: Int = -1,

    @SerializedName("showFloatingBackButton")
    val showFloatingBackButton: Boolean = false,

    @SerializedName("backButtonBehavior")
    val backButtonBehavior: String = "GO_BACK",

    @SerializedName("controlAccent")
    val controlAccent: com.webtoapp.data.model.ControlAccentConfig = com.webtoapp.data.model.ControlAccentConfig(),
    @SerializedName("virtualController")
    val virtualController: com.webtoapp.data.model.VirtualControllerConfig = com.webtoapp.data.model.VirtualControllerConfig(),
    @SerializedName("forwardVolumeKeys")
    val forwardVolumeKeys: Boolean = false,

    @SerializedName("consumeVolumeKeys")
    val consumeVolumeKeys: Boolean = false,

    @SerializedName("mediaAlbumName")
    val mediaAlbumName: String = "",

    @SerializedName("downloadEnabled")
    val downloadEnabled: Boolean = true,

    @SerializedName("openDownloadedApks")
    val openDownloadedApks: Boolean = false,

    @SerializedName("downloadLocationMode")
    val downloadLocationMode: String = "SYSTEM_DOWNLOAD",

    @SerializedName("customDownloadDirUri")
    val customDownloadDirUri: String = "",

    @SerializedName("keyboardAdjustMode")
    val keyboardAdjustMode: String = "RESIZE",

    @SerializedName("swipeRefreshEnabled")
    val swipeRefreshEnabled: Boolean = true,

    @SerializedName("swipeRefreshZone")
    val swipeRefreshZone: String = "TOP_EDGE",

    @SerializedName("overscrollEffectEnabled")
    val overscrollEffectEnabled: Boolean = true,

    @SerializedName("fullscreenEnabled")
    val fullscreenEnabled: Boolean = true,

    @SerializedName("performanceOptimization")
    val performanceOptimization: Boolean = false,

    @SerializedName("pwaOfflineEnabled")
    val pwaOfflineEnabled: Boolean = false,

    @SerializedName("pwaOfflineStrategy")
    val pwaOfflineStrategy: String = "NETWORK_FIRST",

    @SerializedName("staticAssetPackEnabled")
    val staticAssetPackEnabled: Boolean = false,

    @SerializedName("staticAssetPackMaxAgeDays")
    val staticAssetPackMaxAgeDays: Int = 30,

    @SerializedName("staticAssetPackMaxTotalSizeMb")
    val staticAssetPackMaxTotalSizeMb: Int = 50,

    @SerializedName("staticAssetPackIncludeImages")
    val staticAssetPackIncludeImages: Boolean = false,

    @SerializedName("staticAssetPackIncludeCdn")
    val staticAssetPackIncludeCdn: Boolean = true,

    @SerializedName("errorPageConfig")
    val errorPageConfig: ErrorPageShellConfig = ErrorPageShellConfig(),

    @SerializedName("floatingWindowConfig")
    val floatingWindowConfig: FloatingWindowShellConfig = FloatingWindowShellConfig(),

    @SerializedName("proxyMode")
    val proxyMode: String = "NONE",

    @SerializedName("proxyHost")
    val proxyHost: String = "",

    @SerializedName("proxyPort")
    val proxyPort: Int = 0,

    @SerializedName("proxyType")
    val proxyType: String = "HTTP",

    @SerializedName("pacUrl")
    val pacUrl: String = "",

    @SerializedName("proxyBypassRules")
    val proxyBypassRules: List<String> = emptyList(),

    @SerializedName("proxyUsername")
    val proxyUsername: String = "",

    @SerializedName("proxyPassword")
    val proxyPassword: String = "",

    @SerializedName("hostsMappingEnabled")
    val hostsMappingEnabled: Boolean = false,

    @SerializedName("hostsMappings")
    val hostsMappings: List<HostMappingShellEntry> = emptyList(),

    @SerializedName("tlsFingerprintEnabled")
    val tlsFingerprintEnabled: Boolean = false,

    @SerializedName("tlsFingerprintTemplate")
    val tlsFingerprintTemplate: String = "CHROME_131",

    @SerializedName("tlsFingerprintCustomCiphers")
    val tlsFingerprintCustomCiphers: List<String> = emptyList(),

    @SerializedName("forceHttp3")
    val forceHttp3: Boolean = false,

    @SerializedName("antiCapture")
    val antiCapture: Boolean = false,

    @SerializedName("dnsMode")
    val dnsMode: String = "SYSTEM",

    @SerializedName("dnsConfig")
    val dnsConfig: DnsShellConfig = DnsShellConfig()
) {
    val fullscreenPadTop: Int get() = fullscreenContentPaddingTopDp ?: fullscreenContentPaddingDp
    val fullscreenPadBottom: Int get() = fullscreenContentPaddingBottomDp ?: fullscreenContentPaddingDp
    val fullscreenPadStart: Int get() = fullscreenContentPaddingStartDp ?: fullscreenContentPaddingDp
    val fullscreenPadEnd: Int get() = fullscreenContentPaddingEndDp ?: fullscreenContentPaddingDp
}

data class FloatingWindowShellConfig(
    @SerializedName("enabled")
    val enabled: Boolean = false,

    @SerializedName("windowSizePercent")
    val windowSizePercent: Int = 80,

    @SerializedName("widthPercent")
    val widthPercent: Int = 80,

    @SerializedName("heightPercent")
    val heightPercent: Int = 80,

    @SerializedName("lockAspectRatio")
    val lockAspectRatio: Boolean = false,

    @SerializedName("aspectRatioMode")
    val aspectRatioMode: String = "FREE",

    @SerializedName("customAspectRatioWidth")
    val customAspectRatioWidth: Int = 16,

    @SerializedName("customAspectRatioHeight")
    val customAspectRatioHeight: Int = 9,

    @SerializedName("opacity")
    val opacity: Int = 100,

    @SerializedName("cornerRadius")
    val cornerRadius: Int = 16,

    @SerializedName("borderStyle")
    val borderStyle: String = "SUBTLE",

    @SerializedName("minimizedIconPath")
    val minimizedIconPath: String? = null,

    @SerializedName("minimizedIconSizePercent")
    val minimizedIconSizePercent: Int = 100,

    @SerializedName("minimizedIconEdgeDocking")
    val minimizedIconEdgeDocking: Boolean = false,

    @SerializedName("showTitleBar")
    val showTitleBar: Boolean = true,

    @SerializedName("autoHideTitleBar")
    val autoHideTitleBar: Boolean = false,

    @SerializedName("startMinimized")
    val startMinimized: Boolean = false,

    @SerializedName("rememberPosition")
    val rememberPosition: Boolean = true,

    @SerializedName("edgeSnapping")
    val edgeSnapping: Boolean = true,

    @SerializedName("showResizeHandle")
    val showResizeHandle: Boolean = true,

    @SerializedName("lockPosition")
    val lockPosition: Boolean = false
)

data class ErrorPageShellConfig(
    @SerializedName("mode")
    val mode: String = "BUILTIN_STYLE",

    @SerializedName("builtInStyle")
    val builtInStyle: String = "MATERIAL",

    @SerializedName("showMiniGame")
    val showMiniGame: Boolean = false,

    @SerializedName("miniGameType")
    val miniGameType: String = "RANDOM",

    @SerializedName("autoRetrySeconds")
    val autoRetrySeconds: Int = 15,

    @SerializedName("customHtml")
    val customHtml: String = "",

    @SerializedName("customMediaPath")
    val customMediaPath: String = "",

    @SerializedName("retryButtonText")
    val retryButtonText: String = "",

    @SerializedName("showHttp4xxErrorUi")
    val showHttp4xxErrorUi: Boolean = true,

    @SerializedName("showHttp5xxErrorUi")
    val showHttp5xxErrorUi: Boolean = true,

    @SerializedName("showNetworkErrorUi")
    val showNetworkErrorUi: Boolean = true,

    @SerializedName("showSslErrorUi")
    val showSslErrorUi: Boolean = true,

    @SerializedName("ignoreSslErrors")
    val ignoreSslErrors: Boolean = false,

    @SerializedName("showRenderCrashErrorUi")
    val showRenderCrashErrorUi: Boolean = true
)

data class ShellUserScript(
    @SerializedName("name")
    val name: String = "",

    @SerializedName("code")
    val code: String = "",

    @SerializedName("enabled")
    val enabled: Boolean = true,

    @SerializedName("runAt")
    val runAt: String = "DOCUMENT_END"
)

data class BgmShellItem(
    @SerializedName("id")
    val id: String = "",

    @SerializedName("name")
    val name: String = "",

    @SerializedName("assetPath")
    val assetPath: String = "",

    @SerializedName("lrcAssetPath")
    val lrcAssetPath: String? = null,

    @SerializedName("coverAssetPath")
    val coverAssetPath: String? = null,

    @SerializedName("sortOrder")
    val sortOrder: Int = 0
)

data class LrcShellTheme(
    @SerializedName("id")
    val id: String = "",

    @SerializedName("name")
    val name: String = "",

    @SerializedName("fontFamily")
    val fontFamily: String = "default",

    @SerializedName("fontSize")
    val fontSize: Float = 18f,

    @SerializedName("textColor")
    val textColor: String = "#FFFFFF",

    @SerializedName("highlightColor")
    val highlightColor: String = "#FFD700",

    @SerializedName("backgroundColor")
    val backgroundColor: String = "#80000000",

    @SerializedName("strokeColor")
    val strokeColor: String? = null,

    @SerializedName("strokeWidth")
    val strokeWidth: Float = 0f,

    @SerializedName("shadowEnabled")
    val shadowEnabled: Boolean = true,

    @SerializedName("animationType")
    val animationType: String = "FADE",

    @SerializedName("position")
    val position: String = "BOTTOM",

    @SerializedName("showTranslation")
    val showTranslation: Boolean = true
)

data class AutoStartShellConfig(
    @SerializedName("bootStartEnabled")
    val bootStartEnabled: Boolean = false,

    @SerializedName("scheduledStartEnabled")
    val scheduledStartEnabled: Boolean = false,

    @SerializedName("scheduledTime")
    val scheduledTime: String = "08:00",

    @SerializedName("scheduledDays")
    val scheduledDays: List<Int> = listOf(1, 2, 3, 4, 5, 6, 7),

    @SerializedName("scheduledRepeat")
    val scheduledRepeat: Boolean = true,

    @SerializedName("bootDelay")
    val bootDelay: Long = 5000L
)

data class IsolationShellConfig(
    @SerializedName("enabled")
    val enabled: Boolean = false,

    @SerializedName("fingerprintConfig")
    val fingerprintConfig: FingerprintShellConfig = FingerprintShellConfig(),

    @SerializedName("blockWebRTC")
    val blockWebRTC: Boolean = true,

    @SerializedName("protectCanvas")
    val protectCanvas: Boolean = true,

    @SerializedName("protectAudio")
    val protectAudio: Boolean = true,

    @SerializedName("protectWebGL")
    val protectWebGL: Boolean = true,

    @SerializedName("protectFonts")
    val protectFonts: Boolean = false,

    @SerializedName("spoofTimezone")
    val spoofTimezone: Boolean = false,

    @SerializedName("customTimezone")
    val customTimezone: String? = null,

    @SerializedName("spoofLanguage")
    val spoofLanguage: Boolean = false,

    @SerializedName("customLanguage")
    val customLanguage: String? = null,

    @SerializedName("spoofScreen")
    val spoofScreen: Boolean = false,

    @SerializedName("customScreenWidth")
    val customScreenWidth: Int? = null,

    @SerializedName("customScreenHeight")
    val customScreenHeight: Int? = null,

    @SerializedName("customDevicePixelRatio")
    val customDevicePixelRatio: Float? = null
) {
    fun toIsolationConfig(): com.webtoapp.core.privacy.IsolationConfig {
        return com.webtoapp.core.privacy.IsolationConfig(
            enabled = enabled,
            fingerprintConfig = com.webtoapp.core.privacy.FingerprintConfig(
                randomize = fingerprintConfig.randomize,
                regenerateOnLaunch = fingerprintConfig.regenerateOnLaunch,
                customUserAgent = fingerprintConfig.customUserAgent,
                randomUserAgent = fingerprintConfig.randomUserAgent,
                fingerprintId = fingerprintConfig.fingerprintId
            ),
            blockWebRTC = blockWebRTC,
            protectCanvas = protectCanvas,
            protectAudio = protectAudio,
            protectWebGL = protectWebGL,
            protectFonts = protectFonts,
            spoofTimezone = spoofTimezone,
            customTimezone = customTimezone,
            spoofLanguage = spoofLanguage,
            customLanguage = customLanguage,
            spoofScreen = spoofScreen,
            customScreenWidth = customScreenWidth,
            customScreenHeight = customScreenHeight,
            customDevicePixelRatio = customDevicePixelRatio
        )
    }
}

data class FingerprintShellConfig(
    @SerializedName("randomize")
    val randomize: Boolean = true,

    @SerializedName("regenerateOnLaunch")
    val regenerateOnLaunch: Boolean = false,

    @SerializedName("customUserAgent")
    val customUserAgent: String? = null,

    @SerializedName("randomUserAgent")
    val randomUserAgent: Boolean = true,

    @SerializedName("fingerprintId")
    val fingerprintId: String = java.util.UUID.randomUUID().toString()
)

data class BackgroundRunShellConfig(
    @SerializedName("notificationTitle")
    val notificationTitle: String = "",

    @SerializedName("notificationContent")
    val notificationContent: String = "",

    @SerializedName("keepCpuAwake")
    val keepCpuAwake: Boolean = true
)

data class NotificationShellConfig(
    @SerializedName("type")
    val type: String = "none",

    @SerializedName("pollUrl")
    val pollUrl: String = "",

    @SerializedName("pollIntervalMinutes")
    val pollIntervalMinutes: Int = 15,

    @SerializedName("pollMethod")
    val pollMethod: String = "GET",

    @SerializedName("pollHeaders")
    val pollHeaders: String = "",

    @SerializedName("clickUrl")
    val clickUrl: String = "",

    @SerializedName("wsUrl")
    val wsUrl: String = "",

    @SerializedName("wsHeaders")
    val wsHeaders: String = "",

    @SerializedName("registerUrl")
    val registerUrl: String = "",

    @SerializedName("registerHeaders")
    val registerHeaders: String = "",

    @SerializedName("authToken")
    val authToken: String = "",
    @SerializedName("background")
    val background: Boolean = true,
    @SerializedName("detectUnread")
    val detectUnread: Boolean = true,
    @SerializedName("sound")
    val sound: Boolean = true,
    @SerializedName("vibration")
    val vibration: Boolean = true,
    @SerializedName("badge")
    val badge: Boolean = true,
    @SerializedName("openLinks")
    val openLinks: Boolean = true
)
