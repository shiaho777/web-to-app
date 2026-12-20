package com.webtoapp.core.engine

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsCallback
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import androidx.browser.customtabs.CustomTabsService
import androidx.browser.customtabs.CustomTabsServiceConnection
import androidx.browser.customtabs.CustomTabsSession
import androidx.browser.trusted.ScreenOrientation
import androidx.browser.trusted.TrustedWebActivityDisplayMode
import androidx.browser.trusted.TrustedWebActivityIntentBuilder
import com.webtoapp.data.model.BrowserLaunchConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal data class BrowserProvider(val packageName: String, val tabs: Boolean, val trusted: Boolean)

internal fun browserProviders(context: Context): List<BrowserProvider> {
    val pm = context.packageManager
    val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.example.org/")).addCategory(Intent.CATEGORY_BROWSABLE)
    val preferred = pm.resolveActivity(web, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
    val services = pm.queryIntentServices(Intent(CustomTabsService.ACTION_CUSTOM_TABS_CONNECTION), PackageManager.GET_RESOLVED_FILTER)
        .filter { it.serviceInfo.exported }.associateBy { it.serviceInfo.packageName }
    return pm.queryIntentActivities(web, PackageManager.MATCH_DEFAULT_ONLY or PackageManager.GET_RESOLVED_FILTER)
        .filter { (it.filter?.countDataAuthorities() ?: 0) == 0 }
        .filter { it.activityInfo.exported && it.activityInfo.packageName != context.packageName }
        .map { it.activityInfo.packageName }.distinct()
        .sortedByDescending { it == preferred }
        .map { name ->
            val service = services[name]
            BrowserProvider(name, service != null, service?.filter?.hasCategory(CustomTabsService.TRUSTED_WEB_ACTIVITY_CATEGORY) == true)
        }
}

internal enum class BrowserResult { OPENED, UNAVAILABLE, UNVERIFIED, INVALID }

internal fun chooseBrowser(providers: List<BrowserProvider>, requested: String): BrowserProvider? =
    if (requested.isBlank()) providers.firstOrNull { it.tabs } ?: providers.firstOrNull()
    else providers.firstOrNull { it.packageName == requested }

internal fun browserFallback(config: BrowserLaunchConfig, provider: BrowserProvider?, preview: Boolean): String {
    if (config.mode == BrowserLaunchConfig.TWA && !preview && config.fallback != BrowserLaunchConfig.CUSTOM_TABS) {
        return config.fallback
    }
    return if (provider?.tabs == true) BrowserLaunchConfig.CUSTOM_TABS else BrowserLaunchConfig.BROWSER
}

private fun orientation(mode: String): Int = when (mode) {
    "PORTRAIT" -> ScreenOrientation.PORTRAIT_PRIMARY
    "LANDSCAPE" -> ScreenOrientation.LANDSCAPE_PRIMARY
    "REVERSE_PORTRAIT" -> ScreenOrientation.PORTRAIT_SECONDARY
    "REVERSE_LANDSCAPE" -> ScreenOrientation.LANDSCAPE_SECONDARY
    "SENSOR_LANDSCAPE" -> ScreenOrientation.LANDSCAPE
    "SENSOR_PORTRAIT" -> ScreenOrientation.PORTRAIT
    else -> ScreenOrientation.DEFAULT
}

private class TrustedSession(private val origin: String) : CustomTabsServiceConnection() {
    val session = CompletableDeferred<CustomTabsSession?>()
    val validated = CompletableDeferred<Boolean>()

    override fun onCustomTabsServiceConnected(name: ComponentName, client: CustomTabsClient) {
        client.warmup(0L)
        session.complete(client.newSession(object : CustomTabsCallback() {
            override fun onRelationshipValidationResult(relation: Int, requestedOrigin: Uri, result: Boolean, extras: Bundle?) {
                val url = requestedOrigin.toString().toHttpUrlOrNull() ?: return
                if (relation == CustomTabsService.RELATION_HANDLE_ALL_URLS && BrowserLaunchConfig.origin(url) == origin) {
                    validated.complete(result)
                }
            }
        }))
    }

    override fun onServiceDisconnected(name: ComponentName) {
        session.complete(null)
        validated.complete(false)
    }

    override fun onNullBinding(name: ComponentName) = onServiceDisconnected(name)
    override fun onBindingDied(name: ComponentName) = onServiceDisconnected(name)
}

internal fun trustedIntent(
    session: CustomTabsSession,
    config: BrowserLaunchConfig,
    uri: Uri,
    origins: List<String>,
    colors: CustomTabColorSchemeParams,
    orientationMode: String
): androidx.browser.trusted.TrustedWebActivityIntent {
    val trusted = TrustedWebActivityIntentBuilder(uri)
        .setAdditionalTrustedOrigins(origins.drop(1))
        .setDefaultColorSchemeParams(colors)
        .setScreenOrientation(orientation(orientationMode))
    if (config.immersive) {
        trusted.setDisplayMode(TrustedWebActivityDisplayMode.ImmersiveMode(true, 0))
    }
    return trusted.build(session)
}

internal suspend fun launchBrowser(
    context: Activity,
    config: BrowserLaunchConfig,
    url: String,
    orientationMode: String,
    preview: Boolean
): BrowserResult {
    if (!config.external || !config.valid(url)) return BrowserResult.INVALID
    val uri = Uri.parse(requireNotNull(config.target(url)).toString())
    val providers = browserProviders(context)
    val provider = chooseBrowser(providers, config.browserPackage)
    val colors = CustomTabColorSchemeParams.Builder().apply {
        if (config.toolbarColor.isNotEmpty()) {
            val color = Color.parseColor(config.toolbarColor)
            setToolbarColor(color)
            setNavigationBarColor(color)
        }
    }.build()
    if (!preview && config.mode == BrowserLaunchConfig.TWA && provider?.trusted == true) {
        val origins = requireNotNull(config.origins(url))
        val connection = TrustedSession(origins.first())
        val bound = try {
            CustomTabsClient.bindCustomTabsService(context, provider.packageName, connection)
        } catch (_: SecurityException) {
            false
        }
        if (bound) {
            try {
                val session = withTimeoutOrNull(4000) { connection.session.await() }
                if (session != null) {
                    val verified = config.fallback == BrowserLaunchConfig.CUSTOM_TABS ||
                        session.validateRelationship(CustomTabsService.RELATION_HANDLE_ALL_URLS, Uri.parse(origins.first()), null) &&
                        withTimeoutOrNull(10000) { connection.validated.await() } == true
                    if (verified) {
                        trustedIntent(session, config, uri, origins, colors, orientationMode)
                            .launchTrustedWebActivity(context)
                        return BrowserResult.OPENED
                    }
                }
            } finally {
                context.unbindService(connection)
            }
        }
    }
    val fallback = provider ?: chooseBrowser(providers, "")
    when (browserFallback(config, fallback, preview)) {
        BrowserLaunchConfig.ERROR -> return if (provider == null) BrowserResult.UNAVAILABLE else BrowserResult.UNVERIFIED
        BrowserLaunchConfig.CUSTOM_TABS -> {
            val tab = CustomTabsIntent.Builder().setDefaultColorSchemeParams(colors).build()
            tab.intent.setPackage(requireNotNull(fallback).packageName)
            tab.launchUrl(context, uri)
        }
        else -> {
            val external = fallback ?: return BrowserResult.UNAVAILABLE
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)
                .setPackage(external.packageName))
        }
    }
    return BrowserResult.OPENED
}
