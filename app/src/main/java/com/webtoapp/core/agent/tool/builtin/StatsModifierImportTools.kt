package com.webtoapp.core.agent.tool.builtin

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.webtoapp.core.agent.tool.Tool
import com.webtoapp.core.agent.tool.ToolContext
import com.webtoapp.core.agent.tool.ToolResult
import com.webtoapp.core.appmodifier.AppCloner
import com.webtoapp.core.appmodifier.AppFilterType
import com.webtoapp.core.appmodifier.AppListProvider
import com.webtoapp.core.appmodifier.AppModifyConfig
import com.webtoapp.core.appmodifier.AppModifyResult
import com.webtoapp.core.appmodifier.InstalledAppInfo
import com.webtoapp.core.stats.AppHealthMonitor
import com.webtoapp.core.stats.AppHealthRecord
import com.webtoapp.core.stats.AppStatsRepository
import com.webtoapp.core.stats.BatchImportService
import com.webtoapp.core.stats.HealthKey
import kotlinx.coroutines.flow.first
import org.koin.java.KoinJavaComponent
import java.util.concurrent.ConcurrentHashMap

class GetUsageStatsTool : Tool {
    override val name = "GetUsageStats"
    override val description = """
        Get usage statistics for apps: overall totals, or per-app stats (launch count, total usage time).
        Pass appId for a single app's stats.
    """.trimIndent()
    override val parametersSchema: JsonElement = jsonSchema {
        integer("appId", "Get stats for a single app only.")
    }
    override fun isReadOnly() = true
    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val repo = KoinJavaComponent.get<AppStatsRepository>(AppStatsRepository::class.java, null, null)
        val appId = args.get("appId")?.asLong
        if (appId != null) {
            val stats = repo.allStats.first().firstOrNull { it.appId == appId }
                ?: return ToolResult.ok("No usage stats for app $appId.")
            return ToolResult.ok("App $appId: launches=${stats.launchCount}, totalUsage=${stats.totalUsageMs}ms, lastSession=${stats.lastSessionDurationMs}ms")
        }
        val overall = repo.getOverallStats()
        return ToolResult.ok(buildString {
            appendLine("Overall: launches=${overall.totalLaunchCount}, totalUsage=${overall.formattedTotalUsage}, activeApps=${overall.activeAppCount}, avgSession=${overall.formattedAvgSession}")
        }.trimEnd())
    }
}

class CheckAppHealthTool : Tool {
    override val name = "CheckAppHealth"
    override val description = """
        Check HTTP or HTTPS health for web apps using each project's CA settings. Confirm HEAD responses of 404, 405 or 501 and ambiguous LuCI sign-in pages with one GET to the original URL.
        Basic authentication challenges (401) and LuCI sign-in pages (401 or 403) count as reachable. The check does not sign in or verify protected content.
        Include each enabled HTTP(S) website in multi-site apps. Pass appId for one project or omit it to check all projects.
        To recheck a single site, supply its appId and the siteId from a previous result.
    """.trimIndent()
    override val parametersSchema: JsonElement = jsonSchema {
        integer("appId", "Check a single app only.")
        string("siteId", "Limit the check to one site in the specified multi-site app.")
    }
    override fun isReadOnly() = false
    override fun activityDescription(args: JsonObject): String? =
        args.get("appId")?.asLong?.let { "Checking URL health of app $it" }
            ?: "Checking URL health of all apps"
    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val monitor = KoinJavaComponent.get<AppHealthMonitor>(AppHealthMonitor::class.java, null, null)
        val appId = args.get("appId")?.asLong
        val siteId = args.get("siteId")?.asString?.takeIf { it.isNotBlank() }
        if (siteId != null && appId == null) return ToolResult.error("CheckAppHealth: siteId requires appId.")
        val targets = monitor.targets.first().filterKeys {
            (appId == null || it.appId == appId) && (siteId == null || it.siteId == siteId)
        }
        if (targets.isEmpty()) {
            if (appId == null) return ToolResult.ok("No HTTP(S) websites found.")
            return ToolResult.error("CheckAppHealth: no matching HTTP(S) websites in app $appId.")
        }
        val records = ConcurrentHashMap<HealthKey, AppHealthRecord>()
        monitor.checkUrls(targets) { key, record -> if (record != null) records[key] = record }
        val lines = targets.entries.joinToString("\n") { (key, target) ->
            val site = if (key.siteId.isEmpty()) "" else " siteId=${key.siteId} name=${target.name}"
            val result = records[key]?.let { "status=${it.status} code=${it.httpStatusCode} time=${it.responseTimeMs}ms" }
                ?: "project changed during check"
            "- appId=${key.appId}$site $result"
        }
        return ToolResult.ok("${records.size} health record(s):\n$lines")
    }
}

class ListInstalledAppsTool : Tool {
    override val name = "ListInstalledApps"
    override val description = """
        List installed apps on the device (for the App Modifier feature). Returns package name, name, and size.
        Use this before cloning or modifying an installed app.
    """.trimIndent()
    override val parametersSchema: JsonElement = jsonSchema {
        enum("filter", listOf("ALL", "USER", "SYSTEM"), "Filter app type. Default: USER.")
        string("query", "Search by app name or package name.")
    }
    override fun isReadOnly() = true
    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val provider = AppListProvider(ctx.androidContext)
        val filterStr = args.get("filter")?.asString ?: "USER"
        val filter = runCatching { AppFilterType.valueOf(filterStr) }.getOrDefault(AppFilterType.USER)
        val query = args.get("query")?.asString ?: ""
        val apps = provider.getInstalledApps(filter, query)
        if (apps.isEmpty()) return ToolResult.ok("No installed apps found.")
        val lines = apps.take(50).joinToString("\n") { a ->
            "- ${a.packageName}  \"${a.appName}\"  ${a.formattedSize}"
        }
        return ToolResult.ok("${apps.size} app(s)" + (if (apps.size > 50) " (showing first 50)" else "") + ":\n$lines")
    }
}

