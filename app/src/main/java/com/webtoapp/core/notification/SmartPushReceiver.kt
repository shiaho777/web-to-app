package com.webtoapp.core.notification

import com.webtoapp.ui.design.WtaNativeDialog
import android.app.Activity
import android.content.Context
import com.webtoapp.core.i18n.Strings
import android.os.Handler
import android.os.Looper
import com.webtoapp.WebToAppApplication
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.shell.ShellConfig
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.unifiedpush.android.connector.FailedReason
import org.unifiedpush.android.connector.MessagingReceiver
import org.unifiedpush.android.connector.UnifiedPush
import org.unifiedpush.android.connector.data.PushEndpoint
import org.unifiedpush.android.connector.data.PushMessage
import org.unifiedpush.android.connector.data.ResolvedDistributor
import java.util.concurrent.TimeUnit

class SmartPushReceiver : MessagingReceiver() {
    private data class Target(val url: String, val vapid: String) {
        val id = NoticeState.hash("$url\n$vapid")
    }

    companion object {
        private val client by lazy {
            OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
                .callTimeout(7, TimeUnit.SECONDS).build()
        }
        private val main = Handler(Looper.getMainLooper())
        private var lastAttempt = ""
        private var attemptedAt = 0L
        private var asking = false
        private var offered = false

        private fun confirm(context: Context, config: ShellConfig, dest: Target, provider: String): Boolean {
            val identity = NoticeState.hash(dest.id + "/" + provider)
            val choice = NoticeState.update(context) { it.optString("pushConsent") }
            if (choice == identity) return true
            if (choice.startsWith("-") || asking || offered) return false
            val activity = context as? Activity ?: return false
            if (activity.isFinishing || activity.isDestroyed || !activity.hasWindowFocus()) return false
            val prompt = WtaNativeDialog(activity, config)
                .setTitle(Strings.notificationConfigTitle)
                .setMessage(Strings.smartPushConsent + "\n\n" + dest.url + "\n" + provider)
                .setPositiveButton(Strings.enable) { _, _ ->
                    NoticeState.update(context) { it.put("pushConsent", identity) }
                    resume(activity, config)
                }
                .setNegativeButton(Strings.cancel) { _, _ ->
                    NoticeState.update(context) { it.put("pushConsent", "-$identity") }
                    unregister(context)
                }
                .setOnDismissListener { asking = false }
                .create()
            prompt.show()
            asking = true
            offered = true
            return false
        }

        private fun target(config: ShellConfig, raw: String): Target? {
            if (!config.notificationEnabled || config.notificationConfig?.background != true ||
                config.appType != "WEB" || config.webViewConfig.clearBrowsingDataOnLaunch ||
                raw.length !in 1..2048) return null
            val base = config.targetUrl.toHttpUrlOrNull() ?: return null
            val data = try {
                JSONObject(raw)
            } catch (_: org.json.JSONException) {
                return null
            }
            val url = data.optString("url").toHttpUrlOrNull() ?: return null
            if (!base.isHttps || !url.isHttps || base.host != url.host || base.port != url.port ||
                url.username.isNotEmpty() || url.password.isNotEmpty() || url.query != null || url.fragment != null) return null
            val key = data.optString("vapid")
            if (key.isNotEmpty() && !Regex("B[A-Za-z0-9_-]{86}").matches(key)) return null
            return Target(url.toString(), key)
        }

        private fun current(context: Context, config: ShellConfig): Target? {
            val raw = NoticeState.update(context) { if (it.optBoolean("paused")) "" else it.optString("pushTarget") }
            return target(config, raw)
        }

        fun discover(context: Context, config: ShellConfig, raw: String) {
            if (target(config, raw) == null || NoticeState.paused(context)) return
            NoticeState.update(context) { it.put("pushTarget", raw) }
            resume(context, config)
        }

        fun resume(context: Context, config: ShellConfig) {
            val app = context.applicationContext
            main.post {
                try {
                    val dest = current(app, config)
                    if (dest == null || !PushNotificationHelper.canPostNotifications(app)) {
                        unregister(app)
                        return@post
                    }
                    val now = android.os.SystemClock.elapsedRealtime()
                    if (dest.id == lastAttempt && now - attemptedAt < 300000L) return@post
                    val provider = UnifiedPush.getAckDistributor(app)
                        ?: (UnifiedPush.resolveDefaultDistributor(app) as? ResolvedDistributor.Found)?.packageName
                        ?: return@post
                    if (provider == app.packageName) return@post
                    val previous = NoticeState.update(app) { it.optString("pushInstance") }
                    if (previous.isNotBlank() && previous != dest.id) unregister(app)
                    if (!confirm(context, config, dest, provider)) return@post
                    if (UnifiedPush.getSavedDistributor(app) != provider) UnifiedPush.saveDistributor(app, provider)
                    NoticeState.update(app) { it.put("pushInstance", dest.id) }
                    lastAttempt = dest.id
                    attemptedAt = now
                    UnifiedPush.register(app, dest.id, vapid = dest.vapid.takeIf(String::isNotBlank))
                } catch (error: Exception) {
                    AppLogger.w("SmartPush", "Push distributor unavailable")
                }
            }
        }

        fun manage(activity: Activity) {
            val config = WebToAppApplication.shellMode.getConfig()
            val dest = if (config != null) current(activity, config) else null
            if (dest == null || config == null) {
                activity.finish()
                return
            }
            val active = NoticeState.update(activity) { it.optString("pushInstance") == dest.id }
            WtaNativeDialog(activity, config)
                .setTitle(Strings.notificationConfigTitle)
                .setMessage(Strings.smartPushConsent + "\n\n" + dest.url)
                .setPositiveButton(if (active) Strings.disable else Strings.enable) { _, _ ->
                    if (active) {
                        NoticeState.update(activity) { it.put("pushConsent", "-disabled") }
                        unregister(activity)
                    } else {
                        val provider = UnifiedPush.getAckDistributor(activity)
                            ?: (UnifiedPush.resolveDefaultDistributor(activity) as? ResolvedDistributor.Found)?.packageName
                        if (provider != null) {
                            NoticeState.update(activity) { it.put("pushConsent", NoticeState.hash(dest.id + "/" + provider)) }
                            resume(activity, config)
                        } else {
                            android.widget.Toast.makeText(activity, Strings.failed, android.widget.Toast.LENGTH_LONG).show()
                        }
                    }
                }
                .setNegativeButton(Strings.cancel, null)
                .setOnDismissListener { activity.finish() }
                .show()
        }

        fun unregister(context: Context) {
            val previous = NoticeState.update(context) { state ->
                state.optString("pushInstance").also { state.remove("pushInstance") }
            }
            if (previous.isBlank()) return
            lastAttempt = ""
            try {
                UnifiedPush.unregister(context, previous)
            } catch (error: Exception) {
                AppLogger.w("SmartPush", "Could not remove distributor registration")
            }
        }

        private fun allowed(context: Context, instance: String): Pair<ShellConfig, Target>? {
            val mode = WebToAppApplication.shellMode
            if (!mode.isShellMode() || !PushNotificationHelper.canPostNotifications(context)) return null
            val config = mode.getConfig() ?: return null
            val dest = current(context, config) ?: return null
            val provider = UnifiedPush.getAckDistributor(context) ?: return null
            val identity = NoticeState.hash(dest.id + "/" + provider)
            val active = NoticeState.update(context) {
                it.optString("pushInstance") == instance && it.optString("pushConsent") == identity
            }
            if (instance != dest.id || !active) return null
            return config to dest
        }
    }

