package com.telecon.gcheck.core

import okhttp3.ConnectionPool
import okhttp3.Dns
import okhttp3.OkHttpClient
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

object HttpClientFactory {

    const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Mobile Safari/537.36"

    private val baseClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .retryOnConnectionFailure(true)
            .build()
    }

    /**
     * 零空闲连接池：每次探测都新建干净 TCP/TLS 连接并在响应结束后立即释放，
     * 避免策略组遍历 / Watch Mode 切换节点后复用旧节点的 HTTP/2 Keep-Alive 长连接导致读到上一个节点的出口结果。
     */
    private val freshPool: ConnectionPool by lazy {
        ConnectionPool(0, 1, TimeUnit.MILLISECONDS)
    }

    enum class IpFamily {
        AUTO,
        IPV4_ONLY,
        IPV6_ONLY
    }

    private val ipv4Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val addrs = Dns.SYSTEM.lookup(hostname).filterIsInstance<Inet4Address>()
            if (addrs.isEmpty()) throw UnknownHostException("No IPv4 address for $hostname")
            return addrs
        }
    }

    private val ipv6Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val addrs = Dns.SYSTEM.lookup(hostname).filterIsInstance<Inet6Address>()
            if (addrs.isEmpty()) throw UnknownHostException("No IPv6 address for $hostname")
            return addrs
        }
    }

    fun build(
        proxyUrl: String? = null,
        followRedirects: Boolean = true,
        timeoutSec: Long = 20,
        ipFamily: IpFamily = IpFamily.AUTO,
        freshConnection: Boolean = true
    ): OkHttpClient {
        val builder = baseClient.newBuilder()
            .connectTimeout(timeoutSec.coerceAtMost(12), TimeUnit.SECONDS)
            .readTimeout(timeoutSec, TimeUnit.SECONDS)
            .writeTimeout(timeoutSec, TimeUnit.SECONDS)
            .callTimeout(timeoutSec + 4, TimeUnit.SECONDS)
            .followRedirects(followRedirects)
            .followSslRedirects(followRedirects)

        if (freshConnection) {
            builder.connectionPool(freshPool)
        }

        val parsed = Parsers.parseProxyUri(proxyUrl)
        if (parsed != null) {
            val proxyType = if (parsed.scheme == "socks5") Proxy.Type.SOCKS else Proxy.Type.HTTP
            builder.proxy(Proxy(proxyType, InetSocketAddress.createUnresolved(parsed.host, parsed.port)))
        } else {
            // 显式走系统路由/TUN，避免继承旧代理
            builder.proxy(Proxy.NO_PROXY)
        }

        when (ipFamily) {
            IpFamily.IPV4_ONLY -> builder.dns(ipv4Dns)
            IpFamily.IPV6_ONLY -> builder.dns(ipv6Dns)
            IpFamily.AUTO -> Unit
        }

        return builder.build()
    }
}
