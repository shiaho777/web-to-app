package com.webtoapp.core.adblock

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class AdBlockerHostRuntimeTest {

    private lateinit var context: Context
    private lateinit var adBlocker: AdBlocker

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        adBlocker = AdBlocker()
        AdBlockFilterCache.clearCache(context)
    }

    @Test
    fun prepareRuntimeFiltersReappliesCachedSubscriptionAfterInitializeWipe() = runBlocking {
        val source = "https://example.test/easylist.txt"
        val content = """
            [Adblock Plus 2.0]
            ||ads.example.test^
            ||tracker.example.test^
        """.trimIndent()
        AdBlockFilterCache.saveSourceContent(context, source, content)
        AdBlockFilterCache.cacheUrlContent(context, source, content)

        adBlocker.prepareRuntimeFilters(
            context = context,
            enabled = true,
            customRules = emptyList(),
            subscriptionUrls = listOf(source)
        )
        assertThat(adBlocker.isEnabled()).isTrue()
        assertThat(adBlocker.shouldBlock("https://ads.example.test/banner.js", resourceType = "script")).isTrue()

        adBlocker.initialize(emptyList(), useDefaultRules = false)
        assertThat(adBlocker.shouldBlock("https://ads.example.test/banner.js", resourceType = "script")).isFalse()

        adBlocker.prepareRuntimeFilters(
            context = context,
            enabled = true,
            customRules = listOf("||custom.example.test^"),
            subscriptionUrls = listOf(source)
        )
        assertThat(adBlocker.shouldBlock("https://ads.example.test/banner.js", resourceType = "script")).isTrue()
        assertThat(adBlocker.shouldBlock("https://custom.example.test/x.js", resourceType = "script")).isTrue()
    }

    @Test
    fun compileRulesTextIncludesSelectedSubscriptionAndCustomRules() = runBlocking {
        val source = "https://example.test/list.txt"
        val content = """
            [Adblock Plus 2.0]
            ||compiled-ad.example.test^
        """.trimIndent()
        AdBlockFilterCache.saveSourceContent(context, source, content)
        AdBlockFilterCache.cacheUrlContent(context, source, content)

        val compiled = adBlocker.compileRulesText(
            context = context,
            subscriptionUrls = listOf(source),
            customRules = listOf("||manual.example.test^")
        )
        assertThat(compiled).contains("compiled-ad.example.test")
        assertThat(compiled).contains("manual.example.test")
    }

    @Test
    fun compileRulesTextKeepsAbpLinesAndConvertsHostsWithoutBuildingAnEngine() = runBlocking {
        val abp = "https://example.test/ublock.txt"
        AdBlockFilterCache.saveSourceContent(
            context,
            abp,
            """
            [Adblock Plus 2.0]
            ! Title: uBlock filters
            ||ads.example.test^
            example.com##.ad-slot
            example.com##+js(set, ads, false)
            # comment kept out
            """.trimIndent()
        )
        val hosts = "https://example.test/hosts.txt"
        AdBlockFilterCache.saveSourceContent(
            context,
            hosts,
            """
            # hosts list
            0.0.0.0 tracker.example.test
            127.0.0.1 localhost
            """.trimIndent()
        )

        val started = System.nanoTime()
        val compiled = adBlocker.compileRulesText(
            context = context,
            subscriptionUrls = listOf(abp, hosts),
            customRules = listOf("! ignored", "||custom.example.test^")
        )
        val elapsedMs = (System.nanoTime() - started) / 1_000_000

        assertThat(compiled).contains("||ads.example.test^")
        assertThat(compiled).contains("example.com##.ad-slot")
        assertThat(compiled).contains("example.com##+js(set, ads, false)")
        assertThat(compiled).contains("||tracker.example.test^")
        assertThat(compiled).contains("||custom.example.test^")
        assertThat(compiled).doesNotContain("Title:")
        assertThat(compiled).doesNotContain("localhost")
        assertThat(compiled).doesNotContain("! ignored")
        val bulk = "https://example.test/bulk.txt"
        val bulkBody = buildString {
            append("[Adblock Plus 2.0]\n")
            repeat(20_000) { append("/ads/banner-").append(it).append(".js\n") }
        }
        AdBlockFilterCache.saveSourceContent(context, bulk, bulkBody)
        val bulkStarted = System.nanoTime()
        val bulkCompiled = adBlocker.compileRulesText(context, listOf(bulk))
        val bulkMs = (System.nanoTime() - bulkStarted) / 1_000_000
        assertThat(bulkCompiled.lines()).hasSize(20_000)
        assertThat(bulkMs).isLessThan(2_000)
        assertThat(elapsedMs).isLessThan(2_000)
    }

    @Test
    fun officialUBlockFeedsPreserveSubscriptionKeysAndOfferAllFiveLists() {
        val ads = "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/filters.txt"
        val privacy = "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/privacy.txt"
        val keys = listOf(ads, privacy, UBlockFilterSources.QUICK_FIXES, UBlockFilterSources.BADWARE, UBlockFilterSources.UNBREAK)
        assertThat(AdBlocker.getPopularHostsSources().map { it.url }).containsAtLeastElementsIn(keys)
        assertThat(UBlockFilterSources.downloadUrl(ads))
            .isEqualTo("https://ublockorigin.github.io/uAssetsCDN/filters/filters.min.txt")
        assertThat(UBlockFilterSources.downloadUrl(privacy))
            .isEqualTo("https://ublockorigin.github.io/uAssetsCDN/filters/privacy.min.txt")
    }

    @Test
    fun selectedUBlockSourcesMatchInPreviewAndExport() = runBlocking {
        val quickFixes = UBlockFilterSources.QUICK_FIXES
        val badware = UBlockFilterSources.BADWARE
        val unbreak = UBlockFilterSources.UNBREAK

        AdBlockFilterCache.saveSourceContent(context, quickFixes, """
            ! Title: Fixture Quick Fixes
            !#if env_mobile
            ||ads.example.test^
            !#if env_firefox
            ||firefox.example.test^
            !#else
            ||mobile-chromium.example.test^
            !#endif
            !#else
            ||desktop.example.test^
            !#endif
            !#if cap_html_filtering
            ||html-filtering.example.test^
            !#endif
            !#if !new_future_capability
            ||unverified.example.test^
            !#else
            ||also-unverified.example.test^
            !#endif
        """.trimIndent())
        AdBlockFilterCache.saveSourceContent(context, badware, """
            ! Title: Fixture Badware Risks
            ||risky.example.test^${'$'}doc
            ||all-risk.example.test^${'$'}all
            @@||all-risk.example.test/ok.html${'$'}document
        """.trimIndent())
        AdBlockFilterCache.saveSourceContent(context, unbreak, """
            ! Title: Fixture Unbreak
            !#if env_chromium
            @@||ads.example.test/required.js${'$'}script
            !#endif
        """.trimIndent())

        val selected = listOf(quickFixes, badware, unbreak)
        adBlocker.prepareRuntimeFilters(context, enabled = true, subscriptionUrls = selected, refreshSources = false)
        val compiled = adBlocker.compileRulesText(context, selected)
        val exported = AdBlocker()
        exported.installCompiledRules { add -> compiled.lineSequence().forEach(add) }

        for (runtime in listOf(adBlocker, exported)) {
            assertThat(runtime.shouldBlock("https://ads.example.test/extra.js", resourceType = "script")).isTrue()
            assertThat(runtime.shouldBlock("https://ads.example.test/required.js", resourceType = "script")).isFalse()
            assertThat(runtime.shouldBlock("https://risky.example.test/", resourceType = "document")).isTrue()
            assertThat(runtime.shouldBlock("https://risky.example.test/script.js", resourceType = "script")).isFalse()
            assertThat(runtime.shouldBlock("https://all-risk.example.test/", resourceType = "main_frame")).isTrue()
            assertThat(runtime.shouldBlock("https://all-risk.example.test/script.js", resourceType = "script")).isTrue()
            assertThat(runtime.shouldBlock("https://all-risk.example.test/ok.html", resourceType = "main_frame")).isFalse()
            assertThat(runtime.shouldBlock("https://ads.example.test/", resourceType = "main_frame")).isFalse()
            assertThat(runtime.shouldBlock("https://mobile-chromium.example.test/")).isTrue()
            for (site in listOf("firefox", "desktop", "html-filtering", "unverified", "also-unverified")) {
                assertThat(runtime.shouldBlock("https://$site.example.test/")).isFalse()
            }
        }
    }

    @Test
    fun prepareRuntimeFiltersDisablesWhenRequested() = runBlocking {
        adBlocker.prepareRuntimeFilters(
            context = context,
            enabled = true,
            customRules = listOf("||ads.example.test^"),
            subscriptionUrls = emptyList()
        )
        assertThat(adBlocker.isEnabled()).isTrue()
        adBlocker.prepareRuntimeFilters(
            context = context,
            enabled = false,
            customRules = emptyList(),
            subscriptionUrls = emptyList()
        )
        assertThat(adBlocker.isEnabled()).isFalse()
        assertThat(adBlocker.shouldBlock("https://ads.example.test/a.js", resourceType = "script")).isFalse()
    }

    @Test
    fun importHostsFromUrlPersistsSourceRegistryBeforeHeavyParseSurvivesProcessDeath() = runBlocking {
        val source = "https://example.test/loop.txt"
        val content = """
            [Adblock Plus 2.0]
            ||ads.example.test^
            ||tracker.example.test^
        """.trimIndent()
        AdBlockFilterCache.cacheUrlContent(context, source, content)

        val first = adBlocker
        val result = first.importHostsFromUrl(source, context, onProgress = null)
        assertThat(result.isSuccess).isTrue()
        assertThat(first.isHostsSourceEnabled(source)).isTrue()

        val deadProcessAdBlocker = AdBlocker()

        deadProcessAdBlocker.loadHostsRules(context)

        assertThat(deadProcessAdBlocker.isHostsSourceEnabled(source)).isTrue()
        assertThat(deadProcessAdBlocker.getEnabledHostsSources()).contains(source)

        deadProcessAdBlocker.prepareRuntimeFilters(
            context = context,
            enabled = true,
            customRules = emptyList(),
            subscriptionUrls = listOf(source)
        )
        assertThat(deadProcessAdBlocker.shouldBlock("https://ads.example.test/banner.js", resourceType = "script")).isTrue()
    }

    @Test
    fun ruleInstallHoldDelaysTheFirstLoadUntilRelease() {
        adBlocker.holdRuleInstall()
        var loads = 0
        adBlocker.runWhenRulesInstalled { loads++ }
        assertThat(loads).isEqualTo(0)

        adBlocker.releaseRuleInstall()
        assertThat(loads).isEqualTo(1)

        adBlocker.runWhenRulesInstalled { loads++ }
        assertThat(loads).isEqualTo(2)
    }

    @Test
    fun installCompiledRulesEnablesBlocking() = runBlocking {
        adBlocker.installCompiledRules { addRule ->
            addRule("[Adblock Plus 2.0]")
            addRule("||bundled.example.test^")
        }
        assertThat(adBlocker.isEnabled()).isTrue()
        assertThat(
            adBlocker.shouldBlock("https://bundled.example.test/ad.js", resourceType = "script")
        ).isTrue()
    }

    @Test
    fun bundledImageLiteralsMatchUrlSubstringsAndSurviveCacheRestore() = runBlocking {
        val rules = listOf("ads\$image", "adslot.example\$image", "@@||allowed.example^")
        adBlocker.installCompiledRules { addRule -> rules.forEach(addRule) }
        adBlocker.saveHostsRules(context).getOrThrow()
        val restored = AdBlocker()
        restored.loadHostsRules(context).getOrThrow()
        restored.setEnabled(true)
        val url = "https://cdn.example/img/preADSlot.test/post"
        assertThat(restored.shouldBlock(url, resourceType = "image")).isTrue()
        assertThat(restored.shouldBlock(url, resourceType = "script")).isFalse()
        assertThat(restored.shouldBlock("https://allowed.example/img/ads", resourceType = "image")).isFalse()
        assertThat(restored.getCompiledRulesText()).contains("adslot.example\$image")
        restored.removeRule("ads\$image")
        assertThat(restored.shouldBlock(url, resourceType = "image")).isFalse()
        assertThat(restored.shouldBlock("https://cdn.example/xadslot.examplez", resourceType = "image")).isTrue()
        restored.clearRules()
        assertThat(restored.shouldBlock("https://cdn.example/xadslot.examplez", resourceType = "image")).isFalse()
    }

    @Test
    fun bundledImageLiteralsMatchRegexSemanticsInUnicodeUrls() = runBlocking {
        val cases = listOf(
            listOf("adslot") to "https://cdn.example/相册/adslot.png",
            listOf("adslot") to "https://cdn.example/相册/clean.png",
            listOf("adslot") to "https://cdn.example/adſlot.png",
            listOf("adsslot") to "https://cdn.example/adßlot.png",
            listOf("ads") to "https://cdn.example/adßlot.png",
            listOf("adsslot", "ad") to "https://cdn.example/adẞlot.png",
            listOf("imagead") to "https://cdn.example/ımagead.png"
        )
        for ((literals, url) in cases) {
            adBlocker.installCompiledRules { addRule ->
                literals.forEach { addRule("${it}\$image") }
            }
            val expected = literals.any {
                Regex(Regex.escape(it), RegexOption.IGNORE_CASE).containsMatchIn(url.lowercase())
            }
            assertThat(adBlocker.shouldBlock(url, resourceType = "image")).isEqualTo(expected)
        }
    }

    @Test
    fun bundledWildcardAnchorsStillMatchAfterRestoringCachedRules() = runBlocking {
        val url = "https://sub.adcdn.example/banner.png"
        adBlocker.installCompiledRules { addRule -> addRule("||*adcdn.example^\$image") }
        assertThat(adBlocker.shouldBlock(url, resourceType = "image")).isTrue()
        adBlocker.saveHostsRules(context).getOrThrow()

        val restored = AdBlocker()
        restored.loadHostsRules(context).getOrThrow()
        restored.setEnabled(true)
        assertThat(restored.shouldBlock(url, resourceType = "image")).isTrue()
    }

    @Test
    fun pathologicalAbpPatternDoesNotCrashParserAndSafeRuleStillApplies() {
        val pathological = "||evil" + "*".repeat(5) + ".test^"
        adBlocker.setEnabled(true)
        adBlocker.addRule(pathological)

        adBlocker.addRule("||safe.example.test^")

        assertThat(adBlocker.shouldBlock("https://safe.example.test/ad.js", resourceType = "script")).isTrue()
    }
}
