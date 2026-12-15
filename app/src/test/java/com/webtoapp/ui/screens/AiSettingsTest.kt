package com.webtoapp.ui.screens

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.ai.AiConfigManager
import com.webtoapp.core.ai.TestApplication
import com.webtoapp.data.model.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = TestApplication::class)
class AiSettingsTest {
    private val service = ApiKeyConfig(provider = AiProvider.OLLAMA, apiKey = "")
    private val config get() = AiConfigManager(ApplicationProvider.getApplicationContext<Context>())

    @Before
    @After
    fun clearTestModels() = runTest {
        config.savedModelsFlow.first().forEach { config.deleteSavedModel(it.id) }
    }

    private fun model(id: String) = configureAiModel(
        null, AiModel(id, id, service.provider), service, "", ModelCapability.TEXT, null
    )

    @Test
    fun defaultIsSharedAcrossSettingsAndFeatureSelectionAndClearedOnRemoval() = runTest {
        val one = model("first")
        val two = model("second")
        assertThat(config.saveModels(listOf(one, two))).isTrue()
        assertThat(config.setDefaultModel(two.id)).isTrue()
        assertThat(config.getDefaultModelForFeature(AiFeature.AGENT).first()?.id).isEqualTo(two.id)
        assertThat(config.settingsFlow.first().savedModels.single { it.isDefault }.id).isEqualTo(two.id)
        assertThat(config.updateSavedModel(two.copy(alias = "new name"))).isTrue()
        assertThat(config.getSavedModelById(two.id)?.isDefault).isTrue()
        assertThat(config.deleteSavedModel(two.id)).isTrue()
        assertThat(config.defaultModelIdFlow.first()).isNull()
        assertThat(config.getDefaultModelForFeature(AiFeature.AGENT).first()?.id).isEqualTo(one.id)
    }

    @Test
    fun duplicateDoesNotPartiallySaveBatch() = runTest {
        assertThat(config.saveModel(model("first"))).isTrue()
        assertThat(config.saveModels(listOf(model("second"), model("first")))).isFalse()
        assertThat(config.savedModelsFlow.first().map { it.model.id }).containsExactly("first")
    }

    @Test
    fun editingPreservesCustomFeatureMappingUntilCapabilityChanges() {
        val original = model("private").copy(featureMappings = mapOf(ModelCapability.TEXT to setOf(AiFeature.TRANSLATION)))
        val edited = configureAiModel(original, original.model, service, " a ", ModelCapability.TEXT, 8192)
        assertThat(edited.id).isEqualTo(original.id)
        assertThat(edited.alias).isEqualTo("a")
        assertThat(edited.effectiveContextLength).isEqualTo(8192)
        assertThat(edited.getSupportedFeatures()).containsExactly(AiFeature.TRANSLATION)
        val image = configureAiModel(edited, edited.model, service, "", ModelCapability.IMAGE_GENERATION, null)
        assertThat(image.getSupportedFeatures()).containsExactly(AiFeature.AGENT_IMAGE)
    }

    @Test
    fun serviceAddressAndEndpointAreSeparate() {
        assertThat(validAiUrl("http://localhost:11434")).isTrue()
        assertThat(validAiUrl("https://example.org/v1")).isTrue()
        assertThat(validAiUrl("https://example.org/?key=private")).isFalse()
        assertThat(validAiPath("/v1/models")).isTrue()
        assertThat(validAiPath("//example.org")).isFalse()
        assertThat(validAiPath("https://example.org")).isFalse()
    }
}
