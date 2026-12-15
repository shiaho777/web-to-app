package com.webtoapp.core.apkbuilder

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import androidx.room.withTransaction
import com.webtoapp.WebToAppApplication
import com.webtoapp.core.crypto.AssetEncryptor
import com.webtoapp.core.crypto.EncryptedApkBuilder
import com.webtoapp.core.crypto.EncryptionConfig
import com.webtoapp.core.crypto.KeyManager
import com.webtoapp.core.crypto.toHexString
import com.webtoapp.core.host.AdvancedAppTypes
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.data.database.AppDatabase
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.ExportPermissionCatalog
import com.webtoapp.data.model.LrcData
import com.webtoapp.data.model.PermissionFeatureDefaults
import com.webtoapp.data.model.PublishedPerAppSigning
import com.webtoapp.data.model.WebApp
import com.webtoapp.util.AppConstants
import com.webtoapp.util.NetworkTrustStorage
import com.webtoapp.util.TextFileClassifier
import java.io.*
import java.util.zip.*
import javax.crypto.SecretKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal fun resolveOutputDir(context: Context): File {
    val external = context.getExternalFilesDir(null)
    if (external != null) {
        val dir = File(external, "built_apks")
        if (dir.exists() || dir.mkdirs()) return dir
        AppLogger.w("ApkBuilder", "External built_apks dir unavailable, falling back to filesDir")
    }
    return File(context.filesDir, "built_apks").apply { mkdirs() }
}

class ApkBuilder(private val context: Context) {

    companion object {
        private val PACKAGE_NAME_REGEX = AppConstants.PACKAGE_NAME_REGEX
        private val CHARSET_REGEX = AppConstants.CHARSET_REGEX
        private const val FLOATING_WINDOW_MINIMIZED_ICON_ASSET = "floating_window_minimized_icon.png"

        private val buildLocks = java.util.concurrent.ConcurrentHashMap<String, Mutex>()

        private fun lockFor(packageName: String): Mutex =
            buildLocks.getOrPut(packageName.replace(Regex("[^A-Za-z0-9_.-]"), "_")) {
                Mutex()
            }

        private const val ADAPTIVE_ICON_PX = 432
        private val GECKOVIEW_RUNTIME_COMPONENTS = (0..39)
            .map { "org.mozilla.gecko.process.GeckoChildProcessServices\$tab$it" }
            .toSet() + setOf(
            "org.mozilla.gecko.media.MediaManager",
            "org.mozilla.gecko.process.GeckoChildProcessServices\$gmplugin",
            "org.mozilla.gecko.process.GeckoChildProcessServices\$socket",
            "org.mozilla.gecko.process.GeckoChildProcessServices\$gpu",
            "org.mozilla.gecko.process.GeckoChildProcessServices\$utility",
            "org.mozilla.gecko.process.GeckoChildProcessServices\$ipdlunittest"
        )

        internal fun injectedDeviceLibEntries(appType: String, deviceAbi: String): Set<String> =
            injectedNativeLibNames(appType).mapTo(mutableSetOf()) { "lib/$deviceAbi/$it" }

        internal fun deviceInjectionAbi(deviceAbi: String, abiFilters: List<String>): String? =
            deviceAbi.takeIf { abiFilters.isEmpty() || it in abiFilters }

        internal fun injectedMultiAbiLibEntries(
            appType: String,
            deviceAbi: String,
            abiFilters: List<String>
        ): Set<String> = if (appType == "NODEJS_APP") {
            com.webtoapp.core.nodejs.NodeDependencyManager.NODE_EXPORT_ABIS
                .filter { it != deviceAbi && (abiFilters.isEmpty() || it in abiFilters) }
                .mapTo(mutableSetOf()) {
                    "lib/$it/${com.webtoapp.core.nodejs.NodeDependencyManager.NODE_BINARY_NAME}"
                }
        } else emptySet()

        internal fun geckoRuntimeEntryNames(
            nativeLibNamesByAbi: Map<String, List<String>>,
            abiFilters: List<String>
        ): Set<String> = buildSet {
            nativeLibNamesByAbi.forEach { (abi, libNames) ->
                if (abiFilters.isEmpty() || abi in abiFilters) {
                    libNames.forEach { libName -> add("lib/$abi/$libName") }
                }
            }
            add("assets/omni.ja")
        }

        internal fun cronetNeededForExport(config: ApkConfig): Boolean {
            if (!(config.tlsFingerprint.forceHttp3 || config.dns.config.echEffective)) return false
            val socksUpstream = config.proxyMode == "STATIC" &&
                (config.proxyType == "SOCKS5" || config.proxyType == "SOCKS")
            return !socksUpstream
        }

        private fun injectedNativeLibNames(appType: String): Set<String> = when (appType) {
            "GO_APP" -> setOf("libgo_exec_loader.so")
            "NODEJS_APP" -> setOf("libc++_shared.so", "libnode_bridge.so", "libnode.so")
            "PHP_APP", "WORDPRESS" -> setOf("libphp.so")
            "PYTHON_APP" -> setOf("libpython3.so", "libmusl-linker.so")
            else -> emptySet()
        }

        private const val DEFAULT_VERSION_NAME = "1.0.0"

        internal fun customPackageName(webApp: WebApp): String? =
            webApp.apkExportConfig?.customPackageName?.takeIf(PACKAGE_NAME_REGEX::matches)

        fun resolvePackageName(webApp: WebApp): String =
            customPackageName(webApp)
                ?: webApp.packageName?.takeIf(PACKAGE_NAME_REGEX::matches)
                ?: generatePackageName(webApp.name)

        fun generatePackageName(appName: String): String =
            "com.w2a.p" + java.util.UUID.nameUUIDFromBytes(appName.toByteArray()).toString().replace("-", "")

        internal fun legacyPackageName(appName: String): String {
            val raw = appName.hashCode().let {
                if (it < 0) (-it).toString(36) else it.toString(36)
            }.take(4).padStart(4, '0')

            val segment = normalizePackageSegment(raw)

            return "com.w2a.$segment"
        }

        private fun normalizePackageSegment(segment: String): String {
            if (segment.isEmpty()) return "a"

            val chars = segment.lowercase().toCharArray()

            chars[0] = when {
                chars[0] in 'a'..'z' -> chars[0]
                chars[0] in '0'..'9' -> ('a' + (chars[0] - '0'))
                else -> 'a'
            }

            return String(chars)
        }

        fun findInstalledVersionCode(context: Context, packageName: String): Long? {
            if (packageName.isBlank()) return null
            return try {
                val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    context.packageManager.getPackageInfo(
                        packageName,
                        PackageManager.PackageInfoFlags.of(0)
                    )
                } else {
                    @Suppress("DEPRECATION")
                    context.packageManager.getPackageInfo(packageName, 0)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    info.longVersionCode
                } else {
                    @Suppress("DEPRECATION")
                    info.versionCode.toLong()
                }
            } catch (_: Exception) {
                null
            }
        }

        fun launchInstalledPackage(context: Context, packageName: String): Boolean {
            if (packageName.isBlank()) return false
            val launch = context.packageManager.getLaunchIntentForPackage(packageName)
                ?: return false
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return try {
                context.startActivity(launch)
                true
            } catch (e: Exception) {
                AppLogger.e("ApkBuilder", "Launch installed package failed", e)
                false
            }
        }

        internal fun withInstallAwareVersion(context: Context, webApp: WebApp): WebApp {
            val (code, name) = suggestedVersionForInstall(context, webApp) ?: return webApp
            val config = webApp.apkExportConfig
                ?: com.webtoapp.data.model.ApkExportConfig()
            return webApp.copy(
                apkExportConfig = config.copy(
                    customVersionCode = code,
                    customVersionName = name
                )
            )
        }

        fun suggestedVersionForInstall(context: Context, webApp: WebApp): Pair<Int, String>? {
            val config = webApp.apkExportConfig
            if (config?.autoVersionBump == false) return null
            val installed = findInstalledVersionCode(context, resolvePackageName(webApp))
                ?: return null
            val configured = config?.customVersionCode ?: 1
            if (configured >= installed) return null

            val bumpedCode = (installed + 1).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            val currentName = config?.customVersionName?.takeIf { it.isNotBlank() }
                ?: DEFAULT_VERSION_NAME
            return bumpedCode to bumpVersionName(currentName)
        }