    override fun onNewEndpoint(context: Context, endpoint: PushEndpoint, instance: String) {
        val keys = endpoint.pubKeySet ?: return
        val address = endpoint.url.toHttpUrlOrNull() ?: return
        if (endpoint.temporary || !address.isHttps || address.username.isNotEmpty() || address.password.isNotEmpty() ||
            address.fragment != null || endpoint.url.length > 1000) return
        val pending = goAsync()
        Thread({
            try {
                val (_, dest) = allowed(context, instance) ?: return@Thread
                val subscription = JSONObject().put("endpoint", endpoint.url)
                    .put("keys", JSONObject().put("p256dh", keys.pubKey).put("auth", keys.auth))
                val request = Request.Builder().url(dest.url)
                    .post(subscription.toString().toRequestBody("application/json".toMediaType())).build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) AppLogger.w("SmartPush", "Subscription declined")
                }
            } catch (error: Exception) {
                AppLogger.w("SmartPush", "Subscription delivery failed")
            } finally {
                pending.finish()
            }
        }, "notification-subscription").start()
    }

    override fun onMessage(context: Context, message: PushMessage, instance: String) {
        if (!message.decrypted || message.content.size !in 1..4096) return
        val (config, _) = allowed(context, instance) ?: return
        SmartNotifications.receive(context, String(message.content, Charsets.UTF_8), config.appName,
            config.notificationConfig?.clickUrl.orEmpty(), false)
    }

    override fun onRegistrationFailed(context: Context, reason: FailedReason, instance: String) {
        AppLogger.w("SmartPush", "Push registration failed: $reason")
    }

    override fun onUnregistered(context: Context, instance: String) {
        NoticeState.update(context) {
            if (it.optString("pushInstance") == instance) it.remove("pushInstance")
            Unit
        }
    }
}

class SmartPushSettingsActivity : Activity() {
    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        SmartPushReceiver.manage(this)
    }
}
