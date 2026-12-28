package com.telecon.gcheck.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.telecon.gcheck.model.AndroidNetworkEnv
import com.telecon.gcheck.model.LocalPortHit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Android 环境与本地代理/控制端口发现器（符合非 Root 沙盒规范）
 */
object AndroidEnvDetector {

    private val COMMON_PROXY_PORTS = listOf(
        7890 to "Clash / Mihomo 混合端口",
        7897 to "Clash Verge / FlClash",
        7891 to "Clash SOCKS5",
        10808 to "v2rayNG / Xray",
        10809 to "v2rayNG HTTP",
        2080 to "sing-box / NekoBox",
        2081 to "NekoBox HTTP",
        12334 to "Hiddify",
        6152 to "Surge / Shadowrocket",
        8888 to "HTTP 代理",
        1080 to "SOCKS 代理"
    )

    private fun isLocalPortOpen(port: Int, timeoutMs: Int = 250): Boolean {
        return try {
            Socket().use { s ->
                s.connect(InetSocketAddress("127.0.0.1", port), timeoutMs)
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun scanLocalProxyPorts(): List<LocalPortHit> = coroutineScope {
        COMMON_PROXY_PORTS.map { (port, label) ->
            async(Dispatchers.IO) {
                if (isLocalPortOpen(port)) {
                    val scheme = if (port == 7891 || port == 1080) "socks5" else "http"
                    LocalPortHit(
                        port = port,
                        label = label,
                        proxyUrl = "$scheme://127.0.0.1:$port"
                    )
                } else null
            }
        }.awaitAll().filterNotNull()
    }

    suspend fun inspect(context: Context): AndroidNetworkEnv = coroutineScope {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = cm?.activeNetwork
        val caps = if (activeNetwork != null) cm.getNetworkCapabilities(activeNetwork) else null

        var vpnActive = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        val transports = mutableListOf<String>()
        if (caps != null) {
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) transports.add("VPN / TUN")
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) transports.add("Wi-Fi")
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) transports.add("移动网络")
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) transports.add("以太网")
        }

        // 双重保险：部分机型 activeNetwork 未直接带 VPN 标记，遍历所有网络检查是否存在活跃 VPN
        if (!vpnActive && cm != null) {
            @Suppress("DEPRECATION")
            val allNets = cm.allNetworks
            if (allNets.any { n ->
                    cm.getNetworkCapabilities(n)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
                }
            ) {
                vpnActive = true
                if ("VPN / TUN" !in transports) transports.add(0, "VPN / TUN")
            }
        }

        val defaultProxy = cm?.defaultProxy
        val sysProxy = when {
            defaultProxy != null && !defaultProxy.host.isNullOrBlank() && defaultProxy.port > 0 ->
                "http://${defaultProxy.host}:${defaultProxy.port}"
            !System.getProperty("http.proxyHost").isNullOrBlank() && !System.getProperty("http.proxyPort").isNullOrBlank() ->
                "http://${System.getProperty("http.proxyHost")}:${System.getProperty("http.proxyPort")}"
            else -> null
        }

        val portsDef = async { scanLocalProxyPorts() }
        val ctrlDef = async { ControllerClient.findController() }

        val localPorts = portsDef.await()
        val controller = ctrlDef.await()

        val pill = when {
            vpnActive -> "VPN / TUN 活跃"
            sysProxy != null -> "系统代理 ${sysProxy.removePrefix("http://")}"
            localPorts.isNotEmpty() -> "发现本地端口 :${localPorts.first().port}"
            transports.isNotEmpty() -> "直连 (${transports.first()})"
            else -> "未检测到网络"
        }

        AndroidNetworkEnv(
            vpnActive = vpnActive,
            transports = transports,
            systemProxy = sysProxy,
            localPorts = localPorts,
            controller = controller,
            summaryPill = pill
        )
    }
}
