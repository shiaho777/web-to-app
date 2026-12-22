package com.webtoapp.core.agent

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.webtoapp.data.converter.Converters
import com.webtoapp.data.model.MultiWebAppearance
import com.webtoapp.data.model.MultiWebConfig
import com.webtoapp.data.model.MultiWebPicture
import com.webtoapp.data.model.withStableCardColors
import java.util.UUID

internal object MultiWebAgentConfig {
    private val choices = mapOf(
        "displayMode" to "TABS|TOP_TABS|CARDS|DRAWER|FEED",
        "drawerEntry" to "FLOATING|BAR", "drawerFabAnchor" to "TOP_END|BOTTOM_START",
        "startTab" to "LAST|SITE",
        "tabContent" to "AUTO|BOTH|ICONS|TEXT", "tabWidth" to "AUTO|EQUAL|SCROLL",
        "tabIndicator" to "AUTO|DOT|LINE|FILL", "tabBackground" to "AUTO|PAGE|THEME|CUSTOM",
        "swipeArea" to "PAGE|BAR|EDGE", "tabAnimation" to "AUTO|SLIDE|FADE|NONE",
        "reselectAction" to "NONE|RELOAD|TOP|HOME", "coverScale" to "CROP|FIT|FILL",
        "cardTitle" to "TOP|CENTER|BOTTOM", "drawerGesture" to "OFF|EDGE|FULL"
    )
    private val ranges = mapOf(
        "refreshInterval" to 1..1440, "cardColumns" to 1..4, "drawerColumns" to 1..3,
        "cardRadius" to 0..36, "cardSpacing" to 0..24, "coverPercent" to 0..100,
        "cardShadow" to 0..12, "cardOpacity" to 30..100, "drawerWidth" to 200..420
    )
    private val schema by lazy {
        Converters.gson.toJsonTree(MultiWebConfig(appearance = MultiWebAppearance(
            swipeEnabled = false, background = MultiWebPicture()
        ))).asJsonObject
    }

    val help by lazy {
        fun fields(obj: JsonObject) = obj.keySet().filterNot { it in setOf("projectId", "background", "appearance", "sites") }
            .joinToString(", ") { key ->
                val range = ranges[key]
                when {
                    key in choices -> "$key=${choices[key]}"
                    range != null -> "$key=${if (key == "drawerWidth") "0|" else ""}$range"
                    key == "cardAspectRatio" -> "$key=0.9..3.2"
                    else -> key
                }
            }
        """MULTI_WEB example {"multiWebConfig":{"sites":[{"name":"A","url":"https://example.org"}],"displayMode":"TOP_TABS","appearance":{"swipeEnabled":false}}}.
        Omit sites on layout updates. TABS is bottom. Swipe defaults on for TOP_TABS only.
        multiWebConfig: ${fields(schema)}. Nested appearance: ${fields(schema.getAsJsonObject("appearance"))}."""
    }

    private fun validate(obj: JsonObject, defaults: JsonObject, path: String) {
        for ((key, value) in obj.entrySet()) {
            val sample = defaults.get(key) ?: error("Unknown $path.$key")
            val valid = when {
                sample.isJsonObject -> value.isJsonObject
                sample.isJsonArray -> value.isJsonArray && value.asJsonArray.all { it.isJsonObject }
                !value.isJsonPrimitive -> false
                sample.asJsonPrimitive.isBoolean -> value.asJsonPrimitive.isBoolean
                sample.asJsonPrimitive.isNumber -> value.asJsonPrimitive.isNumber
                else -> value.asJsonPrimitive.isString
            }
            require(valid) { "Invalid type for $path.$key" }
            if (sample.isJsonObject) validate(value.asJsonObject, sample.asJsonObject, "$path.$key")
            choices[key]?.let { options ->
                require(value.asString in options.split('|')) { "$path.$key expects $options" }
            }
            ranges[key]?.let { range ->
                val number = value.asString.toIntOrNull()
                require(number in range || key == "drawerWidth" && number == 0) { "$path.$key expects $range" }
            }
            if (key == "cardAspectRatio") require(value.asDouble in 0.9..3.2) { "cardAspectRatio expects 0.9..3.2" }
            if (key == "backgroundColor" && value.asString.isNotEmpty()) {
                require(value.asString.matches(Regex("#[0-9a-fA-F]{6}([0-9a-fA-F]{2})?"))) { "Use a hex backgroundColor" }
            }
        }
    }