        internal fun bumpVersionName(current: String): String {
            val match = Regex("""^(.*?)(\d+)$""").find(current.trim()) ?: return current
            val (prefix, number) = match.destructured
            val bumped = number.toLongOrNull()?.plus(1) ?: return current
            return "$prefix$bumped"
        }
    }

    private val template = ApkTemplate(context)
    private val templateProvider = CompositeTemplateProvider.default(context)
    private val signer = JarSigner(context)
    private val axmlRebuilder = AxmlRebuilder()
    private val featureStackGrafter = FeatureStackGrafter(axmlRebuilder, ArscPackageGrafter())
    private val logDirectory = BuildLogger(context)
    private val encryptedApkBuilder = EncryptedApkBuilder(context)
    private val keyManager = KeyManager.getInstance(context)
    private val buildCache = ApkBuildCache(context)

    private val outputDir = resolveOutputDir(context)
    private val tempDir = File(context.cacheDir, "apk_build_temp").apply { mkdirs() }

    private fun pkgWorkDir(packageName: String): File =
        File(tempDir, "pkg_" + packageName.replace(Regex("[^A-Za-z0-9_.-]"), "_")).apply { mkdirs() }

    private val originalAppName = "WebToApp"
    private val originalPackageName = "com.webtoapp"

    fun clearIncrementalCache(webApp: WebApp, packageName: String) {
        buildCache.clear(webApp, packageName)
    }

    fun clearIncrementalCache(webApp: WebApp) {
        buildCache.clear(webApp, resolvePackageName(webApp))
    }

    fun clearAllIncrementalCaches() {
        buildCache.clearAll()
    }

    fun cleanTempFiles() {
        try {
            tempDir.listFiles()?.forEach { file ->
                if (file.isDirectory) {
                    file.deleteRecursively()
                } else {
                    file.delete()
                }
            }
            AppLogger.d("ApkBuilder", "Temp files cleaned")
        } catch (e: Exception) {
            AppLogger.e("ApkBuilder", "Failed to clean temp files", e)
        }
    }

    fun getTempDirSize(): Long {
        return tempDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    fun cleanOldBuilds(keepCount: Int = 5) {
        try {
            val apkFiles = outputDir.listFiles { file -> file.extension.equals("apk", ignoreCase = true) }
                ?.sortedByDescending { it.lastModified() }
                ?: return

            if (apkFiles.size > keepCount) {
                apkFiles.drop(keepCount).forEach { file ->
                    file.delete()
                    AppLogger.d("ApkBuilder", "Deleted old build: ${file.name}")
                }
            }
        } catch (e: Exception) {
            AppLogger.e("ApkBuilder", "Failed to clean old builds", e)
        }
    }

    suspend fun buildApk(
        webApp: WebApp,
        forceFullRebuild: Boolean = false,
        onProgress: (Int, String) -> Unit = { _, _ -> }
    ): BuildResult {
        if (!AdvancedAppTypes.isUsable(context, webApp.appType)) {
            return BuildResult.Error(Strings.advancedFeaturesOff)
        }
        return withContext(Dispatchers.IO) {
            ApkBuildService.acquire(context, webApp.name)
            try {
                if (webApp.id > 0) {
                    lockFor("_project_${webApp.id}").withLock {
                        buildWithResolvedIdentity(resolvePublishedIdentity(webApp), forceFullRebuild, onProgress)
                    }
                } else {
                    buildWithResolvedIdentity(webApp, forceFullRebuild, onProgress)
                }
            } finally {
                ApkBuildService.release(context)
            }
        }
    }

    private suspend fun buildWithResolvedIdentity(
        webApp: WebApp,
        forceFullRebuild: Boolean,
        onProgress: (Int, String) -> Unit
    ): BuildResult = lockFor(resolvePackageName(webApp)).withLock {
        val versioned = withInstallAwareVersion(context, webApp)
        buildApkInternal(versioned, forceFullRebuild) { percent, text ->
            ApkBuildService.updateProgress(context, percent, text)
            onProgress(percent, text)
        }
    }

    private suspend fun resolvePublishedIdentity(webApp: WebApp): WebApp {
        val current = AppDatabase.getInstance(context).webAppDao().getWebAppById(webApp.id) ?: return webApp
        val config = webApp.apkExportConfig ?: ApkExportConfig()
        return webApp.copy(
            packageName = current.packageName
                ?: BuildMetadataWriter.findLegacyAutomaticPackageName(context, current)
                ?: webApp.packageName,
            apkExportConfig = config.copy(
                publishedPerAppSigning = current.apkExportConfig?.publishedPerAppSigning
                    ?: config.publishedPerAppSigning
            )
        )
    }

    private suspend fun recordPublishedIdentity(webApp: WebApp, packageName: String, fingerprint: String?) {
        if (webApp.id <= 0) return
        val database = AppDatabase.getInstance(context)
        database.withTransaction {
            val dao = database.webAppDao()
            val current = dao.getWebAppById(webApp.id) ?: return@withTransaction
            if (customPackageName(current) != customPackageName(webApp)) return@withTransaction
            val pinned = current.packageName ?: packageName.takeIf { customPackageName(webApp) == null }
            val currentConfig = current.apkExportConfig
            val updated = if (fingerprint != null) {
                (currentConfig ?: ApkExportConfig()).copy(
                    perAppSigningEnabled = true,
                    publishedPerAppSigning = PublishedPerAppSigning(packageName, fingerprint)
                )
            } else currentConfig
            if (pinned != current.packageName || updated != currentConfig) {
                dao.update(current.copy(packageName = pinned, apkExportConfig = updated))
            }
        }
    }

    private suspend fun buildApkInternal(
        webApp: WebApp,
        forceFullRebuild: Boolean,
        onProgress: (Int, String) -> Unit
    ): BuildResult = withContext(Dispatchers.IO) {
        var currentStage = BuildStage.PREPARE
        var currentPackageName: String? = null
        var currentUnsignedApkPath: String? = null
        var publication: ApkPublication? = null
        val buildStartMs = System.currentTimeMillis()
        val logger = BuildLogger(context)

        logger.startNewLog(webApp.name)

        try {
            onProgress(0, "Preparing build...")

            val encryptionConfig = webApp.apkExportConfig?.encryptionConfig?.toEncryptionConfig()
                ?: EncryptionConfig.DISABLED

            val encryptionExportConfig = webApp.apkExportConfig?.encryptionConfig
                ?: com.webtoapp.data.model.ApkEncryptionConfig()

            val perAppIdentity = if (webApp.apkExportConfig?.perAppSigningEnabled == true) {
                try {
                    val packageName = resolvePackageName(webApp)
                    val published = webApp.apkExportConfig.publishedPerAppSigning
                        ?.takeIf { it.packageName == packageName }
                    PerAppSigningIdentity.identityFor(
                        context,
                        packageName,
                        requireExisting = published != null,
                        expectedFingerprint = published?.certificateSha256
                    )
                } catch (e: Exception) {
                    return@withContext failBuild(
                        logger = logger,
                        stage = BuildStage.PREPARE,
                        cause = BuildFailureCause.SIGNING_EXCEPTION,
                        message = "Per-app signing identity unavailable: ${e.message ?: "unknown error"}",
                        throwable = e,
                        details = mapOf("packageName" to resolvePackageName(webApp))
                    )
                }
            } else null

            val signingCertHash: () -> ByteArray = {
                perAppIdentity?.certSha256() ?: signer.getCertificateSignatureHash()
            }

            val perfOptEnabled = webApp.apkExportConfig?.performanceOptimization == true
            val perfConfig = if (perfOptEnabled) {
                webApp.apkExportConfig?.performanceConfig?.toOptimizerConfig()
                    ?: com.webtoapp.core.linux.PerformanceOptimizer.OptimizeConfig()
            } else null

            logger.section("WebApp Config")
            logger.logKeyValue("appName", webApp.name)
            logger.logKeyValue("appType", webApp.appType)
            logger.logKeyValue("url", webApp.url)
            logger.logKeyValue("iconPath", webApp.iconPath)
            logger.logKeyValue("splashEnabled", webApp.splashEnabled)
            logger.logKeyValue("bgmEnabled", webApp.bgmEnabled)
            logger.logKeyValue("activationEnabled", webApp.activationEnabled)
            logger.logKeyValue("adBlockEnabled", webApp.adBlockEnabled)
            logger.logKeyValue("translateEnabled", webApp.translateEnabled)
            logger.logKeyValue("encryptionEnabled", encryptionConfig.enabled)
            logger.logKeyValue("runtimeProtectionResponse", encryptionExportConfig.threatResponse.name)

            logger.logKeyValue("performanceOptimization", perfOptEnabled)

            logger.section("APK Export Config")
            logger.logKeyValue("customPackageName", webApp.apkExportConfig?.customPackageName)
            logger.logKeyValue("customVersionCode", webApp.apkExportConfig?.customVersionCode)
            logger.logKeyValue("customVersionName", webApp.apkExportConfig?.customVersionName)

            val godotNative = webApp.apkExportConfig?.engineType == com.webtoapp.core.shell.GodotAndroidRuntime.engineType
            val architecture = webApp.apkExportConfig?.architecture
                ?: com.webtoapp.data.model.ApkArchitecture.UNIVERSAL
            val abiFilters = if (godotNative) listOf(com.webtoapp.core.shell.GodotAndroidRuntime.abi)
                else architecture.abiFilters
            logger.logKeyValue("architecture", architecture.name)
            logger.logKeyValue("abiFilters", abiFilters.joinToString(", "))

            logger.section("WebView Config")
            logger.logKeyValue("hideToolbar", webApp.webViewConfig.hideToolbar)
            logger.logKeyValue("javaScriptEnabled", webApp.webViewConfig.javaScriptEnabled)
            logger.logKeyValue("desktopMode", webApp.webViewConfig.desktopMode)
            logger.logKeyValue("landscapeMode", webApp.webViewConfig.landscapeMode)
            logger.logKeyValue("userAgentMode", webApp.webViewConfig.userAgentMode.name)
            logger.logKeyValue("customUserAgent", webApp.webViewConfig.customUserAgent)
            logger.logKeyValue("userAgent(legacy)", webApp.webViewConfig.userAgent)

            logger.section("Media Config")
            logger.logKeyValue("mediaConfig", webApp.mediaConfig)
            logger.logKeyValue("mediaConfig.mediaPath", webApp.mediaConfig?.mediaPath)

            if (webApp.appType == com.webtoapp.data.model.AppType.HTML) {
                logger.section("HTML Config")
                logger.logKeyValue("htmlConfig.projectId", webApp.htmlConfig?.projectId)
                logger.logKeyValue("htmlConfig.entryFile", webApp.htmlConfig?.entryFile)
                logger.logKeyValue("htmlConfig.files.size", webApp.htmlConfig?.files?.size ?: 0)
                webApp.htmlConfig?.files?.forEachIndexed { index, file ->
                    val exists = File(file.path).exists()
                    logger.log("  file[$index]: name=${file.name}, path=${file.path}, exists=$exists")
                }
            }

            logger.section("Splash Screen Config")
            logger.logKeyValue("splashEnabled", webApp.splashEnabled)
            logger.logKeyValue("splashConfig.type", webApp.splashConfig?.type)
            logger.logKeyValue("splashConfig.mediaPath", webApp.splashConfig?.mediaPath)
            logger.logKeyValue("splashMediaPath (getSplashMediaPath)", webApp.getSplashMediaPath())

            logger.section("BGM Config")
            logger.logKeyValue("bgmEnabled", webApp.bgmEnabled)
            logger.logKeyValue("bgmConfig.playlist.size", webApp.bgmConfig?.playlist?.size ?: 0)

            AppLogger.d("ApkBuilder", "Build started - WebApp config:")
            AppLogger.d("ApkBuilder", "  appName=${webApp.name}")
            AppLogger.d("ApkBuilder", "  appType=${webApp.appType}")

            logger.section("Generate Package Name")
            val packageName = resolvePackageName(webApp)
            currentPackageName = packageName
            val workDir = pkgWorkDir(packageName)

            val customPkg = webApp.apkExportConfig?.customPackageName?.takeIf {
                it.isNotBlank() && it.matches(PACKAGE_NAME_REGEX)
            }

            if (webApp.apkExportConfig?.customPackageName?.isNotBlank() == true && customPkg == null) {
                logger.warn("Custom package name format invalid, using auto-generated: $packageName")
            }
            logger.logKeyValue("finalPackageName", packageName)

            val config = webApp.toApkConfigWithModules(packageName, context)
            if (godotNative) {
                require(webApp.appType == com.webtoapp.data.model.AppType.FRONTEND) { Strings.godotNativeProjectRequired }
                require(!encryptionConfig.enabled && !config.activationEnabled && webApp.apkExportConfig?.saepEnabled != true) {
                    Strings.godotNativeProtectionUnavailable
                }
            }
            logger.logKeyValue("versionCode", config.versionCode)
            logger.logKeyValue("versionName", config.versionName)
            logger.logKeyValue("embeddedPlugins.size", config.embeddedPlugins.size)

            config.embeddedPlugins.forEachIndexed { index, plugin ->
                logger.log("  embeddedPlugin[$index]: id=${plugin.id}, name=${plugin.name}, kind=${plugin.kind}, runAt=${plugin.runAt}, jsLength=${plugin.mainJs.length}")
            }

            onProgress(10, "Checking template...")
            logger.section("Parallel Resource Preparation")

            val unsignedApk = File(workDir, "${packageName}_unsigned.apk")
            val output = ApkPublication(outputDir, webApp.name, config.versionName)
            publication = output
            val signedApk = output.stagedApk
            currentUnsignedApkPath = unsignedApk.absolutePath
            logger.logKeyValue("unsignedApkPath", unsignedApk.absolutePath)
            logger.logKeyValue("signedApkPath", signedApk.absolutePath)

            unsignedApk.delete()

            val prepStartTime = System.currentTimeMillis()
            currentStage = BuildStage.RESOURCE_PREP

            val inputs = ApkBuildInputs(context, webApp)
            data class PreparedResources(val templateApk: File?, val encryptionKey: SecretKey?, val staticPackDir: File?)

            val prepared = coroutineScope {

                val templateDeferred = async {
                    templateProvider.getTemplateFor(config)
                }

                val encKeyDeferred = async {
                    if (encryptionConfig.enabled) {
                        if (encryptionConfig.keyMode == "EMBEDDED") {
                            javax.crypto.spec.SecretKeySpec(
                                com.webtoapp.core.crypto.EmbeddedKey.generate(), "AES"
                            )
                        } else {
                            val signatureHash = if (encryptionConfig.customPassword.isNullOrBlank()) {
                                signingCertHash()
                            } else {
                                ByteArray(0)
                            }
                            keyManager.generateKeyForPackage(
                                packageName, signatureHash,
                                encryptionConfig.customPassword
                            )
                        }
                    } else null
                }

                val staticPack = async { prepareStaticPack(context, webApp, config) }
                inputs.syncNodeSource()
                PreparedResources(templateDeferred.await(), encKeyDeferred.await(), staticPack.await())
            }

            val prepElapsed = System.currentTimeMillis() - prepStartTime
            logger.log("Parallel resource preparation completed in ${prepElapsed}ms")

            val templateApk = prepared.templateApk
            if (templateApk == null) {
                return@withContext failBuild(
                    logger = logger,
                    stage = BuildStage.TEMPLATE,
                    cause = BuildFailureCause.TEMPLATE_UNAVAILABLE,
                    message = "Failed to get template APK",
                    details = mapOf(
                        "appName" to webApp.name,
                        "appType" to webApp.appType,
                        "packageName" to packageName,
                        "engineType" to config.engineType
                    )
                )
            }
            logger.logKeyValue("templatePath", templateApk.absolutePath)
            logger.logKeyValue("templateSize", "${templateApk.length() / 1024} KB")

            if (godotNative) {
                val pack = GodotAndroidExport.findPack(inputs.projectDir)
                require(pack != null && GodotAndroidExport.packMatchesRuntime(pack)) { Strings.godotNativeProjectRequired }
            }

            logger.section("Prepared Resources")
            logger.logKeyValue("mediaContentPath", inputs.mediaContentPath)
            logger.logKeyValue("htmlFiles.size", inputs.htmlFiles.size)
            logger.logKeyValue("bgmPlaylistPaths.size", inputs.bgmPlaylistPaths.size)
            logger.logKeyValue("galleryItems.size", inputs.galleryItems.size)
            logger.logKeyValue("projectDir", inputs.projectDir?.absolutePath)
            logger.logKeyValue("linkedProjects", inputs.multiWebSiteSourceDirs.size)
            if (encryptionConfig.enabled) {
                logger.section("Encryption Key")
                logger.log("Encryption key generated (using target signature)")
            }

            onProgress(20, "Preparing resources...")

            logger.section("Build Input Preflight")
            currentStage = BuildStage.INPUT_PRECHECK

            val appTypeEnum = runCatching { com.webtoapp.data.model.AppType.valueOf(config.appType) }.getOrNull()
            if (appTypeEnum != null) {
                onProgress(18, "Ensuring runtime dependencies...")
                val ensured = ExportRuntimeEnsure.ensure(
                    context,
                    appTypeEnum,
                    cronetNeededForExport(config),
                    neededAbis = abiFilters
                )
                logger.logKeyValue("exportRuntimeEnsure", ensured)
                if (!ensured) {
                    logger.warn("Export runtime ensure failed for ${config.appType}")
                }
            }

            val preflight = if (godotNative) BuildInputPreflightResult(emptyList()) else BuildInputPreflight.check(inputs.preflight())
            logger.logKeyValue("preflightPassed", preflight.passed)
            logger.logKeyValue("preflightIssueCount", preflight.issues.size)
            preflight.issues.forEachIndexed { index, issue ->
                logger.warn("preflight[$index] ${issue.summary()}")
            }
            if (!preflight.passed) {
                return@withContext failBuild(
                    logger = logger,
                    stage = BuildStage.INPUT_PRECHECK,
                    cause = BuildFailureCause.INPUT_PRECHECK_FAILED,
                    message = "Build input preflight failed: ${preflight.issues.size} issue(s)",
                    details = mapOf(
                        "appName" to webApp.name,
                        "appType" to webApp.appType,
                        "packageName" to packageName,
                        "issueCount" to preflight.issues.size,
                        "issues" to preflight.issues.joinToString(" | ") { it.summary() }
                    )
                )
            }

            logger.section("Incremental Build Plan")
            val compiledAdBlock = if (config.adBlock.enabled) {
                WebToAppApplication.adBlock.compileRulesText(
                    context = context,
                    subscriptionUrls = config.adBlock.subscriptions
                ).toByteArray(Charsets.UTF_8)
            } else null
            val incrementalPlan = if (encryptionConfig.enabled) {
                IncrementalPlan.encrypted(forceFullRebuild)
            } else {
                buildCache.plan(
                    compiledAdBlock = compiledAdBlock,
                    webApp = webApp,
                    packageName = packageName,
                    config = config,
                    templateApk = templateApk,
                    encryptionEnabled = false,
                    abiFilters = abiFilters,
                    projectDirs = inputs.cacheDirectories(prepared.staticPackDir),
                    mediaContentPath = inputs.mediaContentPath,
                    splashMediaPath = inputs.splashMediaPath,
                    bgmPlaylistPaths = inputs.bgmPlaylistPaths,
                    bgmCoverPaths = inputs.bgmCoverPaths,
                    bgmLrcDataList = inputs.bgmLrcDataList,
                    announcementIconPath = inputs.announcementIconPath,
                    htmlFiles = inputs.htmlFiles,
                    galleryItems = inputs.galleryItems,
                    errorPageMediaPath = inputs.errorPageMediaPath,
                    extensionDirs = config.embeddedPlugins
                        .filter { it.kind == "CHROME_EXTENSION" }
                        .mapNotNull { plugin ->
                            com.webtoapp.core.extension.ExtensionFileManager(context)
                                .findChromeExtensionRoot(plugin.chromeExtId)
                        },
                    nativeLibsFingerprint = runtimeAssetsFingerprint(
                        webApp.appType,
                        config.engineType,
                        cronetNeededForExport(config),
                        abiFilters
                    ) + if (godotNative) "|godot=${GodotAndroidExport.runtimeSha256}" else "",
                    hostVersionCode = rememberHostVersionCode(),
                    forceFullRebuild = forceFullRebuild,
                    manifestFingerprint = buildRequiredPermissions(config).sorted().joinToString(",") +
                        "|" + buildRequiredComponents(config).sorted().joinToString(",") +
                        "|tv=" + config.meta.androidTvMode + "|stacks=" + featureStackFingerprint(config),
                    perfFingerprint = webApp.apkExportConfig?.let { ec ->
                        "opt=${ec.performanceOptimization}|cfg=${ec.performanceConfig}"
                    },
                    signingFingerprint = runCatching {
                        signingCertHash().joinToString("") { "%02x".format(it) }
                    }.getOrNull(),
                    multiWebSiteGalleryItems = inputs.siteMedia.galleryItems.values.flatten(),
                    multiWebSiteMediaPaths = inputs.siteMedia.mediaPaths.values.toList()
                )
            }
            logger.logKeyValue("incrementalMode", incrementalPlan.mode.name)
            logger.logKeyValue("incrementalReason", incrementalPlan.reason)
            if (!encryptionConfig.enabled) {
                logger.logKeyValue("identityFingerprint", incrementalPlan.identityFingerprint.take(16) + "...")
                logger.logKeyValue("contentFingerprint", incrementalPlan.contentFingerprint.take(16) + "...")
            }
            logger.section("Modify APK Content")
            currentStage = BuildStage.MODIFY_APK
            when (incrementalPlan.mode) {
                IncrementalBuildMode.REUSE_UNSIGNED -> onProgress(35, "Reusing cached unsigned APK...")
                IncrementalBuildMode.CONTENT_OVERLAY -> onProgress(30, "Applying content overlay...")
                IncrementalBuildMode.FULL -> if (encryptionConfig.enabled) onProgress(30, "Encrypting resources...")
            }

            val completedPlan = assembleUnsignedApk(incrementalPlan, templateApk, unsignedApk, onFallback = { cause ->
                logger.warn("${incrementalPlan.mode} failed, rebuilding from template: ${cause.message}")
                AppLogger.w("ApkBuilder", "Retrying incremental build from template", cause)
            }) { source, mode ->
                val defaultMessage = when {
                    mode == ModifyApkMode.CONTENT_OVERLAY -> "Updating app content..."
                    perfOptEnabled && encryptionConfig.enabled -> "Optimizing & encrypting resources..."
                    perfOptEnabled -> "Optimizing resources..."
                    encryptionConfig.enabled -> "Encrypting and processing resources..."
                    else -> "Processing resources..."
                }
                modifyApk(
                    sourceApk = source,
                    outputApk = unsignedApk,
                    config = config,
                    inputs = inputs,
                    iconPath = webApp.iconPath,
                    iconBackgroundColor = webApp.apkExportConfig?.iconBackgroundColor,
                    preserveIconShape = webApp.apkExportConfig?.preserveIconShape == true,
                    encryptionConfig = encryptionConfig,
                    encryptionKey = prepared.encryptionKey,
                    abiFilters = abiFilters,
                    staticPackDir = prepared.staticPackDir,
                    perfConfig = perfConfig,
                    compiledAdBlock = compiledAdBlock,
                    mode = mode,
                    saepEnabled = webApp.apkExportConfig?.saepEnabled == true,
                    signingCertHash = signingCertHash,
                    logger = logger
                ) { progress, message ->
                    onProgress(30 + (progress * 0.4).toInt(), message.ifBlank { defaultMessage })
                }
            }

            onProgress(70, "Signing APK...")

            if (!unsignedApk.exists() || unsignedApk.length() == 0L) {
                return@withContext failBuild(
                    logger = logger,
                    stage = BuildStage.MODIFY_APK,
                    cause = BuildFailureCause.UNSIGNED_OUTPUT_INVALID,
                    message = "Failed to generate unsigned APK",
                    details = mapOf(
                        "unsignedApk" to unsignedApk.absolutePath,
                        "exists" to unsignedApk.exists(),
                        "sizeBytes" to unsignedApk.length()
                    )
                )
            }
            logger.logKeyValue("unsignedApkSize", "${unsignedApk.length() / 1024} KB")

            logger.section("Zip Align APK")
            val zipAligned = ZipAligner.alignInPlace(unsignedApk)
            logger.logKeyValue("zipAlign16kNativeLibs", zipAligned)
            if (!zipAligned) {
                logger.error("16KB zip-alignment of native libraries failed; aborting build")
                throw IllegalStateException(
                    "16KB zip-alignment of native libraries failed. The generated APK would crash on " +
                        "Android 15+ (16KB-page) devices at dlopen time. Clear the app's build cache and retry."
                )
            }
            if (!ZipAligner.verifyNativeLibAlignment(unsignedApk)) {
                logger.error("Native lib zip-alignment verification failed after ZipAlign; aborting build")
                throw IllegalStateException(
                    "One or more native libraries are not 16KB zip-aligned after ZipAlign. The generated APK " +
                        "would crash on Android 15+ (16KB-page) devices at dlopen time. Clear the app's build cache and retry."
                )
            }

            logger.section("Verify APK Artifact")
            currentStage = BuildStage.ARTIFACT_VERIFY
            val artifactVerification = ApkArtifactVerifier.verify(
                inputs.verification(unsignedApk, config, encryptionConfig.enabled)
            )
            logger.logKeyValue("artifactEntryCount", artifactVerification.entryCount)
            logger.logKeyValue("artifactCheckedEntryCount", artifactVerification.checkedEntryCount)
            logger.logKeyValue("artifactVerificationPassed", artifactVerification.passed)
            artifactVerification.issues.forEachIndexed { index, issue ->
                logger.warn("artifact[$index] ${issue.summary()}")
            }
            if (!artifactVerification.passed) {
                return@withContext failBuild(
                    logger = logger,
                    stage = BuildStage.ARTIFACT_VERIFY,
                    cause = BuildFailureCause.ARTIFACT_VERIFICATION_FAILED,
                    message = "APK artifact verification failed: ${artifactVerification.issues.size} issue(s)",
                    details = mapOf(
                        "unsignedApk" to unsignedApk.absolutePath,
                        "appName" to webApp.name,
                        "appType" to webApp.appType,
                        "packageName" to packageName,
                        "issueCount" to artifactVerification.issues.size,
                        "issues" to artifactVerification.issues.joinToString(" | ") { it.summary() }
                    )
                )
            }

            if (!encryptionConfig.enabled && completedPlan.mode != IncrementalBuildMode.REUSE_UNSIGNED &&
                unsignedApk.isFile && unsignedApk.length() > 0L
            ) {
                buildCache.saveUnsigned(
                    webApp = webApp,
                    packageName = packageName,
                    unsignedApk = unsignedApk,
                    identityFingerprint = completedPlan.identityFingerprint,
                    contentFingerprint = completedPlan.contentFingerprint,
                    shellTemplateId = completedPlan.shellTemplateId
                )
            }

            logger.section("Sign APK")
            currentStage = BuildStage.SIGN
            logger.logKeyValue(
                "signerType",
                if (perAppIdentity != null) "PER_APP" else signer.getSignerType().name
            )
            perAppIdentity?.let {
                logger.logKeyValue("perAppCertSha256", it.certSha256Hex())
                logger.logKeyValue("perAppKeystore", it.storeFile.name)
            }

            try {
                val verified = signer.sign(
                    unsignedApk, signedApk,
                    targetSdk = config.targetSdkOverride ?: GeneratedSdkLevels.TEMPLATE_TARGET_SDK,
                    minSdk = config.minSdkOverride ?: GeneratedSdkLevels.TEMPLATE_MIN_SDK,
                    identity = perAppIdentity?.toSigningIdentity()
                )
                check(verified) { "APK signing verification failed" }
            } catch (e: Exception) {
                return@withContext failBuild(
                    logger = logger,
                    stage = BuildStage.SIGN,
                    cause = BuildFailureCause.SIGNING_EXCEPTION,
                    message = "Signing failed: ${e.message ?: "Unknown error"}",
                    throwable = e,
                    details = mapOf(
                        "unsignedApk" to unsignedApk.absolutePath,
                        "signedApk" to signedApk.absolutePath,
                        "signerType" to signer.getSignerType().name
                    )
                )
            }

            if (!signedApk.exists() || signedApk.length() == 0L) {
                if (signedApk.exists()) signedApk.delete()
                return@withContext failBuild(
                    logger = logger,
                    stage = BuildStage.SIGN,
                    cause = BuildFailureCause.SIGNED_OUTPUT_INVALID,
                    message = "APK signing failed: output file invalid",
                    details = mapOf(
                        "signedApk" to signedApk.absolutePath,
                        "exists" to signedApk.exists(),
                        "sizeBytes" to signedApk.length()
                    )
                )
            }

            logger.logKeyValue("signedApkSize", "${signedApk.length() / 1024} KB")

            onProgress(85, "Verifying APK...")
            currentStage = BuildStage.VERIFY
            logger.section("Verify APK")

            val parseResult = debugApkStructure(signedApk)
            logger.logKeyValue("apkPreParseResult", parseResult)
            if (!parseResult) {
                logger.warn("APK pre-parse failed, may not be installable")
            }

            onProgress(90, "Analyzing & cleaning up...")
            currentStage = BuildStage.ANALYZE_CLEANUP

            val analysisReport = coroutineScope {
                val analysisDeferred = async {
                    try {
                        val report = ApkAnalyzer.analyze(signedApk)
                        logger.section("APK Analysis")
                        logger.log(ApkAnalyzer.formatReport(report))
                        report
                    } catch (e: Exception) {
                        AppLogger.e("ApkBuilder", "APK analysis failed (non-fatal)", e)
                        null
                    }
                }
                val cleanupDeferred = async {
                    unsignedApk.delete()
                }

                cleanupDeferred.await()
                analysisDeferred.await()
            }

            val usedIncremental = completedPlan.mode != IncrementalBuildMode.FULL
            val resolvedMode = completedPlan.mode.name
            val resolvedReason = completedPlan.reason
            logger.logKeyValue("buildMode", resolvedMode)
            logger.logKeyValue("incrementalUsed", usedIncremental)

            val certSha256Hex = runCatching {
                (perAppIdentity?.certSha256() ?: signer.getCertificateSignatureHash())
                    .joinToString(":") { "%02X".format(it) }
            }.getOrNull()
            val metadataFile = BuildMetadataWriter.write(
                context = context,
                webApp = webApp,
                config = config,
                apkFile = signedApk,
                signerType = if (perAppIdentity != null) "PER_APP" else signer.getSignerType().name,
                certSha256Hex = certSha256Hex,
                buildMode = resolvedMode,
                buildReason = resolvedReason,
                durationMs = System.currentTimeMillis() - buildStartMs,
                logPath = logger.getCurrentLogPath()
            )

            output.publish(checkNotNull(metadataFile) { "APK metadata unavailable" }) {
                recordPublishedIdentity(webApp, packageName, perAppIdentity?.certSha256Hex())
            }
            logger.logKeyValue("finalApkPath", output.apk.absolutePath)
            logger.logKeyValue("finalApkSize", "${output.apk.length() / 1024} KB")
            logger.endLog(true, "Build successful")
            onProgress(100, "Build complete")

            BuildResult.Success(
                apkFile = output.apk,
                logPath = logger.getCurrentLogPath(),
                analysisReport = analysisReport,
                incremental = usedIncremental,
                buildMode = resolvedMode,
                buildReason = resolvedReason,
                metadataPath = output.metadata.absolutePath,
                packageName = packageName
            )

        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failBuild(
                logger = logger,
                stage = currentStage,
                cause = BuildFailureCause.UNHANDLED_EXCEPTION,
                message = "Build failed: ${e.message ?: "Unknown error"}",
                throwable = e,
                details = mapOf(
                    "appName" to webApp.name,
                    "appType" to webApp.appType,
                    "packageName" to currentPackageName,
                    "unsignedApk" to currentUnsignedApkPath,
                    "signedApk" to publication?.apk?.absolutePath
                )
            )
        } finally {
            publication?.close()
            try { currentUnsignedApkPath?.let { File(it).delete() } } catch (_: Exception) {}
        }
    }

    private fun failBuild(
        logger: BuildLogger,
        stage: BuildStage,
        cause: BuildFailureCause,
        message: String,
        throwable: Throwable? = null,
        details: Map<String, Any?> = emptyMap()
    ): BuildResult.Error {
        val diagnostic = BuildDiagnostic(
            stage = stage,
            cause = cause,
            details = details.filterValues { it != null }
        )

        logger.section("Build Failure Diagnostic")
        logger.logKeyValue("stage", diagnostic.stage)
        logger.logKeyValue("cause", diagnostic.cause)
        diagnostic.details.forEach { (key, value) ->
            logger.logKeyValue("context.$key", value)
        }
        logger.error(message, throwable)
        logger.endLog(false, "${stage.label}: $message")

        return BuildResult.Error(
            message = message,
            logPath = logger.getCurrentLogPath(),
            diagnostic = diagnostic
        )
    }

    internal suspend fun modifyApk(
        sourceApk: File,
        outputApk: File,
        config: ApkConfig,
        iconPath: String?,
        iconBackgroundColor: String? = null,
        preserveIconShape: Boolean = false,
        inputs: ApkBuildInputs,
        encryptionConfig: EncryptionConfig = EncryptionConfig.DISABLED,
        encryptionKey: SecretKey? = null,
        abiFilters: List<String> = emptyList(),
        staticPackDir: File? = null,
        perfConfig: com.webtoapp.core.linux.PerformanceOptimizer.OptimizeConfig? = null,
        compiledAdBlock: ByteArray? = null,
        mode: ModifyApkMode = ModifyApkMode.FULL,
        saepEnabled: Boolean = false,
        signingCertHash: () -> ByteArray = { signer.getCertificateSignatureHash() },
        logger: BuildLogger = logDirectory,
        onProgress: (Int, String) -> Unit
    ) {
        logger.log(
            "modifyApk started, mode=${mode.name}, encryption=${encryptionConfig.enabled}, " +
                "abiFilter=${abiFilters.ifEmpty { "all" }}, source=${sourceApk.name}"
        )
        val customIcon = iconPath?.let(template::loadBitmap)
        check(!preserveIconShape || iconPath.isNullOrBlank() || customIcon != null) {
            Strings.originalAppIconUnavailable
        }
        val useOriginalIcon = preserveIconShape && customIcon != null
        val iconBitmap = customIcon ?: generateDefaultIcon(config.appName, config.themeType, logger)
        var hasConfigFile = false
        var strippedNativeLibSize = 0L
        val replacedIconPaths = mutableSetOf<String>()
        var discoveredOldIconPaths = emptySet<String>()
        var discoveredIconSpecs = emptyList<ArscRebuilder.DiscoveredIconPath>()

        val deviceAbi = android.os.Build.SUPPORTED_ABIS?.firstOrNull() ?: "arm64-v8a"
        val injectedLibs = injectedDeviceLibEntries(config.appType, deviceAbi) +
            injectedMultiAbiLibEntries(config.appType, deviceAbi, abiFilters)
        val alignDir = File(outputApk.parentFile ?: tempDir, "elf16k")

        val geckoEngineFiles = if (mode == ModifyApkMode.FULL && config.engineType == "GECKOVIEW") {
            val manager = com.webtoapp.core.engine.download.EngineFileManager(context)
            val engineType = com.webtoapp.core.engine.EngineType.GECKOVIEW
            GeckoRuntimeFiles(
                nativeLibs = manager.listEngineNativeLibs(engineType),
                omniJa = manager.getOmniJaFile(engineType)
            )
        } else null
        val geckoRuntimeEntries = geckoEngineFiles?.let { runtime ->
            geckoRuntimeEntryNames(
                runtime.nativeLibs.mapValues { (_, files) -> files.map(File::getName) },
                abiFilters
            )
        }.orEmpty()

        val assetEncryptor = if (encryptionConfig.enabled && encryptionKey != null) {
            AssetEncryptor(encryptionKey)
        } else null

        val saepResource = when {
            mode != ModifyApkMode.FULL -> null
            saepEnabled -> SaepPolicy.resolveTemplate(context, sourceApk)
            else -> runCatching { SaepPolicy.findTemplateResource(context, sourceApk) }
                .onFailure { logger.log("SAEP placeholder cleanup skipped: ${it.message}") }
                .getOrNull()
        }
        val saepBytes = saepResource?.activity?.let {
            SaepPolicy.generate(
                config.packageName, it, config.appName, System.currentTimeMillis()
            )
        }

        val stackBundles = if (mode == ModifyApkMode.FULL) {
            FeatureStacks.enabledFor(config).mapNotNull { id ->
                runCatching {
                    context.assets.open("${FeatureStacks.ASSET_DIR}/$id.zip").use {
                        FeatureStackBundle.parse(it.readBytes())
                    }
                }.onFailure {
                    logger.log("feature stack '$id' not grafted: ${it.message}")
                }.getOrNull()
            }
        } else emptyList()

        ZipFile(sourceApk).use { zipIn ->
            val tvBannerPath = if (mode == ModifyApkMode.FULL && config.meta.androidTvMode) {
                TvApkExport.bannerPath(context, sourceApk).also { path ->
                    check(zipIn.getEntry(path) != null) { "Shell template is missing its TV banner resource" }
                }
            } else null
            val networkSecurityEntries = if (mode == ModifyApkMode.FULL) {
                ApkNetworkSecurityConfig.replacements(
                    zipIn, config.networkTrustConfig, config.antiCaptureEnabled, axmlRebuilder
                )
            } else {
                emptyMap()
            }
            val templateDex = TemplateDex()
            StartupIndexedZipOutputStream(FileOutputStream(outputApk)).use { zipOut ->

                val entries = zipIn.entries().toList()
                    .sortedWith(compareBy<ZipEntry> { it.name != "resources.arsc" })
                val entryNames = entries.map { it.name }.toSet()

                var processedCount = 0
                var lastReportedProgress = -1
                var lastReportTimeMs = 0L

                entries.forEach { entry ->
                    processedCount++
                    val progressLabel = if (mode == ModifyApkMode.CONTENT_OVERLAY) {
                        "Updating cached base..."
                    } else {
                        "Repacking base template..."
                    }
                    val progress = (processedCount * 100) / entries.size
                    val nowMs = System.currentTimeMillis()
                    if (progress != lastReportedProgress &&
                        (progress - lastReportedProgress >= 2 ||
                            nowMs - lastReportTimeMs >= 200 ||
                            processedCount == entries.size)
                    ) {
                        lastReportedProgress = progress
                        lastReportTimeMs = nowMs
                        onProgress(progress, progressLabel)
                    }

                    if (templateDex.collect(zipIn, entry)) return@forEach
                    if (mode == ModifyApkMode.CONTENT_OVERLAY) {
                        when {
                            entry.name.startsWith("META-INF/") &&
                                (entry.name.endsWith(".SF") || entry.name.endsWith(".RSA") ||
                                    entry.name.endsWith(".DSA") || entry.name == "META-INF/MANIFEST.MF") -> {
                            }
                            buildCache.isContentReplaceableEntry(entry.name) -> {
                            }
                            entry.name in injectedLibs -> {
                                AppLogger.d("ApkBuilder", "Skipping cached native lib (re-injected this build): ${entry.name}")
                            }
                            else -> {
                                ZipUtils.copyTemplateEntry(zipIn, zipOut, entry, preserveMethod = true)
                            }
                        }
                        return@forEach
                    }

                    when {

                        entry.name.startsWith("META-INF/") &&
                        (entry.name.endsWith(".SF") || entry.name.endsWith(".RSA") ||
                         entry.name.endsWith(".DSA") || entry.name == "META-INF/MANIFEST.MF") -> {

                        }

                        entry.name.startsWith("assets/splash_media.") -> {
                            AppLogger.d("ApkBuilder", "Skipping old splash media: ${entry.name}")
                        }

                        entry.name == "AndroidManifest.xml" -> {
                            val originalData = zipIn.getInputStream(entry).readBytes()
                            val policyAdjustedData = axmlRebuilder.rewriteSaepPolicyMetadata(
                                originalData, saepBytes?.let { saepResource?.id }
                            )

                            var modifiedData = axmlRebuilder.expandAndModifyFull(
                                policyAdjustedData,
                                originalPackageName,
                                config.packageName,
                                config.versionCode,
                                config.versionName,
                                config.deepLinkHosts,
                                config.deepLinkSchemes,
                                buildRequiredPermissions(config),
                                buildRequiredComponents(config),
                                targetSdk = config.targetSdkOverride,
                                minSdk = config.minSdkOverride,
                                shareReceiveMimeTypes = config.shareReceiveMimeTypes,
                                openWithEnabled = config.openWithEnabled,
                                androidTvMode = config.meta.androidTvMode
                            )
                            stackBundles.forEach { bundle ->
                                modifiedData = featureStackGrafter.graftManifest(
                                    modifiedData, bundle, config.packageName,
                                    emptyMap()
                                )
                            }
                            writeEntryDeflated(zipOut, entry.name, modifiedData)
                        }

                        entry.name == tvBannerPath -> {
                            writeEntryDeflated(zipOut, entry.name, TvApkExport.banner(checkNotNull(iconBitmap), config.appName))
                        }

                        entry.name in networkSecurityEntries -> {
                            writeEntryDeflated(zipOut, entry.name, networkSecurityEntries.getValue(entry.name))
                        }

                        saepResource != null && entry.name == saepResource.path -> {
                            saepBytes?.let { writeEntryDeflated(zipOut, entry.name, it) }
                        }

                        entry.name == "resources.arsc" -> {
                            val originalData = zipIn.getInputStream(entry).readBytes()
                            val arscRebuilder = ArscRebuilder()
                            var modifiedData = arscRebuilder.rebuildWithNewAppNameAndIcons(
                                originalData,
                                config.appName,
                                replaceIcons = true,
                                preserveIconShape = useOriginalIcon
                            )

                            discoveredOldIconPaths = arscRebuilder.getLastDiscoveredIconPaths()
                            discoveredIconSpecs = arscRebuilder.getLastDiscoveredIconSpecs()
                            logger.log("Discovered old icon paths from ARSC: $discoveredOldIconPaths")
                            stackBundles.forEach { bundle ->
                                modifiedData = featureStackGrafter.graftResourceTable(
                                    modifiedData, bundle
                                )
                            }
                            writeEntryStored(zipOut, entry.name, modifiedData)
                        }

                        entry.name == ApkTemplate.CONFIG_PATH -> {
                            hasConfigFile = true
                            writeConfigEntry(zipOut, config, assetEncryptor, encryptionConfig)
                        }

                        iconBitmap != null && (isIconEntry(entry.name) || discoveredOldIconPaths.contains(entry.name)) -> {

                            val spec = discoveredIconSpecs.firstOrNull { it.path == entry.name }
                            val iconBytes = when (spec?.kind) {
                                ArscRebuilder.LauncherIconKind.FOREGROUND ->
                                    template.createAdaptiveForegroundIcon(iconBitmap, ADAPTIVE_ICON_PX)
                                ArscRebuilder.LauncherIconKind.ROUND ->
                                    createRoundLauncherIcon(iconBitmap, iconPixelSizeForDensity(spec.densityDpi), useOriginalIcon)
                                ArscRebuilder.LauncherIconKind.LAUNCHER ->
                                    template.scaleBitmapToPng(iconBitmap, iconPixelSizeForDensity(spec.densityDpi))
                                null -> template.createAdaptiveForegroundIcon(iconBitmap, ADAPTIVE_ICON_PX)
                            }
                            writeEntryDeflated(zipOut, entry.name, iconBytes)
                            replacedIconPaths.add(entry.name)
                            AppLogger.d("ApkBuilder", "Replaced icon entry: ${entry.name} (kind=${spec?.kind}, ${iconBytes.size} bytes)")
                        }

                        entry.name in geckoRuntimeEntries -> {
                            AppLogger.d("ApkBuilder", "Skipping template Gecko runtime entry; downloaded runtime will replace it: ${entry.name}")
                        }

                        entry.name.startsWith("lib/") -> {
                            val abi = entry.name.removePrefix("lib/").substringBefore("/")
                            val libName = entry.name.substringAfterLast("/")

                            when {

                                injectedLibs.contains(entry.name) -> {
                                    AppLogger.d("ApkBuilder", "Skipping template/cached native lib (injected this build): ${entry.name}")
                                }

                                abiFilters.isNotEmpty() && !abiFilters.contains(abi) -> {
                                    AppLogger.d("ApkBuilder", "Skipping architecture: ${entry.name}")
                                }

                                !requiredNativeLib(libName, config.appType) -> {
                                    val sizeKb = if (entry.size >= 0) entry.size / 1024 else entry.compressedSize / 1024
                                    AppLogger.d("ApkBuilder", "APK slim: stripped $libName (${sizeKb} KB)")
                                    logger.log("APK slim: stripped $libName (${sizeKb} KB) - not needed for ${config.appType}")
                                    strippedNativeLibSize += if (entry.size >= 0) entry.size else entry.compressedSize
                                }
                                else -> {
                                    ZipUtils.copyEntryPreserveMethod(zipIn, zipOut, entry)
                                }
                            }
                        }

                        entry.name.startsWith("kotlin/") || entry.name == "DebugProbesKt.bin" -> {

                        }

                        editorOnlyAsset(
                            entry.name,
                            config.appType,
                            config.engineType,
                            config.browserDisguiseConfig?.enabled == true
                        ) -> {
                            AppLogger.d("ApkBuilder", "APK slim: stripped editor asset: ${entry.name}")
                        }

                        perfConfig != null && perfConfig.removeUnusedResources &&
                        com.webtoapp.core.linux.PerformanceOptimizerApk.getRemovableEntries(entry.name, config.appType) -> {
                            AppLogger.d("ApkBuilder", "Perf: removed unused resource: ${entry.name}")
                        }

                        perfConfig != null && entry.name.startsWith("assets/") && isOptimizableAsset(entry.name) -> {
                            val originalData = zipIn.getInputStream(entry).readBytes()
                            val optimizedData = com.webtoapp.core.linux.PerformanceOptimizerApk.optimizeBytesForApk(
                                context, entry.name.substringAfterLast("/"), originalData, perfConfig
                            )
                            writeEntryDeflated(zipOut, entry.name, optimizedData)
                            if (optimizedData.size < originalData.size) {
                                AppLogger.d("ApkBuilder", "Perf: optimized ${entry.name}: ${originalData.size} -> ${optimizedData.size}")
                            }
                        }

                        else -> {
                            ZipUtils.copyTemplateEntry(zipIn, zipOut, entry, preserveMethod = false)
                        }
                    }
                }

                if (!hasConfigFile) {
                    writeConfigEntry(zipOut, config, assetEncryptor, encryptionConfig)
                }

                if (config.adBlock.enabled) {
                    val rules = checkNotNull(compiledAdBlock)
                    if (rules.isNotEmpty()) {
                        writeEntryDeflated(zipOut, "assets/wta_adblock_compiled.txt", rules)
                        logger.log("AdBlock compiled rules bundled (${rules.size} bytes)")
                    }
                }

                ensureRequiredRuntimeAssets(zipOut, config.appType, entryNames, logger)

                if (encryptionConfig.enabled) {

                    val signatureHash = signingCertHash()
                    encryptedApkBuilder.writeEncryptionMetadata(
                        zipOut, encryptionConfig, config.packageName, signatureHash,
                        embeddedKey = if (encryptionConfig.keyMode == "EMBEDDED") {
                            encryptionKey?.encoded
                        } else null
                    )
                    logger.log("Encryption metadata written")
                }

                if (encryptionConfig.enabled) {
                    onProgress(78, "Applying runtime protection...")
                    logger.section("Runtime Protection")
                    logger.log("Resource encryption enabled: shell enforces runtime protection (anti-debug / anti-Frida / DEX-tamper) at launch via app_config.json")
                }

                if (mode == ModifyApkMode.FULL && stackBundles.isNotEmpty()) {
                    featureStackGrafter.extraEntries(stackBundles, entryNames)
                        .forEach { (name, data) -> writeEntryDeflated(zipOut, name, data) }
                    logger.log(
                        "feature stacks grafted: " +
                            stackBundles.joinToString(", ") { it.id }
                    )
                }

                if (mode == ModifyApkMode.FULL) {
                    if (iconBitmap != null && replacedIconPaths.isEmpty()) {
                        addIconsToApk(zipOut, iconBitmap, useOriginalIcon)
                        logger.log("Added PNG mipmap icons (no existing PNG icons found in template)")
                    } else if (iconBitmap != null) {
                        logger.log("Replaced ${replacedIconPaths.size} existing PNG icon entries")
                    }

                    if (iconBitmap != null && !useOriginalIcon) {
                        addAdaptiveIconPngs(zipOut, iconBitmap, entryNames)

                        val bgColor = ApkTemplate.parseIconBackgroundColor(iconBackgroundColor)
                        val bgBytes = ApkTemplate.createSolidBackgroundIcon(
                            iconBitmap, ADAPTIVE_ICON_PX, bgColor
                        )
                        writeEntryDeflated(zipOut, ArscRebuilder.LAUNCHER_BACKGROUND_DRAWABLE_PATH, bgBytes)
                        logger.log(
                            "Added solid launcher background drawable (${bgBytes.size} bytes, " +
                                "color=${iconBackgroundColor ?: "auto"})"
                        )
                    }
                }

                val splashMediaPath = inputs.splashMediaPath
                val errorPageMediaPath = inputs.errorPageMediaPath
                val announcementIconPath = inputs.announcementIconPath
                AppLogger.d("ApkBuilder", "Splash config: splashEnabled=${config.splashEnabled}, splashMediaPath=$splashMediaPath, splashType=${config.splashType}")
                onProgress(86, "Embedding app assets...")
                if (config.splashEnabled && splashMediaPath != null) {
                    addSplashMediaToAssets(zipOut, splashMediaPath, config.splashType, assetEncryptor, encryptionConfig)
                } else {
                    AppLogger.w("ApkBuilder", "Skipping splash embed: splashEnabled=${config.splashEnabled}, splashMediaPath=$splashMediaPath")
                }

                if (errorPageMediaPath != null) {
                    addErrorPageMediaToAssets(zipOut, errorPageMediaPath, assetEncryptor, encryptionConfig)
                }

                if (config.announcement.hasCustomIcon && announcementIconPath != null) {
                    addAnnouncementIconToAssets(zipOut, announcementIconPath, assetEncryptor, encryptionConfig)
                }

                if (config.statusBarBackgroundType == "IMAGE" && !config.statusBarBackgroundImage.isNullOrEmpty()) {
                    addStatusBarBackgroundToAssets(zipOut, config.statusBarBackgroundImage!!)
                }

                if (config.statusBarBackgroundTypeDark == "IMAGE" && !config.statusBarBackgroundImageDark.isNullOrEmpty()) {
                    addStatusBarBackgroundToAssets(zipOut, config.statusBarBackgroundImageDark!!, "assets/statusbar_background_dark.png")
                }

                if (config.floatingWindowEnabled && !config.floatingWindowMinimizedIconPath.isNullOrEmpty()) {
                    addFloatingWindowMinimizedIconToAssets(zipOut, config.floatingWindowMinimizedIconPath!!)
                }

                if (config.bgmEnabled && inputs.bgmPlaylistPaths.isNotEmpty()) {
                    logger.log("Embedding BGM: ${inputs.bgmPlaylistPaths.size} files")
                    addBgmToAssets(zipOut, inputs.bgmPlaylistPaths, inputs.bgmLrcDataList, inputs.bgmCoverPaths, assetEncryptor, encryptionConfig)
                }

                addCustomCaCertsToAssets(zipOut, config.networkTrustConfig.customCaCertificates, logger)
                embedNativeLaunchScenes(zipOut, config)
                embedGalleryLaunchCatalog(zipOut, config, assetEncryptor)

                addChromeExtensionAssetsToApk(
                    zipOut = zipOut,
                    config = config,
                    encryptor = assetEncryptor,
                    encryptionConfig = encryptionConfig,
                    logger = logger
                )

                val projectDir = inputs.projectDir
                val godotNative = config.engineType == com.webtoapp.core.shell.GodotAndroidRuntime.engineType
                val embedder = if (godotNative || config.appType == "GALLERY" && config.gallery.useDeviceFolder) null
                else AppContentEmbedderFactory.create(config.appType)
                if (godotNative) {
                    val pack = requireNotNull(GodotAndroidExport.findPack(projectDir))
                    ZipUtils.writeEntryStoredStreaming(zipOut, GodotAndroidExport.packEntry, pack)
                    if (mode == ModifyApkMode.FULL) {
                        onProgress(98, Strings.godotNativePreparing)
                        GodotAndroidExport.embedRuntime(context, zipOut)
                        GodotAndroidExport.embedNotice(context, zipOut)
                    }
                }
                if (embedder != null) {
                    if (config.appType == "GO_APP" && projectDir != null) {
                        onProgress(90, "Verifying Go binary...")
                        ensureGoProjectBinaryForExport(projectDir, config, onProgress, logger)
                    }
                    onProgress(94, "Embedding project files...")
                    val embedCtx = EmbedContext(
                        config = config,
                        logger = logger,
                        encryptor = assetEncryptor,
                        encryptionConfig = encryptionConfig,
                        mediaContentPath = inputs.mediaContentPath,
                        htmlFiles = inputs.htmlFiles,
                        galleryItems = inputs.galleryItems,
                        projectDir = projectDir,
                        secondaryProjectDir = inputs.multiWebProjectDir,
                        fnAddMediaContent = ::addMediaContentToAssets,
                        fnAddHtmlFiles = ::addHtmlFilesToAssets,
                        fnAddGalleryItems = ::addGalleryItemsToAssets,
                        fnAddWordPressFiles = { zo, dir -> addWordPressFilesToAssets(zo, dir, abiFilters, alignDir, logger) },
                        fnAddNodeJsFiles = { zo, dir -> addNodeJsFilesToAssets(zo, dir, abiFilters, alignDir, logger) },
                        fnAddFrontendFiles = { zo, dir, files, enc, ec ->
                            addFrontendFilesToAssets(zo, dir, files, logger, enc, ec, config.htmlEntryFile)
                        },
                        fnAddFrontendFallback = { zo, files, enc, ec -> addFrontendFilesFallback(zo, files, enc, ec, logger) },
                        fnAddPhpAppFiles = { zo, dir -> addPhpAppFilesToAssets(zo, dir, abiFilters, alignDir, logger) },
                        fnAddPythonAppFiles = { zo, dir -> addPythonAppFilesToAssets(zo, dir, abiFilters, alignDir, logger) },
                        fnAddGoAppFiles = { zo, dir -> addGoAppFilesToAssets(zo, dir, abiFilters, alignDir, logger) },
                        multiWebSiteSourceDirs = inputs.multiWebSiteSourceDirs,
                        multiWebSiteGalleryItems = inputs.siteMedia.galleryItems,
                        multiWebSiteMediaPaths = inputs.siteMedia.mediaPaths,
                        projectFileHook = projectEncryptionHook(assetEncryptor, encryptionConfig, logger)
                    )
                    val result = embedder.embed(zipOut, embedCtx)
                    logger.log("Content embedding [${config.appType}]: ${result.message}")
                }

                if (staticPackDir != null && staticPackDir.exists() && staticPackDir.isDirectory) {
                    onProgress(95, "Embedding static asset pack...")
                    logger.section("Embed Static Asset Pack")
                    val (packCount, packSize) = RuntimeAssetEmbedder.embedProjectFiles(
                        zipOut = zipOut,
                        projectDir = staticPackDir,
                        config = RuntimeAssetEmbedder.EmbedConfig(
                            runtimeName = "staticAssetPack",
                            assetPrefix = "assets/${com.webtoapp.core.webview.StaticAssetPack.ASSET_BASE}",
                            excludeDirs = emptySet(),
                            fileHook = if (encryptionConfig.enabled && assetEncryptor != null) {
                                { zo, assetPath, file ->
                                    val assetName = assetPath.removePrefix("assets/")
                                    val entry = java.util.zip.ZipEntry("${assetPath}.enc")
                                    entry.method = java.util.zip.ZipEntry.DEFLATED
                                    zo.putNextEntry(entry)
                                    val written = file.inputStream().buffered().use { input ->
                                        assetEncryptor.encryptStreaming(input, assetName, zo)
                                    }
                                    zo.closeEntry()
                                    logger.log("File encrypted: ${assetPath}.enc ($written bytes)")
                                    true
                                }
                            } else null
                        ),
                        logger = logger
                    )
                    logger.log("Static asset pack embedded: $packCount files, ${packSize / 1024} KB")
                }

                if (mode == ModifyApkMode.FULL && config.engineType == "GECKOVIEW") {
                    onProgress(98, "Injecting native runtime...")
                    logger.section("Inject GeckoView Runtime (native libs + omni.ja)")
                    injectGeckoViewRuntime(zipOut, abiFilters, checkNotNull(geckoEngineFiles), logger)
                }

                if (mode == ModifyApkMode.FULL && cronetNeededForExport(config)) {
                    onProgress(98, "Injecting HTTP/3 runtime...")
                    logger.section("Inject Cronet Runtime (forced HTTP/3 / ECH)")
                    injectCronetNativeLib(zipOut, abiFilters, alignDir, logger)
                }
                zipOut.writeStartupIndices()
            }
            templateDex.appendTo(sourceApk, outputApk)
        }

        if (strippedNativeLibSize > 0) {
            val savedMb = strippedNativeLibSize / 1024 / 1024
            logger.log("APK slim: total native lib savings: ${savedMb} MB")
            AppLogger.d("ApkBuilder", "APK slim: stripped ${savedMb} MB of unused native libraries")
        }

        iconBitmap?.recycle()
    }

    private data class GeckoRuntimeFiles(
        val nativeLibs: Map<String, List<File>>,
        val omniJa: File
    )

    private fun injectGeckoViewRuntime(
        zipOut: ZipOutputStream,
        abiFilters: List<String>,
        runtimeFiles: GeckoRuntimeFiles,
        logger: BuildLogger = logDirectory
    ) {
        try {
            val nativeLibs = runtimeFiles.nativeLibs

            if (nativeLibs.isEmpty()) {
                throw IllegalStateException(
                    "GeckoView native libraries were not found. Download the Firefox engine before building."
                )
            }

            var totalInjected = 0
            nativeLibs.forEach { (abi, soFiles) ->

                if (abiFilters.isNotEmpty() && !abiFilters.contains(abi)) {
                    logger.log("Skipping GeckoView ABI: $abi (not in abiFilters)")
                    return@forEach
                }

                soFiles.forEach { soFile ->
                    val entryPath = "lib/$abi/" + soFile.name
                    logger.log("Injecting: $entryPath (" + (soFile.length() / 1024) + " KB)")
                    ZipUtils.writeEntryDeflatedStreaming(zipOut, entryPath, soFile)
                    totalInjected++
                }
            }

            if (totalInjected == 0) {
                throw IllegalStateException(
                    "GeckoView has no downloaded native libraries for the selected APK architectures: ${abiFilters.ifEmpty { listOf("all") }}"
                )
            }
            logger.logKeyValue("geckoNativeLibsInjected", totalInjected)

            val omniJa = runtimeFiles.omniJa
            if (omniJa.exists() && omniJa.length() > 0) {
                ZipUtils.writeEntryDeflatedStreaming(zipOut, "assets/omni.ja", omniJa)
                logger.log("Injecting: assets/omni.ja (" + (omniJa.length() / 1024) + " KB)")
                logger.logKeyValue("geckoOmniJaInjected", true)
            } else {

                logger.error("GeckoView omni.ja missing at ${omniJa.absolutePath} — engine not fully downloaded")
                throw IllegalStateException(
                    "GeckoView omni.ja not found. The Firefox engine must be fully downloaded before building."
                )
            }
        } catch (e: Exception) {
            logger.error("Failed to inject GeckoView runtime", e)
            throw e
        }
    }

    private fun addSplashMediaToAssets(
        zipOut: ZipOutputStream,
        mediaPath: String,
        splashType: String,
        encryptor: AssetEncryptor? = null,
        encryptionConfig: EncryptionConfig = EncryptionConfig.DISABLED
    ) {
        AppLogger.d("ApkBuilder", "Preparing to embed splash media: path=$mediaPath, type=$splashType, encrypt=${encryptionConfig.enabled}")

        val mediaFile = File(mediaPath)
        if (!mediaFile.exists()) {
            AppLogger.e("ApkBuilder", "Splash media file does not exist: $mediaPath")
            return
        }

        if (!mediaFile.canRead()) {
            AppLogger.e("ApkBuilder", "Splash media file cannot be read: $mediaPath")
            return
        }

        val fileSize = mediaFile.length()
        if (fileSize == 0L) {
            AppLogger.e("ApkBuilder", "Splash media file is empty: $mediaPath")
            return
        }

        val extension = if (splashType == "VIDEO") "mp4" else "png"
        val assetPath = "splash_media.$extension"
        val isVideo = splashType == "VIDEO"

        writeFileAsset(zipOut, assetPath, mediaFile, encryptor, encryptionConfig, indexedVideo = isVideo)
    }

    private fun addAnnouncementIconToAssets(
        zipOut: ZipOutputStream,
        iconPath: String,
        encryptor: AssetEncryptor? = null,
        encryptionConfig: EncryptionConfig = EncryptionConfig.DISABLED
    ) {
        val iconFile = File(iconPath)
        if (!iconFile.exists() || !iconFile.canRead() || iconFile.length() == 0L) {
            AppLogger.w("ApkBuilder", "Announcement icon skipped: invalid file $iconPath")
            return
        }
        val assetPath = "announcement_icon.png"
        writeFileAsset(zipOut, assetPath, iconFile, encryptor, encryptionConfig)
    }

    private fun addErrorPageMediaToAssets(
        zipOut: ZipOutputStream,
        mediaPath: String,
        encryptor: AssetEncryptor? = null,
        encryptionConfig: EncryptionConfig = EncryptionConfig.DISABLED
    ) {
        AppLogger.d("ApkBuilder", "Preparing to embed error page media: path=$mediaPath, encrypt=${encryptionConfig.enabled}")

        val mediaFile = File(mediaPath)
        if (!mediaFile.exists() || !mediaFile.canRead()) {
            AppLogger.w("ApkBuilder", "Error page media file not accessible: $mediaPath")
            return
        }

        val isVideo = mediaPath.endsWith(".mp4") || mediaPath.endsWith(".webm")
        val extension = if (isVideo) {
            if (mediaPath.endsWith(".webm")) "webm" else "mp4"
        } else {
            "png"
        }
        val assetPath = "error_page_media.$extension"

        writeFileAsset(zipOut, assetPath, mediaFile, encryptor, encryptionConfig)
    }

    private fun addStatusBarBackgroundToAssets(
        zipOut: ZipOutputStream,
        imagePath: String,
        assetEntry: String = "assets/statusbar_background.png"
    ) {
        AppLogger.d("ApkBuilder", "Preparing to embed status bar background: path=$imagePath, entry=$assetEntry")

        val imageFile = File(imagePath)
        if (!imageFile.exists()) {
            AppLogger.e("ApkBuilder", "Status bar background image does not exist: $imagePath")
            return
        }

        if (!imageFile.canRead()) {
            AppLogger.e("ApkBuilder", "Status bar background image cannot be read: $imagePath")
            return
        }

        if (imageFile.length() > 0L) {
            ZipUtils.writeFile(zipOut, assetEntry, imageFile, deflate = true)
        }
    }

    private fun addChromeExtensionAssetsToApk(
        zipOut: ZipOutputStream,
        config: ApkConfig,
        encryptor: com.webtoapp.core.crypto.AssetEncryptor?,
        encryptionConfig: com.webtoapp.core.crypto.EncryptionConfig,
        logger: BuildLogger = logDirectory
    ) {
        val extensions = config.embeddedPlugins.filter {
            it.kind == "CHROME_EXTENSION" && it.chromeExtId.isNotBlank()
        }
        if (extensions.isEmpty()) return

        val fileManager = com.webtoapp.core.extension.ExtensionFileManager(context)
        val writtenEntries = HashSet<String>()
        var fileCount = 0
        var totalBytes = 0L
        extensions.forEach { plugin ->
            val root = fileManager.findChromeExtensionRoot(plugin.chromeExtId)
            if (root == null) {
                AppLogger.w(
                    "ApkBuilder",
                    "Chrome extension files not found for ${plugin.chromeExtId}; popup/background will be empty"
                )
                logger.log("Chrome extension files missing: ${plugin.chromeExtId}")
                return@forEach
            }
            root.walkTopDown()
                .filter { it.isFile }
                .forEach { file ->
                    val relative = file.relativeTo(root).path.replace(File.separatorChar, '/')
                    if (relative.isBlank() || relative.split('/').any { it.startsWith(".") }) {
                        return@forEach
                    }
                    val assetName = "extensions/${plugin.chromeExtId}/$relative"
                    val entryEncryptor = if (encryptionConfig.enabled) encryptor else null
                    val entryName = "assets/$assetName" + if (entryEncryptor != null) ".enc" else ""
                    if (!writtenEntries.add(entryName)) return@forEach
                    if (entryEncryptor != null) {
                        val entry = java.util.zip.ZipEntry(entryName)
                        entry.method = java.util.zip.ZipEntry.DEFLATED
                        zipOut.putNextEntry(entry)
                        file.inputStream().buffered().use { input ->
                            entryEncryptor.encryptStreaming(input, assetName, zipOut)
                        }
                        zipOut.closeEntry()
                    } else {
                        ZipUtils.writeEntryDeflatedStreaming(zipOut, entryName, file)
                    }
                    fileCount++
                    totalBytes += file.length()
                }
        }
        logger.log("Chrome extension assets embedded: $fileCount files, ${totalBytes / 1024} KB")
    }

    private fun addCustomCaCertsToAssets(
        zipOut: ZipOutputStream,
        certificates: List<com.webtoapp.data.model.CustomCaCertificate>,
        logger: BuildLogger = logDirectory
    ) {
        if (certificates.isEmpty()) return
        val factory = java.security.cert.CertificateFactory.getInstance("X.509")
        var written = 0
        certificates.forEachIndexed { index, cert ->
            val file = File(cert.filePath)
            if (!file.isFile || !file.canRead()) {
                AppLogger.w("ApkBuilder", "Custom CA file unavailable, skipping: ${cert.filePath}")
                return@forEachIndexed
            }
            runCatching {
                val parsed = NetworkTrustStorage.parseCertificates(file.readBytes())
                if (parsed.isEmpty()) {
                    AppLogger.w("ApkBuilder", "Custom CA unparsable at build time, skipping: ${cert.filePath}")
                    return@runCatching
                }
                parsed.forEachIndexed { sub, x509 ->
                    val name = if (parsed.size == 1) "${index + 1}.cer" else "${index + 1}_${sub + 1}.cer"
                    writeEntryDeflated(zipOut, "assets/wta_custom_ca/$name", x509.encoded)
                    written++
                }
            }.onFailure { e ->
                AppLogger.w("ApkBuilder", "Failed to embed custom CA ${cert.filePath}: ${e.message}")
            }
        }
        logger.logKeyValue("customCaCertsEmbedded", written.toString())
    }

    private fun addFloatingWindowMinimizedIconToAssets(
        zipOut: ZipOutputStream,
        imagePath: String
    ) {
        AppLogger.d("ApkBuilder", "Preparing to embed floating window icon: path=$imagePath")

        val imageFile = File(imagePath)
        if (!imageFile.exists()) {
            AppLogger.e("ApkBuilder", "Floating window icon does not exist: $imagePath")
            return
        }

        if (!imageFile.canRead()) {
            AppLogger.e("ApkBuilder", "Floating window icon cannot be read: $imagePath")
            return
        }

        if (imageFile.length() > 0L) {
            ZipUtils.writeFile(zipOut, "assets/$FLOATING_WINDOW_MINIMIZED_ICON_ASSET", imageFile, deflate = true)
        }
    }

    private fun writeEntryStoredSimple(zipOut: ZipOutputStream, name: String, data: ByteArray) {
        ZipUtils.writeEntryStoredSimple(zipOut, name, data)
    }

    private fun writeEntryStoredStreaming(zipOut: ZipOutputStream, name: String, file: File) {
        ZipUtils.writeEntryStoredStreaming(zipOut, name, file)
    }

    private fun ensureAligned16kNativeLib(
        sourceFile: File,
        displayName: String,
        alignDir: File = File(tempDir, "elf16k"),
        logger: BuildLogger = logDirectory
    ): File {
        val requireAligned =
            displayName == com.webtoapp.core.nodejs.NodeDependencyManager.NODE_BINARY_NAME ||
                displayName == "libnode_bridge.so" ||
                displayName == "libc++_shared.so" ||
                displayName == "libgo_exec_loader.so" ||
                displayName == "libphp.so" ||
                displayName == "libpython3.so" ||
                displayName == "libmusl-linker.so"
        return try {
            val result = ElfAligner16k.ensureAligned(sourceFile, alignDir)
            when {
                result.alreadyAligned -> logger.log("ELF 16KB already aligned: $displayName")
                result.repacked -> logger.log(
                    "ELF 16KB repacked: $displayName (${sourceFile.length() / 1024} KB -> ${result.outputFile.length() / 1024} KB)"
                )
                result.changed -> logger.log("ELF 16KB metadata patched: $displayName")
            }
            result.outputFile
        } catch (e: Exception) {
            if (requireAligned) {
                val msg = "ELF 16KB alignment failed for $displayName: ${e.message}"
                logger.error(msg, e)
                throw IllegalStateException(msg, e)
            }
            logger.warn("ELF 16KB alignment failed for $displayName: ${e.message}; using original binary")
            sourceFile
        }
    }

    internal fun addMediaContentToAssets(
        zipOut: ZipOutputStream,
        mediaPath: String,
        isVideo: Boolean,
        encryptor: AssetEncryptor? = null,
        encryptionConfig: EncryptionConfig = EncryptionConfig.DISABLED,
        assetNameOverride: String? = null
    ) {
        AppLogger.d("ApkBuilder", "Preparing to embed media content: path=$mediaPath, isVideo=$isVideo, encrypt=${encryptionConfig.enabled}")

        val originalMedia = File(mediaPath)
        if (!originalMedia.exists()) {
            AppLogger.e("ApkBuilder", "Media file does not exist: $mediaPath")
            return
        }

        if (!originalMedia.canRead()) {
            AppLogger.e("ApkBuilder", "Media file cannot be read: $mediaPath")
            return
        }

        val fileSize = originalMedia.length()
        if (fileSize == 0L) {
            AppLogger.e("ApkBuilder", "Media file is empty: $mediaPath")
            return
        }

        val extension = if (isVideo) "mp4" else "png"
        val assetName = assetNameOverride ?: "media_content.$extension"

        val reordered = if (isVideo) Mp4FastStart.prepare(originalMedia, tempDir) else null
        val mediaFile = reordered ?: originalMedia
        try {
            writeFileAsset(zipOut, assetName, mediaFile, encryptor, encryptionConfig, indexedVideo = isVideo)
            if (!isVideo && !encryptionConfig.enabled) {
                runCatching { embedStartupImage(zipOut, originalMedia, assetName) }
                    .onFailure { AppLogger.w("ApkBuilder", "Could not embed sampled image", it) }
            }
        } finally {
            reordered?.delete()
        }
    }

    internal fun addGalleryItemsToAssets(
        zipOut: ZipOutputStream,
        galleryItems: List<com.webtoapp.data.model.GalleryItem>,
        encryptor: AssetEncryptor? = null,
        encryptionConfig: EncryptionConfig = EncryptionConfig.DISABLED,
        assetPrefix: String = "gallery"
    ) {
        AppLogger.d("ApkBuilder", "Preparing to embed ${galleryItems.size} gallery items at $assetPrefix, encrypt=${encryptionConfig.enabled}")

        galleryItems.forEachIndexed { index, item ->
            try {
                val mediaFile = File(item.path)
                if (!mediaFile.exists()) {
                    AppLogger.w("ApkBuilder", "Gallery item file not found: ${item.path}")
                    return@forEachIndexed
                }
                if (!mediaFile.canRead()) {
                    AppLogger.w("ApkBuilder", "Gallery item file cannot be read: ${item.path}")
                    return@forEachIndexed
                }

                val ext = if (item.type == com.webtoapp.data.model.GalleryItemType.VIDEO) "mp4" else "png"
                val assetName = "$assetPrefix/item_$index.$ext"
                writeFileAsset(zipOut, assetName, mediaFile, encryptor, encryptionConfig)

                item.thumbnailPath?.let { thumbPath ->
                    val thumbFile = File(thumbPath)
                    if (thumbFile.exists() && thumbFile.canRead()) {
                        val thumbAssetName = "$assetPrefix/thumb_$index.jpg"
                        writeFileAsset(zipOut, thumbAssetName, thumbFile, encryptor, encryptionConfig, deflate = true)
                    }
                }
            } catch (e: Exception) {
                throw IOException("Failed to embed gallery item ${item.path}", e)
            }
        }
    }

    private fun addWordPressFilesToAssets(
        zipOut: ZipOutputStream,
        projectDir: File,
        abiFilters: List<String> = emptyList(),
        alignDir: File = File(tempDir, "elf16k"),
        logger: BuildLogger = logDirectory
    ) {
        AppLogger.d("ApkBuilder", "Embedding WordPress files from: ${projectDir.absolutePath}")

        var fileCount = 0
        var totalSize = 0L

        fun addDirRecursive(dir: File, basePath: String) {
            dir.listFiles()?.forEach { file ->
                val relativePath = "$basePath/${file.name}"
                if (file.isDirectory) {
                    addDirRecursive(file, relativePath)
                } else {
                    try {
                        val assetPath = "assets/wordpress$relativePath"

                        ZipUtils.writeFile(zipOut, assetPath, file, isTextFile(file.name))
                        fileCount++
                        totalSize += file.length()
                    } catch (e: Exception) {
                        throw IOException("Failed to embed WordPress file: ${file.absolutePath}", e)
                    }
                }
            }
        }
        addDirRecursive(projectDir, "")
        logger.logKeyValue("wordpressFilesEmbedded", fileCount)
        logger.logKeyValue("wordpressTotalSize", "${totalSize / 1024} KB")

        val phpBinary = resolvePhpBinary()
        if (phpBinary == null || !phpBinary.canRead()) {
            throw IllegalStateException(
                "WordPress export needs the PHP runtime, but the PHP binary is missing or unreadable. " +
                    "Download the PHP runtime in WebToApp (Linux Environment) and rebuild."
            )
        }
        try {
            val deviceAbi = com.webtoapp.core.wordpress.WordPressDependencyManager.getDeviceAbi()
            val abi = deviceInjectionAbi(deviceAbi, abiFilters)
            if (abi == null) {
                logger.warn("Device ABI $deviceAbi not in selected architectures; libphp.so not injected")
                return
            }
            val alignedPhpBinary = ensureAligned16kNativeLib(phpBinary, "libphp.so", alignDir, logger)

            writeEntryStoredStreaming(zipOut, "lib/$abi/libphp.so", alignedPhpBinary)
            logger.log("PHP binary injected as native lib: lib/$abi/libphp.so (${alignedPhpBinary.length() / 1024} KB)")
        } catch (e: Exception) {
            throw IllegalStateException(
                "Failed to embed the PHP binary as libphp.so for the WordPress app: ${e.message}", e
            )
        }
    }

    private fun addNodeJsFilesToAssets(
        zipOut: ZipOutputStream,
        projectDir: File,
        abiFilters: List<String>,
        alignDir: File = File(tempDir, "elf16k"),
        logger: BuildLogger = logDirectory
    ) {

        RuntimeAssetEmbedder.embedProjectFiles(zipOut, projectDir, RuntimeAssetEmbedder.nodeJsConfig(), logger)
        injectNodeJsNativeLibs(zipOut, abiFilters, alignDir, logger)
    }

    private fun resolveNodeJsBinary(): File? {
        val nativeNode = File(
            context.applicationInfo.nativeLibraryDir,
            com.webtoapp.core.nodejs.NodeDependencyManager.NODE_BINARY_NAME
        )
        if (nativeNode.exists() && nativeNode.canRead() && nativeNode.length() > 0L) {
            AppLogger.d("ApkBuilder", "Using nativeLibraryDir Node: ${nativeNode.absolutePath}")
            return nativeNode
        }
        val downloaded = File(
            com.webtoapp.core.nodejs.NodeDependencyManager.getNodeDir(context),
            com.webtoapp.core.nodejs.NodeDependencyManager.NODE_BINARY_NAME
        )
        if (downloaded.exists() && downloaded.canRead() && downloaded.length() > 0L) {
            AppLogger.d("ApkBuilder", "Using downloaded Node: ${downloaded.absolutePath}")
            return downloaded
        }
        return null
    }

    @Volatile
    private var cachedHostVersionCode: Int? = null

    private fun rememberHostVersionCode(): Int {
        cachedHostVersionCode?.let { return it }
        val code = try {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                info.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                info.versionCode
            }
        } catch (_: Exception) {
            0
        }
        cachedHostVersionCode = code
        return code
    }

    private fun runtimeAssetsFingerprint(
        appType: com.webtoapp.data.model.AppType,
        engineType: String?,
        cronetNeeded: Boolean = false,
        abiFilters: List<String> = emptyList()
    ): String? {
        val parts = mutableListOf<String>()
        if (appType == com.webtoapp.data.model.AppType.NODEJS_APP) {
            val nativeDir = File(context.applicationInfo.nativeLibraryDir)
            val node = resolveNodeJsBinary() ?: return null
            parts += "bridge=${libFingerprint(File(nativeDir, "libnode_bridge.so"))}"
            parts += "cxx=${libFingerprint(File(nativeDir, "libc++_shared.so"))}"
            parts += "node=${libFingerprint(node)}"
            val deviceAbi = com.webtoapp.core.nodejs.NodeDependencyManager.getDeviceAbi()
            com.webtoapp.core.nodejs.NodeDependencyManager.NODE_EXPORT_ABIS
                .filter { it != deviceAbi && (abiFilters.isEmpty() || it in abiFilters) }
                .forEach { extraAbi ->
                    val lib = File(
                        com.webtoapp.core.nodejs.NodeDependencyManager.getNodeDir(context, extraAbi),
                        com.webtoapp.core.nodejs.NodeDependencyManager.NODE_BINARY_NAME
                    )
                    parts += "node-$extraAbi=${libFingerprint(lib)}"
                }
        }
        if (appType == com.webtoapp.data.model.AppType.PHP_APP ||
            appType == com.webtoapp.data.model.AppType.WORDPRESS
        ) {
            resolvePhpBinary()?.let { parts += "php=${libFingerprint(it)}" }
        }
        if (appType == com.webtoapp.data.model.AppType.PYTHON_APP) {
            val pythonHome = com.webtoapp.core.python.PythonDependencyManager.getPythonDir(context)
            val bin = listOf(
                File(pythonHome, "bin/${com.webtoapp.core.python.PythonDependencyManager.getVersionedPythonBinaryName()}"),
                File(pythonHome, "bin/python3")
            ).firstOrNull { it.isFile && it.length() > 1024 * 1024 }
            if (bin != null) {
                parts += "python=${libFingerprint(bin)}"
                resolvePythonExportMuslLinker(context)?.let { parts += "musl=${libFingerprint(it)}" }
                parts += "stdlib=${buildCache.treeFingerprint(File(pythonHome, "lib"))}"
            }
        }
        if (cronetNeeded) {
            val cronet = com.webtoapp.core.webview.CronetDependencyManager.resolveCronetLib(context)
            parts += "cronet=${libFingerprint(cronet ?: File(context.cacheDir, "cronet-missing"))}"
        }
        if (engineType == "GECKOVIEW") {
            val manager = com.webtoapp.core.engine.download.EngineFileManager(context)
            val gecko = com.webtoapp.core.engine.EngineType.GECKOVIEW
            manager.listEngineNativeLibs(gecko).forEach { (abi, files) ->
                files.forEach { parts += "gecko[$abi/${it.name}]=${libFingerprint(it)}" }
            }
            parts += "omni=${libFingerprint(manager.getOmniJaFile(gecko))}"
        }
        return parts.takeIf { it.isNotEmpty() }?.joinToString("|")
    }

    private fun libFingerprint(file: File): String {
        if (!file.isFile || !file.canRead() || file.length() <= 0L) return "missing"
        val sha = try {
            buildCache.fileSha256(file)
        } catch (_: Exception) {
            "err"
        }
        val aligned = try {
            ElfAligner16k.isAligned16k(file)
        } catch (_: Exception) {
            false
        }
        return "sha256=$sha,size=${file.length()},aligned16k=$aligned"
    }

    private fun injectNodeJsNativeLibs(
        zipOut: ZipOutputStream,
        abiFilters: List<String>,
        alignDir: File = File(tempDir, "elf16k"),
        logger: BuildLogger = logDirectory
    ) {
        val deviceAbi = com.webtoapp.core.nodejs.NodeDependencyManager.getDeviceAbi()
        val abi = deviceInjectionAbi(deviceAbi, abiFilters)
        val nativeDir = File(context.applicationInfo.nativeLibraryDir)
        val bridge = File(nativeDir, "libnode_bridge.so")
        if (!bridge.exists() || !bridge.canRead() || bridge.length() <= 0L) {
            val msg =
                "Node bridge missing at ${bridge.absolutePath}. Rebuild the host app with native node_bridge, then re-export the NODEJS_APP."
            logger.error(msg)
            throw IllegalStateException(msg)
        }
        val cxxShared = File(nativeDir, "libc++_shared.so")
        if (!cxxShared.exists() || !cxxShared.canRead() || cxxShared.length() <= 0L) {
            val msg =
                "libc++_shared.so missing at ${cxxShared.absolutePath}. libnode_bridge.so and libnode.so require it; rebuild the host app, then re-export the NODEJS_APP."
            logger.error(msg)
            throw IllegalStateException(msg)
        }
        val nodeBinary = resolveNodeJsBinary()
        if (nodeBinary == null) {
            val cachePath = File(
                com.webtoapp.core.nodejs.NodeDependencyManager.getNodeDir(context),
                com.webtoapp.core.nodejs.NodeDependencyManager.NODE_BINARY_NAME
            ).absolutePath
            val msg =
                "libnode.so missing from host nativeLibraryDir and download cache ($cachePath). Download Node.js runtime in Settings → Runtime Engines, then re-export."
            logger.error(msg)
            throw IllegalStateException(msg)
        }
        try {
            if (abi != null) {
                val alignedCxx = ensureAligned16kNativeLib(cxxShared, "libc++_shared.so", alignDir, logger)
                writeEntryStoredStreaming(zipOut, "lib/$abi/libc++_shared.so", alignedCxx)
                logger.log(
                    "C++ shared runtime embedded as native lib: lib/$abi/libc++_shared.so (${alignedCxx.length() / 1024} KB)"
                )

                val alignedBridge = ensureAligned16kNativeLib(bridge, "libnode_bridge.so", alignDir, logger)
                writeEntryStoredStreaming(zipOut, "lib/$abi/libnode_bridge.so", alignedBridge)
                logger.log(
                    "Node bridge embedded as native lib: lib/$abi/libnode_bridge.so (${alignedBridge.length() / 1024} KB)"
                )

                val alignedNode = ensureAligned16kNativeLib(
                    nodeBinary,
                    com.webtoapp.core.nodejs.NodeDependencyManager.NODE_BINARY_NAME,
                    alignDir,
                    logger
                )
                writeEntryStoredStreaming(
                    zipOut,
                    "lib/$abi/${com.webtoapp.core.nodejs.NodeDependencyManager.NODE_BINARY_NAME}",
                    alignedNode
                )
                logger.log(
                    "Node.js binary embedded as native lib: lib/$abi/${com.webtoapp.core.nodejs.NodeDependencyManager.NODE_BINARY_NAME} (${alignedNode.length() / 1024} KB)"
                )
            } else {
                logger.warn("Device ABI $deviceAbi not in selected architectures; device-ABI Node libs not injected")
            }

            val selectedAbis = if (abiFilters.isEmpty()) {
                com.webtoapp.core.nodejs.NodeDependencyManager.NODE_EXPORT_ABIS
            } else {
                abiFilters.toSet()
            }
            for (extraAbi in selectedAbis - deviceAbi) {
                val extraLib = com.webtoapp.core.nodejs.NodeDependencyManager
                    .nodeLibForAbi(context, extraAbi)
                when {
                    extraLib != null -> {
                        val alignedExtra = ensureAligned16kNativeLib(
                            extraLib,
                            com.webtoapp.core.nodejs.NodeDependencyManager.NODE_BINARY_NAME,
                            alignDir,
                            logger
                        )
                        writeEntryStoredStreaming(
                            zipOut,
                            "lib/$extraAbi/${com.webtoapp.core.nodejs.NodeDependencyManager.NODE_BINARY_NAME}",
                            alignedExtra
                        )
                        logger.log(
                            "Node.js binary embedded as native lib: lib/$extraAbi/" +
                                "${com.webtoapp.core.nodejs.NodeDependencyManager.NODE_BINARY_NAME} (${alignedExtra.length() / 1024} KB)"
                        )
                    }
                    extraAbi in com.webtoapp.core.nodejs.NodeDependencyManager.NODE_EXPORT_ABIS -> {
                        val msg = "libnode.so for $extraAbi missing from the Node.js runtime cache. " +
                            "Re-download Node.js in Settings → Runtime Engines (the zip carries all ABIs), then re-export."
                        logger.error(msg)
                        throw IllegalStateException(msg)
                    }
                    else -> logger.warn(
                        "No upstream libnode.so for $extraAbi — that ABI will not run this app's Node.js runtime"
                    )
                }
            }
        } catch (e: IllegalStateException) {
            throw e
        } catch (e: Exception) {
            logger.error("Failed to embed Node.js native libs", e)
            throw IllegalStateException("Failed to embed Node.js native libs: ${e.message}", e)
        }
    }

    private fun addPhpAppFilesToAssets(
        zipOut: ZipOutputStream,
        projectDir: File,
        abiFilters: List<String> = emptyList(),
        alignDir: File = File(tempDir, "elf16k"),
        logger: BuildLogger = logDirectory
    ) {

        RuntimeAssetEmbedder.embedProjectFiles(zipOut, projectDir, RuntimeAssetEmbedder.phpConfig(), logger)

        val phpBinary = resolvePhpBinary()
        if (phpBinary == null || !phpBinary.canRead()) {
            throw IllegalStateException(
                "PHP app export needs the PHP runtime, but the PHP binary is missing or unreadable. " +
                    "Download the PHP runtime in WebToApp (Linux Environment) and rebuild."
            )
        }
        try {
            val deviceAbi = com.webtoapp.core.wordpress.WordPressDependencyManager.getDeviceAbi()
            val abi = deviceInjectionAbi(deviceAbi, abiFilters)
            if (abi == null) {
                logger.warn("Device ABI $deviceAbi not in selected architectures; libphp.so not injected")
                return
            }
            val alignedPhpBinary = ensureAligned16kNativeLib(phpBinary, "libphp.so", alignDir, logger)

            writeEntryStoredStreaming(zipOut, "lib/$abi/libphp.so", alignedPhpBinary)
            logger.log("PHP binary injected as native lib: lib/$abi/libphp.so (${alignedPhpBinary.length() / 1024} KB)")
        } catch (e: Exception) {
            throw IllegalStateException(
                "Failed to embed the PHP binary as libphp.so for the PHP app: ${e.message}", e
            )
        }
    }

    private fun resolvePhpBinary(): File? {

        val nativePhp = File(context.applicationInfo.nativeLibraryDir, "libphp.so")
        if (nativePhp.exists() && nativePhp.canExecute()) {
            AppLogger.d("ApkBuilder", "Using nativeLibraryDir PHP: ${nativePhp.absolutePath}")
            return nativePhp
        }

        val downloaded = com.webtoapp.core.wordpress.WordPressDependencyManager
            .getPhpExecutablePath(context)
            ?.let { File(it) }
        if (downloaded != null && downloaded.exists() && downloaded.canRead()) {
            AppLogger.d("ApkBuilder", "Using downloaded PHP: ${downloaded.absolutePath}")
            return downloaded
        }
        AppLogger.w(
            "ApkBuilder",
            "PHP binary missing in nativeLibraryDir and wordpress_deps; " +
                "user should install PHP via 运行时管理 first"
        )
        return null
    }

    private fun addPythonAppFilesToAssets(
        zipOut: ZipOutputStream,
        projectDir: File,
        abiFilters: List<String> = emptyList(),
        alignDir: File = File(tempDir, "elf16k"),
        logger: BuildLogger = logDirectory
    ) {

        val reqFile = File(projectDir, "requirements.txt")
        val sitePackages = File(projectDir, ".pypackages")
        val depsFresh = com.webtoapp.core.python.PythonDependencyManager.hasCurrentDependencies(projectDir)
        val needsPrebundle = com.webtoapp.core.python.PythonDependencyManager.hasInstallableRequirements(reqFile) &&
            !depsFresh
        if (needsPrebundle) {
            val pythonBin = com.webtoapp.core.python.PythonDependencyManager.getPythonExecutablePath(context)
            val muslLinker = com.webtoapp.core.python.PythonDependencyManager.getMuslLinkerPath(context)
            val pythonBinaryReady = File(pythonBin).exists()
            if (pythonBinaryReady && !muslLinker.isNullOrBlank()) {
                logger.log("Pre-installing Python dependencies for APK bundling...")
                try {
                    val installed = kotlinx.coroutines.runBlocking {
                        com.webtoapp.core.python.PythonDependencyManager.installRequirements(context, projectDir) { line ->
                            AppLogger.d("ApkBuilder", "[pip-preinstall] $line")
                        }
                    }
                    if (!installed || !com.webtoapp.core.python.PythonDependencyManager.hasInstalledPackages(sitePackages)) {
                        throw IllegalStateException(
                            "Python requirements could not be pre-bundled into .pypackages. " +
                                "Exporting this APK would require runtime pip install on device."
                        )
                    }
                    val pkgCount = sitePackages.listFiles()?.size ?: 0
                    logger.log("Python dependencies pre-installed: $pkgCount packages in .pypackages")
                } catch (e: Exception) {
                    throw IllegalStateException("Python dependency pre-install failed: ${e.message}", e)
                }
            } else {
                throw IllegalStateException(
                    "Python dependency pre-install unavailable: runtime binary or musl linker is missing locally. " +
                        "Download Python runtime first, then re-export."
                )
            }
        } else if (depsFresh) {
            logger.log("Python .pypackages matches requirements (${sitePackages.listFiles()?.size ?: 0} packages), skipping pre-install")
        } else if (reqFile.isFile) {
            logger.log("requirements.txt has no installable dependencies; embedding it with the project files")
        }

        RuntimeAssetEmbedder.embedProjectFiles(zipOut, projectDir, RuntimeAssetEmbedder.pythonConfig(), logger)

        val sitecustomizeContent = """
import os, sys, builtins

try:
    import importlib.metadata
    _orig_version = importlib.metadata.version
    def _patched_version(name):
        try:
            return _orig_version(name)
        except importlib.metadata.PackageNotFoundError:
            try:
                mod = __import__(name.replace('-', '_'))
                version_value = getattr(mod, '__dict__', {}).get('__version__')
                if isinstance(version_value, str) and version_value:
                    return version_value
            except (ImportError, Exception):
                pass
            return "0.0.0"
    importlib.metadata.version = _patched_version
except Exception:
    pass

_w2a_port = int(os.environ.get('PORT', '5000'))
_orig_builtins_import = builtins.__import__
_flask_patched = False

def _w2a_import(name, *args, **kwargs):
    global _flask_patched
    result = _orig_builtins_import(name, *args, **kwargs)
    if name == 'flask' and not _flask_patched:
        _flask_patched = True
        try:
            _orig_run = result.Flask.run
            def _new_run(self, host=None, port=None, **kw):
                kw.pop('debug', None)
                _orig_run(self, host='127.0.0.1', port=_w2a_port, debug=False, **kw)
            result.Flask.run = _new_run
        except Exception:
            pass
    return result

builtins.__import__ = _w2a_import
""".trimIndent()
        try {
            ZipUtils.writeEntryDeflated(zipOut, "assets/python_app/sitecustomize.py", sitecustomizeContent.toByteArray())
            logger.log("Embedded sitecustomize.py for Android runtime fixes (metadata + port)")
        } catch (e: Exception) {
            logger.warn("Failed to embed sitecustomize.py: ${e.message}")
        }

        val pythonHome = com.webtoapp.core.python.PythonDependencyManager.getPythonDir(context)
        val versionedPythonBinaryName = com.webtoapp.core.python.PythonDependencyManager.getVersionedPythonBinaryName()
        var pythonBinaryVersioned = File(pythonHome, "bin/$versionedPythonBinaryName")
        var pythonBinary3 = File(pythonHome, "bin/python3")
        var pythonBinary = when {
            pythonBinaryVersioned.exists() && pythonBinaryVersioned.length() > 1024 * 1024 -> pythonBinaryVersioned
            pythonBinary3.exists() && pythonBinary3.length() > 1024 * 1024 -> pythonBinary3
            else -> null
        }

        if (pythonBinary == null) {
            logger.warn("Python binary not found locally, attempting auto-download...")
            try {
                val downloadSuccess = kotlinx.coroutines.runBlocking {
                    com.webtoapp.core.python.PythonDependencyManager.downloadPythonRuntime(context)
                }
                if (downloadSuccess) {
                    logger.log("Python runtime downloaded successfully")

                    pythonBinaryVersioned = File(pythonHome, "bin/$versionedPythonBinaryName")
                    pythonBinary3 = File(pythonHome, "bin/python3")
                    pythonBinary = when {
                        pythonBinaryVersioned.exists() && pythonBinaryVersioned.length() > 1024 * 1024 -> pythonBinaryVersioned
                        pythonBinary3.exists() && pythonBinary3.length() > 1024 * 1024 -> pythonBinary3
                        else -> null
                    }
                } else {
                    logger.error("Python runtime download failed - exported APK will not have Python interpreter!")
                }
            } catch (e: Exception) {
                logger.error("Failed to auto-download Python runtime: ${e.message}", e)
            }
        }

        val deviceAbi = com.webtoapp.core.wordpress.WordPressDependencyManager.getDeviceAbi()
        if (pythonBinary == null || !pythonBinary.canRead()) {
            throw IllegalStateException(
                "Python app export needs the Python runtime, but the interpreter is missing or unreadable " +
                    "(looked for $versionedPythonBinaryName / python3 under $pythonHome). " +
                    "Download the Python runtime in WebToApp (Linux Environment) and rebuild."
            )
        }
        val abi = deviceInjectionAbi(deviceAbi, abiFilters)
        if (abi == null) {
            logger.warn("Device ABI $deviceAbi not in selected architectures; Python native libs not injected")
        } else {
            try {
                val alignedPythonBinary = ensureAligned16kNativeLib(pythonBinary, "libpython3.so", alignDir, logger)
                writeEntryStoredStreaming(zipOut, "lib/$abi/libpython3.so", alignedPythonBinary)
                logger.log("Python binary embedded as native lib: lib/$abi/libpython3.so (${alignedPythonBinary.length() / 1024} KB, src=${pythonBinary.name})")

                ZipUtils.writeFile(zipOut, "assets/python/$abi/python3", alignedPythonBinary, deflate = false)
            } catch (e: Exception) {
                throw IllegalStateException(
                    "Failed to embed the Python binary as libpython3.so for the Python app: ${e.message}", e
                )
            }

            val muslLinkerFile = resolvePythonExportMuslLinker(context)
                ?: throw IllegalStateException(Strings.pyRuntimeDownloadIncomplete)
            val alignedMuslLinkerFile = ensureAligned16kNativeLib(muslLinkerFile, "libmusl-linker.so", alignDir, logger)
            writeEntryStoredStreaming(zipOut, "lib/$abi/libmusl-linker.so", alignedMuslLinkerFile)
            logger.log("musl linker embedded as native lib: lib/$abi/libmusl-linker.so (${alignedMuslLinkerFile.length() / 1024} KB)")
        }

        val pythonLibDir = File(pythonHome, "lib")
        RuntimeAssetEmbedder.embedPythonStdlib(zipOut, pythonLibDir, logger)
    }

    private fun addGoAppFilesToAssets(
        zipOut: ZipOutputStream,
        projectDir: File,
        abiFilters: List<String> = emptyList(),
        alignDir: File = File(tempDir, "elf16k"),
        logger: BuildLogger = logDirectory
    ) {
        RuntimeAssetEmbedder.embedProjectFiles(zipOut, projectDir, RuntimeAssetEmbedder.goConfig(), logger)
        injectGoExecLoaderNativeLib(zipOut, abiFilters, alignDir, logger)
    }

    private fun injectGoExecLoaderNativeLib(
        zipOut: ZipOutputStream,
        abiFilters: List<String> = emptyList(),
        alignDir: File = File(tempDir, "elf16k"),
        logger: BuildLogger = logDirectory
    ) {
        val loader = File(context.applicationInfo.nativeLibraryDir, "libgo_exec_loader.so")
        if (!loader.exists() || !loader.canRead()) {
            val msg =
                "Go exec loader missing at ${loader.absolutePath}. Rebuild the host app with native go_exec_loader, then re-export the GO_APP."
            logger.error(msg)
            throw IllegalStateException(msg)
        }
        try {
            val deviceAbi = com.webtoapp.core.golang.GoDependencyManager.getDeviceAbi()
            val abi = deviceInjectionAbi(deviceAbi, abiFilters)
            if (abi == null) {
                logger.warn("Device ABI $deviceAbi not in selected architectures; libgo_exec_loader.so not injected")
                return
            }
            val aligned = ensureAligned16kNativeLib(loader, "libgo_exec_loader.so", alignDir, logger)
            writeEntryStoredStreaming(zipOut, "lib/$abi/libgo_exec_loader.so", aligned)
            logger.log(
                "Go exec loader embedded as native lib: lib/$abi/libgo_exec_loader.so (${aligned.length() / 1024} KB)"
            )
        } catch (e: IllegalStateException) {
            throw e
        } catch (e: Exception) {
            logger.error("Failed to embed Go exec loader", e)
            throw IllegalStateException("Failed to embed Go exec loader: ${e.message}", e)
        }
    }

    private fun injectCronetNativeLib(
        zipOut: ZipOutputStream,
        abiFilters: List<String> = emptyList(),
        alignDir: File = File(tempDir, "elf16k"),
        logger: BuildLogger = logDirectory
    ) {
        val cronet = com.webtoapp.core.webview.CronetDependencyManager
        if (com.webtoapp.BuildConfig.FDROID) {
            ZipFile(context.applicationInfo.sourceDir).use { source ->
                val libraries = source.entries().asSequence().filter { entry ->
                    entry.name.startsWith("lib/") && entry.name.substringAfterLast('/') == cronet.LIB_FILE_NAME
                }.associateBy { it.name.substringAfter("lib/").substringBefore('/') }
                val abis = abiFilters.ifEmpty { libraries.keys.sorted() }
                check(abis.isNotEmpty()) { "The installed F-Droid builder lacks the Cronet native libraries" }
                for (abi in abis) {
                    val entry = checkNotNull(libraries[abi]) { "The installed F-Droid builder lacks Cronet for $abi" }
                    val staging = File(alignDir, "cronet/$abi").apply { mkdirs() }
                    val lib = File(staging, cronet.LIB_FILE_NAME)
                    source.getInputStream(entry).use { input ->
                        lib.outputStream().use { output -> input.copyTo(output) }
                    }
                    val aligned = ensureAligned16kNativeLib(lib, cronet.LIB_FILE_NAME, staging, logger)
                    writeEntryStoredStreaming(zipOut, entry.name, aligned)
                    logger.log("Bundled Cronet runtime embedded for $abi")
                }
            }
            return
        }
        val lib = cronet.resolveCronetLib(context)
        if (lib == null) {
            val cachePath = cronet.getLibFile(context).absolutePath
            val msg =
                "Cronet native library missing (host nativeLibraryDir and download cache $cachePath). " +
                    "Open the app once with 强制 HTTP/3 enabled in preview (auto-downloads it), then re-export."
            logger.error(msg)
            throw IllegalStateException(msg)
        }
        try {
            val deviceAbi = cronet.getDeviceAbi()
            val abi = deviceInjectionAbi(deviceAbi, abiFilters)
            if (abi == null) {
                logger.warn("Device ABI $deviceAbi not in selected architectures; ${cronet.LIB_FILE_NAME} not injected")
                return
            }
            val aligned = ensureAligned16kNativeLib(lib, cronet.LIB_FILE_NAME, alignDir, logger)
            writeEntryStoredStreaming(zipOut, "lib/$abi/${cronet.LIB_FILE_NAME}", aligned)
            logger.log(
                "Cronet runtime embedded as native lib: lib/$abi/${cronet.LIB_FILE_NAME} (${aligned.length() / 1024} KB)"
            )
        } catch (e: IllegalStateException) {
            throw e
        } catch (e: Exception) {
            logger.error("Failed to embed Cronet native lib", e)
            throw IllegalStateException("Failed to embed Cronet native lib: ${e.message}", e)
        }
    }

    private fun ensureGoProjectBinaryForExport(
        projectDir: File,
        config: ApkConfig,
        onProgress: ((Int, String) -> Unit)? = null,
        logger: BuildLogger = logDirectory
    ) {
        val desiredBinaryName = config.goAppBinaryName.ifBlank { projectDir.name }
        val hasCompatibleBinary = com.webtoapp.core.golang.GoDependencyManager.findBinaryPath(projectDir, desiredBinaryName) != null ||
            com.webtoapp.core.golang.GoDependencyManager.detectAnyCompatibleBinary(projectDir) != null

        if (hasCompatibleBinary) {
            logger.log("Go binary already exists for export")
            return
        }

        throw IllegalStateException(
            "Go project has no runnable binary for export. WebToApp no longer compiles Go source during APK build. Build the binary first and retry export."
        )
    }

    private fun projectEncryptionHook(
        encryptor: AssetEncryptor?,
        encryptionConfig: EncryptionConfig,
        logger: BuildLogger
    ): ((ZipOutputStream, String, File) -> Boolean)? {
        if (!encryptionConfig.enabled || encryptor == null) return null
        return { zipOut, assetPath, file ->
            val assetName = assetPath.removePrefix("assets/")
            val written = writeEncryptedAsset(zipOut, assetName, encryptor) { file.inputStream() }
            logger.log("File encrypted: ${assetPath}.enc ($written bytes)")
            true
        }
    }

    private fun addFrontendFilesToAssets(
        zipOut: ZipOutputStream,
        projectDir: File,
        htmlFiles: List<com.webtoapp.data.model.HtmlFile>,
        logger: BuildLogger = logDirectory,
        encryptor: AssetEncryptor? = null,
        encryptionConfig: EncryptionConfig = EncryptionConfig.DISABLED,
        entryFile: String,
    ) {
        RuntimeAssetEmbedder.embedProjectFiles(
            zipOut,
            projectDir,
            RuntimeAssetEmbedder.frontendConfig().copy(
                fileHook = projectEncryptionHook(encryptor, encryptionConfig, logger),
                webEntry = entryFile,
                encryptWebAssets = encryptionConfig.enabled
            ),
            logger
        )
    }

    private fun addFrontendFilesFallback(
        zipOut: ZipOutputStream,
        htmlFiles: List<com.webtoapp.data.model.HtmlFile>,
        encryptor: AssetEncryptor?,
        encryptionConfig: EncryptionConfig,
        logger: BuildLogger
    ): Int {
        var count = 0
        htmlFiles.forEach { htmlFile ->
            if (htmlFile.name == com.webtoapp.core.shell.GodotAndroidRuntime.packName) return@forEach
            val sourceFile = File(htmlFile.path)
            if (!sourceFile.exists() || !sourceFile.canRead()) {
                logger.warn("Frontend fallback file not accessible: ${htmlFile.path}")
                return@forEach
            }
            val assetPath = "assets/frontend_app/${htmlFile.name}"
            val assetName = "frontend_app/${htmlFile.name}"
            val hook = projectEncryptionHook(encryptor, encryptionConfig, logger)
            if (hook != null && hook(zipOut, assetPath, sourceFile)) {
                count++
                return@forEach
            }
            ZipUtils.writeFile(zipOut, assetPath, sourceFile, isTextFile(htmlFile.name))
            count++
        }
        return count
    }

    private fun writeIndexedVideo(
        zipOut: ZipOutputStream,
        file: File,
        assetName: String,
        encryptor: AssetEncryptor,
    ): Long {
        val staging = File.createTempFile("indexed-video-", ".enc", context.cacheDir)
        try {
            file.inputStream().buffered().use { input ->
                staging.outputStream().buffered().use { output ->
                    encryptor.encryptIndexedVideo(input, file.length(), assetName, output)
                }
            }
            writeEntryStoredStreaming(zipOut, "assets/${assetName}.enc", staging)
            return staging.length()
        } finally {
            staging.delete()
        }
    }

    private fun writeEncryptedAsset(
        zipOut: ZipOutputStream,
        name: String,
        encryptor: AssetEncryptor,
        open: () -> InputStream
    ): Long = open().use { input ->
        zipOut.putNextEntry(ZipEntry("assets/$name.enc").apply { method = ZipEntry.DEFLATED })
        val bufferSize = if (input is FileInputStream) input.available().coerceIn(1, 64 * 1024) else 64 * 1024
        val written = encryptor.encryptStreaming(input, name, zipOut, bufferSize)
        zipOut.closeEntry()
        written
    }

    private fun writeFileAsset(
        zipOut: ZipOutputStream,
        name: String,
        file: File,
        encryptor: AssetEncryptor?,
        encryptionConfig: EncryptionConfig,
        deflate: Boolean = false,
        indexedVideo: Boolean = false
    ) {
        if (!encryptionConfig.enabled) {
            ZipUtils.writeFile(zipOut, "assets/$name", file, deflate)
            return
        }
        val cipher = checkNotNull(encryptor)
        if (indexedVideo && file.length() > 10L * 1024 * 1024) {
            writeIndexedVideo(zipOut, file, name, cipher)
        } else {
            writeEncryptedAsset(zipOut, name, cipher) { file.inputStream() }
        }
    }

    private fun writeBgmAsset(
        zipOut: ZipOutputStream,
        name: String,
        path: String,
        encryptor: AssetEncryptor?,
        encryptionConfig: EncryptionConfig
    ): Boolean {
        if (path.startsWith("asset:///")) {
            val open = { context.assets.open(path.removePrefix("asset:///")) }
            if (encryptionConfig.enabled) writeEncryptedAsset(zipOut, name, checkNotNull(encryptor), open)
            else ZipUtils.writeEntryStoredStreaming(zipOut, "assets/$name", open)
        } else {
            val file = File(path)
            if (!file.isFile || !file.canRead() || file.length() == 0L) return false
            writeFileAsset(zipOut, name, file, encryptor, encryptionConfig)
        }
        return true
    }

    private fun isTextFile(fileName: String): Boolean {
        return TextFileClassifier.isTextFile(fileName)
    }

    private fun addBgmToAssets(
        zipOut: ZipOutputStream,
        bgmPaths: List<String>,
        lrcDataList: List<LrcData?>,
        coverPaths: List<String?> = emptyList(),
        encryptor: AssetEncryptor? = null,
        encryptionConfig: EncryptionConfig = EncryptionConfig.DISABLED
    ) {
        AppLogger.d("ApkBuilder", "Preparing to embed ${bgmPaths.size} BGM files, encrypt=${encryptionConfig.enabled}")

        bgmPaths.forEachIndexed { index, bgmPath ->
            try {
                val assetName = "bgm/bgm_$index.mp3"
                if (!writeBgmAsset(zipOut, assetName, bgmPath, encryptor, encryptionConfig)) {
                    AppLogger.w("ApkBuilder", "BGM file unavailable: $bgmPath")
                    return@forEachIndexed
                }

                val lrcData = lrcDataList.getOrNull(index)
                if (lrcData != null && lrcData.lines.isNotEmpty()) {
                    val lrcContent = convertLrcDataToLrcString(lrcData)
                    val lrcAssetName = "bgm/bgm_$index.lrc"
                    val lrcBytes = lrcContent.toByteArray(Charsets.UTF_8)

                    if (encryptionConfig.enabled && encryptor != null) {
                        val encryptedLrc = encryptor.encrypt(lrcBytes, lrcAssetName)
                        writeEntryDeflated(zipOut, "assets/${lrcAssetName}.enc", encryptedLrc)
                        AppLogger.d("ApkBuilder", "LRC encrypted and embedded: assets/${lrcAssetName}.enc")
                    } else {
                        writeEntryDeflated(zipOut, "assets/$lrcAssetName", lrcBytes)
                        AppLogger.d("ApkBuilder", "LRC embedded: assets/$lrcAssetName")
                    }
                }

                val coverPath = coverPaths.getOrNull(index)
                val coverAssetName = resolveBgmCoverAssetName(index, coverPath)
                if (coverAssetName != null && !coverPath.isNullOrBlank()) {
                    writeBgmAsset(zipOut, coverAssetName, coverPath, encryptor, encryptionConfig)
                }
            } catch (e: Exception) {
                throw IOException("Failed to embed BGM: $bgmPath", e)
            }
        }
    }

    private fun resolveBgmCoverAssetName(index: Int, coverPath: String?): String? {
        if (coverPath.isNullOrBlank()) return null
        val rawExt = when {
            coverPath.startsWith("asset:///") -> coverPath.substringAfterLast('.', "jpg")
            else -> File(coverPath).extension
        }.lowercase().ifBlank { "jpg" }
        val ext = when (rawExt) {
            "jpeg", "jpe", "jfif" -> "jpg"
            "png", "jpg", "webp", "gif", "bmp", "heic", "heif" -> rawExt
            else -> "jpg"
        }
        return "bgm/bgm_$index.$ext"
    }

    private fun addHtmlFilesToAssets(
        zipOut: ZipOutputStream,
        htmlFiles: List<com.webtoapp.data.model.HtmlFile>,
        encryptor: AssetEncryptor? = null,
        encryptionConfig: EncryptionConfig = EncryptionConfig.DISABLED
    ): Int {
        AppLogger.d("ApkBuilder", "Preparing to embed ${htmlFiles.size} HTML project files")

        val project = com.webtoapp.util.HtmlProjectHelper.ProjectFiles(htmlFiles)
        val htmlFilesList = project.html
        val cssFilesList = project.css
        val jsFilesList = project.js
        val otherFiles = project.other
        val isComplexProject = project.hasModules || project.exceedsInlineLimit() ||
            isComplexHtmlProject(htmlFiles, htmlFilesList, jsFilesList)

        if (isComplexProject) {
            AppLogger.i("ApkBuilder", "Complex/large project detected (React/WASM/ES modules/size limit) — using PRESERVE mode (no inlining)")
            return addHtmlFilesPreserveStructure(zipOut, htmlFiles, encryptor, encryptionConfig)
        }

        AppLogger.d("ApkBuilder", "Simple project — using INLINE mode")

        var successCount = 0

        val cssContent = cssFilesList.mapNotNull { cssFile ->
            try {
                val file = File(cssFile.path)
                if (file.exists() && file.canRead()) {
                    val encoding = detectFileEncoding(file)
                    com.webtoapp.util.HtmlProjectProcessor.readFileWithEncoding(file, encoding)
                } else null
            } catch (e: Exception) {
                AppLogger.e("ApkBuilder", "Failed to read CSS file: ${cssFile.path}", e)
                null
            }
        }.joinToString("\n\n")

        val jsContent = jsFilesList.mapNotNull { jsFile ->
            try {
                val file = File(jsFile.path)
                if (file.exists() && file.canRead()) {
                    val encoding = detectFileEncoding(file)
                    com.webtoapp.util.HtmlProjectProcessor.readFileWithEncoding(file, encoding)
                } else null
            } catch (e: Exception) {
                AppLogger.e("ApkBuilder", "Failed to read JS file: ${jsFile.path}", e)
                null
            }
        }.joinToString("\n\n")

        AppLogger.d("ApkBuilder", "CSS content length: ${cssContent.length}, JS content length: ${jsContent.length}")

        htmlFilesList.forEach { htmlFile ->
            try {
                val sourceFile = File(htmlFile.path)
                AppLogger.d("ApkBuilder", "Processing HTML file: ${htmlFile.path}")

                if (!sourceFile.exists()) {
                    AppLogger.e("ApkBuilder", "HTML file does not exist: ${htmlFile.path}")
                    return@forEach
                }

                if (!sourceFile.canRead()) {
                    AppLogger.e("ApkBuilder", "HTML file cannot be read: ${htmlFile.path}")
                    return@forEach
                }

                val encoding = detectFileEncoding(sourceFile)
                var htmlContent = com.webtoapp.util.HtmlProjectProcessor.readFileWithEncoding(sourceFile, encoding)

                if (htmlContent.isEmpty()) {
                    AppLogger.w("ApkBuilder", "HTML file content is empty: ${htmlFile.path}")
                    return@forEach
                }

                htmlContent = com.webtoapp.util.HtmlProjectProcessor.processHtmlContent(
                    htmlContent = htmlContent,
                    cssContent = cssContent.takeIf { it.isNotBlank() },
                    jsContent = jsContent.takeIf { it.isNotBlank() },
                    fixPaths = true
                )

                val assetPath = "assets/html/${htmlFile.name}"
                val htmlBytes = htmlContent.toByteArray(Charsets.UTF_8)

                if (encryptionConfig.enabled && encryptor != null) {

                    val encryptedData = encryptor.encrypt(htmlBytes, "html/${htmlFile.name}")
                    writeEntryDeflated(zipOut, "${assetPath}.enc", encryptedData)
                    AppLogger.d("ApkBuilder", "HTML file encrypted and embedded: ${assetPath}.enc (${encryptedData.size} bytes)")
                } else {
                    writeEntryDeflated(zipOut, assetPath, htmlBytes)
                    AppLogger.d("ApkBuilder", "HTML file embedded(inline CSS/JS): $assetPath (${htmlContent.length} bytes)")
                }
                successCount++
            } catch (e: Exception) {
                AppLogger.e("ApkBuilder", "Failed to embed HTML file: ${htmlFile.path}", e)
            }
        }

        otherFiles.forEach { otherFile ->
            try {
                val sourceFile = File(otherFile.path)
                if (sourceFile.exists() && sourceFile.canRead() && sourceFile.length() > 0L) {
                    writeFileAsset(
                        zipOut, "html/${otherFile.name}", sourceFile, encryptor, encryptionConfig,
                        deflate = sourceFile.length() <= 2L * 1024 * 1024 || isTextFile(otherFile.name)
                    )
                    successCount++
                }
            } catch (e: Exception) {
                throw IOException("Failed to embed other file: ${otherFile.path}", e)
            }
        }

        AppLogger.d("ApkBuilder", "HTML files embedding complete: $successCount/${htmlFiles.size} successful")
        return successCount
    }

    private fun isComplexHtmlProject(
        allFiles: List<com.webtoapp.data.model.HtmlFile>,
        htmlFiles: List<com.webtoapp.data.model.HtmlFile>,
        jsFiles: List<com.webtoapp.data.model.HtmlFile>
    ): Boolean {

        val hasWasm = allFiles.any { it.name.endsWith(".wasm", ignoreCase = true) }
        if (hasWasm) {
            AppLogger.d("ApkBuilder", "Complex project indicator: WASM files detected")
            return true
        }

        if (jsFiles.size > 3) {
            AppLogger.d("ApkBuilder", "Complex project indicator: ${jsFiles.size} JS files (>3)")
            return true
        }

        val chunkPattern = Regex("""(chunk|vendor|main|runtime|polyfill)[.\-][a-f0-9]{6,}\.js""", RegexOption.IGNORE_CASE)
        val hasChunkedJs = jsFiles.any { chunkPattern.containsMatchIn(it.name) }
        if (hasChunkedJs) {
            AppLogger.d("ApkBuilder", "Complex project indicator: chunked JS filenames detected")
            return true
        }

        val htmlUsesModules = htmlFiles.any { htmlFile ->
            try {
                val file = File(htmlFile.path)
                if (file.exists() && file.length() < 1024 * 1024) {
                    val content = file.readText(Charsets.UTF_8)
                    content.contains("type=\"module\"", ignoreCase = true) ||
                    content.contains("type='module'", ignoreCase = true)
                } else false
            } catch (_: Exception) { false }
        }
        if (htmlUsesModules) {
            AppLogger.d("ApkBuilder", "Complex project indicator: ES module (type=\"module\") detected in HTML")
            return true
        }

        val hasSourceMaps = allFiles.any { it.name.endsWith(".map", ignoreCase = true) }

        val hasManifest = allFiles.any {
            it.name.equals("asset-manifest.json", ignoreCase = true) ||
            it.name.equals("manifest.json", ignoreCase = true) ||
            it.name.equals(".vite-manifest.json", ignoreCase = true)
        }
        if (hasManifest) {
            AppLogger.d("ApkBuilder", "Complex project indicator: build manifest detected")
            return true
        }

        if (allFiles.size > 10 && hasSourceMaps) {
            AppLogger.d("ApkBuilder", "Complex project indicator: ${allFiles.size} files with source maps")
            return true
        }

        val jsUsesModules = jsFiles.take(2).any { jsFile ->
            try {
                val file = File(jsFile.path)
                if (file.exists() && file.length() < 512 * 1024) {
                    val content = file.readText(Charsets.UTF_8).take(5000)
                    content.contains("import ", ignoreCase = false) &&
                    (content.contains(" from ", ignoreCase = false) || content.contains("import(", ignoreCase = false))
                } else false
            } catch (_: Exception) { false }
        }
        if (jsUsesModules) {
            AppLogger.d("ApkBuilder", "Complex project indicator: ES import/export syntax in JS files")
            return true
        }

        return false
    }

    private fun addHtmlFilesPreserveStructure(
        zipOut: ZipOutputStream,
        htmlFiles: List<com.webtoapp.data.model.HtmlFile>,
        encryptor: AssetEncryptor? = null,
        encryptionConfig: EncryptionConfig = EncryptionConfig.DISABLED
    ): Int {
        var successCount = 0

        htmlFiles.forEach { htmlFile ->
            try {
                val sourceFile = File(htmlFile.path)
                if (!sourceFile.exists() || !sourceFile.canRead()) {
                    AppLogger.w("ApkBuilder", "File not accessible: ${htmlFile.path}")
                    return@forEach
                }

                if (sourceFile.length() == 0L) {
                    AppLogger.w("ApkBuilder", "File is empty: ${htmlFile.path}")
                    return@forEach
                }

                val assetPath = "assets/html/${htmlFile.name}"
                val assetName = "html/${htmlFile.name}"
                val isHtml = htmlFile.name.endsWith(".html", ignoreCase = true) ||
                             htmlFile.name.endsWith(".htm", ignoreCase = true)
                val isText = isHtml ||
                             htmlFile.name.endsWith(".js", ignoreCase = true) ||
                             htmlFile.name.endsWith(".mjs", ignoreCase = true) ||
                             htmlFile.name.endsWith(".css", ignoreCase = true) ||
                             htmlFile.name.endsWith(".json", ignoreCase = true) ||
                             htmlFile.name.endsWith(".svg", ignoreCase = true) ||
                             htmlFile.name.endsWith(".xml", ignoreCase = true) ||
                             htmlFile.name.endsWith(".map", ignoreCase = true) ||
                             htmlFile.name.endsWith(".txt", ignoreCase = true)

                if (!isHtml) {
                    writeFileAsset(zipOut, assetName, sourceFile, encryptor, encryptionConfig, deflate = isText)
                    successCount++
                    return@forEach
                }

                val encoding = detectFileEncoding(sourceFile)
                val content = com.webtoapp.util.HtmlProjectProcessor.readFileWithEncoding(sourceFile, encoding)
                val processed = if (!content.contains("viewport", ignoreCase = true)) {
                    com.webtoapp.util.HtmlProjectProcessor.processHtmlContent(
                        htmlContent = content,
                        cssContent = null,
                        jsContent = null,
                        fixPaths = false,
                        removeLocalRefs = false
                    )
                } else {
                    com.webtoapp.util.HtmlProjectProcessor.rewriteCharsetDeclaration(content)
                }
                val bytes = processed.toByteArray(Charsets.UTF_8)
                if (encryptionConfig.enabled) {
                    writeEntryDeflated(zipOut, "$assetPath.enc", checkNotNull(encryptor).encrypt(bytes, assetName))
                } else {
                    writeEntryDeflated(zipOut, assetPath, bytes)
                }
                successCount++
            } catch (e: Exception) {
                throw IOException("Failed to embed file: ${htmlFile.path}", e)
            }
        }

        AppLogger.d("ApkBuilder", "PRESERVE mode complete: $successCount/${htmlFiles.size} files embedded")
        return successCount
    }

    private fun detectFileEncoding(file: File): String {
        return try {
            val bytes = ByteArray(1024)
            val read = file.inputStream().buffered().use { it.read(bytes) }.let { if (it < 0) 0 else it }
            val head = bytes.copyOf(read)

            when {
                head.size >= 3 && head[0] == 0xEF.toByte() && head[1] == 0xBB.toByte() && head[2] == 0xBF.toByte() -> "UTF-8"
                head.size >= 2 && head[0] == 0xFE.toByte() && head[1] == 0xFF.toByte() -> "UTF-16BE"
                head.size >= 2 && head[0] == 0xFF.toByte() && head[1] == 0xFE.toByte() -> "UTF-16LE"
                else -> {

                    val content = String(head, Charsets.ISO_8859_1)
                    val charsetMatch = CHARSET_REGEX.find(content)
                    charsetMatch?.groupValues?.get(1)?.uppercase() ?: "UTF-8"
                }
            }
        } catch (e: Exception) {
            "UTF-8"
        }
    }

    private fun convertLrcDataToLrcString(lrcData: LrcData): String {
        val sb = StringBuilder()

        lrcData.title?.let { sb.appendLine("[ti:$it]") }
        lrcData.artist?.let { sb.appendLine("[ar:$it]") }
        lrcData.album?.let { sb.appendLine("[al:$it]") }
        sb.appendLine()

        lrcData.lines.forEach { line ->
            val minutes = line.startTime / 60000
            val seconds = (line.startTime % 60000) / 1000
            val centiseconds = (line.startTime % 1000) / 10
            sb.appendLine("[%02d:%02d.%02d]%s".format(minutes, seconds, centiseconds, line.text))

            line.translation?.let { translation ->
                sb.appendLine("[%02d:%02d.%02d]%s".format(minutes, seconds, centiseconds, translation))
            }
        }

        return sb.toString()
    }

    private fun debugApkStructure(apkFile: File): Boolean {
        return try {
            val pm = context.packageManager
            val flags = PackageManager.GET_ACTIVITIES or
                    PackageManager.GET_SERVICES or
                    PackageManager.GET_PROVIDERS

            val info = pm.getPackageArchiveInfo(apkFile.absolutePath, flags)

            if (info == null) {
                AppLogger.e(
                    "ApkBuilder",
                    "getPackageArchiveInfo returned null, cannot parse APK: ${apkFile.absolutePath}"
                )
                false
            } else {
                AppLogger.d(
                    "ApkBuilder",
                    "APK parsed successfully: packageName=${info.packageName}, " +
                            "versionName=${info.versionName}, " +
                            "activities=${info.activities?.size ?: 0}, " +
                            "services=${info.services?.size ?: 0}, " +
                            "providers=${info.providers?.size ?: 0}"
                )
                true
            }
        } catch (e: Exception) {
            AppLogger.e("ApkBuilder", "Exception while debug parsing APK: ${apkFile.absolutePath}", e)
            false
        }
    }

    private fun generateDefaultIcon(
        appName: String,
        themeType: String = "AURORA",
        logger: BuildLogger = logDirectory
    ): Bitmap {
        val size = 512
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val bgColor = 0xFF000000.toInt()
        bitmap.eraseColor(bgColor)

        val initial = getDefaultIconInitial(appName)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = size * 0.45f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        val textX = size / 2f
        val textY = size / 2f - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(initial, textX, textY, textPaint)

        logger.log("Generated default icon for '$appName' (initial='$initial', theme=$themeType, color=#${Integer.toHexString(bgColor)})")
        return bitmap
    }

    private fun getDefaultIconInitial(appName: String): String =
        appName.trim()
            .takeIf { it.isNotEmpty() }
            ?.let { name ->
                val codePoint = name.codePointAt(0)
                String(Character.toChars(codePoint)).uppercase()
            }
            ?: "A"

    private fun addIconsToApk(zipOut: ZipOutputStream, bitmap: Bitmap, preserveIconShape: Boolean) {

        ApkTemplate.ICON_PATHS.forEach { (path, size) ->
            val iconBytes = template.scaleBitmapToPng(bitmap, size)
            writeEntryDeflated(zipOut, path, iconBytes)
        }

        ApkTemplate.ROUND_ICON_PATHS.forEach { (path, size) ->
            val iconBytes = createRoundLauncherIcon(bitmap, size, preserveIconShape)
            writeEntryDeflated(zipOut, path, iconBytes)
        }
    }

    private fun createRoundLauncherIcon(bitmap: Bitmap, size: Int, preserveIconShape: Boolean): ByteArray =
        if (preserveIconShape) template.scaleBitmapToPng(bitmap, size) else template.createRoundIcon(bitmap, size)

    private fun addAdaptiveIconPngs(
        zipOut: ZipOutputStream,
        bitmap: Bitmap,
        existingEntryNames: Set<String>
    ) {

        val bases = listOf(
            "res/drawable/ic_launcher_foreground",
            "res/drawable/ic_launcher_foreground_new",
            "res/drawable-v24/ic_launcher_foreground",
            "res/drawable-v24/ic_launcher_foreground_new",
            "res/drawable-anydpi-v24/ic_launcher_foreground",
            "res/drawable-anydpi-v24/ic_launcher_foreground_new"
        )

        val iconBytes = template.createAdaptiveForegroundIcon(bitmap, ADAPTIVE_ICON_PX)

        bases.forEach { base ->
            val pngPath = "${base}.png"
            if (!existingEntryNames.contains(pngPath)) {
                writeEntryDeflated(zipOut, pngPath, iconBytes)
                AppLogger.d("ApkBuilder", "Added adaptive icon foreground: $pngPath")
            }
        }
    }

    private fun iconPixelSizeForDensity(densityDpi: Int): Int = when (densityDpi) {
        120 -> 36
        160 -> 48
        240 -> 72
        320 -> 96
        480 -> 144
        else -> 192
    }

    private fun writeEntryDeflated(zipOut: ZipOutputStream, name: String, data: ByteArray) {
        ZipUtils.writeEntryDeflated(zipOut, name, data)
    }

    private fun writeEntryStored(zipOut: ZipOutputStream, name: String, data: ByteArray) {
        ZipUtils.writeEntryStored(zipOut, name, data)
    }

    private fun writeConfigEntry(
        zipOut: ZipOutputStream,
        config: ApkConfig,
        encryptor: AssetEncryptor? = null,
        encryptionConfig: EncryptionConfig = EncryptionConfig.DISABLED
    ) {
        AppLogger.d("ApkBuilder", "Writing config file: splashEnabled=${config.splashEnabled}, splashType=${config.splashType}")
        AppLogger.d("ApkBuilder", "Config userAgentMode=${config.userAgentMode}, customUserAgent=${config.customUserAgent}")

        if (encryptionConfig.enabled && encryptor != null) {

            val configJson = template.createConfigJson(config)
            val encryptedData = encryptor.encryptJson(configJson, "app_config.json")
            writeConfigBytes(zipOut, ApkTemplate.CONFIG_PATH + ".enc", encryptedData)

            val stubJson = template.createEncryptedStubJson(config)
            val stubData = stubJson.toByteArray(Charsets.UTF_8)
            writeConfigBytes(zipOut, ApkTemplate.CONFIG_PATH, stubData)
            AppLogger.d("ApkBuilder", "Config file encrypted (minimal stub, no sensitive data)")
        } else {

            val configJson = template.createConfigJson(config)
            val data = configJson.toByteArray(Charsets.UTF_8)
            writeConfigBytes(zipOut, ApkTemplate.CONFIG_PATH, data)
        }
    }

    private fun writeConfigBytes(zipOut: ZipOutputStream, name: String, data: ByteArray) {
        if (ZipUtils.configBytesShouldBeStored(data.size)) {
            ZipUtils.writeEntryStoredSimple(zipOut, name, data)
        } else {
            writeEntryDeflated(zipOut, name, data)
        }
    }

    private fun isOptimizableAsset(entryName: String): Boolean {
        val ext = entryName.substringAfterLast('.', "").lowercase()
        return ext in setOf("png", "jpg", "jpeg", "js", "css", "svg")
    }

    private fun runtimeAssetsRequiredFor(appType: String): List<String> = when (appType) {
        "PHP_APP", "WORDPRESS" -> listOf(com.webtoapp.core.php.PhpServerLaunch.ROUTER_ASSET)
        else -> emptyList()
    }

    private fun ensureRequiredRuntimeAssets(
        zipOut: ZipOutputStream,
        appType: String,
        templateEntries: Set<String>,
        logger: BuildLogger = logDirectory
    ) {
        val required = runtimeAssetsRequiredFor(appType)
        for (assetName in required) {
            val entryName = "assets/$assetName"
            if (entryName in templateEntries) {

                continue
            }
            try {
                val bytes = context.assets.open(assetName).use { it.readBytes() }
                writeEntryDeflated(zipOut, entryName, bytes)
                logger.log("Injected runtime asset from host APK (template missing): $entryName (${bytes.size} bytes)")
                AppLogger.i("ApkBuilder", "Runtime asset injected from host APK: $entryName (${bytes.size} bytes)")
            } catch (e: Exception) {
                logger.error("CRITICAL: required runtime asset missing in BOTH template AND host APK: $assetName", e)
                AppLogger.e("ApkBuilder", "Runtime asset injection FAILED: $assetName", e)
            }
        }
    }

    private fun isIconEntry(entryName: String): Boolean {

        if (ApkTemplate.ICON_PATHS.any { it.first == entryName } ||
            ApkTemplate.ROUND_ICON_PATHS.any { it.first == entryName }) {
            return true
        }

        val iconPatterns = listOf(
            "ic_launcher.png",
            "ic_launcher_round.png"

        )
        return iconPatterns.any { pattern ->
            entryName.endsWith(pattern) &&
            (entryName.contains("mipmap") || entryName.contains("drawable"))
        }
    }

    private fun isAdaptiveIconEntry(entryName: String): Boolean {

        if ((entryName.contains("drawable")) &&
            (entryName.contains("ic_launcher_foreground") || entryName.contains("ic_launcher_foreground_new")) &&
            (entryName.endsWith(".xml") || entryName.endsWith(".jpg") || entryName.endsWith(".png"))) {
            return true
        }
        return false
    }

    private fun isAdaptiveIconDefinition(entryName: String): Boolean {
        return entryName.startsWith("res/mipmap-anydpi") &&
            (entryName.contains("ic_launcher") || entryName.contains("ic_launcher_round")) &&
            entryName.endsWith(".xml")
    }

    private fun featureStackFingerprint(config: ApkConfig): String =
        FeatureStacks.enabledFor(config).joinToString(",") { id ->
            val sha = runCatching {
                context.assets.open("${FeatureStacks.ASSET_DIR}/$id.zip").use {
                    FeatureStackBundle.parse(it.readBytes()).sha256
                }
            }.getOrNull() ?: "missing"
            "$id:$sha"
        }.ifEmpty { "none" }

    internal fun permissionsForExport(config: ApkConfig): List<String> =
        buildRequiredPermissions(config)

    private fun buildRequiredPermissions(config: ApkConfig): List<String> {
        val needsNetwork = config.requiresNetworkPermissions()
        val permissions = ExportPermissionCatalog.manifestPermissions(
            packageName = config.packageName,
            permissions = config.runtimePermissions,
            defaults = PermissionFeatureDefaults(
                network = needsNetwork,
                mediaPlayback = config.enableMediaSession || config.backgroundMediaPlayback,
                specialUse = config.backgroundRunEnabled ||
                    config.notificationEnabled ||
                    config.floatingWindowEnabled,
                scheduledExactAlarm = config.scheduledStartEnabled,
                activationBiometric = config.activationEnabled
            ),
            downloadWithoutNotification = config.downloadEnabled
        )
        return if (!needsNetwork && config.engineType == "GECKOVIEW") {
            permissions + android.Manifest.permission.ACCESS_NETWORK_STATE
        } else {
            permissions
        }
    }

    private fun buildRequiredComponents(config: ApkConfig): Set<String> {
        val components = linkedSetOf(
            "com.webtoapp.WebToAppApplication",
            "com.webtoapp.ui.MainActivity",
            "com.webtoapp.ui.shell.ShellActivity",
            "androidx.core.content.FileProvider"
        )

        if (config.appType == "NODEJS_APP") {
            components += "com.webtoapp.core.nodejs.NodeService"
        }

        if (config.backgroundRunEnabled) {
            components += "com.webtoapp.core.background.BackgroundRunService"
        }

        if (config.notificationEnabled) {
            components += "com.webtoapp.core.notification.NotificationPollingService"
            components += "com.webtoapp.core.notification.NotificationWebSocketService"
            if (!com.webtoapp.BuildConfig.FDROID) {
                components += "com.webtoapp.core.notification.NotificationFcmService"
            }
        }

        if (config.enableNativeBridge && config.webViewBehavior.nativeBridgeNotificationScheduled) {
            components += "com.webtoapp.core.notification.BridgeAlarmReceiver"
        }

        if (config.floatingWindowEnabled) {
            components += "com.webtoapp.core.floatingwindow.FloatingWindowService"
        }

        if (config.enableMediaSession || config.backgroundMediaPlayback) {
            components += "com.webtoapp.core.webview.WebMediaPlaybackService"
        }

        if (config.bootStartEnabled || config.scheduledStartEnabled) {
            components += "com.webtoapp.core.autostart.BootReceiver"
        }

        if (config.scheduledStartEnabled) {
            components += "com.webtoapp.core.autostart.ScheduledStartReceiver"
        }

        if (config.appType in setOf("NODEJS_APP", "WORDPRESS", "PHP_APP", "PYTHON_APP", "GO_APP")) {
            components += "com.webtoapp.core.port.PortQueryReceiver"
            components += "com.webtoapp.core.port.PortReleaseReceiver"
        }

        if (config.engineType == "GECKOVIEW") {
            components += GECKOVIEW_RUNTIME_COMPONENTS
        }

        return components
    }

    private fun String.isLoopbackHttpUrl(): Boolean {
        val host = runCatching { java.net.URI(this).host }.getOrNull()?.lowercase() ?: return false
        return host == "127.0.0.1" || host == "localhost" || host == "::1"
    }

    private fun ApkConfig.requiresNetworkPermissions(): Boolean {
        if (appType != "HTML" && appType != "FRONTEND") return true
        if (!htmlUsesFileScheme) return true
        if ((targetUrl.startsWith("http://", ignoreCase = true) ||
                targetUrl.startsWith("https://", ignoreCase = true)) &&
            !targetUrl.isLoopbackHttpUrl()) return true
        if (announcementEnabled &&
            (announcementLink.startsWith("http://", ignoreCase = true) ||
                announcementLink.startsWith("https://", ignoreCase = true) ||
                announcementTriggerOnNoNetwork ||
                announcementTriggerIntervalMinutes > 0)) return true
        if (activationRemoteEnabled) return true
        if (translateEnabled) return true
        if (proxyMode != "NONE") return true
        if (dnsMode != "SYSTEM") return true
        if (tlsFingerprintEnabled || tlsFingerprintForceHttp3) return true
        if (pwaOfflineEnabled) return true
        if (enableCloudflareCompat && webViewBehavior.cloudflareCompatMode == "ALWAYS_ON") return true
        if (failoverEnabled && failoverUrls.isNotEmpty()) return true
        return false
    }

    fun installApk(apkFile: File): Boolean = ApkInstaller.install(context, apkFile)

    fun getBuiltApks(): List<File> {
        return outputDir.listFiles()?.filter { it.extension.equals("apk", ignoreCase = true) } ?: emptyList()
    }

    fun deleteApk(apkFile: File): Boolean {
        File(apkFile.parentFile, apkFile.nameWithoutExtension + ".build.json").delete()
        return apkFile.delete()
    }

    fun clearAll() {
        outputDir.listFiles()?.forEach { it.delete() }
        tempDir.listFiles()?.forEach { it.delete() }
    }

    fun getBuildLogs(): List<File> {
        return logDirectory.getAllLogFiles()
    }

    fun getLogDirectory(): String {
        val external = context.getExternalFilesDir(null)
        val dir = if (external != null) {
            val d = File(external, "build_logs")
            if (d.exists() || d.mkdirs()) d else File(context.filesDir, "build_logs")
        } else {
            File(context.filesDir, "build_logs")
        }
        dir.mkdirs()
        return dir.absolutePath
    }
}

