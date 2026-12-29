package com.webtoapp.core.kernel

import com.webtoapp.data.model.UserAgentMode

data class BrowserIdentity(
    val userAgent: String?,
    val profile: KernelFlavorProfile?
) {
    val isNoOp: Boolean
        get() = userAgent.isNullOrBlank() && profile == null

    companion object {
        val SYSTEM_DEFAULT = BrowserIdentity(userAgent = null, profile = null)
    }
}

object BrowserIdentityResolver {
    fun resolve(
        flavor: KernelFlavor,
        legacyMode: UserAgentMode,
        customUserAgent: String?,
        desktopMode: Boolean,
        desktopUserAgent: String?,
        legacyUserAgent: String?,
        deviceDisguiseUserAgent: String?
    ): BrowserIdentity = project(
        if (flavor == KernelFlavor.SYSTEM_DEFAULT) legacyMode.toKernelFlavor() else flavor,
        legacyMode, customUserAgent, desktopMode, desktopUserAgent, legacyUserAgent,
        deviceDisguiseUserAgent, false, null
    ).identity

    internal fun project(
        preset: KernelFlavor,
        userAgentMode: UserAgentMode,
        customUserAgent: String?,
        desktopMode: Boolean,
        desktopAgent: String?,
        userAgent: String?,
        deviceUserAgent: String?,
        deviceDesktop: Boolean,
        isolationAgent: String?
    ): ProjectBrowserIdentity {
        val custom = customUserAgent?.trim()?.takeIf { userAgentMode == UserAgentMode.CUSTOM && it.isNotEmpty() }
        val deviceAgent = deviceUserAgent?.trim()?.takeIf { it.isNotEmpty() }
        val isolated = isolationAgent?.trim()?.takeIf { it.isNotEmpty() }
        val source = when {
            isolated != null -> IdentitySource.ISOLATION
            custom != null -> IdentitySource.CUSTOM
            deviceAgent != null -> IdentitySource.DEVICE
            preset != KernelFlavor.SYSTEM_DEFAULT -> IdentitySource.PRESET
            desktopMode -> IdentitySource.DESKTOP
            !userAgent.isNullOrBlank() -> IdentitySource.LEGACY
            else -> IdentitySource.ENGINE
        }
        val explicit = when (source) {
            IdentitySource.ISOLATION -> isolated
            IdentitySource.CUSTOM -> custom
            IdentitySource.DEVICE -> deviceAgent
            IdentitySource.LEGACY -> userAgent?.trim()
            else -> null
        }
        val resolved = when {
            explicit != null -> BrowserIdentity(explicit, UserAgentProfileDeriver.derive(explicit))
            source == IdentitySource.PRESET -> BrowserIdentity(preset.profile.userAgent, preset.profile)
            source == IdentitySource.DESKTOP && desktopAgent != null ->
                BrowserIdentity(desktopAgent, UserAgentProfileDeriver.derive(desktopAgent))
            else -> BrowserIdentity.SYSTEM_DEFAULT
        }
        val desktop = when (source) {
            IdentitySource.PRESET -> preset.isDesktop
            IdentitySource.DEVICE -> deviceDesktop || resolved.profile?.mobile == false
            IdentitySource.ISOLATION -> resolved.profile?.mobile == false
            else -> desktopMode
        }
        return ProjectBrowserIdentity(resolved, source, desktop)
    }
}

internal object UserAgentProfileDeriver {

    private val CHROME_VERSION = Regex("""Chrome/(\d+)""")
    private val EDGE_VERSION = Regex("""Edg(?:A|ios)?/(\d+)""")
    private val FIREFOX_VERSION = Regex("""Firefox/(\d+)""")
    private val SAFARI_VERSION = Regex("""Version/(\d+)""")

    private val WINDOWS = Regex("""Windows NT (\d+)\.(\d+)""")
    private val MACOS = Regex("""Mac OS X (\d+)[_.](\d+)""")
    private val IOS = Regex("""(?:iPhone|iPad); CPU (?:iPhone )?OS (\d+)[_.](\d+)""")
    private val ANDROID = Regex("""Android (\d+)""")

    fun derive(userAgent: String): KernelFlavorProfile? {
        val platform = platformOf(userAgent) ?: return null
        val chromeMajor = CHROME_VERSION.find(userAgent)?.groupValues?.get(1)
        val isChromium = chromeMajor != null
        val isEdge = EDGE_VERSION.containsMatchIn(userAgent)

        val brands = when {
            isEdge && chromeMajor != null -> listOf(
                KernelBrand("Not_A Brand", "24", "24.0.0.0"),
                KernelBrand("Chromium", chromeMajor, "$chromeMajor.0.0.0"),
                KernelBrand("Microsoft Edge", chromeMajor, "$chromeMajor.0.0.0")
            )
            isChromium && chromeMajor != null -> listOf(
                KernelBrand("Not_A Brand", "24", "24.0.0.0"),
                KernelBrand("Chromium", chromeMajor, "$chromeMajor.0.0.0"),
                KernelBrand("Google Chrome", chromeMajor, "$chromeMajor.0.0.0")
            )


            else -> emptyList()
        }

        return KernelFlavorProfile(
            flavor = KernelFlavor.SYSTEM_DEFAULT,
            userAgent = userAgent,
            vendor = when {
                isChromium -> "Google Inc."
                userAgent.contains("Safari") -> "Apple Computer, Inc."
                else -> ""
            },
            hasWindowChrome = isChromium,
            supportsClientHints = isChromium,
            brands = brands,
            mobile = userAgent.contains("Mobile"),
            platform = platform.first,
            platformVersion = platform.second,
            fullVersion = if (isChromium && chromeMajor != null) "$chromeMajor.0.0.0" else "",
            architecture = architectureOf(userAgent, platform.first),
            bitness = "64",
            model = ""
        )
    }

    private fun architectureOf(userAgent: String, platform: String): String {
        val desktop = platform == "Windows" || platform == "macOS" || platform == "Linux"
        if (!desktop) return ""
        if (userAgent.contains("aarch64") || userAgent.contains("ARM64")) return "arm"
        if (
            platform == "Windows" ||
            userAgent.contains("Win64") ||
            userAgent.contains("x64") ||
            userAgent.contains("x86_64") ||
            userAgent.contains("Intel")
        ) {
            return "x86"
        }
        return ""
    }

    private fun platformOf(userAgent: String): Pair<String, String>? {
        ANDROID.find(userAgent)?.let {
            return "Android" to "${it.groupValues[1]}.0.0"
        }
        IOS.find(userAgent)?.let {
            return "iOS" to "${it.groupValues[1]}.${it.groupValues[2]}.0"
        }
        WINDOWS.find(userAgent)?.let {
            return "Windows" to "${it.groupValues[1]}.${it.groupValues[2]}.0"
        }
        MACOS.find(userAgent)?.let {
            return "macOS" to "${it.groupValues[1]}.${it.groupValues[2]}.0"
        }
        if (userAgent.contains("Linux")) return "Linux" to ""
        return null
    }
}
