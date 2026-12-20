package com.webtoapp.core.apkbuilder

import android.content.Context
import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.network.NetworkModule
import com.webtoapp.data.model.WebApp
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Request

internal data class SiteAssociation(val packageName: String, val fingerprints: List<String>) {
    fun withPlayCertificate(raw: String): SiteAssociation {
        val play = fingerprint(raw) ?: return this
        return copy(fingerprints = (fingerprints + play).distinct())
    }

    fun document(): String = Gson().toJson(listOf(mapOf(
        "relation" to listOf(RELATION),
        "target" to mapOf(
            "namespace" to "android_app",
            "package_name" to packageName,
            "sha256_cert_fingerprints" to fingerprints
        )
    )))

    enum class Status { MATCH, INVALID, MISMATCH }

    fun inspect(json: String): Status {
        val reader = JsonReader(json.reader())
        val root = try {
            val value = Gson().getAdapter(JsonElement::class.java).read(reader)
            if (reader.peek() != JsonToken.END_DOCUMENT) return Status.INVALID
            value
        } catch (_: IOException) {
            return Status.INVALID
        } catch (_: com.google.gson.JsonParseException) {
            return Status.INVALID
        }
        if (!root.isJsonArray) return Status.INVALID
        val matches = mutableSetOf<String>()
        for (item in root.asJsonArray) {
            if (!item.isJsonObject) return Status.INVALID
            val statement = item.asJsonObject
            val relations = statement["relation"]?.takeIf { it.isJsonArray } ?: continue
            if (relations.asJsonArray.none { it.isJsonPrimitive && it.asString == RELATION }) continue
            val target = statement["target"]?.takeIf { it.isJsonObject }?.asJsonObject ?: continue
            if (target["namespace"] != com.google.gson.JsonPrimitive("android_app") ||
                target["package_name"] != com.google.gson.JsonPrimitive(packageName)) continue
            val hashes = target["sha256_cert_fingerprints"]?.takeIf { it.isJsonArray } ?: continue
            hashes.asJsonArray.filter { it.isJsonPrimitive }.forEach { matches.add(it.asString) }
        }
        return if (fingerprints.isNotEmpty() && matches.containsAll(fingerprints)) Status.MATCH else Status.MISMATCH
    }

    suspend fun check(origins: List<String>): List<String> = coroutineScope {
        val permits = Semaphore(4)
        origins.map { origin ->
            async(Dispatchers.IO) {
                permits.withPermit {
                    val result = try {
                        val request = Request.Builder().url(origin + PATH).build()
                        client.newCall(request).execute().use { response ->
                            val body = response.body
                            when {
                                response.code != 200 -> "HTTP " + response.code
                                body == null || body.contentType()?.let { it.type == "application" && it.subtype == "json" } != true ->
                                    Strings.twaBadFile + " (application/json)"
                                body.source().request(1024L * 1024 + 1) -> Strings.twaBadFile
                                else -> when (inspect(body.string())) {
                                    Status.MATCH -> Strings.twaMatches
                                    Status.INVALID -> Strings.twaBadFile
                                    Status.MISMATCH -> Strings.twaMismatch
                                }
                            }
                        }
                    } catch (e: IOException) {
                        Strings.failoverTriggerNetworkError + " (" + e.javaClass.simpleName + ")"
                    }
                    origin + "\n" + result
                }
            }
        }.awaitAll()
    }

    companion object {
        const val PATH = "/.well-known/assetlinks.json"
        const val RELATION = "delegate_permission/common.handle_all_urls"
        private val client by lazy {
            NetworkModule.defaultClient.newBuilder().followRedirects(false).followSslRedirects(false)
                .callTimeout(12, TimeUnit.SECONDS).build()
        }

        fun fingerprint(raw: String): String? {
            val value = raw.trim()
            if (!value.matches(Regex("(?i)([a-f0-9]{64}|[a-f0-9]{2}(:[a-f0-9]{2}){31})"))) return null
            return value.replace(":", "").uppercase().chunked(2).joinToString(":")
        }

        suspend fun resolve(context: Context, app: WebApp): SiteAssociation = withContext(Dispatchers.IO) {
            val pkg = ApkBuilder.resolvePackageName(app.copy(
                packageName = app.packageName ?: BuildMetadataWriter.findLegacyAutomaticPackageName(context, app)
            ))
            val local = if (app.apkExportConfig?.perAppSigningEnabled == true) {
                PerAppSigningIdentity.existingFingerprint(context, pkg)
            } else {
                JarSigner(context).getCertificateFingerprints()?.sha256
            }
            SiteAssociation(pkg, listOfNotNull(local))
        }
    }
}
