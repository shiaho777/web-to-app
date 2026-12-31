package com.webtoapp.data.model

import com.google.gson.annotations.SerializedName
import com.webtoapp.core.i18n.Strings

enum class ProviderCategory {
    RECOMMENDED,
    INTERNATIONAL,
    CHINESE,
    AGGREGATOR,
    SELF_HOSTED,
    CUSTOM;

    val displayName: String get() = when (this) {
        RECOMMENDED -> Strings.providerCategoryRecommended
        INTERNATIONAL -> Strings.providerCategoryInternational
        CHINESE -> Strings.providerCategoryChinese
        AGGREGATOR -> Strings.providerCategoryAggregator
        SELF_HOSTED -> Strings.providerCategorySelfHosted
        CUSTOM -> Strings.providerCategoryCustom
    }
}

enum class AiProvider(
    val baseUrl: String,
    val modelsEndpoint: String = "/v1/models",
    val apiKeyUrl: String = "",
    val category: ProviderCategory = ProviderCategory.INTERNATIONAL
) {

    GOOGLE(
        baseUrl = "https://generativelanguage.googleapis.com",
        modelsEndpoint = "/v1beta/models",
        apiKeyUrl = "https://aistudio.google.com/apikey",
        category = ProviderCategory.RECOMMENDED
    ),
    OPENROUTER(
        baseUrl = "https://openrouter.ai/api",
        modelsEndpoint = "/v1/models",
        apiKeyUrl = "https://openrouter.ai/keys",
        category = ProviderCategory.RECOMMENDED
    ),

    OPENAI(
        baseUrl = "https://api.openai.com",
        modelsEndpoint = "/v1/models",
        apiKeyUrl = "https://platform.openai.com/api-keys",
        category = ProviderCategory.INTERNATIONAL
    ),
    ANTHROPIC(
        baseUrl = "https://api.anthropic.com",
        modelsEndpoint = "/v1/models",
        apiKeyUrl = "https://console.anthropic.com/settings/keys",
        category = ProviderCategory.INTERNATIONAL
    ),
    GROK(
        baseUrl = "https://api.x.ai",
        modelsEndpoint = "/v1/models",
        apiKeyUrl = "https://console.x.ai/",
        category = ProviderCategory.INTERNATIONAL
    ),

    TOGETHER(
        baseUrl = "https://api.together.xyz",
        modelsEndpoint = "/v1/models",
        apiKeyUrl = "https://api.together.xyz/settings/api-keys",
        category = ProviderCategory.AGGREGATOR
    ),
    PERPLEXITY(
        baseUrl = "https://api.perplexity.ai",
        modelsEndpoint = "/v1/models",
        apiKeyUrl = "https://www.perplexity.ai/settings/api",
        category = ProviderCategory.AGGREGATOR
    ),
    FIREWORKS(
        baseUrl = "https://api.fireworks.ai/inference",
        modelsEndpoint = "/v1/models",
        apiKeyUrl = "https://fireworks.ai/api-keys",
        category = ProviderCategory.AGGREGATOR
    ),

    DEEPSEEK(
        baseUrl = "https://api.deepseek.com",
        modelsEndpoint = "/v1/models",
        apiKeyUrl = "https://platform.deepseek.com/api_keys",
        category = ProviderCategory.CHINESE
    ),
    QWEN(
        baseUrl = "https://dashscope.aliyuncs.com/compatible-mode",
        modelsEndpoint = "/v1/models",
        apiKeyUrl = "https://dashscope.console.aliyun.com/apiKey",
        category = ProviderCategory.CHINESE
    ),
    GLM(
        baseUrl = "https://open.bigmodel.cn/api/paas",
        modelsEndpoint = "/v4/models",
        apiKeyUrl = "https://open.bigmodel.cn/usercenter/apikeys",
        category = ProviderCategory.CHINESE
    ),

    OLLAMA(
        baseUrl = "http://localhost:11434",
        modelsEndpoint = "/api/tags",
        apiKeyUrl = "https://ollama.com/",
        category = ProviderCategory.SELF_HOSTED
    ),
    LM_STUDIO(
        baseUrl = "http://localhost:1234",
        modelsEndpoint = "/v1/models",
        apiKeyUrl = "https://lmstudio.ai/",
        category = ProviderCategory.SELF_HOSTED
    ),
    VLLM(
        baseUrl = "http://localhost:8000",
        modelsEndpoint = "/v1/models",
        apiKeyUrl = "https://docs.vllm.ai/",
        category = ProviderCategory.SELF_HOSTED
    ),

    CUSTOM(
        baseUrl = "",
        modelsEndpoint = "/v1/models",
        apiKeyUrl = "",
        category = ProviderCategory.CUSTOM
    );

    companion object {
        val REMOVED_PROVIDER_BASE_URLS: Map<String, String> = mapOf(
            "MISTRAL" to "https://api.mistral.ai",
            "COHERE" to "https://api.cohere.com",
            "AI21" to "https://api.ai21.com",
            "GROQ" to "https://api.groq.com/openai",
            "CEREBRAS" to "https://api.cerebras.ai",
            "SAMBANOVA" to "https://api.sambanova.ai",
            "DEEPINFRA" to "https://api.deepinfra.com",
            "NOVITA" to "https://api.novita.ai",
            "VOLCANO" to "https://ark.cn-beijing.volces.com/api",
            "MOONSHOT" to "https://api.moonshot.cn",
            "MINIMAX" to "https://api.minimax.chat",
            "SILICONFLOW" to "https://api.siliconflow.cn",
            "BAICHUAN" to "https://api.baichuan-ai.com",
            "YI" to "https://api.lingyiwanwu.com",
            "STEPFUN" to "https://api.stepfun.com",
            "HUNYUAN" to "https://api.hunyuan.cloud.tencent.com",
            "SPARK" to "https://spark-api-open.xf-yun.com"
        )
    }

    val displayName: String get() = when (this) {
        GOOGLE -> Strings.providerGoogle
        OPENROUTER -> Strings.providerOpenRouter
        OPENAI -> Strings.providerOpenAI
        ANTHROPIC -> Strings.providerAnthropic
        GROK -> Strings.providerGrok
        TOGETHER -> Strings.providerTogether
        PERPLEXITY -> Strings.providerPerplexity
        FIREWORKS -> Strings.providerFireworks
        DEEPSEEK -> Strings.providerDeepSeek
        QWEN -> Strings.providerQwen
        GLM -> Strings.providerGLM
        OLLAMA -> Strings.providerOllama
        LM_STUDIO -> Strings.providerLmStudio
        VLLM -> Strings.providerVllm
        CUSTOM -> Strings.providerCustom
    }

    val description: String get() = when (this) {
        GOOGLE -> Strings.providerGoogleDesc
        OPENROUTER -> Strings.providerOpenRouterDesc
        OPENAI -> Strings.providerOpenAIDesc
        ANTHROPIC -> Strings.providerAnthropicDesc
        GROK -> Strings.providerGrokDesc
        TOGETHER -> Strings.providerTogetherDesc
        PERPLEXITY -> Strings.providerPerplexityDesc
        FIREWORKS -> Strings.providerFireworksDesc
        DEEPSEEK -> Strings.providerDeepSeekDesc
        QWEN -> Strings.providerQwenDesc
        GLM -> Strings.providerGLMDesc
        OLLAMA -> Strings.providerOllamaDesc
        LM_STUDIO -> Strings.providerLmStudioDesc
        VLLM -> Strings.providerVllmDesc
        CUSTOM -> Strings.providerCustomDesc
    }

    val pricing: String get() = when (this) {
        GOOGLE -> Strings.providerGooglePricing
        OPENROUTER -> Strings.providerOpenRouterPricing
        OPENAI -> Strings.providerOpenAIPricing
        ANTHROPIC -> Strings.providerAnthropicPricing
        GROK -> Strings.providerGrokPricing
        TOGETHER -> Strings.providerTogetherPricing
        PERPLEXITY -> Strings.providerPerplexityPricing
        FIREWORKS -> Strings.providerFireworksPricing
        DEEPSEEK -> Strings.providerDeepSeekPricing
        QWEN -> Strings.providerQwenPricing
        GLM -> Strings.providerGLMPricing
        OLLAMA -> Strings.providerOllamaPricing
        LM_STUDIO -> Strings.providerLmStudioPricing
        VLLM -> Strings.providerVllmPricing
        CUSTOM -> Strings.providerCustomPricing
    }

    val requiresApiKey: Boolean get() = when (this) {
        OLLAMA, LM_STUDIO, VLLM -> false
        else -> true
    }

    val allowCustomBaseUrl: Boolean get() = when (this) {
        CUSTOM, OLLAMA, LM_STUDIO, VLLM -> true
        else -> false
    }
}

