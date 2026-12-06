package com.webtoapp.core.apkbuilder

import com.webtoapp.core.shell.NativeLaunchScenes
import com.webtoapp.core.shell.StartupAssetIndex
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = android.app.Application::class)
class StartupArtifactsTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun compilesSceneWithCanonicalEntryAndSameOriginAction() {
        val input = """{"version":1,"scenes":[{"entry":"https://EXAMPLE.com:443/home","blocks":[
            {"type":"heading","text":"Welcome"},{"type":"link","text":"Read","value":"/reading"}]}]}"""
        val scene = NativeLaunchScenes.parse(input).single()
        assertEquals("https://example.com/home", scene.entry)
        assertEquals("https://example.com/reading", scene.blocks.last().value)
        assertEquals(scene, NativeLaunchScenes.decode(String(NativeLaunchScenes.encode(scene))))
        val invalid = input.replace("/reading", "https://other.example/reading")
        try {
            NativeLaunchScenes.parse(invalid)
            fail("Cross-origin launch action accepted")
        } catch (_: IllegalArgumentException) {
        }
    }

    @Test
    fun indexesFinalZipEntriesIncludingImplicitEntryClose() {
        val archive = folder.newFile()
        val bytes = "test project".toByteArray()
        StartupIndexedZipOutputStream(archive.outputStream()).use { output ->
            output.putNextEntry(ZipEntry("assets/html/index.html"))
            output.write(bytes)
            output.putNextEntry(ZipEntry("assets/multiweb_sites/site1/frontend_app/module.js"))
            output.write(17)
            output.writeStartupIndices()
        }
        ZipFile(archive).use { zip ->
            val root = zip.getEntry("assets/${StartupAssetIndex.path("html")}")
            val index = zip.getInputStream(root).use(StartupAssetIndex::read)
            assertEquals("index.html", index.single().path)
            assertEquals(bytes.size.toLong(), index.single().size)
            assertEquals(CRC32().apply { update(bytes) }.value, index.single().crc)
            assertEquals(java.security.MessageDigest.getInstance("SHA-256").digest(bytes).toHexString(), index.single().sha256)
            val nested = zip.getEntry("assets/${StartupAssetIndex.path("multiweb_sites/site1/frontend_app")}")
            assertEquals(
                java.security.MessageDigest.getInstance("SHA-256").digest(byteArrayOf(17)).toHexString(),
                zip.getInputStream(nested).use(StartupAssetIndex::read).single().sha256
            )
        }
    }

    @Test
    fun movesMp4IndexAndKeepsMediaPayload() {
        val ftyp = box("ftyp", ByteArray(8))
        val payload = byteArrayOf(4, 8, 15, 16, 23, 42)
        val mdat = box("mdat", payload)
        val offset = ftyp.size + 8
        val stco = box("stco", ByteBuffer.allocate(12).putInt(0).putInt(1).putInt(offset).array())
        val moov = box("moov", box("trak", box("mdia", box("minf", box("stbl", stco)))))
        val original = File(folder.root, "input.mp4")
        original.writeBytes(ftyp + mdat + moov)
        val optimized = requireNotNull(Mp4FastStart.prepare(original, folder.root))
        val data = optimized.readBytes()
        assertEquals("moov", String(data.copyOfRange(ftyp.size + 4, ftyp.size + 8)))
        assertEquals(offset + moov.size, ByteBuffer.wrap(data).getInt(ftyp.size + moov.size - 4))
        assertArrayEquals(payload, data.takeLast(payload.size).toByteArray())
        assertNull(Mp4FastStart.prepare(optimized, folder.root))
    }

    private fun box(type: String, payload: ByteArray): ByteArray = ByteArrayOutputStream().run {
        write(ByteBuffer.allocate(4).putInt(payload.size + 8).array())
        write(type.toByteArray())
        write(payload)
        toByteArray()
    }
}