enum class BuildStage(val label: String) {
    PREPARE("Preparing build"),
    RESOURCE_PREP("Preparing resources"),
    INPUT_PRECHECK("Checking build inputs"),
    TEMPLATE("Loading template APK"),
    MODIFY_APK("Modifying APK"),
    ARTIFACT_VERIFY("Verifying APK artifact"),
    SIGN("Signing APK"),
    VERIFY("Verifying APK"),
    ANALYZE_CLEANUP("Analyzing and cleaning up")
}

enum class BuildFailureCause {
    TEMPLATE_UNAVAILABLE,
    INPUT_PRECHECK_FAILED,
    UNSIGNED_OUTPUT_INVALID,
    ARTIFACT_VERIFICATION_FAILED,
    SIGNING_EXCEPTION,
    SIGNED_OUTPUT_INVALID,
    UNHANDLED_EXCEPTION
}

data class BuildDiagnostic(
    val stage: BuildStage,
    val cause: BuildFailureCause,
    val details: Map<String, Any?> = emptyMap()
)

sealed class BuildResult {
    data class Success(
        val apkFile: File,
        val logPath: String? = null,
        val analysisReport: ApkAnalyzer.AnalysisReport? = null,
        val incremental: Boolean = false,
        val buildMode: String = "FULL",
        val buildReason: String = "",
        val metadataPath: String? = null,
        val packageName: String? = null
    ) : BuildResult()
    data class Error(
        val message: String,
        val logPath: String? = null,
        val diagnostic: BuildDiagnostic? = null
    ) : BuildResult()
}