enum class AiFeature(
    val icon: String,
    val defaultCapabilities: List<ModelCapability> = emptyList()
) {
    @SerializedName("AI_CODING")
    AGENT("Code", listOf(ModelCapability.TEXT, ModelCapability.MULTIMODAL)),
    @SerializedName("AI_CODING_IMAGE")
    AGENT_IMAGE("Image", listOf(ModelCapability.IMAGE_GENERATION)),
    MODULE_DEVELOPMENT("Extension", listOf(ModelCapability.TEXT, ModelCapability.MULTIMODAL)),
    LRC_GENERATION("MusicNote", listOf(ModelCapability.TEXT, ModelCapability.MULTIMODAL)),
    TRANSLATION("Translate", listOf(ModelCapability.TEXT, ModelCapability.MULTIMODAL)),
    GENERAL("Chat", listOf(ModelCapability.TEXT, ModelCapability.MULTIMODAL));

    val displayName: String get() = when (this) {
        AGENT -> Strings.featureAgent
        AGENT_IMAGE -> Strings.featureAgentImage
        MODULE_DEVELOPMENT -> Strings.featureModuleDev
        LRC_GENERATION -> Strings.featureLrcGen
        TRANSLATION -> Strings.featureTranslate
        GENERAL -> Strings.featureGeneral
    }

    val description: String get() = when (this) {
        AGENT -> Strings.featureAgentDesc
        AGENT_IMAGE -> Strings.featureAgentImageDesc
        MODULE_DEVELOPMENT -> Strings.featureModuleDevDesc
        LRC_GENERATION -> Strings.featureLrcGenDesc
        TRANSLATION -> Strings.featureTranslateDesc
        GENERAL -> Strings.featureGeneralDesc
    }
}

