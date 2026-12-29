package com.webtoapp.core.desktopbuilder

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.webtoapp.core.apkbuilder.ApkTemplate
import android.system.Os
import com.webtoapp.core.apkbuilder.BuildFileDigests
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.script.UserScriptStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipInputStream

internal enum class DesktopTarget(val archive: String, val cpu: Int, val platform: String, val architecture: String) {
    MACOS_ARM64("macos.zip", 0x0100000c, "macOS", "ARM64"),
    WINDOWS_X64("windows.zip", 0x8664, "Windows", "x64"),
    LINUX_X64("linux.tar.gz", 62, "Linux", "x64")
}

internal data class DesktopTemplate(val target: DesktopTarget, val binary: File, val sha256: String, val serverRuntime: Boolean = false, val engine: DesktopEnginePack? = null, val browser: DesktopEnginePack? = null)

internal fun Bitmap.desktopPng(): ByteArray = ByteArrayOutputStream().use {
    check(compress(Bitmap.CompressFormat.PNG, 100, it))
    it.toByteArray()
}

internal class DesktopBuilder(private val context: Context, private val progress: (String) -> Unit = {}) {
    private fun desktopIcon(project: DesktopProject, bitmap: Bitmap): Bitmap {
        if (project.app.iconPath.isNullOrBlank()) return Bitmap.createScaledBitmap(bitmap, 256, 256, true)
        val options = project.app.apkExportConfig
        val preserve = options?.preserveIconShape == true
        val result = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (!preserve) {
            paint.color = ApkTemplate.parseIconBackgroundColor(options?.iconBackgroundColor)
                ?: ApkTemplate.deriveLauncherBackgroundColor(bitmap)
            canvas.drawRoundRect(0f, 0f, 256f, 256f, 54f, 54f, paint)
            paint.alpha = 255
        }
        val scale = (if (preserve) 256f else 196f) / maxOf(bitmap.width, bitmap.height)
        val w = bitmap.width * scale / 2
        val h = bitmap.height * scale / 2
        canvas.drawBitmap(bitmap, null, RectF(128f - w, 128f - h, 128f + w, 128f + h), paint)
        return result
    }

    suspend fun export(
        mapped: DesktopProject,
        icon: Bitmap,
        template: DesktopTemplate,
        output: File
    ): File = withContext(Dispatchers.IO) {
        val target = template.target
        require(template.serverRuntime || !(mapped.systemFiles || mapped.google || mapped.notifications.native)) {
            Strings.desktopServerTemplateRequired
        }
        require(mapped.engine == null || template.serverRuntime && template.engine?.let { it.kind == mapped.engine && it.target == target } == true) { Strings.desktopServerTemplateRequired }
        mapped.problem()?.let { throw IllegalArgumentException(it) }
        val name = mapped.name
        val mac = target == DesktopTarget.MACOS_ARM64
        val work = File(context.cacheDir, "desktop-${UUID.randomUUID()}")
        val bundle = File(work, if (mac) "$name.app" else name)
        val runtime = File(bundle, if (mac) "Contents/Resources/runtime" else "runtime")
        val executable = File(bundle, when (target) {
            DesktopTarget.MACOS_ARM64 -> "Contents/MacOS/WebToApp"
            DesktopTarget.WINDOWS_X64 -> "$name.exe"
            DesktopTarget.LINUX_X64 -> name
        })
        val archive = File(output, target.archive)
        require(output.isDirectory || output.mkdirs())
        val pending = File.createTempFile("desktop-", ".part", output)
        try {
            check(runtime.mkdirs())
            require(template.binary.isFile)
            val launcher = if (target == DesktopTarget.WINDOWS_X64) File.createTempFile("launcher-", ".tmp", work) else executable
            template.binary.copyTo(launcher, overwrite = target == DesktopTarget.WINDOWS_X64)
            require(BuildFileDigests().hash(launcher) == template.sha256) { Strings.desktopCorrupt }
            if (target == DesktopTarget.WINDOWS_X64) installWindows(launcher, executable)
            check(executable.setExecutable(true, false))
            val scaled = desktopIcon(mapped, icon)
            try {
                File(runtime, "icon.png").writeBytes(scaled.desktopPng())
                writeProject(mapped, runtime, template, work)
                when (target) {
                    DesktopTarget.MACOS_ARM64 -> {
                        executable.inputStream().buffered().use {
                            require(it.littleInt() == 0xfeedfacf.toInt() && it.littleInt() == target.cpu)
                        }
                        MacOsSigner.seal(bundle, mapped, scaled)
                    }
                    DesktopTarget.WINDOWS_X64 -> WindowsIcon.replace(executable, scaled)
                    DesktopTarget.LINUX_X64 -> executable.inputStream().buffered().use {
                        require(it.littleInt() == 0x464c457f && it.read() == 2 && it.read() == 1)
                        require(it.skip(12) == 12L && it.read() == target.cpu && it.read() == 0)
                    }
                }
            } finally {
                if (scaled !== icon) scaled.recycle()
            }
            archive(bundle, executable, pending, target)
            currentCoroutineContext().ensureActive()
            Os.rename(pending.absolutePath, archive.absolutePath)
            archive
        } finally {
            pending.delete()
            work.deleteRecursively()
        }
    }