    fun apply(input: JsonElement?, previous: MultiWebConfig? = null): MultiWebConfig {
        require(input != null && input.isJsonObject) { "Expected multiWebConfig object" }
        val patch = input.asJsonObject.deepCopy()
        validate(patch, schema, "multiWebConfig")
        if (patch.getAsJsonObject("appearance")?.size() == 0) patch.remove("appearance")
        val appearance = patch.getAsJsonObject("appearance")
        if (appearance != null) {
            if (appearance.has("followPageColor") && !appearance.has("tabBackground")) {
                appearance.addProperty("tabBackground", if (appearance.get("followPageColor").asBoolean) "PAGE" else "CUSTOM")
            }
            if (appearance.has("tabBackground") && appearance.get("tabBackground").asString != "AUTO") {
                appearance.addProperty("followPageColor", appearance.get("tabBackground").asString == "PAGE")
            }
        }
        val base = previous ?: MultiWebConfig(appearance = MultiWebAppearance())
        val merged = Converters.mergeMissingDefaults(Converters.gson.toJsonTree(base), patch)
        val config = Converters.gson.fromJson(merged, MultiWebConfig::class.java)
        if (patch.has("sites")) {
            require(config.sites.all { it.type != "URL" || it.url.isNotBlank() }) { "Missing site URL" }
        }
        val sites = when {
            patch.has("sites") -> config.sites.mapIndexed { index, site ->
                site.copy(id = site.id.ifBlank { UUID.randomUUID().toString() }, sortIndex = index)
            }
            previous != null && previous.appearance == null && appearance != null -> previous.withStableCardColors()
            else -> config.sites
        }
        require(sites.isNotEmpty() && sites.map { it.id }.distinct().size == sites.size) { "Expected sites with unique IDs" }
        require(config.startTab != "SITE" || sites.any { it.enabled && it.id == config.startSiteId }) { "Unknown startSiteId" }
        return config.copy(sites = sites)
    }

    fun importFile(text: String): MultiWebConfig {
        val root = JsonParser.parseString(text).asJsonObject
        val obj = root.getAsJsonObject("multiWebConfig") ?: root
        obj.remove("layout")?.let { if (!obj.has("displayMode")) obj.addProperty("displayMode", it.asString.uppercase()) }
        obj.remove("refreshIntervalMinutes")?.let { if (!obj.has("refreshInterval")) obj.add("refreshInterval", it) }
        obj.remove("projectId")
        obj.remove("name")
        val fields = setOf("id", "name", "url", "themeColor", "cssSelector", "linkSelector", "iconEmoji", "faviconUrl", "category", "enabled")
        obj.getAsJsonArray("sites")?.forEach {
            val site = it.asJsonObject
            site.remove("contentSelector")?.let { selector -> if (!site.has("cssSelector")) site.add("cssSelector", selector) }
            site.remove("iconUrl")?.let { icon -> if (!site.has("faviconUrl")) site.add("faviconUrl", icon) }
            site.keySet().retainAll(fields)
            for ((key, value) in site.entrySet()) {
                require(value.isJsonPrimitive && if (key == "enabled") value.asJsonPrimitive.isBoolean else value.asJsonPrimitive.isString) {
                    "Invalid site.$key"
                }
            }
            require(!site.get("url")?.asString.isNullOrBlank()) { "Missing site URL" }
        }
        return apply(obj)
    }
}
