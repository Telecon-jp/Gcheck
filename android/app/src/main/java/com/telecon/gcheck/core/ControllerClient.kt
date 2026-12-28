package com.telecon.gcheck.core

import com.telecon.gcheck.model.ControllerConfigs
import com.telecon.gcheck.model.ControllerHit
import com.telecon.gcheck.model.GroupsResponse
import com.telecon.gcheck.model.PolicyGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URLEncoder

/**
 * 统一代理控制接口适配层：
 * 1. Clash / Mihomo / FlClash / sing-box (clash_api)
 * 2. Surge HTTP API (局域网跨设备控制也可使用)
 */
object ControllerClient {

    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    private val LEAK_GROUP_REGEX = Regex("漏网|兜底|final|其他流量|默认|default|match", RegexOption.IGNORE_CASE)

    private fun encodePathSegment(raw: String): String =
        URLEncoder.encode(raw, "UTF-8").replace("+", "%20")

    private fun clashRequest(url: String, secret: String): Request.Builder {
        val b = Request.Builder()
            .url(url)
            .header("Content-Type", "application/json")
        if (secret.isNotBlank()) {
            b.header("Authorization", "Bearer $secret")
        }
        return b
    }

    private fun surgeRequest(url: String, secret: String): Request.Builder {
        val b = Request.Builder()
            .url(url)
            .header("Content-Type", "application/json")
        if (secret.isNotBlank()) {
            b.header("X-Key", secret)
        }
        return b
    }