    private fun installWindows(launcher: File, executable: File) {
        val signature = launcher.inputStream().use { it.littleInt() }
        if ((signature and 0xffff) == 0x5a4d) {
            check(launcher.renameTo(executable)) { Strings.desktopCacheError }
            return
        }
        require(signature == 0x04034b50) { Strings.desktopCorrupt }
        val pending = mutableSetOf("launcher.exe", "WebView2Loader.dll", "libunwind.dll", "LICENSE-LLVM.txt")
        ZipInputStream(launcher.inputStream().buffered()).use { input ->
            while (true) {
                val entry = input.nextEntry ?: break
                require(pending.remove(entry.name) && entry.method == java.util.zip.ZipEntry.STORED) { Strings.desktopCorrupt }
                val file = if (entry.name == "launcher.exe") executable else File(executable.parentFile, entry.name)
                file.outputStream().buffered().use { output ->
                    require(input.copyTo(output) == entry.size) { Strings.desktopCorrupt }
                }
            }
        }
        require(pending.isEmpty()) { Strings.desktopCorrupt }
    }

    private fun java.io.InputStream.littleInt(): Int {
        var value = 0
        repeat(4) { byte ->
            val part = read()
            require(part >= 0)
            value = value or (part shl (byte * 8))
        }
        return value
    }

    private suspend fun writeProject(project: DesktopProject, runtime: File, template: DesktopTemplate, work: File) {
        val protection = if (project.locked) DesktopProtection(project) else null
        val config = project.config { code ->
            if (!UserScriptStorage.isFileReference(code)) return@config code
            val fileName = code.removePrefix(UserScriptStorage.FILE_REF_PREFIX).trim()
            val message = "${Strings.userScripts} · ${Strings.readFileFailed}"
            require(fileName.matches(Regex("script_${project.app.id}_[0-9a-f]+[.]js"))) { message }
            UserScriptStorage.loadScriptCode(context, code).also { require(it.isNotBlank()) { message } }
        }
        if (!template.serverRuntime) config.put("antiCapture", false)
        val page = config.getJSONObject("page")
        if (template.serverRuntime) {
            if (!project.godot) {
                if (project.systemFiles) page.optJSONObject("desktop")?.optJSONObject("inbox")?.put("system", true)
                project.notifications.problem()?.let { error(it) }
                config.put("push", project.notifications.payload())
                page.optJSONObject("desktop")?.optJSONObject("smart")?.apply {
                    put("native", true)
                    if (!project.locked && optBoolean("background") &&
                        (project.notifications.native || project.url?.isHttps == true && !project.freshSession)) {
                        put("scheduledSource", project.notifications.native)
                        put("schedule", org.json.JSONArray(listOf(Strings.smartBackground, Strings.smartSchedule,
                            Strings.enable, Strings.disable, Strings.cancel, Strings.failed, Strings.smartLiveConsent, Strings.smartPushConsent,
                            Strings.smartWebConsent, Strings.smartLocalReceiver)))
                    }
                }
                if (project.google) {
                    require(project.inputs.validGoogle()) { Strings.desktopGoogleId }
                    config.put("google",org.json.JSONObject().put("id",project.inputs.googleId)
                        .put("secret",project.inputs.googleSecret).put("complete",Strings.desktopReturnApp))
                    page.getJSONObject("desktop").getJSONObject("bridge").put("googleSignIn",true)
                }
            }
            val settings = project.app.apkExportConfig
            if (settings?.deepLinkEnabled == true && project.url != null && project.remote?.deliverUrl != true) {
                config.put("linkHosts", org.json.JSONArray(settings.customDeepLinkHosts.mapNotNull {
                    com.webtoapp.data.model.CleartextPolicy.normalizeHost(it.trim())
                }.distinct()))
            }
            val documents = settings?.appDocuments?.effective(project.app.appType.name)
            config.put("diagnostics", settings?.loggingEnabled == true)
            if (documents != null) config.put("documents", org.json.JSONObject()
                .put("shared", documents.shared).put("downloads", documents.downloads)
                .put("data", documents.runtimeData).put("logs", documents.logs).put("writable", documents.writable))
            val background = settings?.backgroundRunConfig
            val notice = background?.takeIf { settings?.backgroundRunEnabled == true && project.persistentNotification }
            page.put("power", org.json.JSONObject()
                .put("enabled", settings?.backgroundRunEnabled == true)
                .put("cpu", background?.keepCpuAwake != false)
                .put("title", notice?.notificationTitle)
                .put("body", notice?.notificationContent))
        }
        project.server?.let { service ->
            val pack = requireNotNull(template.engine) { Strings.desktopServerTemplateRequired }
            val extra = project.dependencyArchive?.let {
                val staging = File(work, "dependency-" + UUID.randomUUID())
                check(staging.mkdir()) { Strings.desktopCacheError }
                staging
            }
            val server = try {
                if (extra != null) DesktopArchive.extract(context, requireNotNull(project.dependencyArchive), template.target, extra)
                service.write(context, project, runtime, protection, pack, extra, progress)
            } finally {
                if (extra != null) check(extra.deleteRecursively()) { Strings.desktopCacheError }
            }
            page.put("server", server.put("engine", pack.materialize(runtime)))
            page.put("serverError", Strings.serverStartFailed + " · " + service.runtime)
        }
        if (project.godot) {
            val pack = requireNotNull(template.engine) { Strings.desktopServerTemplateRequired }
            page.put("game", DesktopGodot.write(context, project.app, runtime, pack, protection))
            page.put("serverError", Strings.loadFailed + " · Godot")
        } else {
            DesktopWebAssets(context, project, runtime, protection).install(page, template.target, progress)
            DesktopContent(context, project, runtime, protection).write(page)
        }
        if (project.javaScript) {
            DesktopFeatures.install(context, project, config, project.gecko || template.target == DesktopTarget.WINDOWS_X64)
        }
        if (project.bundlesBrowser(template.target)) {
            if (project.macNetworkRuntime(template.target)) {
                require(template.serverRuntime) { Strings.desktopServerTemplateRequired }
                page.put("macNetworkRuntime", true)
            }
            if (template.serverRuntime) {
                val browser = requireNotNull(template.browser) { Strings.desktopServerTemplateRequired }
                require(browser.kind == "gecko" && browser.target == template.target) { Strings.desktopCorrupt }
                page.put("browserPack", browser.materialize(runtime))
            }
            listOf("application.ini", "chrome.manifest", "chrome/main.xhtml", "chrome/main.js", "chrome/page.js").forEach { path ->
                val target = File(runtime, "gecko/$path")
                target.parentFile?.mkdirs()
                context.assets.open("desktop/gecko/$path").use { input ->
                    target.outputStream().use { output ->
                        if (path == "chrome/main.js") output.write(project.geckoPreferences().toByteArray())
                        input.copyTo(output)
                    }
                }
            }
        }
        if (protection == null) File(runtime, "config.json").writeText(config.toString())
        else protection.write(runtime, config)
    }

