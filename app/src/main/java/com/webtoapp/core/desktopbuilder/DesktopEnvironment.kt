package com.webtoapp.core.desktopbuilder

import com.webtoapp.data.model.geckoBrowserPolicy
import com.webtoapp.core.privacy.FingerprintGenerator
import com.webtoapp.core.privacy.IsolationConfig
import org.json.JSONObject

internal fun IsolationConfig.desktopEnvironment(): JSONObject? {
    if (!enabled) return null
    val profile = fingerprintConfig
    val generated = FingerprintGenerator.generateFingerprint(profile.fingerprintId)
    return JSONObject()
        .put("seed", generated.canvasNoiseSeed.toInt())
        .put("rotate", profile.regenerateOnLaunch)
        .put("random", profile.randomize)
        .put("threads", profile.hardwareConcurrency?.coerceIn(1, 128))
        .put("memory", profile.deviceMemory?.coerceIn(1, 128))
        .put("platform", profile.platform?.takeIf { it.isNotBlank() })
        .put("vendor", profile.vendor?.takeIf { it.isNotBlank() })
        .put("canvas", protectCanvas)
        .put("audio", protectAudio)
        .put("webgl", protectWebGL)
        .put("fonts", protectFonts)
        .put("relay", blockWebRTC)
        .put("timezone", if (spoofTimezone) customTimezone?.takeIf { it.isNotBlank() } ?: generated.timezone else null)
        .put("language", if (spoofLanguage) customLanguage?.takeIf { it.isNotBlank() }
            ?: generated.language.substringBefore(',').substringBefore(';') else null)
        .put("screen", if (spoofScreen) JSONObject()
            .put("width", (customScreenWidth ?: generated.screenWidth).coerceIn(1, 32768))
            .put("height", (customScreenHeight ?: generated.screenHeight).coerceIn(1, 32768))
            .put("ratio", customDevicePixelRatio?.takeIf { it.isFinite() }?.coerceIn(0.1f, 16f)?.toDouble() ?: 1.0)
            else null)
}

internal fun DesktopProject.geckoPreferences(): String {
    val policy = web.geckoBrowserPolicy
    val isolation = app.apkExportConfig?.isolationConfig?.takeIf { it.enabled }
    return buildString {
        fun boolean(name: String, value: Boolean) {
            appendLine("Services.prefs.setBoolPref('$name',$value);")
        }
        fun number(name: String, value: Int) {
            appendLine("Services.prefs.setIntPref('$name',$value);")
        }
        fun preference(name: String, enabled: Boolean, value: Boolean) {
            if (enabled) boolean(name, value)
            else appendLine("if (Services.prefs.prefHasUserValue('$name')) Services.prefs.clearUserPref('$name');")
        }
        number("permissions.default.camera", if (camera) 0 else 2)
        number("permissions.default.microphone", if (microphone) 0 else 2)
        number("permissions.default.geo", if (location) 0 else 2)
        number("network.cookie.cookieBehavior", policy.cookieBehavior)
        number("network.cookie.cookieBehavior.pbmode", policy.cookieBehavior)
        preference("network.cookie.sameSite.laxByDefault", policy.laxByDefault, true)
        boolean("security.mixed_content.block_active_content", policy.blockActiveContent)
        boolean("security.mixed_content.block_display_content", policy.blockDisplayContent)
        preference("media.peerconnection.ice.relay_only", isolation?.blockWebRTC == true, true)
        preference("media.peerconnection.ice.no_host", isolation?.blockWebRTC == true, true)
        preference("webgl.enable-debug-renderer-info", isolation?.protectWebGL == true, false)
    }
}
