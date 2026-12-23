package com.webtoapp.core.adblock

import com.google.common.truth.Truth.assertThat
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Test

class AdBlockRuleSnapshotTest {
    private val blocker = AdBlocker().apply {
        initialize(listOf("/old-banner.js", "news.example##.old"))
        setEnabled(true)
    }

    private fun blocked(file: String) =
        blocker.shouldBlock("https://news.example/$file.js", resourceType = "script")

    @Test
    fun readersKeepTheCompleteOldRulesUntilInstallationFinishes() = runBlocking {
        val started = CountDownLatch(1)
        val resume = CountDownLatch(1)
        val install = async(Dispatchers.IO) {
            blocker.installCompiledRules { add ->
                add("/new-banner.js")
                started.countDown()
                check(resume.await(10, TimeUnit.SECONDS))
                add("news.example##.new")
            }
        }
        try {
            check(started.await(10, TimeUnit.SECONDS))
            assertThat(blocked("old-banner")).isTrue()
            assertThat(blocked("new-banner")).isFalse()
            assertThat(blocker.getCosmeticFilterCss("news.example")).contains(".old")
        } finally {
            resume.countDown()
        }
        install.await()
        assertThat(blocked("old-banner")).isFalse()
        assertThat(blocked("new-banner")).isTrue()
        assertThat(blocker.getCosmeticFilterCss("news.example")).contains(".new")
    }

    @Test
    fun failedInstallationDoesNotReplaceOrDisableExistingRules() = runBlocking {
        val failure = runCatching {
            blocker.installCompiledRules { add ->
                add("/new-banner.js")
                error("interrupted")
            }
        }
        assertThat(failure.exceptionOrNull()).isInstanceOf(IllegalStateException::class.java)
        assertThat(blocked("old-banner")).isTrue()
        assertThat(blocked("new-banner")).isFalse()
    }

    @Test
    fun deletingAnEarlierFilterKeepsDomainAndExceptionLookupsValid() {
        blocker.addRule("||news.example/new-banner*")
        blocker.addRule("@@||news.example/new-banner-safe*")
        blocker.removeRule("/old-banner.js")
        assertThat(blocked("new-banner")).isTrue()
        assertThat(blocked("new-banner-safe")).isFalse()
        blocker.removeRule("@@||news.example/new-banner-safe*")
        assertThat(blocked("new-banner-safe")).isTrue()
    }
}
