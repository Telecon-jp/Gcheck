package com.telecon.gcheck.core

import com.telecon.gcheck.model.ProbeStatus
import com.telecon.gcheck.model.StunLeakResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.security.SecureRandom

/**
 * 原生 RFC 5389 STUN UDP 绑定探测（WebRTC 底层同源机制）
 * 通过向公共 STUN 服务器发轻量 UDP Binding Request，解析 XOR-MAPPED-ADDRESS / MAPPED-ADDRESS，
 * 检测是否存在 UDP 绕过代理导致的真实公网 IP 暴露。
 */
object StunWebRtcProbe {

    private const val STUN_MAGIC_COOKIE = 0x2112A442
    private const val ATTR_MAPPED_ADDRESS = 0x0001
    private const val ATTR_XOR_MAPPED_ADDRESS = 0x0020

    private val STUN_SERVERS = listOf(
        "stun.cloudflare.com" to 3478,
        "stun.l.google.com" to 19302
    )

    private val rng = SecureRandom()

    fun buildBindingRequest(txId: ByteArray): ByteArray {
        require(txId.size == 12)
        val req = ByteArray(20)
        req[0] = 0x00
        req[1] = 0x01 // Binding Request
        req[2] = 0x00
        req[3] = 0x00 // Message Length = 0
        req[4] = 0x21
        req[5] = 0x12
        req[6] = 0xA4.toByte()
        req[7] = 0x42
        System.arraycopy(txId, 0, req, 8, 12)
        return req
    }

    /** 解析 STUN Binding Success Response 中的映射 IP（纯函数，便于单测） */
    fun parseMappedIp(packet: ByteArray, length: Int, expectedTxId: ByteArray): String? {
        if (length < 20) return null
        val msgType = ((packet[0].toInt() and 0xFF) shl 8) or (packet[1].toInt() and 0xFF)
        if (msgType != 0x0101) return null
        val cookie = ((packet[4].toInt() and 0xFF) shl 24) or
            ((packet[5].toInt() and 0xFF) shl 16) or
            ((packet[6].toInt() and 0xFF) shl 8) or
            (packet[7].toInt() and 0xFF)
        if (cookie != STUN_MAGIC_COOKIE) return null
        for (i in 0 until 12) {
            if (packet[8 + i] != expectedTxId[i]) return null
        }

        val msgLen = ((packet[2].toInt() and 0xFF) shl 8) or (packet[3].toInt() and 0xFF)
        val limit = (20 + msgLen).coerceAtMost(length)
        var offset = 20
        var fallbackIp: String? = null

        while (offset + 4 <= limit) {
            val attrType = ((packet[offset].toInt() and 0xFF) shl 8) or (packet[offset + 1].toInt() and 0xFF)
            val attrLen = ((packet[offset + 2].toInt() and 0xFF) shl 8) or (packet[offset + 3].toInt() and 0xFF)
            val valStart = offset + 4
            if (valStart + attrLen > limit) break

            if (attrType == ATTR_XOR_MAPPED_ADDRESS && attrLen >= 8) {
                val family = packet[valStart + 1].toInt() and 0xFF
                if (family == 0x01 && attrLen >= 8) {
                    val ipBytes = ByteArray(4)
                    ipBytes[0] = (packet[valStart + 4].toInt() xor 0x21).toByte()
                    ipBytes[1] = (packet[valStart + 5].toInt() xor 0x12).toByte()
                    ipBytes[2] = (packet[valStart + 6].toInt() xor 0xA4).toByte()
                    ipBytes[3] = (packet[valStart + 7].toInt() xor 0x42).toByte()
                    return InetAddress.getByAddress(ipBytes).hostAddress
                } else if (family == 0x02 && attrLen >= 20) {
                    val mask = ByteArray(16)
                    mask[0] = 0x21; mask[1] = 0x12; mask[2] = 0xA4.toByte(); mask[3] = 0x42
                    System.arraycopy(expectedTxId, 0, mask, 4, 12)
                    val ipBytes = ByteArray(16)
                    for (i in 0 until 16) {
                        ipBytes[i] = (packet[valStart + 4 + i].toInt() xor mask[i].toInt()).toByte()
                    }
                    return InetAddress.getByAddress(ipBytes).hostAddress
                }
            } else if (attrType == ATTR_MAPPED_ADDRESS && attrLen >= 8) {
                val family = packet[valStart + 1].toInt() and 0xFF
                if (family == 0x01) {
                    val ipBytes = packet.copyOfRange(valStart + 4, valStart + 8)
                    fallbackIp = InetAddress.getByAddress(ipBytes).hostAddress
                } else if (family == 0x02 && attrLen >= 20) {
                    val ipBytes = packet.copyOfRange(valStart + 4, valStart + 20)
                    fallbackIp = InetAddress.getByAddress(ipBytes).hostAddress
                }
            }

            // STUN 属性按 4 字节对齐填充
            val padded = (attrLen + 3) and 3.inv()
            offset = valStart + padded
        }

        return fallbackIp
    }

