package com.fling.app

import org.junit.Assert.*
import org.junit.Test
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.util.concurrent.FutureTask

class DiscoveryTest {
    private val local = endpoint("192.168.5.3:5000")!!.address as Inet4Address
    private val nets = listOf(Subnet(local, 24))

    @Test fun rejectNamesAndAmbiguousInput() {
        for (value in listOf("example.com:5000", "10.0.0.01:5000", "192.168.1.1", "10.0.0.2:08000",
            "10.0.0.9:22", "10.0.0.2:65536", "10.0.0.256:4500", "[::1]:8080")) {
            assertNull(endpoint(value))
        }
    }

    @Test fun localUnicastOnly() {
        for (ip in listOf("192.168.5.3", "192.168.5.0", "192.168.5.255", "192.168.6.4",
            "127.0.0.1", "203.0.113.5")) {
            assertNull(route(endpoint("$ip:5000")!!.address, 5000, nets))
        }
        assertEquals(local, route(endpoint("192.168.5.4:5000")!!.address, 5000, nets))
    }

    @Test fun fixedPacketFormat() {
        val request = "FLING?1:0123456789abcdef".toByteArray()
        assertFalse(respond(request, 23))
        assertFalse(respond(request, 25))
        assertTrue(respond(request, 24))
        assertArrayEquals("FLING!1:0123456789abcdef".toByteArray(), request)
        assertFalse(respond(request, 24))
    }

    @Test fun loopbackRequiresMatchingNonce() {
        val loopback = endpoint("127.0.0.1:5000")!!.address
        for (corrupt in listOf(false, true)) {
            DatagramSocket(0, loopback).use { server ->
                server.soTimeout = 3000
                val worker = FutureTask {
                    val packet = DatagramPacket(ByteArray(25), 25)
                    server.receive(packet)
                    check(respond(packet.data, packet.length))
                    if (corrupt) packet.data[8] = packet.data[8].inc()
                    server.send(packet)
                }
                Thread(worker).start()
                DatagramSocket(0, loopback).use { client ->
                    assertEquals(!corrupt, probe(client, InetSocketAddress(loopback, server.localPort)))
                }
                worker.get()
            }
        }
    }
}