class CloneAppTool : Tool {
    override val name = "CloneApp"
    override val description = """
        Clone an installed app: create a modified copy with a new name/icon and install it.
        The clone gets a new package name by default; pass newPackageName to choose a valid,
        non-installed package. Cannot use a custom icon with clone mode.
    """.trimIndent()
    override val parametersSchema: JsonElement = jsonSchema {
        string("packageName", "Package name of the app to clone.", required = true)
        string("newName", "New display name for the clone.")
        string("newPackageName", "Optional package name for the clone. Defaults to a generated unique package.")
    }
    override fun isReadOnly() = false
    override fun activityDescription(args: JsonObject): String? =
        args.get("packageName")?.asString?.let { "Cloning app $it" }
    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val pkg = args.get("packageName")?.asString ?: return ToolResult.error("CloneApp: missing `packageName`.")
        val newName = args.get("newName")?.asString ?: ""
        val newPackageName = args.get("newPackageName")?.asString?.trim()?.takeIf { it.isNotBlank() }
        val provider = AppListProvider(ctx.androidContext)
        val info = provider.getAppInfo(pkg) ?: return ToolResult.error("CloneApp: app $pkg not found.")
        val config = AppModifyConfig(
            originalApp = info,
            newAppName = newName.ifBlank { info.appName },
            newPackageName = newPackageName
        )
        val cloner = AppCloner(ctx.androidContext)
        return when (val result = cloner.cloneAndInstall(config)) {
            is AppModifyResult.CloneSuccess -> ToolResult.ok("Clone built and installer launched: ${result.apkPath}")
            is AppModifyResult.Error -> ToolResult.error("CloneApp failed: ${result.message}")
            else -> ToolResult.ok("Clone result: $result")
        }
    }
}

class BatchImportAppsTool : Tool {
    override val name = "BatchImportApps"
    override val description = """
        Import new web apps from either a text block of app names and URLs (one per line, supports
        Markdown links, pipe/tab/comma separators, bare URLs) or a single JSON template produced by
        ExportAppTemplate. Pass mode="template" with the template JSON in `text` to restore an
        exported app's configuration; the default mode="text" parses name/URL lines. Skips URLs
        that already exist.
    """.trimIndent()
    override val parametersSchema: JsonElement = jsonSchema {
        string("text", "Text to parse and import (one app per line), or a template JSON when mode=template.", required = true)
        enum("mode", listOf("text", "template"), "Import mode (default: text). Use template for ExportAppTemplate JSON.")
    }
    override fun isReadOnly() = false
    override fun activityDescription(args: JsonObject): String? = "Batch importing apps"
    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val text = args.get("text")?.asString ?: return ToolResult.error("BatchImportApps: missing `text`.")
        val mode = args.get("mode")?.takeIf { !it.isJsonNull }?.asString ?: "text"
        val service = BatchImportService(ctx.androidContext, ctx.appRepository)
        if (mode == "template") {
            val template = service.parseTemplate(text)
                ?: return ToolResult.error("BatchImportApps: `text` is not a valid app template JSON.")
            val normalized = service.normalizeUrl(template.url)
                ?: return ToolResult.error("BatchImportApps: template has an invalid url '${template.url}'.")
            val existing = ctx.appRepository.getAllUrls()
                .mapNotNull { service.normalizeUrl(it)?.lowercase(java.util.Locale.US) }
                .toHashSet()
            if (normalized.lowercase(java.util.Locale.US) in existing) {
                return ToolResult.ok("Skipped template \"${template.name}\": an app with this URL already exists.")
            }
            val id = service.importFromTemplate(template)
            return ToolResult.ok("Imported template \"${template.name}\" as app id=$id.")
        }
        if (mode != "text") {
            return ToolResult.error("BatchImportApps: unknown mode '$mode' (valid: text/template).")
        }
        val parseResult = service.parseTextDetailed(text)
        if (parseResult.entries.isEmpty()) {
            return ToolResult.error("BatchImportApps: no valid app entries found. Invalid lines: ${parseResult.invalidLineCount}")
        }
        val importResult = service.importEntriesDetailed(parseResult.entries)
        return ToolResult.ok("Imported ${importResult.imported} app(s). Skipped ${importResult.skippedDuplicate} duplicate(s), ${importResult.skippedInvalid} invalid.")
    }
}

class ExportAppTemplateTool : Tool {
    override val name = "ExportAppTemplate"
    override val description = """
        Export an app's configuration as a shareable JSON template. Re-import it with
        BatchImportApps using mode="template" (pass the JSON as `text`), or share it with others.
        Returns the template JSON.
    """.trimIndent()
    override val parametersSchema: JsonElement = jsonSchema {
        integer("appId", "The app id to export as template.", required = true)
    }
    override fun isReadOnly() = true
    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val appId = args.get("appId")?.asLong ?: return ToolResult.error("ExportAppTemplate: missing `appId`.")
        val app = ctx.appRepository.getWebApp(appId) ?: return ToolResult.error("ExportAppTemplate: app $appId not found.")
        val service = BatchImportService(ctx.androidContext, ctx.appRepository)
        val template = service.exportAsTemplate(app)
        return ToolResult.ok("Template for \"${app.name}\":\n$template")
    }
}
