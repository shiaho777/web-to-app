package com.webtoapp.core.kernel

import com.webtoapp.core.appearance.DeviceDisguiseConfig
import com.webtoapp.core.privacy.FingerprintGenerator
import com.webtoapp.core.privacy.IsolationConfig
import com.webtoapp.core.privacy.IsolationManager
import com.webtoapp.data.model.UserAgentMode
import com.webtoapp.data.model.WebViewConfig

val WebViewConfig.selectedBrowser: KernelFlavor
    get() = if (kernelFlavor != KernelFlavor.SYSTEM_DEFAULT) kernelFlavor else userAgentMode.toKernelFlavor()

fun WebViewConfig.selectBrowser(flavor: KernelFlavor): WebViewConfig = copy(
    kernelFlavor = flavor,
    userAgentMode = UserAgentMode.DEFAULT,
    userAgent = null,
    desktopMode = flavor.isDesktop,
    enableKernelDisguise = flavor != KernelFlavor.SYSTEM_DEFAULT
)

enum class IdentitySource { ENGINE, ISOLATION, CUSTOM, DEVICE, PRESET, DESKTOP, LEGACY }

data class ProjectBrowserIdentity(
    val identity: BrowserIdentity,
    val source: IdentitySource,
    val desktop: Boolean
)

fun IsolationConfig?.projectUserAgent(): String? {
    val fingerprint = this?.takeIf { it.enabled }?.fingerprintConfig ?: return null
    return fingerprint.customUserAgent?.trim()?.takeIf { it.isNotEmpty() }
        ?: FingerprintGenerator.generateFingerprint(fingerprint.fingerprintId).userAgent
}

fun WebViewConfig.browserIdentity(
    device: DeviceDisguiseConfig? = null,
    isolationAgent: String? = null,
    desktopAgent: String? = KernelFlavor.BLINK_CHROME_DESKTOP.profile.userAgent
): ProjectBrowserIdentity {
    return BrowserIdentityResolver.project(
        selectedBrowser, userAgentMode, customUserAgent, desktopMode, desktopAgent, userAgent,
        device?.takeIf { it.enabled }?.generateUserAgent(), device?.requiresDesktopViewport() == true, isolationAgent
    )
}

internal fun WebViewConfig.runtimeBrowserIdentity(
    device: DeviceDisguiseConfig? = null,
    desktopAgent: String? = null
): ProjectBrowserIdentity = browserIdentity(
    device, IsolationManager.getInitializedInstance()?.getUserAgent(), desktopAgent
)

internal fun ProjectBrowserIdentity.pageScript(config: WebViewConfig, device: DeviceDisguiseConfig?): String = buildString {
    if (config.enableKernelDisguise && config.kernelDisguiseLevel != com.webtoapp.data.model.KernelDisguiseLevel.BASIC) {
        append(BrowserKernel.getBuildTimeKernelJs()).append("\n;")
    }
    identity.profile?.let { append(it.buildFlavorJs()).append("\n;") }
    if (source == IdentitySource.DEVICE && device != null) append(device.generateSpoofScript()).append("\n;")
}
