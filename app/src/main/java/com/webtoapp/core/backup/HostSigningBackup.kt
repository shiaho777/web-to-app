package com.webtoapp.core.backup

import android.content.Context
import com.webtoapp.core.apkbuilder.JarSigner
import com.webtoapp.core.apkbuilder.PerAppSigningIdentity
import com.webtoapp.core.i18n.Strings
import java.io.File
import java.security.KeyStore

internal object HostSigningBackup {
    private const val DEFAULT = "@host/default"
    private const val CUSTOM = "@host/custom"
    private val stores = mapOf(DEFAULT to JarSigner.DEFAULT_PKCS12_FILE, CUSTOM to JarSigner.CUSTOM_PKCS12_FILE)

    fun isHostKey(name: String) = name in stores

    fun present(context: Context) = stores.filterValues { File(context.filesDir, it).exists() }.keys

    fun collect(context: Context, keys: MutableMap<String, JarSigner.SigningIdentity>) {
        for (role in present(context)) {
            keys[role] = checkNotNull(JarSigner.existingIdentity(context, role == CUSTOM)) {
                Strings.signingBackupMissingKey
            }
        }
    }

    fun restore(
        context: Context,
        keys: Map<String, JarSigner.SigningIdentity>,
        changes: RestoreFiles
    ) {
        check(CUSTOM in keys || CUSTOM !in present(context)) { Strings.signingBackupConflict }
        for ((role, identity) in keys) {
            val target = stores.getValue(role)
            val custom = role == CUSTOM
            val previous = JarSigner.existingIdentity(context, custom)
            if (previous != null) {
                check(previous.certificate == identity.certificate) { Strings.signingBackupConflict }
                continue
            }
            val alias = if (custom) "CustomKey" else JarSigner.FALLBACK_KEY_ALIAS
            val password = JarSigner.newStorePassword()
            fun write(name: String, save: (File) -> Unit) {
                val staged = File.createTempFile("signing-", ".part", context.cacheDir)
                try {
                    save(staged)
                    changes.replace(staged, File(context.filesDir, name))
                } finally {
                    staged.delete()
                }
            }
            try {
                val store = KeyStore.getInstance("PKCS12")
                store.load(null, password)
                store.setKeyEntry(alias, identity.privateKey, password, arrayOf(identity.certificate))
                write(target) { file -> file.outputStream().use { store.store(it, password) } }
                write(if (custom) JarSigner.CUSTOM_PASSWORD_FILE else JarSigner.DEFAULT_PASSWORD_FILE) {
                    it.writeText(String(password))
                }
                if (custom) {
                    write(JarSigner.CUSTOM_ALIAS_FILE) { it.writeText(alias) }
                    write(JarSigner.CUSTOM_KEYPASS_FILE) { it.writeText(String(password)) }
                }
                check(JarSigner.existingIdentity(context, custom)?.certificate == identity.certificate) {
                    Strings.signingBackupInvalid
                }
            } finally {
                password.fill('\u0000')
            }
        }
    }

    fun fingerprint(identity: JarSigner.SigningIdentity) = PerAppSigningIdentity.fingerprint(identity.certificate)
}
