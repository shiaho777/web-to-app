package com.webtoapp.core.lightentry

import com.webtoapp.core.host.files.ExportNames
import com.webtoapp.core.host.files.ExportNameSet
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import com.webtoapp.core.apkbuilder.ApkBuilder
import com.webtoapp.core.apkbuilder.ApkTemplate
import com.webtoapp.core.apkbuilder.ArscRebuilder
import com.webtoapp.core.apkbuilder.AxmlRebuilder
import com.webtoapp.core.apkbuilder.JarSigner
import com.webtoapp.core.apkbuilder.PerAppSigningIdentity
import com.webtoapp.core.apkbuilder.ZipAligner
import com.webtoapp.core.host.AdvancedAppTypes
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.repository.WebAppRepository
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal data class EntryVersion(val code: Int, val name: String) {
    companion object {
        fun forProject(app: WebApp) = EntryVersion(
            app.apkExportConfig?.customVersionCode?.takeIf { it > 0 } ?: 1,
            app.apkExportConfig?.customVersionName?.takeIf { it.isNotBlank() } ?: "1.0.0"
        )
    }
}

internal object EntryOutput {
    const val ARCHIVE = "WebToApp-Launchers.zip"
    private const val PREFIX = "entries-"

    fun createWorkspace(cache: File): File =
        File(cache, PREFIX + EntryIdentity.newId()).also { check(it.mkdir()) { Strings.backupOutputFailed } }

    fun owns(cache: File, file: File): Boolean {
        val work = file.parentFile ?: return false
        if (!work.name.startsWith(PREFIX)) return false
        if (work.parentFile != cache && work.parentFile != cache.canonicalFile) return false
        if (EntryIdentity.validId(work.name.removePrefix(PREFIX)) == null) return false
        val apk = file.extension == "apk" &&
            EntryIdentity.validId(file.nameWithoutExtension.substringAfterLast('_', "")) != null
        return (apk || file.name == ARCHIVE) &&
            file.canonicalFile == File(File(cache.canonicalFile, work.name), file.name)
    }
}

internal class EntryBuilder(private val context: Context, private val repository: WebAppRepository) {
    private val signer by lazy { JarSigner(context) }
    private val template by lazy { ApkTemplate(context) }

    suspend fun build(
        ids: List<Long>,
        version: EntryVersion?,
        progress: (Int, String) -> Unit
    ): File = withContext(Dispatchers.IO) {
        require(ids.isNotEmpty() && ids.distinct().size == ids.size)
        val work = EntryOutput.createWorkspace(context.cacheDir)
        var completed = false
        try {
            val files = ids.mapIndexed { index, id ->
                currentCoroutineContext().ensureActive()
                val app = checkNotNull(repository.getWebApp(id)) { Strings.appNotFound }
                check(AdvancedAppTypes.awaitUsable(context, app.appType)) { Strings.advancedFeaturesOff }
                progress(index + 1, app.name)
                buildOne(work, app, version ?: EntryVersion.forProject(app))
            }
            val result = if (files.size == 1) files.single() else {
                File(work, EntryOutput.ARCHIVE).also { archive ->
                    ZipOutputStream(archive.outputStream().buffered()).use { zip ->
                        val names = ExportNameSet()
                        for (file in files) {
                            currentCoroutineContext().ensureActive()
                            zip.putNextEntry(ZipEntry(names.reserve(ExportNames.launcher(file))))
                            file.inputStream().use { it.copyTo(zip) }
                            zip.closeEntry()
                            file.delete()
                        }
                    }
                }
            }
            completed = true
            result
        } finally {
            if (!completed) work.deleteRecursively()
        }
    }

    private suspend fun buildOne(work: File, app: WebApp, version: EntryVersion): File {
        val pkg = EntryIdentity.packageFor(app.entryId)
        check(repository.entryMatches(app.entryId).singleOrNull()?.id == app.id) { Strings.entryConflict }
        check(pkg != ApkBuilder.resolvePackageName(app)) { Strings.entryConflict }
        val identity = PerAppSigningIdentity.identityFor(context, pkg, expectedFingerprint = app.entrySigner)
        val unsigned = File(work, "unsigned.apk")
        val output = File(work, ExportNames.launcherFile(app.name, version.name, app.entryId))
        fun asset(name: String) = context.assets.open("light_entry/$name").use { it.readBytes() }
        val manifest = AxmlRebuilder().expandAndModifyFull(
            asset("AndroidManifest.xml.bin"), "dev.webtoapp.identity", pkg,
            version.code, version.name, permissions = emptyList(), requiredComponents = emptySet()
        )
        val resources = ArscRebuilder().rebuildWithNewAppName(asset("resources.arsc.bin"), app.name)
        ZipOutputStream(unsigned.outputStream().buffered()).use { zip ->
            fun put(name: String, bytes: ByteArray) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
            put("AndroidManifest.xml", manifest)
            put("resources.arsc", resources)
            put("res/mipmap-mdpi-v4/ic_launcher.png", icon(app))
            put("classes.dex", asset("classes.dex"))
            put("assets/entry", launcherData())
        }
        val aligned = File(work, "aligned.apk")
        check(ZipAligner.align(unsigned, aligned)) { Strings.apkBuildFailed }
        check(signer.sign(aligned, output, targetSdk = 35, identity = identity.toSigningIdentity(), minSdk = 24)) {
            Strings.apkBuildFailed
        }
        unsigned.delete()
        aligned.delete()
        check(ZipAligner.verifyAlignment(output)) { Strings.apkBuildFailed }
        val info = context.packageManager.getPackageArchiveInfo(output.path, 0)
        check(info?.packageName == pkg && androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(info) == version.code.toLong()) { Strings.apkBuildFailed }
        check(repository.pinEntrySigner(app, identity.certSha256Hex())) { Strings.entryConflict }
        return output
    }

    private fun launcherData(): ByteArray {
        val buffer = ByteArrayOutputStream()
        DataOutputStream(buffer).use { data ->
            data.writeUTF(context.packageName)
            data.writeUTF(Strings.entryMissingHost)
            data.writeUTF(Strings.download)
            data.writeUTF(Strings.btnCancel)
            data.writeUTF(if (context.packageName == "shiaho.webtoapp")
                "https://play.google.com/store/apps/details?id=shiaho.webtoapp"
            else "https://github.com/shiaho777/web-to-app/releases/latest")
        }
        return buffer.toByteArray()
    }

    private fun icon(app: WebApp): ByteArray {
        val bitmap = app.iconPath?.takeIf { it.isNotBlank() }?.let {
            checkNotNull(template.loadBitmap(it)) { Strings.originalAppIconUnavailable }
        } ?: Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.BLACK)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                typeface = Typeface.DEFAULT_BOLD
                textSize = 88f
                textAlign = Paint.Align.CENTER
            }
            val first = app.name.trim().ifEmpty { "A" }.codePointAt(0)
            Canvas(this).drawText(String(Character.toChars(first)).uppercase(), 96f,
                96f - (paint.descent() + paint.ascent()) / 2, paint)
        }
        return template.scaleBitmapToPng(bitmap, 192)
    }
}
