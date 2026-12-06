package com.webtoapp.core.ai

import android.app.Application
import android.content.Context
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import com.google.gson.Gson
import com.webtoapp.data.model.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

class TestApplication : Application()

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = TestApplication::class)
class AiConfigManagerTest {

    private val gson = Gson()

    private fun createManager(): AiConfigManager {
        val context: Context = ApplicationProvider.getApplicationContext()
        return AiConfigManager(context)
    }

    @Test
    fun `test parseApiKeyConfigs roundtrip`() {
        val config = ApiKeyConfig(
            id = "gson-1", provider = AiProvider.OPENROUTER, apiKey = "or-key",
            baseUrl = "https://openrouter.ai/api", apiFormat = ApiFormat.OPENAI_COMPATIBLE
        )
        val json = gson.toJson(listOf(config))
        val result = createManager().parseApiKeyConfigs(json)
        assertNotNull(result)
        assertEquals(1, result!!.size)
        assertEquals(AiProvider.OPENROUTER, result[0].provider)
        assertEquals("or-key", result[0].apiKey)
        println("✅ ApiKeyConfig parser roundtrip OK")
    }

    @Test
    fun `test parseSavedModels roundtrip with featureMappings`() {
        val model = SavedModel(
            id = "gson-m1",
            model = AiModel(id = "test-model", name = "Test Model", provider = AiProvider.OPENAI),
            apiKeyId = "key-1",
            capabilities = listOf(ModelCapability.TEXT, ModelCapability.MULTIMODAL),
            featureMappings = mapOf(
                ModelCapability.TEXT to setOf(AiFeature.AGENT, AiFeature.GENERAL),
                ModelCapability.MULTIMODAL to setOf(AiFeature.AGENT)
            )
        )
        val json = gson.toJson(listOf(model))
        println("SavedModel JSON: $json")

        val result = createManager().parseSavedModels(json)
        assertNotNull(result)
        assertEquals(1, result!!.size)
        val fm = result[0].featureMappings
        assertEquals(2, fm.size)
        assertNotNull(fm[ModelCapability.TEXT])
        assertTrue(fm[ModelCapability.TEXT]!!.contains(AiFeature.AGENT))
        println("✅ SavedModel parser roundtrip OK")
        println("  Key types: ${fm.keys.map { it::class.java.name }}")
    }

    @Test
    fun `test parseSavedModels removes legacy icon generation mappings`() {
        val encoded = """
            [
              {
                "id": "mixed",
                "model": {"id": "image-model", "name": "Image Model", "provider": "OPENAI"},
                "apiKeyId": "key-1",
                "capabilities": ["IMAGE_GENERATION"],
                "featureMappings": {"IMAGE_GENERATION": ["AI_CODING_IMAGE", "ICON_GENERATION"]}
              },
              {
                "id": "icon-only",
                "model": {"id": "image-model", "name": "Image Model", "provider": "OPENAI"},
                "apiKeyId": "key-1",
                "capabilities": ["IMAGE_GENERATION"],
                "featureMappings": {"IMAGE_GENERATION": ["ICON_GENERATION"]}
              }
            ]
        """.trimIndent()

        val decoded = requireNotNull(createManager().parseSavedModels(encoded))
        assertEquals(listOf("mixed", "icon-only"), decoded.map { it.id })
        assertEquals(setOf(AiFeature.AGENT_IMAGE), decoded[0].getSupportedFeatures())
        assertTrue(decoded[1].getSupportedFeatures().isEmpty())
    }

    @Test
    fun `test parseApiKeyConfigs skips malformed items`() {
        val encoded = """
            [
              {"id":"good-1","provider":"OPENAI","apiKey":"key-1"},
              "broken-item",
              {"id":"good-2","provider":"CUSTOM","apiKey":"key-2","apiFormat":"ANTHROPIC"}
            ]
        """.trimIndent()

        val decoded = createManager().parseApiKeyConfigs(encoded)
        assertNotNull(decoded)
        assertEquals(listOf("good-1", "good-2"), decoded!!.map { it.id })
        assertEquals(ApiFormat.ANTHROPIC, decoded[1].apiFormat)
        println("✅ ApiKeyConfig parser malformed-item tolerance OK")
    }

