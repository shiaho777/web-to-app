package com.webtoapp.core.agent.tool.builtin

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.webtoapp.core.agent.permission.PermissionRequest
import com.webtoapp.core.agent.permission.PermissionResponse
import com.webtoapp.core.agent.tool.Tool
import com.webtoapp.core.agent.tool.ToolContext
import com.webtoapp.core.agent.tool.ToolResult

class PreviewTool : Tool {
    override val name = "preview"

    override val description = """
        Inspect a web page in the background without bringing another task to the foreground. The user can watch the live page from the workbench.
        Pass an appId from ListApps or an HTTP(S) url. Repeated calls for the same target in this session reuse the live page. Use reload after editing files.
        Omit script for a snapshot of up to 60 controls tagged data-wta-n. An optional JavaScript function body may inspect or interact with the page and return a value. Scripts require device approval. Each call returns a fresh snapshot. Do not request the entire document.
        This is a system WebView without native bridges. Use manual preview for protected apps, custom certificate policies or native features.
    """.trimIndent()

    override val parametersSchema: JsonElement = jsonSchema {
        integer("appId", "Saved app id from ListApps. Preferred over url.")
        string("url", "http(s) page to open when there is no saved app.")
        string(
            "script",
            "Optional JavaScript function body run in the page. Return the value you need. Empty means snapshot only."
        )
        boolean("reload", "Reload the target before inspection after content changes.", default = false)
        integer(
            "waitMs",
            "Optional pause after the script, before the snapshot. 0 to 1500. Use it when a click needs a moment to paint.",
            default = 0
        )
    }

    override fun isReadOnly() = false

    override fun activityDescription(args: JsonObject): String? {
        val appId = args.get("appId")?.takeIf { !it.isJsonNull }?.asLong
        if (appId != null && appId > 0) return "Previewing app $appId"
        val url = args.get("url")?.takeIf { !it.isJsonNull }?.asString
        if (!url.isNullOrBlank()) return "Previewing $url"
        return "Previewing the open page"
    }

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val appId = args.get("appId")?.takeIf { !it.isJsonNull }?.asLong
        val url = args.get("url")?.takeIf { !it.isJsonNull }?.asString?.trim().orEmpty()
        val script = args.get("script")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
        val waitMs = (args.get("waitMs")?.takeIf { !it.isJsonNull }?.asInt ?: 0)
            .coerceIn(0, PreviewScript.MAX_WAIT_MS)

        if (script.length > PreviewScript.MAX_SCRIPT_CHARS) {
            return ToolResult.error("preview: script is longer than ${PreviewScript.MAX_SCRIPT_CHARS} characters.")
        }
        if (url.isNotEmpty() && !PreviewScript.acceptableHttpUrl(url)) {
            return ToolResult.error("preview: url must be http or https. Use appId for a saved app.")
        }
        if ((appId == null || appId <= 0) && url.isEmpty()) {
            return ToolResult.error("preview: pass appId or url.")
        }
        val app = if (appId != null && appId > 0) {
            ctx.appRepository.getWebApp(appId) ?: return ToolResult.error("preview: app not found")
        } else null
        val document = app?.let { "app/${it.id}" } ?: url
        if (script.isNotBlank() && !confirmScript(ctx, script, document)) {
            return ToolResult.error("preview: the user denied running the script on the device.")
        }
        val result = try {
            ctx.previews.inspect(ctx.androidContext, ctx.sessionId, app, url, script, waitMs, args.get("reload")?.asBoolean == true)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            return ToolResult.error("preview: ${e.message ?: "could not open the preview"}")
        }
        val scriptReport = result.script
        val snapshot = result.snapshot
        val header = buildString {
            append("Preview ").append(document)
            append("\nurl: ").append(result.url)
            result.title?.let { append("\ntitle: ").append(it) }
        }
        val body = if (scriptReport == null) {
            "$header\n\nsnapshot:\n$snapshot"
        } else {
            "$header\n\nscript:\n$scriptReport\n\nsnapshot:\n$snapshot"
        }
        return ToolResult.ok(body)
    }

    private suspend fun confirmScript(ctx: ToolContext, script: String, target: String): Boolean {
        val approvalKey = "${ctx.sessionId}|$target"
        if (ctx.previews.approvedScripts.contains(approvalKey)) return true
        val response = ctx.prompter.request(
            PermissionRequest(
                toolCallId = "preview-${System.nanoTime()}",
                toolName = name,
                activity = "Run a script in the live preview",
                argsPreview = mapOf("script" to script.take(200))
            )
        )
        return when (response) {
            is PermissionResponse.Deny -> false
            is PermissionResponse.AlwaysAllow -> {
                ctx.previews.approvedScripts.add(approvalKey)
                true
            }
            is PermissionResponse.Allow -> true
        }
    }
}
