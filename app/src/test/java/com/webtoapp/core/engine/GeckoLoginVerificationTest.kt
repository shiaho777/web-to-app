package com.webtoapp.core.engine

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.Test

class GeckoLoginVerificationTest {
    private val site = LoginSite("first", "https://login.example.org")
    private val account = SavedLogin(site.siteId, site.origin, "alice", "sample")
    private val book = LoginBook(listOf(account))

    @Test
    fun sameOriginPostCanSaveBetweenPageStartAndSecurityChangeButCannotFill() {
        val page = GeckoLoginPage()
        page.navigate(site.origin)
        assertThat(page.saveOrigin).isNull()
        page.security(site.origin)
        assertThat(page.fillOrigin).isEqualTo(site.origin)
        page.loading(site.origin + "/done")
        assertThat(page.saveOrigin).isEqualTo(site.origin)
        assertThat(page.fillOrigin).isNull()
        page.navigate(site.origin + "/done")
        assertThat(page.fillOrigin).isNull()
        page.security(site.origin)
        assertThat(page.fillOrigin).isEqualTo(site.origin)
        page.loading(site.origin)
        page.security(null)
        assertThat(page.saveOrigin).isNull()
        assertThat(page.fillOrigin).isNull()
    }

    @Test
    fun insecureOrRedirectedRequestsInvalidateBothOperations() {
        for (target in listOf("https://other.example.org", site.origin + ":444", "http://login.example.org")) {
            val page = GeckoLoginPage()
            page.security(site.origin)
            page.navigate(site.origin)
            assertThat(page.fillOrigin).isEqualTo(site.origin)
            page.loading(target)
            assertThat(page.saveOrigin).isNull()
            assertThat(page.fillOrigin).isNull()
            page.navigate(target)
            page.security(site.origin)
            assertThat(page.fillOrigin).isNull()
            page.navigate(null)
            assertThat(page.saveOrigin).isNull()
        }
    }

    @Test
    fun siteScopeRequiresOneIdentifiableSiteAndTracksSelection() {
        val owner = LoginOwner.shell
        var selected = true
        val ids = listOf("", " ", "first", "second", "second")
        for (id in listOf("", " ", "absent", "second")) {
            assertThat(owner.siteScope(id, ids) { true }).isNull()
        }
        val scope = owner.siteScope("first", ids) { selected }!!
        assertThat(scope.owner).isSameInstanceAs(owner)
        assertThat(scope.siteId).isEqualTo(site.siteId)
        assertThat(scope.selected()).isTrue()
        selected = false
        assertThat(scope.selected()).isFalse()
    }

    @Test
    fun cancellationAndBackgroundingPreventCredentialReads() = runBlocking {
        var selected = false
        val scope = LoginOwner.shell.siteScope("first", listOf("first")) { selected }!!
        suspend fun select(verify: () -> Boolean) = verifiedGeckoLogin(
            site, account.id, scope.selected, { verify() }, { error("Unexpected read") }
        )
        assertThat(select { error("Inactive tab") }).isNull()
        selected = true
        assertThat(select { false }).isNull()
        assertThat(select { selected = false; true }).isNull()
    }

    @Test
    fun afterVerificationRequiresSameSiteOriginRecordAndActivePage() = runBlocking {
        var active = true
        suspend fun select(target: LoginSite = site, read: () -> LoginBook = { book }) =
            verifiedGeckoLogin(target, account.id, { active }, { true }, { read() })

        assertThat(select()).isSameInstanceAs(account)
        assertThat(select(site.copy(siteId = "second"))).isNull()
        assertThat(select(site.copy(origin = "https://login.example.org:444"))).isNull()
        assertThat(select { LoginBook() }).isNull()
        val replacement = SavedLogin(site.siteId, site.origin, account.username, "changed")
        assertThat(select { LoginBook(listOf(replacement)) }).isNull()
        assertThat(select { active = false; book }).isNull()
    }
}
