package com.webtoapp.core.shell

import com.webtoapp.data.model.CleartextPolicy
import com.webtoapp.data.model.resolveCleartext

internal fun cleartextTargets(
    type: String,
    url: String,
    fileScheme: Boolean,
    sites: List<MultiWebSiteShellConfig>
): Set<String> {
    if (type != "MULTI_WEB") return CleartextPolicy.targets(type, url, fileScheme)
    return buildSet {
        for (site in sites.filter { it.enabled }) {
            val nested = site.siteShellConfig
            when {
                nested != null -> addAll(CleartextPolicy.targets(nested.appType, nested.targetUrl, nested.htmlUsesFileScheme))
                site.type == "LOCAL" || site.type == "INLINE_HTML" || site.localFilePath.isNotBlank() ->
                    addAll(CleartextPolicy.loopback)
                else -> addAll(CleartextPolicy.targets("WEB", site.url, false))
            }
        }
    }
}

internal fun ShellConfig.cleartextPolicy() = networkTrustConfig.resolveCleartext(
    cleartextTargets(appType, targetUrl, htmlUsesFileScheme, multiWebConfig.sites)
)
