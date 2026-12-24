package com.webtoapp.core.webview

import androidx.test.ext.junit.runners.AndroidJUnit4
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocalProxyPeerInstrumentedTest {
    @Test
    fun unreportedDestinationRequiresLiveClientAndMatchingProcessSocket() {
        val hosts = LocalProxyHosts()
        val loopback = InetAddress.getByName("127.0.0.1")
        val target = "redirect.test"
        ServerSocket(0, 2, loopback).use { listener ->
            Socket(loopback, listener.localPort).use { first ->
                listener.accept().use { peer ->
                    assertFalse(hosts.allowsConnection(target, peer))
                    val session = hosts.attach()
                    assertTrue(hosts.allowsConnection(target, peer))
                    assertFalse(hosts.allows(target))
                    first.close()
                    Socket(loopback, listener.localPort).use {
                        listener.accept().use { second ->
                            assertFalse(hosts.allowsConnection(target, peer))
                            assertTrue(hosts.allowsConnection(target, second))
                            session.close()
                            assertFalse(hosts.allowsConnection(target, second))
                        }
                    }
                }
            }
        }
    }
}
