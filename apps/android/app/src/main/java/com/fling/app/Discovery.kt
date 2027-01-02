package com.fling.app

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.security.SecureRandom

internal data class Subnet(val local: Inet4Address, val prefix: Int)

internal fun networks(): List<Subnet> =
    NetworkInterface.getNetworkInterfaces().toList()
        .filter { it.isUp && !it.isLoopback }
        .flatMap { it.interfaceAddresses }
        .mapNotNull {
            val local = it.address as? Inet4Address ?: return@mapNotNull null
            val prefix = it.networkPrefixLength.toInt()
            if (local.isSiteLocalAddress && prefix in 1..30) Subnet(local, prefix) else null
        }.sortedBy { it.local.hostAddress }

private fun InetAddress.bits() = address.fold(0) { acc, byte ->
    (acc shl 8) or (byte.toInt() and 255)
}

internal fun route(ip: InetAddress, port: Int, nets: List<Subnet>): Inet4Address? {
    if (ip !is Inet4Address || !ip.isSiteLocalAddress || port !in 1024..65535 ||
        nets.any { it.local == ip }) return null
    return nets.firstOrNull {
        val mask = -1 shl (32 - it.prefix)
        val host = ip.bits() and mask.inv()
        host != 0 && host != mask.inv() && (ip.bits() and mask) == (it.local.bits() and mask)
    }?.local
}

internal fun endpoint(text: String): InetSocketAddress? {
    val parts = text.trim().split(':')
    if (parts.size != 2) return null
    val port = parts[1].toIntOrNull() ?: return null
    val octets = parts[0].split('.')
    if (octets.size != 4 || port !in 1024..65535 || port.toString() != parts[1]) return null
    val bytes = ByteArray(4)
    for ((i, octet) in octets.withIndex()) {
        val n = octet.toIntOrNull() ?: return null
        if (n !in 0..255 || n.toString() != octet) return null
        bytes[i] = n.toByte()
    }
    return InetSocketAddress(InetAddress.getByAddress(bytes), port)
}

private val question = "FLING?1:".toByteArray()
private val answer = "FLING!1:".toByteArray()

internal fun respond(data: ByteArray, size: Int): Boolean {
    if (size != 24 || !data.copyOfRange(0, 8).contentEquals(question)) return false
    answer.copyInto(data)
    return true
}

internal fun probe(socket: DatagramSocket, remote: InetSocketAddress): Boolean {
    socket.soTimeout = 1800
    socket.connect(remote)
    val request = ByteArray(24)
    SecureRandom().nextBytes(request)
    question.copyInto(request)
    socket.send(DatagramPacket(request, request.size, remote))
    val reply = DatagramPacket(ByteArray(25), 25)
    socket.receive(reply)
    answer.copyInto(request)
    return reply.length == 24 && request.contentEquals(reply.data.copyOf(24))
}