enum class ModelCapability {
    TEXT, MULTIMODAL, IMAGE_GENERATION;

    val displayName: String get() = when (this) {
        TEXT -> Strings.capabilityText
        MULTIMODAL -> Strings.capabilityMultimodal
        IMAGE_GENERATION -> Strings.capabilityImageGen
    }

    val description: String get() = when (this) {
        TEXT -> Strings.capabilityTextDesc
        MULTIMODAL -> Strings.capabilityMultimodalDesc
        IMAGE_GENERATION -> Strings.capabilityImageGenDesc
    }
}

fun ModelCapability.getLocalizedDisplayName(): String {
    return when (this) {
        ModelCapability.TEXT -> com.webtoapp.core.i18n.Strings.textGeneration
        ModelCapability.MULTIMODAL -> com.webtoapp.core.i18n.Strings.multimodalModel
        ModelCapability.IMAGE_GENERATION -> com.webtoapp.core.i18n.Strings.imageGeneration
    }
}

fun ModelCapability.getLocalizedDescription(): String {
    return when (this) {
        ModelCapability.TEXT -> com.webtoapp.core.i18n.Strings.basicTextDialogue
        ModelCapability.MULTIMODAL -> com.webtoapp.core.i18n.Strings.multimodalModelDesc
        ModelCapability.IMAGE_GENERATION -> com.webtoapp.core.i18n.Strings.generateImages
    }
}

data class CapabilityFeatureMapping(
    val capability: ModelCapability,
    val enabledFeatures: Set<AiFeature>
) {
    companion object {

        fun getDefaultMappings(): List<CapabilityFeatureMapping> {
            return ModelCapability.entries.map { capability ->
                CapabilityFeatureMapping(
                    capability = capability,
                    enabledFeatures = AiFeature.entries.filter { feature ->
                        feature.defaultCapabilities.contains(capability)
                    }.toSet()
                )
            }
        }
    }
}

data class AiModel(
    val id: String,
    val name: String,
    val provider: AiProvider,
    val capabilities: List<ModelCapability> = listOf(ModelCapability.TEXT),
    val contextLength: Int = 4096,
    val inputPrice: Double = 0.0,
    val outputPrice: Double = 0.0,
    val isCustom: Boolean = false
)

enum class ApiFormat {
    OPENAI_COMPATIBLE,
    ANTHROPIC,
    OPENAI_RESPONSES,
    GOOGLE_GEMINI;

