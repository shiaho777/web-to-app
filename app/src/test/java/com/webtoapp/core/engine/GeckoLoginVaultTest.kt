package com.webtoapp.core.engine

import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.webview.WebViewUnitTestApplication
import java.io.File
import javax.crypto.KeyGenerator
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = WebViewUnitTestApplication::class)
class GeckoLoginVaultTest {
    @get:Rule val temp = TemporaryFolder()
    private val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private val owner = LoginOwner.project(1, 100)!!
    private val origin = "https://login.example.org"
    private val site = LoginSite("one", origin)
    private val first = SavedLogin("one", origin, "alice", "fictional-first")
    private val second = SavedLogin("one", origin, "bob", "fictional-second")

    private fun store(target: LoginOwner = owner) = GeckoLoginVault(temp.root, target) { key }
    private fun file(target: LoginOwner = owner) = File(temp.root, "gecko-logins/${target.name}.bin")

    @Test
    fun requiresSavedProjectAndIsolatesProjectsReusedIdsSitesOriginsAndShell() {
        assertThat(LoginOwner.project(0, 100)).isNull()
        assertThat(LoginOwner.project(-1, 100)).isNull()
        assertThat(LoginOwner.project(1, 0)).isNull()
        store().save(first)
        store().save(SavedLogin("two", origin, "alice", "other-site"))
        store().save(SavedLogin("one", "https://login.example.org:444", "alice", "other-port"))
        assertThat(store().read().matching(site).single().password).isEqualTo(first.password)
        for (target in listOf(LoginOwner.shell, LoginOwner.project(2, 100)!!, LoginOwner.project(1, 101)!!)) {
            assertThat(store(target).read().accounts).isEmpty()
            store(target).save(second)
            store(target).clear()
            assertThat(store().read().accounts).hasSize(3)
        }
    }

    @Test
    fun encryptedBytesDoNotContainLoginFieldsAndCannotBeMovedOrTamperedWith() {
        store().save(first)
        val original = file().readBytes()
        listOf(first.username, first.password, first.origin).forEach {
            assertThat(original.toString(Charsets.ISO_8859_1)).doesNotContain(it)
        }
        file(LoginOwner.shell).writeBytes(original)
        assertThrows(java.security.GeneralSecurityException::class.java) { store(LoginOwner.shell).read() }
        original[original.lastIndex] = (original.last().toInt() xor 1).toByte()
        file().writeBytes(original)
        assertThrows(java.security.GeneralSecurityException::class.java) { store().save(second) }
        assertThat(file().readBytes()).isEqualTo(original)
        store().clear()
        assertThat(file().exists()).isFalse()
    }

    @Test
    fun updatesRequireTheSelectedAccountAndCannotOverwriteAnotherOrRestoreDeletedEntries() {
        store().save(first)
        store().save(second)
        assertThrows(IllegalArgumentException::class.java) { store().save(second, first) }
        val edited = SavedLogin(site.siteId, origin, "renamed", "replacement")
        store().save(edited, first)
        assertThrows(IllegalArgumentException::class.java) { store().save(first, first) }
        assertThat(store().read().matching(site).map { it.username }).containsExactly("renamed", "bob")
        store().delete(edited.id)
        assertThrows(IllegalArgumentException::class.java) { store().save(edited, edited) }
        assertThat(store().read().matching(site).single().password).isEqualTo(second.password)
    }

    @Test
    fun neverAskIsScopedAndReversibleAndClearedWithAllLogins() {
        store().exclude(site, true)
        store().save(second)
        assertThat(store().read().excluded).containsExactly(site)
        assertThat(store().read().excluded).doesNotContain(LoginSite("two", origin))
        store().exclude(site, false)
        assertThat(store().read().excluded).isEmpty()
        store().exclude(site, true)
        store().clear()
        assertThat(store().read().excluded).isEmpty()
        assertThat(store().read().accounts).isEmpty()
    }

    @Test
    fun onlySameOriginHttpsFormsWithoutHttpAuthQualify() {
        assertThat(loginOrigin("https://LOGIN.example.org:443/sign-in?q=1")).isEqualTo(origin)
        assertThat(acceptsLogin(origin, origin, origin, null)).isTrue()
        assertThat(acceptsLogin(origin, origin, origin, "realm")).isFalse()
        for (invalid in listOf(null, "", "file:///index.html", "http://login.example.org", "https://login.example.org:0",
            "https://login.example.org:8443", "https://login.example.org.evil.test", "https://user@login.example.org",
            "https://sub.login.example.org", "https://login.example.org:99999", "https://login.example.org\\@evil.test")) {
            assertThat(acceptsLogin(origin, invalid, origin, null)).isFalse()
            assertThat(acceptsLogin(origin, origin, invalid, null)).isFalse()
        }
    }

    @Test
    fun openingManagementReplacesAPickerAndStoppingClosesThePrivateWindow() {
        org.robolectric.Robolectric.buildActivity(androidx.activity.ComponentActivity::class.java).setup().use { controller ->
            val activity = controller.get()
            val picker = android.app.AlertDialog.Builder(activity).create()
            picker.showPrivate(activity)
            assertThat(activity.hasLoginDialog()).isTrue()
            val manager = android.app.AlertDialog.Builder(activity).create()
            manager.showPrivate(activity)
            val main = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            main.idle()
            assertThat(picker.isShowing).isFalse()
            assertThat(manager.isShowing).isTrue()
            assertThat(activity.hasLoginDialog()).isTrue()
            val secure = android.view.WindowManager.LayoutParams.FLAG_SECURE
            assertThat(manager.window!!.attributes.flags and secure).isEqualTo(secure)
            controller.pause().stop()
            main.idle()
            assertThat(activity.hasLoginDialog()).isFalse()
        }
    }

    @Test
    fun baseDomainRequestsMatchOnlyDnsLabelBoundaries() {
        assertThat(loginMatchesDomain(origin, "example.org")).isTrue()
        assertThat(loginMatchesDomain(origin, "login.example.org")).isTrue()
        assertThat(loginMatchesDomain(origin, "in.example.org")).isFalse()
        assertThat(loginMatchesDomain(origin, "")).isFalse()
    }

    @Test
    @Config(sdk = [24])
    fun hostMinimumSdkSupportsEncryptedPersistence() {
        store(LoginOwner.shell).save(first)
        assertThat(store(LoginOwner.shell).read().matching(site).single().username).isEqualTo(first.username)
    }
}
