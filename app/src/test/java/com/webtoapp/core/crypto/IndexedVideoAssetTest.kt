package com.webtoapp.core.crypto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import javax.crypto.spec.SecretKeySpec

class IndexedVideoAssetTest {
    @get:Rule val temporary = TemporaryFolder()

    private val assetPath = "media_content.mp4"
    private val key = SecretKeySpec(ByteArray(32) { it.toByte() }, "AES")
    private val content = ByteArray(900_123) { ((it * 37) xor (it shr 11)).toByte() }

    private fun encodedVideo(): File = temporary.newFile().apply {
        outputStream().use { IndexedVideoAsset.write(content.inputStream(), it, content.size.toLong(), key, assetPath) }
    }

    @Test fun readsAcrossAuthenticatedChunksAndFromTheTail() {
        val encoded = encodedVideo()
        val embedded = temporary.newFile().apply {
            writeBytes(ByteArray(18))
            appendBytes(encoded.readBytes())
        }
        embedded.inputStream().use { input ->
            IndexedVideoAsset.open(input.channel, 18L, encoded.length(), assetPath) { key }!!.use { video ->
                val data = ByteArray(2048)
                val start = 256 * 1024 - 900
                assertEquals(content.size.toLong(), video.length)
                assertEquals(data.size, video.readAt(start.toLong(), data, 0, data.size))
                assertArrayEquals(content.copyOfRange(start, start + data.size), data)
                assertEquals(100, video.readAt(content.size - 100L, data, 0, data.size))
                assertArrayEquals(content.takeLast(100).toByteArray(), data.copyOf(100))
                assertEquals(-1, video.readAt(content.size.toLong(), data, 0, data.size))
            }
        }
    }

    @Test fun rejectsTamperedChunksAndWrongAssetPath() {
        val file = encodedVideo()
        val bytes = file.readBytes()
        bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte()
        file.writeBytes(bytes)
        file.inputStream().use { input ->
            assertThrows(IOException::class.java) {
                IndexedVideoAsset.open(input.channel, 0L, file.length(), "other.mp4") { key }
            }
            IndexedVideoAsset.open(input.channel, 0L, file.length(), assetPath) { key }!!.use { video ->
                assertThrows(IOException::class.java) {
                    video.readAt(content.lastIndex.toLong(), ByteArray(1), 0, 1)
                }
            }
        }
    }

    @Test fun legacyHeaderLeavesTheExistingDecoderInControl() {
        val file = temporary.newFile().apply { writeBytes(ByteArray(64)) }
        file.inputStream().use {
            assertNull(IndexedVideoAsset.open(it.channel, 0L, file.length(), assetPath) { error("Legacy header") })
        }
    }
}