    val displayName: String get() = when (this) {
        OPENAI_COMPATIBLE -> "Chat Completions (/chat/completions)"
        ANTHROPIC -> "Anthropic Messages (/v1/messages)"
        OPENAI_RESPONSES -> "Responses (/responses)"
        GOOGLE_GEMINI -> "Google Gemini"
    }
}

data class ApiKeyConfig(
    val id: String = java.util.UUID.randomUUID().toString(),
    val provider: AiProvider,
    val apiKey: String,
    val baseUrl: String? = null,
    val customModelsEndpoint: String? = null,
    val customChatEndpoint: String? = null,
    val apiFormat: ApiFormat = ApiFormat.OPENAI_COMPATIBLE,
    val alias: String? = null,
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
) {

    val displayName: String get() = alias?.takeIf { it.isNotBlank() } ?: provider.displayName

    fun getEffectiveModelsEndpoint(): String {
        return customModelsEndpoint?.takeIf { it.isNotBlank() } ?: provider.modelsEndpoint
    }

    fun getEffectiveChatEndpoint(): String {
        customChatEndpoint?.takeIf { it.isNotBlank() }?.let { return it }
        return when (provider) {
            AiProvider.ANTHROPIC -> "/v1/messages"
            AiProvider.GOOGLE -> "/v1beta/models"
            AiProvider.OLLAMA -> "/api/chat"
            AiProvider.GLM -> "/v4/chat/completions"
            AiProvider.CUSTOM -> when (apiFormat) {
                ApiFormat.ANTHROPIC -> "/v1/messages"
                ApiFormat.OPENAI_RESPONSES -> "/v1/responses"
                else -> "/v1/chat/completions"
            }
            else -> "/v1/chat/completions"
        }
    }
}

data class SavedModel(
    val id: String = java.util.UUID.randomUUID().toString(),
    val model: AiModel,
    val apiKeyId: String,
    val alias: String? = null,
    val capabilities: List<ModelCapability>,
    val featureMappings: Map<ModelCapability, Set<AiFeature>> = emptyMap(),
    val isDefault: Boolean = false,
    val userContextLength: Int? = null,
    val createdAt: Long = System.currentTimeMillis()
) {

    val effectiveContextLength: Int get() = userContextLength ?: model.contextLength

    fun getSupportedFeatures(): Set<AiFeature> {
        val features = mutableSetOf<AiFeature>()
        capabilities.forEach { capability ->

            val mappedFeatures = featureMappings[capability]
                ?: AiFeature.entries.filter { it.defaultCapabilities.contains(capability) }.toSet()
            features.addAll(mappedFeatures)
        }
        return features
    }

    fun supportsFeature(feature: AiFeature): Boolean {
        return getSupportedFeatures().contains(feature)
    }

    fun getFeaturesForCapability(capability: ModelCapability): Set<AiFeature> {
        return featureMappings[capability]
            ?: AiFeature.entries.filter { it.defaultCapabilities.contains(capability) }.toSet()
    }
}

data class AiSettings(
    val apiKeys: List<ApiKeyConfig> = emptyList(),
    val savedModels: List<SavedModel> = emptyList(),
    val defaultModelId: String? = null
)

enum class LrcTaskStatus {
    PENDING,
    PROCESSING,
    COMPLETED,
    FAILED
}

data class LrcTask(
    val id: String = java.util.UUID.randomUUID().toString(),
    val bgmItemId: String,
    val bgmName: String,
    val bgmPath: String,
    val modelId: String,
    val status: LrcTaskStatus = LrcTaskStatus.PENDING,
    val progress: Int = 0,
    val resultLrc: LrcData? = null,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null
)

