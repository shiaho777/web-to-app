package com.webtoapp.core.shell

import android.content.res.AssetManager
import com.webtoapp.core.crypto.CryptoConstants
import java.io.FileNotFoundException
import java.io.IOException

internal class ProjectAssetLayout(private val assets: AssetManager, private val root: String) {
    val index by lazy {
        try {
            assets.open(StartupAssetIndex.path(root)).use(StartupAssetIndex::read)
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    val byPath by lazy { index.orEmpty().associateBy { it.path } }

    private val encryptedWebProject by lazy {
        val type = root.substringAfterLast('/')
        if (type != "html" && type != "frontend_app") false else try {
            assets.open(CryptoConstants.CONFIG_FILE + CryptoConstants.ENCRYPTED_EXTENSION).use { true }
        } catch (_: FileNotFoundException) {
            false
        }
    }

    fun encrypted(path: String, declared: Boolean? = null): Boolean {
        if (declared != null) return declared
        if (!path.endsWith(CryptoConstants.ENCRYPTED_EXTENSION)) return false
        return byPath[path]?.encrypted ?: encryptedWebProject
    }

    fun target(path: String, encrypted: Boolean): String {
        val name = if (encrypted) path.removeSuffix(CryptoConstants.ENCRYPTED_EXTENSION) else path
        require(StartupAssetIndex.validPath(name)) { "Invalid project asset path: $root/$path" }
        return name
    }
}