    @Test
    fun `test parseSavedModels skips malformed items`() {
        val validModelJson = gson.toJson(
            SavedModel(
                id = "good-model",
                model = AiModel(id = "test-model", name = "Test Model", provider = AiProvider.OPENAI),
                apiKeyId = "key-1",
                capabilities = listOf(ModelCapability.TEXT),
                featureMappings = mapOf(ModelCapability.TEXT to setOf(AiFeature.GENERAL))
            )
        )
        val encoded = "[${validModelJson},\"broken-item\"]"

        val decoded = createManager().parseSavedModels(encoded)
        assertNotNull(decoded)
        assertEquals(listOf("good-model"), decoded!!.map { it.id })
        assertTrue(decoded[0].featureMappings[ModelCapability.TEXT]!!.contains(AiFeature.GENERAL))
        println("✅ SavedModel parser malformed-item tolerance OK")
    }

    @Test
    fun `test Gson all providers serialize and deserialize`() {

        AiProvider.entries.forEach { provider ->
            val config = ApiKeyConfig(id = "test-${provider.name}", provider = provider, apiKey = "key")
            val json = gson.toJson(config)
            val result = gson.fromJson(json, ApiKeyConfig::class.java)
            assertEquals("Provider ${provider.name} should roundtrip", provider, result.provider)
        }
        println("✅ All ${AiProvider.entries.size} providers serialize/deserialize OK")
    }

    @Test
    fun `test Gson all ApiFormat values serialize and deserialize`() {
        ApiFormat.entries.forEach { format ->
            val config = ApiKeyConfig(id = "test", provider = AiProvider.CUSTOM, apiKey = "key", apiFormat = format)
            val json = gson.toJson(config)
            val result = gson.fromJson(json, ApiKeyConfig::class.java)
            assertEquals("ApiFormat ${format.name} should roundtrip", format, result.apiFormat)
        }
        println("✅ All ${ApiFormat.entries.size} API formats serialize/deserialize OK")
    }

    @Test
    fun `test Base64 NO_WRAP vs DEFAULT with binary data`() {

        val iv = ByteArray(12) { (it * 17).toByte() }
        val ciphertext = ByteArray(100) { (it * 31 + 7).toByte() }
        val combined = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)

        val encodedNoWrap = Base64.encodeToString(combined, Base64.NO_WRAP)

        val decodedCorrect = Base64.decode(encodedNoWrap, Base64.NO_WRAP)
        assertArrayEquals("NO_WRAP→NO_WRAP should match", combined, decodedCorrect)
        println("✅ Base64 NO_WRAP roundtrip OK")

