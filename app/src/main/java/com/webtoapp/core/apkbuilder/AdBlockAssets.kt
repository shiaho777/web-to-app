package com.webtoapp.core.apkbuilder

import com.webtoapp.core.shell.APP_AD_BLOCK_ASSET
import com.webtoapp.core.shell.ownAdBlock

internal suspend fun ApkConfig.compileAdBlockAssets(
    compile: suspend (List<String>) -> String
): Map<String, ByteArray> {
    val sources = linkedMapOf<String, List<String>>()
    if (adBlock.enabled) sources[APP_AD_BLOCK_ASSET] = adBlock.subscriptions
    if (appType == "MULTI_WEB" && multiWeb.sitesUseOwnConfig) {
        for (site in multiWeb.sites) {
            val filter = site.ownAdBlock(multiWeb.sitesUseOwnConfig) ?: continue
            if (filter.enabled) {
                sources[filter.asset(adBlock.enabled, adBlock.subscriptions)] = filter.subscriptions
            }
        }
    }
    return sources.mapValues { (_, subscriptions) -> compile(subscriptions).toByteArray() }
}
