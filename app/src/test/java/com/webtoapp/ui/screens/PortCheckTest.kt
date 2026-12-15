package com.webtoapp.ui.screens

import com.google.common.truth.Truth.assertThat
import java.net.ServerSocket
import org.junit.Test

class PortCheckTest {
    @Test
    fun `only accepts ports supported by runtime settings`() {
        listOf("", "0", "1023", "-1024", "65536", "4294967296", "8080a").forEach {
            assertThat(it.runtimePort()).isNull()
        }
        assertThat("1024".runtimePort()).isEqualTo(1024)
        assertThat("65535".runtimePort()).isEqualTo(65535)
    }

    @Test
    fun `a local bind check does not reserve the port`() {
        val port = ServerSocket(0).use {
            val result = checkLocalPort(it.localPort)
            assertThat(result.available).isFalse()
            assertThat(result.owner).isNull()
            it.localPort
        }
        assertThat(checkLocalPort(port).available).isTrue()
        ServerSocket(port).close()
    }
}
