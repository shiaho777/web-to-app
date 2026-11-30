package com.webtoapp.core.crypto

import org.bouncycastle.crypto.digests.SHA256Digest
import org.bouncycastle.crypto.generators.HKDFBytesGenerator
import org.bouncycastle.crypto.params.HKDFParameters
import java.io.Closeable
import java.io.DataInputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.security.SecureRandom
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

internal object IndexedVideoAsset {
    private const val MAGIC = 0x57545631
    private const val CHUNK_SIZE = 256 * 1024
    private const val SALT_SIZE = 32
    private const val HEADER_SIZE = 4 + 8 + SALT_SIZE
    private const val TAG_SIZE = CryptoConstants.AES_GCM_TAG_SIZE / 8
    private val random by lazy { SecureRandom() }
    private val keyInfo = "WebToApp indexed video v1".encodeToByteArray()

    fun write(input: InputStream, output: OutputStream, length: Long, master: SecretKey, assetPath: String) {
        require(length > 0)
        val salt = ByteArray(SALT_SIZE).also(random::nextBytes)
        val header = ByteBuffer.allocate(HEADER_SIZE).putInt(MAGIC).putLong(length).put(salt).array()
        val key = assetKey(master, salt)
        val associated = header + assetPath.encodeToByteArray()
        val source = DataInputStream(input)
        val buffer = ByteArray(CHUNK_SIZE)
        output.write(header)
        var remaining = length
        var block = 0L
        while (remaining > 0) {
            val count = minOf(remaining, CHUNK_SIZE.toLong()).toInt()
            source.readFully(buffer, 0, count)
            val cipher = AesCryptoEngine.newEncryptCipher(key, nonce(block), associated)
            output.write(cipher.doFinal(buffer, 0, count))
            remaining -= count
            block++
        }
        check(source.read() < 0) { "Video size changed during export" }
    }

    fun open(
        file: FileChannel,
        start: Long,
        encodedSize: Long,
        assetPath: String,
        owner: Closeable = file,
        master: () -> SecretKey
    ): Reader? {
        if (encodedSize < HEADER_SIZE) return null
        val header = readBytes(file, start, HEADER_SIZE)
        val fields = ByteBuffer.wrap(header)
        if (fields.int != MAGIC) return null
        val length = fields.long
        if (length <= 0 || length >= encodedSize) throw IOException("Invalid indexed video length")
        val blocks = (length - 1) / CHUNK_SIZE + 1
        if (encodedSize - HEADER_SIZE - blocks * TAG_SIZE != length) throw IOException("Incomplete indexed video")
        val salt = ByteArray(SALT_SIZE).also { fields.get(it) }
        val key = assetKey(master(), salt)
        return Reader(file, owner, start, length, key, header + assetPath.encodeToByteArray()).also {
            it.readAt(0L, ByteArray(1), 0, 1)
        }
    }

    private fun nonce(index: Long): ByteArray = ByteBuffer.allocate(CryptoConstants.AES_GCM_IV_SIZE)
        .putInt(0).putLong(index).array()

    private fun assetKey(master: SecretKey, salt: ByteArray): SecretKey {
        val derived = ByteArray(32)
        val generator = HKDFBytesGenerator(SHA256Digest())
        generator.init(HKDFParameters(master.encoded, salt, keyInfo))
        generator.generateBytes(derived, 0, derived.size)
        return SecretKeySpec(derived, "AES")
    }

    private fun readBytes(file: FileChannel, position: Long, size: Int): ByteArray {
        val result = ByteBuffer.allocate(size)
        while (result.hasRemaining()) {
            if (file.read(result, position + result.position()) <= 0) throw IOException("Unexpected end of indexed video")
        }
        return result.array()
    }

    internal class Reader(
        private val file: FileChannel,
        private val owner: Closeable,
        private val start: Long,
        val length: Long,
        private val key: SecretKey,
        private val associated: ByteArray
    ) : Closeable {
        private val recent = object : LinkedHashMap<Long, ByteArray>(3, 0.75f, true) {
            override fun removeEldestEntry(entry: MutableMap.MutableEntry<Long, ByteArray>?): Boolean = size > 2
        }

        @Synchronized
        fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
            require(position >= 0 && offset >= 0 && size >= 0 && offset <= buffer.size - size)
            if (!file.isOpen) throw IOException("Indexed video closed")
            if (size == 0) return 0
            if (position >= length) return -1
            val readable = minOf(size.toLong(), length - position).toInt()
            var count = 0
            while (count < readable) {
                val cursor = position + count
                val index = cursor / CHUNK_SIZE
                val chunkOffset = (cursor % CHUNK_SIZE).toInt()
                val block = recent.getOrPut(index) { load(index) }
                val step = minOf(block.size - chunkOffset, readable - count)
                block.copyInto(buffer, offset + count, chunkOffset, chunkOffset + step)
                count += step
            }
            return count
        }

        private fun load(index: Long): ByteArray {
            val plainOffset = index * CHUNK_SIZE
            val cipherOffset = start + HEADER_SIZE + plainOffset + index * TAG_SIZE
            val size = minOf(length - plainOffset, CHUNK_SIZE.toLong()).toInt() + TAG_SIZE
            val ciphertext = readBytes(file, cipherOffset, size)
            return try {
                AesCryptoEngine.newDecryptCipher(key, nonce(index), associated).doFinal(ciphertext)
            } catch (e: java.security.GeneralSecurityException) {
                throw IOException("Indexed video chunk authentication failed", e)
            }
        }

        @Synchronized
        override fun close() {
            recent.clear()
            owner.close()
        }
    }
}
