package com.webtoapp.core.engine

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException
import java.io.RandomAccessFile
import java.net.URI
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONArray
import org.json.JSONObject

internal class LoginOwner private constructor(val name: String) {
    companion object {
        val shell = LoginOwner("shell")

        fun project(id: Long, createdAt: Long): LoginOwner? =
            if (id > 0 && createdAt > 0) LoginOwner("project-$id-$createdAt") else null
    }
}

internal class LoginScope(
    val owner: LoginOwner,
    val siteId: String = "",
    val selected: () -> Boolean = { true }
)

internal fun LoginOwner.siteScope(siteId: String, siteIds: List<String>, selected: () -> Boolean): LoginScope? {
    if (siteId.isBlank() || siteIds.count { it == siteId } != 1) return null
    return LoginScope(this, siteId, selected)
}

internal fun loginOrigin(url: String?): String? {
    if (url.isNullOrBlank()) return null
    val uri = try {
        URI(url)
    } catch (_: java.net.URISyntaxException) {
        return null
    }
    val host = uri.host?.lowercase() ?: return null
    if (!uri.scheme.equals("https", true) || uri.rawUserInfo != null || '%' in host ||
        uri.port == 0 || uri.port > 65535 || uri.rawAuthority.endsWith(':')
    ) return null
    return if (uri.port == -1 || uri.port == 443) "https://$host" else "https://$host:${uri.port}"
}

internal fun acceptsLogin(page: String, origin: String?, action: String?, realm: String?): Boolean =
    realm == null && page == loginOrigin(origin) && page == loginOrigin(action)

internal fun loginMatchesDomain(origin: String, domain: String): Boolean {
    val host = URI(origin).host ?: return false
    return domain.isNotBlank() && (host == domain || host.endsWith(".$domain"))
}

internal class SavedLogin(
    val siteId: String,
    val origin: String,
    val username: String,
    val password: String,
    val id: String = UUID.randomUUID().toString()
) {
    init {
        require(origin == loginOrigin(origin))
        require(username.isNotBlank() && password.isNotEmpty())
    }
}

internal data class LoginSite(val siteId: String, val origin: String)

internal class LoginBook(
    val accounts: List<SavedLogin> = emptyList(),
    val excluded: Set<LoginSite> = emptySet()
) {
    fun matching(site: LoginSite) = accounts.filter { it.siteId == site.siteId && it.origin == site.origin }

    fun encode(): ByteArray = JSONObject()
        .put("accounts", JSONArray().apply {
            accounts.forEach {
                put(JSONArray().put(it.siteId).put(it.origin).put(it.username).put(it.password).put(it.id))
            }
        })
        .put("excluded", JSONArray().apply {
            excluded.forEach { put(JSONArray().put(it.siteId).put(it.origin)) }
        }).toString().toByteArray()

    companion object {
        fun decode(bytes: ByteArray): LoginBook {
            val root = JSONObject(bytes.toString(Charsets.UTF_8))
            val rows = root.getJSONArray("accounts")
            val sites = root.getJSONArray("excluded")
            return LoginBook(
                List(rows.length()) { i ->
                    val row = rows.getJSONArray(i)
                    SavedLogin(row.getString(0), row.getString(1), row.getString(2), row.getString(3), row.getString(4))
                },
                List(sites.length()) { i ->
                    val row = sites.getJSONArray(i)
                    LoginSite(row.getString(0), row.getString(1))
                }.toSet()
            )
        }
    }
}

internal class GeckoLoginVault(
    directory: File,
    owner: LoginOwner,
    private val key: (Boolean) -> SecretKey = { create -> deviceKey(create) }
) {
    constructor(context: Context, owner: LoginOwner) : this(context.noBackupFilesDir, owner)

    private val file = AtomicFile(File(directory, "gecko-logins/${owner.name}.bin"))
    private val associatedData = "WebToApp.Logins.1.${owner.name}".toByteArray()

    private fun <T> locked(action: () -> T): T = synchronized(lock) {
        val folder = file.baseFile.parentFile!!
        check(folder.isDirectory || folder.mkdirs() || folder.isDirectory)
        RandomAccessFile(File(folder, ".lock"), "rw").use { stream ->
            val held = stream.channel.lock()
            try {
                action()
            } finally {
                held.release()
            }
        }
    }

    fun read(): LoginBook = locked { readLocked() }

    private fun readLocked(): LoginBook {
        val encrypted = try {
            file.readFully()
        } catch (missing: FileNotFoundException) {
            if (file.baseFile.exists()) throw missing
            return LoginBook()
        }
        require(encrypted.size > 28)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(false), GCMParameterSpec(128, encrypted, 0, 12))
        cipher.updateAAD(associatedData)
        val bytes = cipher.doFinal(encrypted, 12, encrypted.size - 12)
        return try {
            LoginBook.decode(bytes)
        } finally {
            bytes.fill(0)
        }
    }

    fun save(login: SavedLogin, replacing: SavedLogin? = null) = update { book ->
        val site = LoginSite(login.siteId, login.origin)
        val existing = book.matching(site).firstOrNull { it.username == login.username }
        if (replacing != null) {
            require(replacing.siteId == login.siteId && replacing.origin == login.origin)
            require(book.accounts.any { it.id == replacing.id })
        }
        require(existing == null || existing.id == replacing?.id)
        LoginBook(book.accounts.filterNot { it.id == replacing?.id } + login, book.excluded)
    }

    fun delete(id: String) = update { book ->
        LoginBook(book.accounts.filterNot { it.id == id }, book.excluded)
    }

    fun exclude(site: LoginSite, excluded: Boolean) = update { book ->
        LoginBook(book.accounts, if (excluded) book.excluded + site else book.excluded - site)
    }

    fun clear() = locked { deleteFile() }

    private fun deleteFile() {
        file.delete()
        check(!file.baseFile.exists())
    }

    private fun update(change: (LoginBook) -> LoginBook) = locked {
        val book = change(readLocked())
        if (book.accounts.isEmpty() && book.excluded.isEmpty()) return@locked deleteFile()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(true))
        cipher.updateAAD(associatedData)
        val bytes = book.encode()
        val encrypted = try {
            cipher.doFinal(bytes)
        } finally {
            bytes.fill(0)
        }
        check(cipher.iv.size == 12)
        val stream = file.startWrite()
        try {
            stream.write(cipher.iv)
            stream.write(encrypted)
            file.finishWrite(stream)
        } catch (error: Throwable) {
            file.failWrite(stream)
            throw error
        }
    }

    companion object {
        private val lock = Any()
        private const val ALIAS = "webtoapp.gecko.logins.v1"

        private fun deviceKey(create: Boolean): SecretKey {
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
            check(create)
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            generator.init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
            return generator.generateKey()
        }
    }
}
