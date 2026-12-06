package com.webtoapp.ui.shell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShellPrerenderHostTest {
    @Test
    fun `resolves an HTTPS route and keeps its query for activation`() {
        val origin = "https://example.com"
        assertEquals(origin, prerenderHttpsOrigin("https://EXAMPLE.com:443/start"))
        assertEquals(
            "$origin/item?id=1",
            prerenderTarget(origin, "$origin/start", "/item?id=1")
        )
        assertEquals(
            "$origin/item?id=1",
            prerenderTarget(origin, "$origin/start", "HTTPS://EXAMPLE.COM:443/item?id=1")
        )
    }

    @Test
    fun `rejects other origins and same document navigation`() {
        val origin = "https://example.com"
        val current = "$origin/start"
        for (input in listOf(
            "http://example.com/item",
            "https://example.com:8443/item",
            "//other.example/item",
            "https://me@example.com/item",
            "/start",
            "/guide.pdf",
            "#details",
            "javascript:void(0)"
        )) assertNull(input, prerenderTarget(origin, current, input))
        assertNull(prerenderTarget(origin, "https://other.example/start", "$origin/item"))
    }
}
