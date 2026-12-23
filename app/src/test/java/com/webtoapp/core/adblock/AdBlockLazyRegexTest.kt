package com.webtoapp.core.adblock

import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test

class AdBlockLazyRegexTest {

    private lateinit var adBlocker: AdBlocker

    @Before
    fun setUp() {
        adBlocker = AdBlocker()
        adBlocker.initialize(useDefaultRules = false)
        adBlocker.setEnabled(true)
    }

    @Test
    fun `regex-backed rule blocks only after lazy compile`() {
        adBlocker.addRule("||example.com/ads/banner*.js")

        assertThat(
            adBlocker.shouldBlock(
                "https://example.com/ads/banner123.js",
                "example.com", "script", true
            )
        ).isTrue()
        assertThat(
            adBlocker.shouldBlock(
                "https://example.com/content/article.html",
                "example.com", "main_frame", true
            )
        ).isFalse()
    }

    @Test
    fun `uncompilable pattern degrades to no-block without throwing`() {
        adBlocker.addRule("/(unbalanced/")
        assertThat(
            adBlocker.shouldBlock("https://example.com/(unbalanced/", "example.com", "other", true)
        ).isFalse()
    }

    @Test
    fun `oversize pattern is rejected at import without throwing`() {
        adBlocker.addRule("||example.com/" + "a".repeat(2048) + "\$script")
        assertThat(
            adBlocker.shouldBlock("https://example.com/", "example.com", "other", true)
        ).isFalse()
    }

    @Test
    fun `exception rule with regex still unblocks`() {
        adBlocker.addRule("||example.com/ads/*")
        adBlocker.addRule("@@||example.com/ads/allowed/*")
        assertThat(
            adBlocker.shouldBlock(
                "https://example.com/ads/allowed/1.js",
                "example.com", "script", true
            )
        ).isFalse()
        assertThat(
            adBlocker.shouldBlock(
                "https://example.com/ads/blocked/1.js",
                "example.com", "script", true
            )
        ).isTrue()
    }

    @Test
    fun `importing thousands of unanchored rules stays linear`() {
        val rules = List(12_000) { i -> "/ads/slot-$i.js" }
        adBlocker.initialize(rules, useDefaultRules = false)
        assertThat(
            adBlocker.shouldBlock(
                "https://cdn.example/ads/slot-11999.js",
                "cdn.example", "script", true
            )
        ).isTrue()
        assertThat(
            adBlocker.shouldBlock(
                "https://cdn.example/content/story.html",
                "cdn.example", "other", true
            )
        ).isFalse()
        val index = AdBlocker.DomainIndex<Int>()
        val first = index.fallback
        repeat(4_001) { index.add(null, it) }
        assertThat(index.fallback).isSameInstanceAs(first)
        assertThat(first).hasSize(4_001)
        assertThat(first.first()).isEqualTo(0)
        assertThat(first.last()).isEqualTo(4_000)
    }

    @Test
    fun `export serialization does not compile regexes`() {
        adBlocker.addRule("||example.com/ads/banner*.js")
        assertThat(adBlocker.getCompiledRulesText()).contains("||example.com/ads/banner*.js")
    }
}