object PresetLrcThemes {
    val themes get() = listOf(
        LrcTheme("default", Strings.lrcThemeDefault, backgroundColor = "#E6222223",
            highlightColor = "#CCCCCC", shadowEnabled = false),
        LrcTheme("karaoke", Strings.lrcThemeKaraoke, fontSize = 20f, textColor = "#A1A1A1",
            highlightColor = "#FFFFFF", backgroundColor = "#F019191A",
            shadowEnabled = false, animationType = LrcAnimationType.KARAOKE),
        LrcTheme("neon", Strings.lrcThemeNeon, textColor = "#202020", highlightColor = "#717171",
            backgroundColor = "#F7FFFFFF", shadowEnabled = false),
        LrcTheme("minimal", Strings.lrcThemeMinimal, fontSize = 16f,
            highlightColor = "#C7C7C7", backgroundColor = "#00000000", animationType = LrcAnimationType.SLIDE_UP),
        LrcTheme("classic", Strings.lrcThemeClassic, fontSize = 20f, fontFamily = "serif",
            textColor = "#302F2B", highlightColor = "#706E67", backgroundColor = "#F7F8F6F0",
            shadowEnabled = false, animationType = LrcAnimationType.TYPEWRITER),
        LrcTheme("dark", Strings.lrcThemeDark, textColor = "#E7E7E7",
            highlightColor = "#A1A1A1", backgroundColor = "#F0000000", shadowEnabled = false, animationType = LrcAnimationType.SCALE),
        LrcTheme("romantic", Strings.lrcThemeRomantic, fontFamily = "serif", textColor = "#F8F7F2",
            highlightColor = "#C1BFB8", backgroundColor = "#CC363532", shadowEnabled = false),
        LrcTheme("energetic", Strings.lrcThemeEnergetic, fontSize = 22f, textColor = "#181818",
            highlightColor = "#686868", backgroundColor = "#F5F1F1F1", shadowEnabled = false, animationType = LrcAnimationType.SCALE)
    )

    private val legacyColors = mapOf(
        "default" to "#FFFFFF:#FFD700:#80000000",
        "karaoke" to "#FFFFFF:#FF4081:#00000000",
        "neon" to "#00FFFF:#FF00FF:#40000000",
        "minimal" to "#CCCCCC:#FFFFFF:#00000000",
        "classic" to "#FFE4B5:#FFD700:#60000000",
        "dark" to "#AAAAAA:#4FC3F7:#E0000000",
        "romantic" to "#FFB6C1:#FF69B4:#40000000",
        "energetic" to "#FFEB3B:#FF5722:#00000000"
    )

    fun resolve(saved: LrcTheme?): LrcTheme {
        if (saved == null) return themes.first()
        val preset = getById(saved.id) ?: return saved
        val legacyStroke = when (saved.id) {
            "karaoke" -> 2f
            "energetic" -> 3f
            else -> 0f
        }
        val unchanged = legacyColors[saved.id] == "${saved.textColor}:${saved.highlightColor}:${saved.backgroundColor}" &&
            saved.strokeWidth == legacyStroke && saved.strokeColor == (if (legacyStroke > 0f) "#000000" else null) &&
            saved.shadowEnabled && saved.fontFamily == "default"
        if (!unchanged) return saved
        return preset.copy(fontSize = saved.fontSize, animationType = saved.animationType, position = saved.position,
            showTranslation = saved.showTranslation)
    }

    fun getById(id: String): LrcTheme? = themes.find { it.id == id }
}

fun AiProvider.getLocalizedDisplayName(): String = displayName

fun AiFeature.getLocalizedDisplayName(): String {
    return when (this) {
        AiFeature.AGENT -> "HTML ${com.webtoapp.core.i18n.Strings.coding}"
        AiFeature.AGENT_IMAGE -> "HTML ${com.webtoapp.core.i18n.Strings.coding} (${com.webtoapp.core.i18n.Strings.image})"
        AiFeature.MODULE_DEVELOPMENT -> com.webtoapp.core.i18n.Strings.featureModuleDevelopment
        AiFeature.LRC_GENERATION -> com.webtoapp.core.i18n.Strings.featureLrcGeneration
        AiFeature.TRANSLATION -> com.webtoapp.core.i18n.Strings.featureTranslation
        AiFeature.GENERAL -> com.webtoapp.core.i18n.Strings.featureGeneralChat
    }
}

fun AiFeature.getLocalizedDescription(): String {
    return when (this) {
        AiFeature.AGENT -> Strings.agentDesc
        AiFeature.AGENT_IMAGE -> Strings.agentImageDesc
        AiFeature.MODULE_DEVELOPMENT -> Strings.moduleDevelopmentDesc
        AiFeature.LRC_GENERATION -> Strings.lrcGenerationDesc
        AiFeature.TRANSLATION -> Strings.translationDesc
        AiFeature.GENERAL -> Strings.generalChatDesc
    }
}

fun AiProvider.getLocalizedDescription(): String = description

fun AiProvider.getLocalizedPricing(): String = pricing
