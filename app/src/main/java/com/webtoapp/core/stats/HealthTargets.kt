package com.webtoapp.core.stats

import com.webtoapp.data.dao.WebAppStartupCandidate
import com.webtoapp.data.model.AppType
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.UUID

internal data class HealthKey(val appId: Long, val siteId: String = "")

internal data class HealthTarget(
    val url: String,
    val updatedAt: Long,
    val projectUrl: String = url,
    val name: String = "",
    val siteAntiCapture: Boolean = false
)

internal val AppHealthRecord.key get() = HealthKey(appId, siteId)

internal data class HealthSite(val key: HealthKey, val target: HealthTarget, val record: AppHealthRecord?) {
    val status get() = record?.status ?: HealthStatus.UNKNOWN
}

internal fun List<WebAppStartupCandidate>.healthTargets(): Map<HealthKey, HealthTarget> = buildMap {
    for (app in this@healthTargets) {
        if (app.appType == AppType.WEB && app.url.toHttpUrlOrNull() != null) {
            put(HealthKey(app.id), HealthTarget(app.url, app.updatedAt, name = app.name))
            continue
        }
        if (app.appType != AppType.MULTI_WEB) continue
        val config = app.multiWebConfig ?: continue
        val used = mutableSetOf<String>()
        for (site in config.sites) {
            if (site.appType != "WEB" || (site.type != "URL" && site.type != "EXISTING")) continue
            if (site.localFilePath.isNotBlank() || site.url.toHttpUrlOrNull() == null) continue
            val id = site.id.ifBlank { site.siteProjectId }.ifBlank {
                "legacy-${UUID.nameUUIDFromBytes("${site.sourceAppId}|${site.url}".toByteArray())}"
            }
            var unique = id
            var suffix = 1
            while (!used.add(unique)) unique = "$id-${suffix++}"
            if (!site.enabled) continue
            put(HealthKey(app.id, unique), HealthTarget(
                url = site.url,
                updatedAt = app.updatedAt,
                projectUrl = app.url,
                name = site.name.ifBlank { site.url },
                siteAntiCapture = config.sitesUseOwnConfig && site.webViewConfig?.antiCapture == true
            ))
        }
    }
}

internal fun healthSites(
    targets: Map<HealthKey, HealthTarget>,
    records: List<AppHealthRecord>
): List<HealthSite> {
    val latest = records.associateBy { it.key }
    return targets.map { (key, target) ->
        HealthSite(key, target, latest[key]?.takeIf { it.url == target.url })
    }
}

internal fun List<HealthSite>.projectHealth(): HealthStatus = when {
    isEmpty() || any { it.status == HealthStatus.UNKNOWN } -> HealthStatus.UNKNOWN
    all { it.status == HealthStatus.OFFLINE } -> HealthStatus.OFFLINE
    any { it.status == HealthStatus.OFFLINE } -> HealthStatus.PARTIAL
    any { it.status == HealthStatus.SLOW } -> HealthStatus.SLOW
    else -> HealthStatus.ONLINE
}
