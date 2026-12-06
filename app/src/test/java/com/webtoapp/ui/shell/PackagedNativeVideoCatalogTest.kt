package com.webtoapp.ui.shell

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.json.JSONObject
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class PackagedNativeVideoCatalogTest {
    @Test
    fun `accepts packaged MP4 paths keyed by media ID`() {
        assertEquals(
            mapOf("intro" to "media/Intro.MP4", "clip-2" to "clip.mp4"),
            PackagedNativeVideoCatalog.decode("""{"intro":"media/Intro.MP4","clip-2":"clip.mp4"}""")
        )
    }

    @Test
    fun `rejects references outside packaged MP4 assets`() {
        listOf(
            """{"clip":"../clip.mp4"}""",
            """{"clip":"media/../clip.mp4"}""",
            """{"clip":"/clip.mp4"}""",
            """{"clip":"media\\clip.mp4"}""",
            """{"clip":"https://example.com/clip.mp4"}""",
            """{"clip":"clip.webm"}""",
            """{"clip":42}""",
            """{"invalid clip":"clip.mp4"}"""
        ).forEach { manifest ->
            assertThrows(manifest, IllegalArgumentException::class.java) {
                PackagedNativeVideoCatalog.decode(manifest)
            }
        }
    }

    @Test
    fun `accepts an inline video rectangle contained by the viewport`() {
        val request = JSONObject("""{"x":4,"y":20,"width":400,"height":225,"viewportWidth":412,"viewportHeight":915}""")
        assertEquals(InlineVideoRect(4.0, 20.0, 400.0, 225.0, 412.0, 915.0), InlineVideoRect.from(request))
        assertNull(InlineVideoRect.from(request.put("x", 20)))
        assertNull(InlineVideoRect.from(request.put("x", -1)))
        request.put("x", 4).remove("viewportHeight")
        assertNull(InlineVideoRect.from(request))
    }
}