        val decodedOld = Base64.decode(encodedNoWrap, Base64.DEFAULT)
        val matches = combined.contentEquals(decodedOld)
        println("NO_WRAP encode → DEFAULT decode matches? $matches")
        println("  (Robolectric 中可能兼容, 真机行为可能不同)")
    }

    @Test
    fun `test DataStore full save and retrieve end-to-end`() = runTest {
        val context: Context = ApplicationProvider.getApplicationContext()
        val manager = AiConfigManager(context)

        println("=== DataStore E2E Test ===")

        val key1 = ApiKeyConfig(id = "k1", provider = AiProvider.GOOGLE, apiKey = "google-key")
        val key2 = ApiKeyConfig(
            id = "k2", provider = AiProvider.DEEPSEEK, apiKey = "ds-key",
            alias = "DeepSeek 测试"
        )
        val key3 = ApiKeyConfig(
            id = "k3", provider = AiProvider.CUSTOM, apiKey = "custom-key",
            baseUrl = "https://my-api.com", apiFormat = ApiFormat.ANTHROPIC,
            customModelsEndpoint = "/api/models", customChatEndpoint = "/api/chat"
        )

        assertFalse("save must fail without AndroidKeyStore", manager.addApiKey(key1))
        assertFalse(manager.addApiKey(key2))
        assertFalse(manager.addApiKey(key3))

        val keys = manager.apiKeysFlow.first()
        println("[Step 1] API Keys after fail-closed saves: ${keys.size}")
        assertTrue("no API keys may be persisted without encryption", keys.isEmpty())
        println("✅ Step 1: API key saves fail closed (no plaintext fallback) OK")

        val model1 = SavedModel(
            id = "m1",
            model = AiModel(id = "gemini-2.0-flash", name = "Gemini 2.0 Flash", provider = AiProvider.GOOGLE),
            apiKeyId = "k1",
            capabilities = listOf(ModelCapability.TEXT, ModelCapability.MULTIMODAL),
            featureMappings = mapOf(
                ModelCapability.TEXT to setOf(AiFeature.GENERAL, AiFeature.TRANSLATION),
                ModelCapability.MULTIMODAL to setOf(AiFeature.AGENT)
            ),
            isDefault = true
        )
        val model2 = SavedModel(
            id = "m2",
            model = AiModel(id = "deepseek-chat", name = "DeepSeek Chat", provider = AiProvider.DEEPSEEK),
            apiKeyId = "k2",
            capabilities = listOf(ModelCapability.TEXT),
            featureMappings = mapOf(ModelCapability.TEXT to setOf(AiFeature.GENERAL))
        )

        manager.saveModel(model1)
        manager.saveModel(model2)

        val models = manager.savedModelsFlow.first()
        println("[Step 2] Models saved: ${models.size}")
        models.forEach { println("  ${it.id}: ${it.model.name}, default=${it.isDefault}, fm=${it.featureMappings}") }

        assertEquals("Should have 2 models", 2, models.size)
        assertTrue("Model 1 should be default", models[0].isDefault)
        assertEquals(2, models[0].featureMappings.size)
        assertNotNull(models[0].featureMappings[ModelCapability.TEXT])
        assertNotNull(models[0].featureMappings[ModelCapability.MULTIMODAL])
        assertTrue(models[0].featureMappings[ModelCapability.TEXT]!!.contains(AiFeature.TRANSLATION))
        assertEquals(1, models[1].featureMappings.size)
        println("✅ Step 2: Models with featureMappings save/read OK")

        val foundKey = manager.getApiKeyById("k1")
        val foundModel = manager.getSavedModelById("m1")
        assertNull("no key persisted without encryption", foundKey)
        assertNotNull("Should find model m1", foundModel)
        assertEquals("Gemini 2.0 Flash", foundModel!!.model.name)
        println("✅ Step 3: Find by ID OK")

        val updatedModel = model1.copy(alias = "My Gemini", isDefault = false)
        manager.updateSavedModel(updatedModel)
        val modelsAfterUpdate = manager.savedModelsFlow.first()
        assertEquals("My Gemini", modelsAfterUpdate[0].alias)
        assertFalse(modelsAfterUpdate[0].isDefault)
        println("✅ Step 4: Update model OK")

        manager.deleteSavedModel("m2")
        val modelsAfterDelete = manager.savedModelsFlow.first()
        assertEquals(1, modelsAfterDelete.size)
        assertEquals("m1", modelsAfterDelete[0].id)
        println("✅ Step 5: Delete model OK")

        assertFalse("delete must also fail closed", manager.deleteApiKey("k3"))
        val keysAfterDelete = manager.apiKeysFlow.first()
        assertTrue(keysAfterDelete.isEmpty())
        println("✅ Step 6: Delete API key fails closed OK")

        val manager2 = AiConfigManager(context)
        val keys2 = manager2.apiKeysFlow.first()
        val models2 = manager2.savedModelsFlow.first()
        assertTrue("No keys should persist", keys2.isEmpty())
        assertEquals("Models should persist", 1, models2.size)
        println("✅ Step 7: Persistence across instances OK")

        println("\n✅✅✅ ALL E2E STEPS PASSED ✅✅✅")
    }

    @Test
    fun `unreadable stored keys start empty so new keys can be saved`() {
        val keys = createManager().resolveApiKeys("enc_v1:garbage", null) { null }

        assertTrue(keys.isEmpty())
    }

    @Test
    fun `a plaintext backup still wins over an unreadable primary`() {
        val json = """[{"id":"k1","provider":"OPENAI","apiKey":"sk-test","createdAt":1}]"""

        val keys = createManager().resolveApiKeys("enc_v1:garbage", json) { null }

        assertEquals(1, keys.size)
        assertEquals("sk-test", keys.first().apiKey)
    }

    @Test
    fun `a readable primary parses without touching the backup`() {
        val json = """[{"id":"k1","provider":"OPENAI","apiKey":"sk-test","createdAt":1}]"""

        val keys = createManager().resolveApiKeys("enc_v1:cipher", null) { json }

        assertEquals(1, keys.size)
        assertEquals("k1", keys.first().id)
    }
}