    suspend fun isPortReachable(host: String, port: Int, timeoutMs: Int = 500): Boolean = withContext(Dispatchers.IO) {
        try {
            Socket().use { s ->
                s.connect(InetSocketAddress(host, port), timeoutMs)
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun probeClash(base: String, secret: String = ""): ControllerHit? = withContext(Dispatchers.IO) {
        val clean = Parsers.cleanControllerUrl(base) ?: return@withContext null
        try {
            val client = HttpClientFactory.build(proxyUrl = null, timeoutSec = 2, freshConnection = false)
            client.newCall(clashRequest("$clean/version", secret).build()).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (resp.code == 401) {
                    return@withContext ControllerHit(
                        type = "clash",
                        base = clean,
                        version = "需要填写密钥 (401)",
                        meta = false,
                        requiresAuth = true
                    )
                }
                if (text.isBlank()) return@withContext null
                val j = JSONObject(text)
                if (j.has("version") || j.has("meta")) {
                    ControllerHit(
                        type = "clash",
                        base = clean,
                        version = j.optString("version", "unknown"),
                        meta = j.optBoolean("meta", false),
                        requiresAuth = false
                    )
                } else null
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun probeSurge(base: String, secret: String = ""): ControllerHit? = withContext(Dispatchers.IO) {
        val clean = Parsers.cleanControllerUrl(base) ?: return@withContext null
        try {
            val client = HttpClientFactory.build(proxyUrl = null, timeoutSec = 2, freshConnection = false)
            client.newCall(surgeRequest("$clean/v1/environment", secret).build()).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (text.isBlank()) return@withContext null
                val j = JSONObject(text)
                val needKey = j.optString("error").contains("X-Key", ignoreCase = true) || resp.code == 401
                if (j.has("system") || j.has("deviceName") || j.has("build") || needKey) {
                    val sys = j.optString("system")
                    ControllerHit(
                        type = "surge",
                        base = clean,
                        version = when {
                            needKey -> "Surge（需要填写 X-Key）"
                            sys.isNotBlank() -> "Surge ($sys)"
                            else -> "Surge HTTP API"
                        },
                        meta = false,
                        requiresAuth = needKey
                    )
                } else null
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun probeController(base: String, secret: String = "", type: String = "auto"): ControllerHit? {
        return when (type) {
            "surge" -> probeSurge(base, secret)
            "clash" -> probeClash(base, secret)
            else -> probeClash(base, secret) ?: probeSurge(base, secret)
        }
    }

    suspend fun findController(secret: String = ""): ControllerHit? = coroutineScope {
        val clashPorts = listOf(9090, 9091, 9097, 9095, 9000, 9092, 9099)
        val clashHits = clashPorts.map { port ->
            async { probeClash("http://127.0.0.1:$port", secret) }
        }.awaitAll()
        clashHits.firstOrNull { it != null }?.let { return@coroutineScope it }

        val surgePorts = listOf(6171, 6166, 6170)
        val surgeHits = surgePorts.map { port ->
            async { probeSurge("http://127.0.0.1:$port", secret) }
        }.awaitAll()
        surgeHits.firstOrNull { it != null }
    }

    private suspend fun clashConfigs(base: String, secret: String): ControllerConfigs? = withContext(Dispatchers.IO) {
        try {
            val client = HttpClientFactory.build(proxyUrl = null, timeoutSec = 5, freshConnection = false)
            client.newCall(clashRequest("$base/configs", secret).build()).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful || text.isBlank()) return@withContext null
                val j = JSONObject(text)
                val mixed = j.optInt("mixed-port", j.optInt("mixedPort", 0)).takeIf { it > 0 }
                val port = j.optInt("port", 0).takeIf { it > 0 }
                val socks = j.optInt("socks-port", 0).takeIf { it > 0 }
                val tun = j.optJSONObject("tun")?.optBoolean("enable")
                ControllerConfigs(
                    mixedPort = mixed,
                    port = port,
                    socksPort = socks,
                    tun = tun,
                    mode = j.optString("mode").takeIf { it.isNotBlank() }
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun clashGroupsRaw(base: String, secret: String): List<PolicyGroup> = withContext(Dispatchers.IO) {
        val client = HttpClientFactory.build(proxyUrl = null, timeoutSec = 8, freshConnection = false)
        client.newCall(clashRequest("$base/proxies", secret).build()).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (resp.code == 401) {
                throw IllegalStateException("控制接口鉴权失败（HTTP 401），请检查 Secret 密钥")
            }
            if (text.isBlank()) throw IllegalStateException("连不上 Clash 控制接口")
            val j = try {
                JSONObject(text)
            } catch (_: Exception) {
                throw IllegalStateException("控制接口返回非 JSON（请检查端口或密钥 secret）")
            }
            if (j.has("message") && !j.has("proxies")) {
                throw IllegalStateException("控制接口拒绝：${j.optString("message")}")
            }
            val proxies = j.optJSONObject("proxies") ?: return@withContext emptyList()
            val groups = mutableListOf<PolicyGroup>()
            val keys = proxies.keys()
            while (keys.hasNext()) {
                val name = keys.next()
                val v = proxies.optJSONObject(name) ?: continue
                val arr = v.optJSONArray("all") ?: continue
                if (arr.length() == 0) continue
                val all = buildList {
                    for (i in 0 until arr.length()) {
                        arr.optString(i).takeIf { it.isNotBlank() }?.let { add(it) }
                    }
                }
                val gType = v.optString("type", "Selector")
                val selectable = gType.isBlank() || gType.equals("Selector", ignoreCase = true)
                if (all.isNotEmpty()) {
                    groups.add(
                        PolicyGroup(
                            name = name,
                            now = v.optString("now"),
                            count = all.size,
                            all = all,
                            type = gType,
                            selectable = selectable
                        )
                    )
                }
            }
            // 可手动切换的 Selector 分组排在前面，GLOBAL 置后
            groups.sortedWith(
                compareByDescending<PolicyGroup> { it.selectable }
                    .thenBy { it.name.equals("GLOBAL", ignoreCase = true) }
            )
        }
    }

    private suspend fun surgeGroupNow(base: String, group: String, secret: String): String = withContext(Dispatchers.IO) {
        try {
            val client = HttpClientFactory.build(proxyUrl = null, timeoutSec = 5, freshConnection = false)
            val url = "$base/v1/policy_groups/select?group_name=${URLEncoder.encode(group, "UTF-8")}"
            client.newCall(surgeRequest(url, secret).build()).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful || text.isBlank()) return@withContext ""
                JSONObject(text).optString("policy")
            }
        } catch (_: Exception) {
            ""
        }
    }

    private suspend fun surgeGroupsRaw(base: String, secret: String): List<PolicyGroup> = coroutineScope {
        val rawGroups = withContext(Dispatchers.IO) {
            val client = HttpClientFactory.build(proxyUrl = null, timeoutSec = 8, freshConnection = false)
            client.newCall(surgeRequest("$base/v1/policy_groups", secret).build()).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (text.isBlank()) throw IllegalStateException("连不上 Surge HTTP API")
                val j = try {
                    JSONObject(text)
                } catch (_: Exception) {
                    throw IllegalStateException("Surge HTTP API 返回非 JSON（请检查端口或 X-Key）")
                }
                if (j.has("error")) throw IllegalStateException("Surge HTTP API 错误：${j.optString("error")}")
                Parsers.parseSurgePolicyGroups(j)
            }
        }
        val first25 = rawGroups.take(25).map { g ->
            async { g.copy(now = surgeGroupNow(base, g.name, secret)) }
        }.awaitAll()
        first25 + rawGroups.drop(25)
    }

    suspend fun listGroups(base: String, secret: String = "", type: String = "auto"): GroupsResponse = coroutineScope {
        val clean = Parsers.cleanControllerUrl(base)
            ?: throw IllegalArgumentException("控制接口地址格式不正确")
        val detected = if (type == "auto") {
            probeController(clean, secret, "auto")?.type ?: "clash"
        } else {
            type
        }
        if (detected == "surge") {
            val groups = surgeGroupsRaw(clean, secret)
            val leakGuess = groups.firstOrNull { LEAK_GROUP_REGEX.containsMatchIn(it.name) }?.name
            return@coroutineScope GroupsResponse(
                type = "surge",
                groups = groups,
                configs = ControllerConfigs(mixedPort = 6152, mode = "Surge"),
                leakGuess = leakGuess
            )
        }
        val groupsDef = async { clashGroupsRaw(clean, secret) }
        val cfgDef = async { clashConfigs(clean, secret) }
        val groups = groupsDef.await()
        val configs = cfgDef.await()
        val leakGuess = groups.firstOrNull { it.selectable && LEAK_GROUP_REGEX.containsMatchIn(it.name) }?.name
            ?: groups.firstOrNull { LEAK_GROUP_REGEX.containsMatchIn(it.name) }?.name
        GroupsResponse(type = "clash", groups = groups, configs = configs, leakGuess = leakGuess)
    }

    suspend fun switchNode(
        base: String,
        group: String,
        node: String,
        secret: String = "",
        type: String = "clash"
    ) = withContext(Dispatchers.IO) {
        val clean = Parsers.cleanControllerUrl(base)
            ?: throw IllegalArgumentException("控制接口地址格式不正确")
        val client = HttpClientFactory.build(proxyUrl = null, timeoutSec = 8, freshConnection = false)
        if (type == "surge") {
            val body = JSONObject().put("group_name", group).put("policy", node).toString()
            val req = surgeRequest("$clean/v1/policy_groups/select", secret)
                .post(body.toRequestBody(JSON_MEDIA))
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Surge 切换失败（HTTP ${resp.code}）")
                }
            }
        } else {
            val body = JSONObject().put("name", node).toString()
            val req = clashRequest("$clean/proxies/${encodePathSegment(group)}", secret)
                .put(body.toRequestBody(JSON_MEDIA))
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("切换失败（HTTP ${resp.code}，请确认该分组为手动选择 Selector 类型）")
                }
            }
        }
    }
}
