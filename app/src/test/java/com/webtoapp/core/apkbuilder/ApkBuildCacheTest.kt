package com.webtoapp.core.apkbuilder

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ApkBuildCacheTest {

    @Test
    fun `content replaceable entries cover config and project assets`() {
        val cache = ApkBuildCache(RuntimeEnvironment.getApplication())
        assertThat(cache.isContentReplaceableEntry(ApkTemplate.CONFIG_PATH)).isTrue()
        assertThat(cache.isContentReplaceableEntry("assets/wta_adblock_compiled.txt")).isTrue()
        assertThat(cache.isContentReplaceableEntry("assets/wta_adblock_sites/key.txt")).isTrue()
        assertThat(cache.isContentReplaceableEntry("assets/html/index.html")).isTrue()
        assertThat(cache.isContentReplaceableEntry("assets/wta_web_metadata/frontend_app.bin")).isTrue()
        assertThat(cache.isContentReplaceableEntry("assets/nodejs_app/server.js")).isTrue()
        assertThat(cache.isContentReplaceableEntry("assets/splash_media.png")).isTrue()
        assertThat(cache.isContentReplaceableEntry("assets/wta_custom_ca/1.cer")).isTrue()
        assertThat(cache.isContentReplaceableEntry("assets/statusbar_background_dark.png")).isTrue()
        assertThat(cache.isContentReplaceableEntry("assets/announcement_icon.png")).isTrue()
        assertThat(cache.isContentReplaceableEntry("assets/python/arm64-v8a/python3")).isTrue()
        assertThat(cache.isContentReplaceableEntry("assets/python_runtime/lib/os.py")).isTrue()
        assertThat(cache.isContentReplaceableEntry("assets/extensions/ext/popup.html")).isTrue()
        assertThat(cache.isContentReplaceableEntry("AndroidManifest.xml")).isFalse()
        assertThat(cache.isContentReplaceableEntry("resources.arsc")).isFalse()
        assertThat(cache.isContentReplaceableEntry("lib/arm64-v8a/libnode.so")).isFalse()
    }

    @Test
    fun `manifest and perf fingerprint changes force different identity fingerprints`() {
        val context = RuntimeEnvironment.getApplication()
        val cache = ApkBuildCache(context)

        val webApp = com.webtoapp.data.model.WebApp(
            id = 55,
            name = "OverlayApp",
            url = "https://example.com"
        )
        val template = File(context.cacheDir, "shell_overlay.apk").apply {
            writeBytes(ByteArray(16) { 3 })
        }
        val config = ApkConfig(
            meta = MetaBlock(
                appName = "OverlayApp",
                packageName = "com.demo.overlay",
                targetUrl = "https://example.com",
                versionCode = 1,
                versionName = "1.0",
                appType = "WEB"
            )
        )

        fun planWith(manifest: String?, perf: String?, rules: Map<String, ByteArray> = emptyMap()) = cache.plan(
            compiledAdBlock = rules,
            webApp = webApp,
            packageName = "com.demo.overlay",
            config = config,
            templateApk = template,
            encryptionEnabled = false,
            abiFilters = emptyList(),
            projectDirs = emptyList(),
            mediaContentPath = null,
            splashMediaPath = null,
            bgmPlaylistPaths = emptyList(),
            htmlFiles = emptyList(),
            galleryItems = emptyList(),
            errorPageMediaPath = null,
            forceFullRebuild = false,
            manifestFingerprint = manifest,
            perfFingerprint = perf
        )

        val base = planWith(null, null)
        val first = planWith(null, null, mapOf("wta_adblock_sites/key.txt" to byteArrayOf(1)))
        val updated = planWith(null, null, mapOf("wta_adblock_sites/key.txt" to byteArrayOf(2)))
        assertThat(first.contentFingerprint).isNotEqualTo(updated.contentFingerprint)
        assertThat(first.contentFingerprint).isNotEqualTo(base.contentFingerprint)
        assertThat(first.identityFingerprint).isEqualTo(updated.identityFingerprint)
        val withSched = planWith("android.permission.SCHEDULE_EXACT_ALARM|ScheduledStartReceiver", null)
        assertThat(withSched.identityFingerprint).isNotEqualTo(base.identityFingerprint)

        val withPerf = planWith(null, "opt=true|cfg=PerformanceConfig(minify=true)")
        assertThat(withPerf.identityFingerprint).isNotEqualTo(base.identityFingerprint)
        assertThat(withPerf.identityFingerprint).isNotEqualTo(withSched.identityFingerprint)
    }

    @Test
    fun `icon background and original mode change the identity fingerprint`() {
        val context = RuntimeEnvironment.getApplication()
        val cache = ApkBuildCache(context)
        val template = File(context.cacheDir, "shell_icon_bg.apk").apply {
            writeBytes(ByteArray(16) { 4 })
        }
        val config = ApkConfig(
            meta = MetaBlock(
                appName = "IconBg",
                packageName = "com.demo.iconbg",
                targetUrl = "https://example.com",
                versionCode = 1,
                versionName = "1.0",
                appType = "WEB"
            )
        )

        fun planFor(color: String?, preserveIconShape: Boolean = false, generated: String? = null) = cache.plan(
            webApp = com.webtoapp.data.model.WebApp(
                id = 56,
                name = "IconBg",
                url = "https://example.com",
                apkExportConfig = com.webtoapp.data.model.ApkExportConfig(
                    iconBackgroundColor = color,
                    preserveIconShape = preserveIconShape
                )
            ),
            packageName = "com.demo.iconbg",
            config = config,
            templateApk = template,
            encryptionEnabled = false,
            abiFilters = emptyList(),
            projectDirs = emptyList(),
            mediaContentPath = null,
            splashMediaPath = null,
            bgmPlaylistPaths = emptyList(),
            htmlFiles = emptyList(),
            galleryItems = emptyList(),
            errorPageMediaPath = null,
            forceFullRebuild = false,
            generatedIconFingerprint = generated
        )

        val icon = LauncherMonogram("I", 1, 2)
        val themed = planFor(null, generated = icon.fingerprint).identityFingerprint
        assertThat(themed).isNotEqualTo(planFor(null).identityFingerprint)
        assertThat(themed).isEqualTo(planFor(null, generated = icon.copy().fingerprint).identityFingerprint)
        assertThat(themed).isNotEqualTo(planFor(null, generated = icon.copy(background = 3).fingerprint).identityFingerprint)
        assertThat(themed).isNotEqualTo(planFor(null, generated = icon.copy(foreground = 3).fingerprint).identityFingerprint)
        assertThat(planFor("#FFFFFF").identityFingerprint)
            .isNotEqualTo(planFor(null).identityFingerprint)
        assertThat(planFor("#000000").identityFingerprint)
            .isNotEqualTo(planFor("#FFFFFF").identityFingerprint)
        assertThat(planFor(null, preserveIconShape = true).identityFingerprint)
            .isNotEqualTo(planFor(null).identityFingerprint)
    }

    @Test
    fun `SAEP toggle forces full rebuild both ways while unchanged policy reuses cache`() {
        val context = RuntimeEnvironment.getApplication()
        val cache = ApkBuildCache(context)
        val app = com.webtoapp.data.model.WebApp(id = 98765, name = "SAEP", url = "https://example.com")
        val config = ApkConfig(meta = MetaBlock(
            appName = "SAEP", packageName = "org.example.saep", targetUrl = app.url,
            versionCode = 1, versionName = "1.0", appType = "WEB"
        ))
        val template = File(context.cacheDir, "saep-template.apk").apply { writeBytes(byteArrayOf(1, 2)) }
        val unsigned = File(context.cacheDir, "saep-unsigned.apk").apply { writeBytes(byteArrayOf(3, 4)) }
        fun plan(enabled: Boolean) = cache.plan(
            webApp = app.copy(apkExportConfig = com.webtoapp.data.model.ApkExportConfig(saepEnabled = enabled)),
            packageName = config.packageName, config = config, templateApk = template,
            encryptionEnabled = false, abiFilters = emptyList(), projectDirs = emptyList(),
            mediaContentPath = null, splashMediaPath = null, bgmPlaylistPaths = emptyList(),
            htmlFiles = emptyList(), galleryItems = emptyList(), errorPageMediaPath = null,
            forceFullRebuild = false
        )
        fun save(plan: IncrementalPlan) = cache.saveUnsigned(
            app, config.packageName, unsigned, plan.identityFingerprint,
            plan.contentFingerprint, plan.shellTemplateId
        )
        cache.clear(app, config.packageName)
        try {
            save(plan(false))
            assertThat(plan(false).mode).isEqualTo(IncrementalBuildMode.REUSE_UNSIGNED)
            val enabled = plan(true)
            assertThat(enabled.mode).isEqualTo(IncrementalBuildMode.FULL)
            assertThat(enabled.reason).isEqualTo("identityChanged")
            save(enabled)
            assertThat(plan(true).mode).isEqualTo(IncrementalBuildMode.REUSE_UNSIGNED)
            assertThat(plan(false).mode).isEqualTo(IncrementalBuildMode.FULL)
            assertThat(cache.isContentReplaceableEntry("res/a.json")).isFalse()
        } finally {
            cache.clear(app, config.packageName)
        }
    }

    @Test
    fun `save and load unsigned enables reuse plan`() {
        val context = RuntimeEnvironment.getApplication()
        val cache = ApkBuildCache(context)
        cache.clearAll()

        val webApp = com.webtoapp.data.model.WebApp(
            id = 42,
            name = "Demo",
            url = "https://example.com"
        )
        val unsigned = File(context.cacheDir, "demo_unsigned.apk").apply {
            writeBytes(ByteArray(64) { 1 })
        }
        cache.saveUnsigned(
            webApp = webApp,
            packageName = "com.demo.app",
            unsignedApk = unsigned,
            identityFingerprint = "id1",
            contentFingerprint = "c1",
            shellTemplateId = "shell1"
        )

        val template = File(context.cacheDir, "template.apk").apply {
            writeBytes(ByteArray(32) { 2 })
        }
        val config = ApkConfig(
            meta = MetaBlock(
                appName = "Demo",
                packageName = "com.demo.app",
                targetUrl = "https://example.com",
                versionCode = 1,
                versionName = "1.0",
                appType = "WEB"
            )
        )

        val keyDir = File(context.filesDir, "apk_build_cache/app_42")
        assertThat(File(keyDir, "base_unsigned.apk").isFile).isTrue()
        assertThat(File(keyDir, "meta.json").isFile).isTrue()
        assertThat(File(keyDir, "meta.json").readText()).contains("id1")
        assertThat(File(keyDir, "meta.json").readText()).contains("c1")

        cache.clear(webApp, "com.demo.app")
        assertThat(keyDir.exists()).isFalse()
    }

    @Test
    fun `shell template id tracks content rather than mtime or size`() {
        val cache = ApkBuildCache(RuntimeEnvironment.getApplication())
        val file = File(RuntimeEnvironment.getApplication().cacheDir, "t.apk")
        file.writeBytes(byteArrayOf(1, 2, 3, 4))
        val initial = cache.shellTemplateId(file)

        file.setLastModified(file.lastModified() + 60_000L)
        assertThat(cache.shellTemplateId(file)).isEqualTo(initial)

        file.writeBytes(byteArrayOf(4, 3, 2, 1))
        assertThat(cache.shellTemplateId(file)).isNotEqualTo(initial)
    }

    @Test
    fun `plan reuses unsigned when fingerprints match`() {
        val context = RuntimeEnvironment.getApplication()
        val cache = ApkBuildCache(context)
        cache.clearAll()

        val webApp = com.webtoapp.data.model.WebApp(
            id = 7,
            name = "Reuse",
            url = "https://example.com"
        )
        val template = File(context.cacheDir, "shell_template.apk").apply {
            writeBytes(ByteArray(48) { 3 })
        }
        val config = ApkConfig(
            meta = MetaBlock(
                appName = "Reuse",
                packageName = "com.demo.reuse",
                targetUrl = "https://example.com",
                versionCode = 1,
                versionName = "1.0",
                appType = "WEB"
            )
        )
        val plan1 = cache.plan(
            webApp = webApp,
            packageName = "com.demo.reuse",
            config = config,
            templateApk = template,
            encryptionEnabled = false,
            abiFilters = emptyList(),
            projectDirs = emptyList(),
            mediaContentPath = null,
            splashMediaPath = null,
            bgmPlaylistPaths = emptyList(),
            htmlFiles = emptyList(),
            galleryItems = emptyList(),
            errorPageMediaPath = null,
            forceFullRebuild = false
        )
        assertThat(plan1.mode).isEqualTo(IncrementalBuildMode.FULL)
        assertThat(plan1.reason).isEqualTo("cacheMiss")

        val unsigned = File(context.cacheDir, "reuse_unsigned.apk").apply {
            writeBytes(ByteArray(128) { 9 })
        }
        cache.saveUnsigned(
            webApp = webApp,
            packageName = "com.demo.reuse",
            unsignedApk = unsigned,
            identityFingerprint = plan1.identityFingerprint,
            contentFingerprint = plan1.contentFingerprint,
            shellTemplateId = plan1.shellTemplateId
        )

        template.setLastModified(template.lastModified() + 120_000L)
        val plan2 = cache.plan(
            webApp = webApp,
            packageName = "com.demo.reuse",
            config = config,
            templateApk = template,
            encryptionEnabled = false,
            abiFilters = emptyList(),
            projectDirs = emptyList(),
            mediaContentPath = null,
            splashMediaPath = null,
            bgmPlaylistPaths = emptyList(),
            htmlFiles = emptyList(),
            galleryItems = emptyList(),
            errorPageMediaPath = null,
            forceFullRebuild = false
        )
        assertThat(plan2.mode).isEqualTo(IncrementalBuildMode.REUSE_UNSIGNED)
        assertThat(plan2.reason).isEqualTo("identityAndContentMatch")
    }

    @Test
    fun `native libs fingerprint change forces full rebuild instead of reuse`() {
        val context = RuntimeEnvironment.getApplication()
        val cache = ApkBuildCache(context)
        cache.clearAll()

        val webApp = com.webtoapp.data.model.WebApp(
            id = 11,
            name = "NodeApp",
            url = "nodejs://localhost"
        )
        val template = File(context.cacheDir, "shell_template_node.apk").apply {
            writeBytes(ByteArray(48) { 5 })
        }
        val config = ApkConfig(
            meta = MetaBlock(
                appName = "NodeApp",
                packageName = "com.demo.node",
                targetUrl = "nodejs://localhost",
                versionCode = 1,
                versionName = "1.0",
                appType = "NODEJS_APP"
            )
        )

        fun planWith(nativeLibs: String?) = cache.plan(
            webApp = webApp,
            packageName = "com.demo.node",
            config = config,
            templateApk = template,
            encryptionEnabled = false,
            abiFilters = listOf("arm64-v8a"),
            projectDirs = emptyList(),
            mediaContentPath = null,
            splashMediaPath = null,
            bgmPlaylistPaths = emptyList(),
            htmlFiles = emptyList(),
            galleryItems = emptyList(),
            errorPageMediaPath = null,
            nativeLibsFingerprint = nativeLibs,
            forceFullRebuild = false
        )

        val plan1 = planWith("sha256=oldlibnode,size=1,aligned16k=false")
        assertThat(plan1.mode).isEqualTo(IncrementalBuildMode.FULL)

        val unsigned = File(context.cacheDir, "node_unsigned.apk").apply {
            writeBytes(ByteArray(128) { 9 })
        }
        cache.saveUnsigned(
            webApp = webApp,
            packageName = "com.demo.node",
            unsignedApk = unsigned,
            identityFingerprint = plan1.identityFingerprint,
            contentFingerprint = plan1.contentFingerprint,
            shellTemplateId = plan1.shellTemplateId
        )

        val plan2 = planWith("sha256=newlibnode,size=2,aligned16k=true")
        assertThat(plan2.mode).isEqualTo(IncrementalBuildMode.FULL)
        assertThat(plan2.identityFingerprint).isNotEqualTo(plan1.identityFingerprint)
    }

    @Test
    fun `native libs fingerprint null and non-null produce different identity fingerprints`() {
        val context = RuntimeEnvironment.getApplication()
        val cache = ApkBuildCache(context)

        val webApp = com.webtoapp.data.model.WebApp(
            id = 12,
            name = "NodeApp2",
            url = "nodejs://localhost"
        )
        val template = File(context.cacheDir, "shell_t2.apk").apply {
            writeBytes(ByteArray(16) { 7 })
        }
        val config = ApkConfig(
            meta = MetaBlock(
                appName = "NodeApp2",
                packageName = "com.demo.node2",
                targetUrl = "nodejs://localhost",
                versionCode = 1,
                versionName = "1.0",
                appType = "NODEJS_APP"
            )
        )

        val nullPlan = cache.plan(
            webApp = webApp,
            packageName = "com.demo.node2",
            config = config,
            templateApk = template,
            encryptionEnabled = false,
            abiFilters = emptyList(),
            projectDirs = emptyList(),
            mediaContentPath = null,
            splashMediaPath = null,
            bgmPlaylistPaths = emptyList(),
            htmlFiles = emptyList(),
            galleryItems = emptyList(),
            errorPageMediaPath = null,
            nativeLibsFingerprint = null,
            forceFullRebuild = false
        )
        val withLibsPlan = cache.plan(
            webApp = webApp,
            packageName = "com.demo.node2",
            config = config,
            templateApk = template,
            encryptionEnabled = false,
            abiFilters = emptyList(),
            projectDirs = emptyList(),
            mediaContentPath = null,
            splashMediaPath = null,
            bgmPlaylistPaths = emptyList(),
            htmlFiles = emptyList(),
            galleryItems = emptyList(),
            errorPageMediaPath = null,
            nativeLibsFingerprint = "sha256=abc,size=100,aligned16k=true",
            forceFullRebuild = false
        )
        assertThat(nullPlan.identityFingerprint).isNotEqualTo(withLibsPlan.identityFingerprint)
    }

    @Test
    fun `targetSdk override change forces full rebuild instead of reuse`() {
        val context = RuntimeEnvironment.getApplication()
        val cache = ApkBuildCache(context)
        cache.clearAll()

        val webApp = com.webtoapp.data.model.WebApp(
            id = 33,
            name = "WebRaised",
            url = "https://example.com"
        )
        val template = File(context.cacheDir, "shell_tsdk.apk").apply {
            writeBytes(ByteArray(16) { 9 })
        }

        fun configWith(targetSdkOverride: Int?) = ApkConfig(
            meta = MetaBlock(
                appName = "WebRaised",
                packageName = "com.demo.webraised",
                targetUrl = "https://example.com",
                versionCode = 1,
                versionName = "1.0",
                appType = "WEB",
                targetSdkOverride = targetSdkOverride
            )
        )

        val defaultPlan = cache.plan(
            webApp = webApp,
            packageName = "com.demo.webraised",
            config = configWith(null),
            templateApk = template,
            encryptionEnabled = false,
            abiFilters = emptyList(),
            projectDirs = emptyList(),
            mediaContentPath = null,
            splashMediaPath = null,
            bgmPlaylistPaths = emptyList(),
            htmlFiles = emptyList(),
            galleryItems = emptyList(),
            errorPageMediaPath = null,
            nativeLibsFingerprint = null,
            forceFullRebuild = false
        )
        val raisedPlan = cache.plan(
            webApp = webApp,
            packageName = "com.demo.webraised",
            config = configWith(34),
            templateApk = template,
            encryptionEnabled = false,
            abiFilters = emptyList(),
            projectDirs = emptyList(),
            mediaContentPath = null,
            splashMediaPath = null,
            bgmPlaylistPaths = emptyList(),
            htmlFiles = emptyList(),
            galleryItems = emptyList(),
            errorPageMediaPath = null,
            nativeLibsFingerprint = null,
            forceFullRebuild = false
        )
        assertThat(raisedPlan.identityFingerprint).isNotEqualTo(defaultPlan.identityFingerprint)
    }

    @Test
    fun `minSdk override change forces full rebuild instead of reuse`() {
        val context = RuntimeEnvironment.getApplication()
        val cache = ApkBuildCache(context)
        cache.clearAll()

        val webApp = com.webtoapp.data.model.WebApp(
            id = 34,
            name = "WebMinRaised",
            url = "https://example.com"
        )
        val template = File(context.cacheDir, "shell_msdk.apk").apply {
            writeBytes(ByteArray(16) { 9 })
        }

        fun configWith(minSdkOverride: Int?) = ApkConfig(
            meta = MetaBlock(
                appName = "WebMinRaised",
                packageName = "com.demo.webminraised",
                targetUrl = "https://example.com",
                versionCode = 1,
                versionName = "1.0",
                appType = "WEB",
                minSdkOverride = minSdkOverride
            )
        )

        val defaultPlan = cache.plan(
            webApp = webApp,
            packageName = "com.demo.webminraised",
            config = configWith(null),
            templateApk = template,
            encryptionEnabled = false,
            abiFilters = emptyList(),
            projectDirs = emptyList(),
            mediaContentPath = null,
            splashMediaPath = null,
            bgmPlaylistPaths = emptyList(),
            htmlFiles = emptyList(),
            galleryItems = emptyList(),
            errorPageMediaPath = null,
            nativeLibsFingerprint = null,
            forceFullRebuild = false
        )
        val raisedPlan = cache.plan(
            webApp = webApp,
            packageName = "com.demo.webminraised",
            config = configWith(26),
            templateApk = template,
            encryptionEnabled = false,
            abiFilters = emptyList(),
            projectDirs = emptyList(),
            mediaContentPath = null,
            splashMediaPath = null,
            bgmPlaylistPaths = emptyList(),
            htmlFiles = emptyList(),
            galleryItems = emptyList(),
            errorPageMediaPath = null,
            nativeLibsFingerprint = null,
            forceFullRebuild = false
        )
        assertThat(raisedPlan.identityFingerprint).isNotEqualTo(defaultPlan.identityFingerprint)
    }

    @Test
    fun `host versionCode change forces full rebuild instead of reuse`() {
        val context = RuntimeEnvironment.getApplication()
        val cache = ApkBuildCache(context)
        cache.clearAll()

        val webApp = com.webtoapp.data.model.WebApp(
            id = 21,
            name = "HostVcApp",
            url = "https://example.com"
        )
        val template = File(context.cacheDir, "shell_hostvc.apk").apply {
            writeBytes(ByteArray(16) { 9 })
        }
        val config = ApkConfig(
            meta = MetaBlock(
                appName = "HostVcApp",
                packageName = "com.demo.hostvc",
                targetUrl = "https://example.com",
                versionCode = 1,
                versionName = "1.0",
                appType = "WEB"
            )
        )

        val plan1 = cache.plan(
            webApp = webApp,
            packageName = "com.demo.hostvc",
            config = config,
            templateApk = template,
            encryptionEnabled = false,
            abiFilters = emptyList(),
            projectDirs = emptyList(),
            mediaContentPath = null,
            splashMediaPath = null,
            bgmPlaylistPaths = emptyList(),
            htmlFiles = emptyList(),
            galleryItems = emptyList(),
            errorPageMediaPath = null,
            hostVersionCode = 50,
            forceFullRebuild = false
        )
        assertThat(plan1.mode).isEqualTo(IncrementalBuildMode.FULL)

        val unsigned = File(context.cacheDir, "hostvc_unsigned.apk").apply {
            writeBytes(ByteArray(64) { 1 })
        }
        cache.saveUnsigned(
            webApp = webApp,
            packageName = "com.demo.hostvc",
            unsignedApk = unsigned,
            identityFingerprint = plan1.identityFingerprint,
            contentFingerprint = plan1.contentFingerprint,
            shellTemplateId = plan1.shellTemplateId
        )

        val plan2 = cache.plan(
            webApp = webApp,
            packageName = "com.demo.hostvc",
            config = config,
            templateApk = template,
            encryptionEnabled = false,
            abiFilters = emptyList(),
            projectDirs = emptyList(),
            mediaContentPath = null,
            splashMediaPath = null,
            bgmPlaylistPaths = emptyList(),
            htmlFiles = emptyList(),
            galleryItems = emptyList(),
            errorPageMediaPath = null,
            hostVersionCode = 51,
            forceFullRebuild = false
        )
        assertThat(plan2.mode).isEqualTo(IncrementalBuildMode.FULL)
        assertThat(plan2.identityFingerprint).isNotEqualTo(plan1.identityFingerprint)
    }

    @Test
    fun `bgm cover lyrics and announcement icon changes invalidate cached content`() {
        val context = RuntimeEnvironment.getApplication()
        val cache = ApkBuildCache(context)
        cache.clearAll()

        val webApp = com.webtoapp.data.model.WebApp(
            id = 77,
            name = "BgmApp",
            url = "https://example.com"
        )
        val template = File(context.cacheDir, "shell_bgm.apk").apply {
            writeBytes(ByteArray(16) { 6 })
        }
        val config = ApkConfig(
            meta = MetaBlock(
                appName = "BgmApp",
                packageName = "com.demo.bgm",
                targetUrl = "https://example.com",
                versionCode = 1,
                versionName = "1.0",
                appType = "WEB"
            )
        )
        val bgm = File(context.cacheDir, "bgm_track.mp3").apply { writeBytes(ByteArray(32) { 1 }) }
        val cover = File(context.cacheDir, "bgm_cover.png").apply { writeBytes(ByteArray(16) { 2 }) }
        val icon = File(context.cacheDir, "announcement_icon.png").apply { writeBytes(ByteArray(16) { 3 }) }
        val lrc = com.webtoapp.data.model.LrcData(
            lines = listOf(com.webtoapp.data.model.LrcLine(0L, 1000L, "hello"))
        )

        fun planWith(
            covers: List<String?>,
            lrcs: List<com.webtoapp.data.model.LrcData?>,
            announcementIcon: String?
        ) = cache.plan(
            webApp = webApp,
            packageName = "com.demo.bgm",
            config = config,
            templateApk = template,
            encryptionEnabled = false,
            abiFilters = emptyList(),
            projectDirs = emptyList(),
            mediaContentPath = null,
            splashMediaPath = null,
            bgmPlaylistPaths = listOf(bgm.absolutePath),
            bgmCoverPaths = covers,
            bgmLrcDataList = lrcs,
            announcementIconPath = announcementIcon,
            htmlFiles = emptyList(),
            galleryItems = emptyList(),
            errorPageMediaPath = null,
            forceFullRebuild = false
        )

        val base = planWith(listOf(cover.absolutePath), listOf(lrc), icon.absolutePath)
        assertThat(base.mode).isEqualTo(IncrementalBuildMode.FULL)
        val unsigned = File(context.cacheDir, "bgm_unsigned.apk").apply { writeBytes(ByteArray(64) { 9 }) }
        cache.saveUnsigned(
            webApp = webApp,
            packageName = "com.demo.bgm",
            unsignedApk = unsigned,
            identityFingerprint = base.identityFingerprint,
            contentFingerprint = base.contentFingerprint,
            shellTemplateId = base.shellTemplateId
        )
        assertThat(
            planWith(listOf(cover.absolutePath), listOf(lrc), icon.absolutePath).mode
        ).isEqualTo(IncrementalBuildMode.REUSE_UNSIGNED)

        cover.writeBytes(ByteArray(16) { 4 })
        assertThat(
            planWith(listOf(cover.absolutePath), listOf(lrc), icon.absolutePath).mode
        ).isEqualTo(IncrementalBuildMode.CONTENT_OVERLAY)

        val editedLrc = lrc.copy(
            lines = listOf(com.webtoapp.data.model.LrcLine(0L, 1000L, "hello world"))
        )
        assertThat(
            planWith(listOf(cover.absolutePath), listOf(editedLrc), icon.absolutePath).mode
        ).isEqualTo(IncrementalBuildMode.CONTENT_OVERLAY)

        icon.writeBytes(ByteArray(16) { 5 })
        assertThat(
            planWith(listOf(cover.absolutePath), listOf(editedLrc), icon.absolutePath).mode
        ).isEqualTo(IncrementalBuildMode.CONTENT_OVERLAY)

        cache.clear(webApp, "com.demo.bgm")
    }
}
