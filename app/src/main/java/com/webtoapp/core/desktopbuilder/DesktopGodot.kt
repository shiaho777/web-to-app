package com.webtoapp.core.desktopbuilder

import android.content.Context
import android.system.Os
import android.system.OsConstants
import com.webtoapp.core.apkbuilder.ApkBuildInputs
import com.webtoapp.core.apkbuilder.GodotAndroidExport
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.WebApp
import java.io.File
import java.security.DigestInputStream
import java.security.MessageDigest
import org.json.JSONObject

internal object DesktopGodot {
    fun name(target: DesktopTarget) = when (target) {
        DesktopTarget.WINDOWS_X64 -> "game.windows.pck"
        DesktopTarget.MACOS_ARM64 -> "game.macos.pck"
        DesktopTarget.LINUX_X64 -> "game.linux.pck"
    }

    fun source(context: Context, app: WebApp, target: DesktopTarget): File {
        val error = Strings.desktopEntryError + " · Godot 4.7.0 / 4.7.1 · " + name(target) + " / game.pck"
        val root = requireNotNull(ApkBuildInputs(context, app).projectDir) { error }
        require(root.canonicalFile.parentFile == File(context.filesDir, "html_projects").canonicalFile &&
            OsConstants.S_ISDIR(Os.lstat(root.path).st_mode)) { error }
        val file = File(root, name(target)).takeIf { it.exists() } ?: File(root, "game.pck")
        require(file.isFile && OsConstants.S_ISREG(Os.lstat(file.path).st_mode) &&
            GodotAndroidExport.packMatchesRuntime(file)) { error }
        return file
    }

    suspend fun write(
        context: Context,
        app: WebApp,
        runtime: File,
        pack: DesktopEnginePack,
        protection: DesktopProtection?
    ): JSONObject {
        val file = source(context, app, pack.target)
        val target = File(runtime, "game.pck")
        val hash = MessageDigest.getInstance("SHA-256")
        DigestInputStream(file.inputStream().buffered(), hash).use { input ->
            if (protection == null) target.outputStream().buffered().use { input.copyTo(it, 131072) }
            else protection.copy(input, target, "game.pck", "godot")
        }
        return JSONObject().put("digest", hash.digest().joinToString("") { "%02x".format(it) })
            .put("engine", pack.materialize(runtime))
    }
}