    private fun querySingleStun(host: String, port: Int, timeoutMs: Int): String? {
        return try {
            val allAddrs = InetAddress.getAllByName(host)
            val target = allAddrs.firstOrNull { it is Inet4Address } ?: allAddrs.firstOrNull() ?: return null
            val txId = ByteArray(12).also { rng.nextBytes(it) }
            val reqBytes = buildBindingRequest(txId)
            DatagramSocket().use { socket ->
                socket.soTimeout = timeoutMs
                socket.send(DatagramPacket(reqBytes, reqBytes.size, target, port))
                val buf = ByteArray(512)
                val resp = DatagramPacket(buf, buf.size)
                socket.receive(resp)
                parseMappedIp(resp.data, resp.length, txId)
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun probe(exitIp: String? = null, timeoutMs: Int = 2500): StunLeakResult = withContext(Dispatchers.IO) {
        val publicIps = linkedSetOf<String>()
        val localIps = linkedSetOf<String>()

        for ((host, port) in STUN_SERVERS) {
            val ip = querySingleStun(host, port, timeoutMs)
            if (!ip.isNullOrBlank() && ip != "0.0.0.0") {
                if (Parsers.isPrivateIp(ip)) localIps.add(ip) else publicIps.add(ip)
                if (publicIps.isNotEmpty()) break
            }
        }

        val pubList = publicIps.toList()
        val locList = localIps.toList()
        val leakedOther = if (!exitIp.isNullOrBlank()) pubList.filter { it != exitIp } else emptyList()

        when {
            leakedOther.isNotEmpty() -> StunLeakResult(
                status = ProbeStatus.FAIL,
                title = "公网 IP 泄漏 (${leakedOther.first()})",
                detail = "UDP/STUN 暴露了与代理出口 ($exitIp) 不同的公网 IP（可能 UDP 未走代理）",
                publicIps = pubList,
                localIps = locList
            )
            pubList.isNotEmpty() -> StunLeakResult(
                status = if (!exitIp.isNullOrBlank()) ProbeStatus.PASS else ProbeStatus.WARN,
                title = if (!exitIp.isNullOrBlank()) "与出口一致 (${pubList.first()})" else "暴露公网 (${pubList.first()})",
                detail = if (!exitIp.isNullOrBlank()) {
                    "STUN 映射公网 IP 与代理出口一致，未见真实 IP 泄漏"
                } else {
                    "未能比对代理出口 IP，请结合出口 IP 核对"
                },
                publicIps = pubList,
                localIps = locList
            )
            locList.isNotEmpty() -> StunLeakResult(
                status = ProbeStatus.PASS,
                title = "未见公网 IP 泄漏",
                detail = "仅见内网候选 ${locList.first()}（无真实公网暴露）",
                publicIps = emptyList(),
                localIps = locList
            )
            else -> StunLeakResult(
                status = ProbeStatus.PASS,
                title = "未见泄漏（UDP 已受控）",
                detail = "STUN 未返回公网地址（UDP 已阻断或未暴露直连出口）",
                publicIps = emptyList(),
                localIps = emptyList()
            )
        }
    }
}
