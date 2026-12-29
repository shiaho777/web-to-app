package com.webtoapp.core.desktopbuilder

import com.webtoapp.core.activation.ActivationCodeType
import com.webtoapp.core.apkbuilder.ApkBuilder
import com.webtoapp.core.i18n.Strings
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.CipherOutputStream
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import org.json.JSONArray
import org.json.JSONObject

internal class DesktopProtection(private val project: DesktopProject) {
    private val random = SecureRandom()
    private val content = randomBytes(32)
    private val salt = randomBytes(16)

    private fun randomBytes(size: Int) = ByteArray(size).also(random::nextBytes)

    private fun cipher(key: ByteArray, iv: ByteArray, name: String): Cipher =
        Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            updateAAD(name.toByteArray())
        }

    private fun seal(key: ByteArray, name: String, plain: ByteArray): ByteArray {
        val nonce = randomBytes(12)
        return nonce + cipher(key, nonce, name).doFinal(plain)
    }

    fun copy(source: File, file: File, name: String) {
        source.inputStream().use { copy(it, file, name) }
    }

    fun copy(source: java.io.InputStream, file: File, name: String, folder: String = "www") {
        require(file.parentFile?.let { it.isDirectory || it.mkdirs() } == true)
        val nonce = randomBytes(12)
        file.outputStream().buffered().use { output ->
            output.write(nonce)
            CipherOutputStream(output, cipher(content, nonce, "$folder/$name")).use { stream ->
                source.copyTo(stream)
            }
        }
    }

    fun write(runtime: File, config: JSONObject) {
        File(runtime, "project.wta").writeBytes(seal(content, "config.json", config.toString().toByteArray()))
        File(runtime, "access.json").writeText(envelope().toString())
    }

    fun envelope(): JSONObject {
        val app = project.app
        val password = project.password
        val activation = app.activationEnabled
        val remote = project.remote
        val online = remote != null
        val remember = !online && activation && !app.activationRequireEveryTime && password.isEmpty()
        val id = project.identifier
        val prefix = "WTA9|$id|${salt.hex()}|${password.isNotEmpty()}|$activation|$remember|$online"
        val codes = if (activation && !online) app.activationCodeList else listOf(null)
        val slots = JSONArray()
        for (item in codes) {
            val code = item?.code?.trim().orEmpty()
            val credentials = "$password\u0000$code".toCharArray()
            val spec = PBEKeySpec(credentials, salt, 600000, 256)
            credentials.fill('\u0000')
            val pass = try {
                SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            } finally {
                spec.clearPassword()
            }
            try {
                val token = MessageDigest.getInstance("SHA-256").digest("$id\u0000$code".toByteArray()).hex()
                val grant = JSONObject().put("key", content.hex()).put("token", token)
                    .put("expires", item?.expiresAt)
                if (remote != null) {
                    grant.put("remote", JSONObject()
                        .put("verifyUrl", remote.verifyUrl.trim())
                        .put("publicKey", project.publicKey)
                        .put("pin", project.remotePin)
                        .put("deviceBound", remote.deviceBound)
                        .put("packageName", ApkBuilder.resolvePackageName(app))
                        .put("deliverUrl", remote.deliverUrl)
                        .put("aesKey", remote.aesKeyBase64.trim().takeIf { remote.deliverUrl && remote.encryptUrl }))
                }
                if (item != null) {
                    if (item.type == ActivationCodeType.TIME_LIMITED || item.type == ActivationCodeType.COMBINED) {
                        grant.put("duration", requireNotNull(item.timeLimitMs).also { require(it > 0) })
                    }
                    if (item.type == ActivationCodeType.USAGE_LIMITED || item.type == ActivationCodeType.COMBINED) {
                        grant.put("limit", requireNotNull(item.usageLimit).also { require(it > 0) })
                    }
                }
                slots.put(seal(pass, prefix, grant.toString().toByteArray()).hex())
            } finally {
                pass.fill(0)
            }
        }
        val dialog = app.activationDialogConfig.takeIf { activation }
        val labels = listOf(
            dialog?.title.orEmpty(),
            dialog?.subtitle?.ifBlank { null } ?: if (activation) Strings.enterActivationCodeToContinue else Strings.enterEncryptionPassword,
            dialog?.inputLabel?.ifBlank { null } ?: Strings.activationCode,
            Strings.enterEncryptionPassword,
            dialog?.buttonText?.ifBlank { null } ?: Strings.btnConfirm,
            Strings.desktopUnlockFailed
        )
        return JSONObject().put("id", id).put("name", project.name)
            .put("password", password.isNotEmpty()).put("activation", activation)
            .put("remote", online).put("remember", remember).put("labels", JSONArray(labels))
            .put("salt", salt.hex()).put("slots", slots)
    }

    private fun ByteArray.hex() = buildString(size * 2) {
        val digits = "0123456789abcdef"
        for (value in this@hex) {
            append(digits[(value.toInt() ushr 4) and 15])
            append(digits[value.toInt() and 15])
        }
    }
}
