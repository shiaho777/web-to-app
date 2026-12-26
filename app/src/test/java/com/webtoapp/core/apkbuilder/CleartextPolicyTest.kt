package com.webtoapp.core.apkbuilder

import com.google.common.truth.Truth.assertThat
import com.google.gson.Gson
import com.webtoapp.core.shell.MultiWebSiteShellConfig
import com.webtoapp.core.shell.ShellConfig
import com.webtoapp.core.shell.cleartextPolicy
import com.webtoapp.core.shell.cleartextTargets
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.CleartextMode
import com.webtoapp.data.model.CleartextPolicy
import com.webtoapp.data.model.NetworkTrustConfig
import com.webtoapp.data.model.resolveCleartext
import org.junit.Test

class CleartextPolicyTest {
    @Test
    fun oldSwitchesAndNewDefaultsRemainDistinct() {
        fun read(json: String) = Gson().fromJson(json, NetworkTrustConfig::class.java)
        val empty = read("{}")
        assertThat(empty.trafficMode).isEqualTo(CleartextMode.AUTO)
        assertThat(empty.resolveCleartext(emptySet()).permits("http://example.com")).isFalse()
        assertThat(read("""{"cleartextTrafficPermitted":true}""").trafficMode).isEqualTo(CleartextMode.ALLOW_ALL)
        val legacy = read("""{"cleartextTrafficPermitted":false}""")
        val policy = legacy.resolveCleartext(setOf("example.com"))
        assertThat(policy.hosts).containsExactly("localhost", "127.0.0.1")
        assertThat(policy.permits("http://10.0.2.2")).isFalse()
        assertThat(policy.permits("https://example.com")).isTrue()
        assertThat(legacy.copy(cleartextMode = CleartextMode.BLOCK).resolveCleartext(CleartextPolicy.loopback).hosts).isEmpty()
    }

    @Test
    fun normalizeExactHostsAndRejectInvalidListsWithoutPartialPermission() {
        val valid = "Example.COM, example.com.\n例子.测试； 192.168.2.1 [::1]"
        val trust = NetworkTrustConfig(cleartextMode = CleartextMode.CUSTOM, cleartextHosts = valid)
        val policy = trust.resolveCleartext(emptySet())
        assertThat(policy.hosts).containsExactly("example.com", "xn--fsqu00a.xn--0zwm56d", "192.168.2.1", "::1")
        assertThat(policy.permits("http://EXAMPLE.com:777/path")).isTrue()
        assertThat(policy.permits("http://example.com@other.example/")).isFalse()
        assertThat(policy.permits("http://sub.example.com/")).isFalse()
        assertThat(policy.permits("http://[::1]:3000")).isTrue()
        for (bad in listOf("", " ", "*", "*.com", "http://example.org", "a:80", "a/b", "a@b", "a..b",
            "999.10.1.1", "01.02.03.04", "test<example>", "one.valid\nbad:port")) {
            assertThat(CleartextPolicy.parseHosts(bad)).isNull()
            assertThat(trust.copy(cleartextHosts = bad).resolveCleartext(emptySet()).hosts).isEmpty()
        }
    }

    @Test
    fun automaticMatchesOnlyTheRequiredOrigins() {
        assertThat(CleartextPolicy.targets("WEB", "https://example.org", false)).isEmpty()
        assertThat(CleartextPolicy.targets("WEB", "http://example.org:80/start", false)).containsExactly("example.org")
        for (type in AppType.REQUIRES_PROCESS_EXEC) {
            assertThat(CleartextPolicy.targets(type.name, "", false)).isEqualTo(CleartextPolicy.loopback)
        }
        for (type in listOf("HTML", "FRONTEND")) {
            assertThat(CleartextPolicy.targets(type, "", true)).isEmpty()
            assertThat(CleartextPolicy.targets(type, "", false)).isEqualTo(CleartextPolicy.loopback)
        }
        val sites = listOf(
            MultiWebSiteShellConfig(url = "http://one.test/"),
            MultiWebSiteShellConfig(url = "http://inactive.test/", enabled = false),
            MultiWebSiteShellConfig(url = "https://secure.test/"),
            MultiWebSiteShellConfig(type = "LOCAL", localFilePath = "test.html"),
            MultiWebSiteShellConfig(siteShellConfig = ShellConfig(targetUrl = "http://nested.test"))
        )
        assertThat(cleartextTargets("MULTI_WEB", "", false, sites))
            .containsExactly("one.test", "nested.test", "localhost", "127.0.0.1")
    }

    @Test
    fun shellJsonAndSourceXmlUseTheSameEffectivePolicy() {
        for (mode in CleartextMode.entries) {
            val trust = NetworkTrustConfig(cleartextMode = mode, cleartextHosts = "one.test\ntwo.test")
            val apk = ApkConfig(meta = MetaBlock(
                appName = "Test", packageName = "test.example", targetUrl = "http://entry.test", networkTrustConfig = trust
            ))
            val shell = Gson().fromJson(ApkConfigJsonFactory.create(apk), ShellConfig::class.java)
            assertThat(shell.networkTrustConfig.trafficMode).isEqualTo(mode)
            assertThat(shell.cleartextPolicy()).isEqualTo(apk.cleartextPolicy)
            val xml = NetworkSecurityConfigBuilder.build(trust, apk.cleartextPolicy)
            assertThat(xml).contains("""<base-config cleartextTrafficPermitted="${mode == CleartextMode.ALLOW_ALL}">""")
            assertThat(xml).doesNotContain("10.0.2.2")
            assertThat(xml.contains("<domain-config")).isEqualTo(apk.cleartextPolicy.hosts.isNotEmpty())
            for (host in apk.cleartextPolicy.hosts) assertThat(xml).contains(""">${host}</domain>""")
        }
    }
}
