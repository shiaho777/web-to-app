package com.webtoapp.core.download

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Request
import okhttp3.Response
import okio.ByteString.Companion.encodeUtf8
import okio.ByteString.Companion.toByteString

internal object ArtifactDownload {
    class HttpFailure(val status: Int, host: String) : IOException("$host HTTP $status") {
        val permanent get() = status !in 500..599 && status !in setOf(408, 425, 429)
    }

    class Corrupt(reason: String) : IOException(reason)
    private class Restart : IOException("Invalid Content-Range")
    private class StorageFailure(cause: IOException) : IOException(cause)

    private val locks = Array(64) { Mutex() }
    private val strongTag = Regex("\"[!#-~\\x80-\\xff]*\"")
    private val range = Regex("""bytes (\d+)-(\d+)/(\d+)""", RegexOption.IGNORE_CASE)

    private data class Checkpoint(
        val identity: String,
        val offset: Long,
        val tag: String?,
        val total: Long?
    )

    data class Progress(val source: Int, val received: Long, val total: Long, val speed: Long) {
        val fraction get() = if (total > 0) (received.toFloat() / total).coerceIn(0f, 1f) else 0f
    }

    suspend fun fetch(
        client: Call.Factory,
        urls: List<String>,
        target: File,
        sha256: String? = null,
        size: Long? = null,
        limit: Long = Long.MAX_VALUE,
        partial: File = File(target.parentFile, target.name + ".part"),
        attempts: Int = if (urls.size == 1) 3 else 2,
        backoffMs: Long = 500,
        onCall: (Call) -> Unit = {},
        checkActive: suspend () -> Unit = {},
        verifying: () -> Unit = {},
        validate: (File) -> Boolean = { true },
        progress: suspend (Progress) -> Unit = {}
    ): Unit = withContext(Dispatchers.IO) {
        require(urls.isNotEmpty() && attempts > 0 && limit > 0 && (size == null || size in 1..limit))
        require(sha256 == null || sha256.matches(Regex("[a-fA-F0-9]{64}")))
        val destination = target.canonicalFile
        val parent = requireNotNull(partial.absoluteFile.parentFile)
        if (!parent.isDirectory && !parent.mkdirs() && !parent.isDirectory) throw IOException(parent.name)
        require(destination != partial.canonicalFile)
        locks[partial.canonicalFile.hashCode() and 63].withLock {
            val dir = requireNotNull(destination.parentFile)
            if (!dir.isDirectory && !dir.mkdirs() && !dir.isDirectory) throw IOException(dir.name)
            val meta = File(partial.parentFile, partial.name + ".resume")
            fun reset() {
                for (file in listOf(partial, meta)) {
                    if (file.exists() && !file.delete()) throw StorageFailure(IOException(file.name))
                }
            }
            suspend fun publish() {
                checkActive()
                if (partial.length() == 0L || size != null && partial.length() != size) throw Corrupt("Invalid length")
                if (sha256 != null) {
                    verifying()
                    if (!sha256.equals(hash(partial), true)) throw Corrupt("SHA-256 mismatch")
                }
                val accepted = try {
                    validate(partial)
                } catch (e: IOException) {
                    throw Corrupt(e.message ?: "Invalid artifact")
                }
                if (!accepted) throw Corrupt("Invalid artifact")
                currentCoroutineContext().ensureActive()
                checkActive()
                if (!partial.renameTo(target)) throw StorageFailure(IOException(target.name))
                meta.delete()
            }
            if (sha256 != null && size != null && partial.length() == size) {
                try {
                    publish()
                    return@withLock
                } catch (_: Corrupt) {
                    reset()
                }
            }
            val rejected = mutableSetOf<String>()
            var last: IOException? = null
            for (round in 0 until attempts) {
                if (round > 0) delay(backoffMs * round)
                for ((index, url) in urls.withIndex()) {
                    if (url in rejected) continue
                    val request = Request.Builder().url(url).header("Accept-Encoding", "identity").build()
                    val identity = sha256?.lowercase() ?: url.encodeUtf8().sha256().hex()
                    var restarted = false
                    var segments = 0
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        checkActive()
                        val stored = if (meta.isFile && meta.length() in 1..8192) meta.readLines() else emptyList()
                        val tag = stored.getOrNull(1)?.takeIf(strongTag::matches)
                        val previousSize = stored.getOrNull(2)?.toLongOrNull()
                        val wrongIdentity = stored.isNotEmpty() && stored.first() != identity
                        val unsafeResume = sha256 == null && (tag == null || previousSize == null)
                        if (partial.length() >= (size ?: limit) || wrongIdentity || unsafeResume) reset()
                        val offset = partial.length()
                        val checkpoint = Checkpoint(identity, offset, tag.takeIf { sha256 == null && offset > 0 }, previousSize)
                        val next = request.newBuilder().apply {
                            if (offset > 0) {
                                header("Range", "bytes=$offset-")
                                checkpoint.tag?.let { header("If-Range", it) }
                            }
                        }.build()
                        try {
                            if (++segments > 512) throw Corrupt("Too many segments")
                            val call = client.newCall(next)
                            onCall(call)
                            checkActive()
                            val complete = coroutineScope {
                                val watcher = launch(Dispatchers.IO, start = CoroutineStart.UNDISPATCHED) {
                                    try {
                                        awaitCancellation()
                                    } finally {
                                        call.cancel()
                                    }
                                }
                                try {
                                    call.execute().use { response ->
                                        transfer(response, partial, meta, checkpoint, index, size, limit,
                                            sha256 != null, checkActive, progress)
                                    }
                                } finally {
                                    watcher.cancel()
                                }
                            }
                            if (!complete) continue
                            publish()
                            return@withLock
                        } catch (e: IOException) {
                            currentCoroutineContext().ensureActive()
                            checkActive()
                            if (e is StorageFailure) throw e
                            if (e is Restart || e is Corrupt) {
                                reset()
                                if (offset > 0 && !restarted) {
                                    restarted = true
                                    continue
                                }
                            }
                            if (e is HttpFailure && e.permanent) rejected.add(url)
                            last = e
                            break
                        }
                    }
                }
                if (rejected.size == urls.distinct().size) break
            }
            throw checkNotNull(last)
        }
    }

    private suspend fun transfer(
        response: Response, file: File, meta: File, checkpoint: Checkpoint, source: Int,
        size: Long?, limit: Long, pinned: Boolean,
        checkActive: suspend () -> Unit, progress: suspend (Progress) -> Unit
    ): Boolean {
        val (identity, offset, tag, previousSize) = checkpoint
        if (offset > 0 && response.code in setOf(400, 403, 416)) throw Restart()
        if (response.code != 200 && response.code != 206) throw HttpFailure(response.code, response.request.url.host)
        if (!response.header("Content-Encoding", "identity").equals("identity", true)) throw Corrupt("Content-Encoding")
        val body = response.body ?: throw IOException("Empty body")
        val length = body.contentLength()
        val etag = response.headers("ETag").singleOrNull()?.takeIf(strongTag::matches)
        val append = response.code == 206
        val total: Long
        val stop: Long
        if (append) {
            val parts = response.headers("Content-Range").singleOrNull()?.let(range::matchEntire)?.groupValues
                ?: throw Restart()
            val start = parts[1].toLongOrNull() ?: throw Restart()
            val end = parts[2].toLongOrNull() ?: throw Restart()
            total = parts[3].toLongOrNull() ?: throw Restart()
            if (start != offset || end < start || end >= total ||
                length >= 0 && length != end - start + 1 ||
                offset > 0 && previousSize != null && previousSize > 0 && total != previousSize ||
                offset > 0 && tag != null && tag != etag) throw Restart()
            stop = end + 1
        } else {
            if (response.header("Content-Range") != null) throw Restart()
            total = if (length >= 0) length else size ?: -1
            stop = total
        }
        if (total == 0L || total > limit || size != null && size != total) throw Corrupt("Invalid length")
        if (stop < total && etag == null && !pinned) {
            throw Restart()
        }
        val initial = if (append) offset else 0L
        var received = initial
        val started = System.nanoTime()
        val input = body.byteStream()
        val buffer = ByteArray(65536)
        FileOutputStream(file, append).buffered().use { out ->
            if (initial == 0L) meta.writeText("$identity\n${etag.orEmpty()}\n$total")
            progress(Progress(source, initial, total, 0))
            while (true) {
                currentCoroutineContext().ensureActive()
                checkActive()
                val count = input.read(buffer)
                if (count < 0) break
                if (received > limit - count || stop >= 0 && received > stop - count) throw Corrupt("Oversized body")
                try {
                    out.write(buffer, 0, count)
                } catch (e: IOException) {
                    throw StorageFailure(e)
                }
                received += count
                val ms = ((System.nanoTime() - started) / 1_000_000).coerceAtLeast(1)
                progress(Progress(source, received, total, (received - initial) * 1000 / ms))
            }
        }
        if (stop >= 0 && received != stop || received != file.length()) throw IOException("Truncated body")
        return total < 0 || received == total
    }

    private suspend fun hash(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(131072)
            while (true) {
                currentCoroutineContext().ensureActive()
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().toByteString().hex()
    }
}
