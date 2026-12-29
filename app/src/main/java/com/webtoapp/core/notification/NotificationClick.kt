package com.webtoapp.core.notification

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import org.json.JSONObject
import java.util.UUID

internal object NotificationClick {
    const val EXTRA = "notification_click_url"
    private val fields = listOf(EXTRA, "url", "clickUrl", "link", "openUrl", "open_url", "click_url", "deepLink", "deep_link")

    private fun first(read: (String) -> String?): String? =
        fields.firstNotNullOfOrNull { read(it)?.trim()?.takeIf(String::isNotEmpty) }

    fun fromJson(message: JSONObject): String? =
        first { message.opt(it) as? String }
            ?: message.optJSONObject("data")?.let { data -> first { data.opt(it) as? String } }

    fun fromIntent(intent: Intent?): String? {
        if (intent == null || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return null
        if (intent.action == Intent.ACTION_SEND || intent.action == Intent.ACTION_SEND_MULTIPLE ||
            intent.action == Intent.ACTION_VIEW && intent.data != null
        ) return null
        if (intent.action != null && intent.action != Intent.ACTION_MAIN && !intent.hasExtra(EXTRA)) return null
        return first(intent::getStringExtra)
    }

    fun pendingIntent(context: Context, url: String): PendingIntent? {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (url.isNotBlank()) {
            intent.action = "${context.packageName}.NOTIFICATION_CLICK.${UUID.randomUUID()}"
            intent.putExtra(EXTRA, url)
        }
        return PendingIntent.getActivity(
            context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }
}
