package com.webtoapp.core.shell

import android.content.Context
import com.webtoapp.core.adblock.AdBlocker
import java.io.FileNotFoundException
import java.security.MessageDigest

internal const val APP_AD_BLOCK_ASSET = "wta_adblock_compiled.txt"
internal const val SITE_AD_BLOCK_DIRECTORY = "wta_adblock_sites/"

internal data class SiteAdBlock(
    val enabled: Boolean,
    val rules: List<String>,
    val subscriptions: List<String>
) {
    fun asset(parentEnabled: Boolean, parentSubscriptions: List<String>): String {
        if (parentEnabled && subscriptions == parentSubscriptions) return APP_AD_BLOCK_ASSET
        val key = subscriptions.joinToString("") { "${it.length}:$it" }
        val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray())
        val name = digest.joinToString("") { "%02x".format(it) }
        return "$SITE_AD_BLOCK_DIRECTORY$name.txt"
    }
}

internal fun MultiWebSiteShellConfig.ownAdBlock(sitesUseOwnConfig: Boolean): SiteAdBlock? {
    val source = siteShellConfig ?: return null
    if (!enabled || !sitesUseOwnConfig) return null
    return SiteAdBlock(source.adBlockEnabled, source.adBlockRules, source.adBlockSubscriptions)
}

internal suspend fun AdBlocker.installBundledRules(context: Context, rules: List<String>, asset: String) {
    installCompiledRules { addRule ->
        rules.forEach(addRule)
        val bundled = try {
            context.assets.open(asset)
        } catch (_: FileNotFoundException) {
            null
        }
        bundled?.bufferedReader()?.useLines { lines -> lines.forEach(addRule) }
    }
}
