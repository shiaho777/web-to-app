package com.webtoapp.core.market

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal suspend fun Call.readMarketResponse(): String = suspendCancellableCoroutine { continuation ->
    timeout().timeout(12, TimeUnit.SECONDS)
    continuation.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            continuation.resumeWithException(e)
        }

        override fun onResponse(call: Call, response: Response) {
            try {
                val text = response.use {
                    if (!it.isSuccessful) throw IOException("HTTP ${it.code}")
                    it.body?.string()?.takeIf(String::isNotBlank) ?: throw IOException("Empty response")
                }
                continuation.resume(text)
            } catch (e: IOException) {
                continuation.resumeWithException(e)
            }
        }
    })
}