    private suspend fun File.writeEntry(output: java.io.OutputStream, buffer: ByteArray) {
        inputStream().use { stream ->
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = stream.read(buffer)
                if (count < 0) break
                output.write(buffer, 0, count)
            }
        }
    }

    private suspend fun archive(root: File, executable: File, output: File, target: DesktopTarget) {
        val buffer = ByteArray(131072)
        val files = root.walkTopDown().onFail { _, error -> throw error }.filter { it.isFile }
        val parent = requireNotNull(root.parentFile)
        if (target == DesktopTarget.LINUX_X64) {
            val gzip = object : GZIPOutputStream(output.outputStream().buffered(), 65536) {
                init { def.setLevel(java.util.zip.Deflater.BEST_SPEED) }
            }
            TarArchiveOutputStream(gzip).use { tar ->
                tar.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
                tar.setAddPaxHeadersForNonAsciiNames(true)
                files.forEach { file ->
                    currentCoroutineContext().ensureActive()
                    val entry = TarArchiveEntry(file.relativeTo(parent).invariantSeparatorsPath)
                    entry.mode = if (file == executable) 493 else 420
                    entry.size = file.length()
                    tar.putArchiveEntry(entry)
                    file.writeEntry(tar, buffer)
                    tar.closeArchiveEntry()
                }
            }
        } else {
            ZipArchiveOutputStream(output.outputStream().buffered()).use { zip ->
                files.forEach { file ->
                    currentCoroutineContext().ensureActive()
                    val entry = ZipArchiveEntry(file.relativeTo(parent).invariantSeparatorsPath)
                    entry.unixMode = if (file == executable) 0x81ed else 0x81a4
                    zip.setLevel(if (file.extension == "wtr") 0 else 6)
                    zip.putArchiveEntry(entry)
                    file.writeEntry(zip, buffer)
                    zip.closeArchiveEntry()
                }
            }
        }
    }
}
