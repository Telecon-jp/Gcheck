package com.telecon.gcheck.core

import com.telecon.gcheck.model.CfTrace
import com.telecon.gcheck.model.GoogleRegion
import com.telecon.gcheck.model.PolicyGroup
import com.telecon.gcheck.model.ProbeStatus
import com.telecon.gcheck.model.RoutePoint
import com.telecon.gcheck.model.RouteSplitResult
import com.telecon.gcheck.model.TimezoneComparison
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

object Parsers {

    val RESTRICTED_AI_REGIONS = setOf(
        "CN", "HK", "MO", "RU", "BY", "KP", "IR", "SY", "CU"
    )

    private val REGION_MAP = listOf(
        ".com.hk" to "香港",
        ".cn" to "中国",
        ".co.jp" to "日本",
        ".co.kr" to "韩国",
        ".com.sg" to "新加坡",
        ".com.tw" to "台湾",
        ".co.uk" to "英国",
        ".com.au" to "澳大利亚",
        ".com.br" to "巴西",
        ".com.mx" to "墨西哥",
        ".ca" to "加拿大",
        ".de" to "德国",
        ".fr" to "法国",
        ".in" to "印度",
        ".vn" to "越南"
    )

    data class ParsedProxy(
        val scheme: String,
        val host: String,
        val port: Int,
        val normalizedUrl: String
    )

    /** 校验并标准化 http/socks5 代理地址 */
    fun parseProxyUri(raw: String?): ParsedProxy? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val withScheme = if ("://" in trimmed) trimmed else "http://$trimmed"
        return try {
            val uri = URI(withScheme)
            val scheme = uri.scheme?.lowercase(Locale.US) ?: return null
            if (scheme !in setOf("http", "https", "socks", "socks5", "socks5h")) return null
            val host = uri.host ?: return null
            val port = uri.port
            if (port !in 1..65535) return null
            val normScheme = if (scheme.startsWith("socks")) "socks5" else scheme
            ParsedProxy(
                scheme = normScheme,
                host = host,
                port = port,
                normalizedUrl = "$normScheme://$host:$port"
            )
        } catch (_: Exception) {
            null
        }
    }

    /** 校验控制接口 URL（仅允许 http/https） */
    fun cleanControllerUrl(raw: String?): String? {
        val trimmed = raw?.trim()?.trimEnd('/').orEmpty()
        if (trimmed.isEmpty()) return null
        val withScheme = if ("://" in trimmed) trimmed else "http://$trimmed"
        return try {
            val uri = URI(withScheme)
            val scheme = uri.scheme?.lowercase(Locale.US) ?: return null
            if (scheme != "http" && scheme != "https") return null
            if (uri.host.isNullOrBlank()) return null
            withScheme.trimEnd('/')
        } catch (_: Exception) {
            null
        }
    }

    /** 解析 Cloudflare `/cdn-cgi/trace` 纯文本 key=value */
    fun parseCfTrace(raw: String?): CfTrace? {
        if (raw.isNullOrBlank()) return null
        val kv = mutableMapOf<String, String>()
        for (line in raw.lineSequence()) {
            val idx = line.indexOf('=')
            if (idx > 0) {
                kv[line.substring(0, idx).trim()] = line.substring(idx + 1).trim()
            }
        }
        val ip = kv["ip"]?.takeIf { it.isNotEmpty() }
        val loc = kv["loc"]?.takeIf { it.isNotEmpty() }
        if (ip == null && loc == null) return null
        return CfTrace(
            ip = ip,
            loc = loc,
            colo = kv["colo"]?.takeIf { it.isNotEmpty() },
            warp = kv["warp"]?.takeIf { it.isNotEmpty() },
            tls = kv["tls"]?.takeIf { it.isNotEmpty() },
            http = kv["http"]?.takeIf { it.isNotEmpty() }
        )
    }

    /** 从 Google 302 Location 提取地区 */
    fun googleRegionFromLocation(location: String?): GoogleRegion? {
        if (location.isNullOrBlank()) return null
        val m = Regex("^https?://([^/?#]+)", RegexOption.IGNORE_CASE).find(location.trim()) ?: return null
        val host = m.groupValues[1].lowercase(Locale.US)
        if (host == "www.google.com" || host == "google.com") {
            return GoogleRegion(region = "全球（未被重定向）", host = host)
        }
        for ((suffix, region) in REGION_MAP) {
            if (host.endsWith(suffix)) {
                return GoogleRegion(region = region, host = host)
            }
        }
        return GoogleRegion(region = host, host = host)
    }

    data class YoutubeParsed(
        val gl: String?,
        val unavailable: Boolean,
        val status: ProbeStatus,
        val verdict: String
    )

    private val YT_GL_REGEX = Regex("\"INNERTUBE_CONTEXT_GL\"\\s*:\\s*\"([A-Z]{2})\"")
    private val YT_UNAVAIL_REGEX = Regex(
        "YouTube Premium is not available in your country|not available in your country|尚未推出|未在您所在的国家",
        RegexOption.IGNORE_CASE
    )

    /** 解析 YouTube Premium HTML 的 INNERTUBE_CONTEXT_GL */
    fun parseYoutubePremiumHtml(body: String?, code: String): YoutubeParsed {
        val text = body.orEmpty()
        val gl = YT_GL_REGEX.find(text)?.groupValues?.getOrNull(1)
        val unavailable = YT_UNAVAIL_REGEX.containsMatchIn(text)
        val status: ProbeStatus
        val verdict: String
        when {
            gl == "CN" || unavailable -> {
                status = ProbeStatus.WARN
                verdict = if (gl == "CN") {
                    "已被 Google 送中（识别为 CN）"
                } else {
                    "所在地区不支持 YouTube Premium（疑似送中）"
                }
            }
            code.isEmpty() || !Regex("^[23]\\d\\d$").matches(code) -> {
                status = ProbeStatus.FAIL
                verdict = "异常（HTTP ${code.ifEmpty { "无响应" }}）"
            }
            else -> {
                status = ProbeStatus.PASS
                verdict = if (gl != null) "正常（识别地区 $gl）" else "可访问"
            }
        }
        return YoutubeParsed(gl = gl, unavailable = unavailable, status = status, verdict = verdict)
    }

    /** 多平台分流分叉 & 同区多出口分析 */
    fun analyzeRouteSplit(
        ipAddr: String?,
        ipCountry: String?,
        claudeIp: String?,
        claudeLoc: String?,
        chatgptIp: String?,
        chatgptLoc: String?
    ): RouteSplitResult {
        val points = mutableListOf<RoutePoint>()
        if (!ipAddr.isNullOrBlank()) {
            points.add(RoutePoint("IP库", ipAddr, ipCountry.orEmpty()))
        }
        if (!claudeIp.isNullOrBlank()) {
            points.add(RoutePoint("Claude", claudeIp, claudeLoc.orEmpty()))
        }
        if (!chatgptIp.isNullOrBlank()) {
            points.add(RoutePoint("ChatGPT", chatgptIp, chatgptLoc.orEmpty()))
        }

        if (points.size < 2) {
            return RouteSplitResult(checked = false, points = points, status = ProbeStatus.SKIP)
        }

        val locs = points.map { it.loc }.filter { it.isNotBlank() }.distinct()
        val ips = points.map { it.ip }.filter { it.isNotBlank() }.distinct()

        if (locs.size > 1) {
            val detail = points.joinToString(" / ") { "${it.name}=${it.loc.ifBlank { "?" }}" }
            return RouteSplitResult(
                checked = true,
                diverged = true,
                multiIp = ips.size > 1,
                points = points,
                status = ProbeStatus.WARN,
                verdict = "跨区分流分叉：$detail（易触发 AI 风控或降智）"
            )
        }
        if (ips.size > 1) {
            return RouteSplitResult(
                checked = true,
                diverged = false,
                multiIp = true,
                points = points,
                status = ProbeStatus.WARN,
                verdict = "同区多出口 IP（${ips.size} 个不同出口 IP，可能走不同策略组或动态负载均衡池）"
            )
        }
        return RouteSplitResult(
            checked = true,
            diverged = false,
            multiIp = false,
            points = points,
            status = ProbeStatus.PASS,
            verdict = "出口一致（${locs.firstOrNull() ?: "?"} · ${ips.first()}）"
        )
    }

    /** 格式化 UTC 偏移字符串，例如 UTC+08:00 */
    fun formatUtcOffset(offsetMinutes: Int): String {
        val sign = if (offsetMinutes >= 0) "+" else "-"
        val absMin = abs(offsetMinutes)
        val hh = (absMin / 60).toString().padStart(2, '0')
        val mm = (absMin % 60).toString().padStart(2, '0')
        return "UTC$sign$hh:$mm"
    }

    /** 比对本机时区/语言与代理出口时区/国家 */
    fun compareTimezoneAndLocale(
        exitTz: String?,
        exitCountry: String?,
        localTimeZone: TimeZone = TimeZone.getDefault(),
        localLocale: Locale = Locale.getDefault(),
        nowMillis: Long = System.currentTimeMillis()
    ): TimezoneComparison {
        val localId = localTimeZone.id
        val localOffsetMin = localTimeZone.getOffset(nowMillis) / 60000
        val utcStr = formatUtcOffset(localOffsetMin)
        val langTag = localLocale.toLanguageTag().ifBlank { localLocale.toString() }

        if (exitTz.isNullOrBlank()) {
            return TimezoneComparison(
                status = ProbeStatus.IDLE,
                title = "$localId ($utcStr)",
                detail = "语言 $langTag · 尚未拿到出口时区",
                localTz = localId,
                localUtc = utcStr,
                localLang = langTag
            )
        }

        val knownIds = TimeZone.getAvailableIDs().toHashSet()
        val exitOffsetMin = if (exitTz in knownIds) {
            TimeZone.getTimeZone(exitTz).getOffset(nowMillis) / 60000
        } else {
            null
        }

        val sameTz = localId == exitTz
        val sameOffset = exitOffsetMin != null && exitOffsetMin == localOffsetMin
        val isZh = langTag.startsWith("zh", ignoreCase = true)
        val isNonZhCountry = !exitCountry.isNullOrBlank() && exitCountry !in setOf("CN", "HK", "MO", "TW", "SG")

        if (sameTz || sameOffset) {
            return if (isZh && isNonZhCountry) {
                TimezoneComparison(
                    status = ProbeStatus.PASS,
                    title = "时区一致 ($utcStr)",
                    detail = "出口 $exitTz；语言为 $langTag（日常使用无影响）",
                    localTz = localId,
                    localUtc = utcStr,
                    localLang = langTag
                )
            } else {
                TimezoneComparison(
                    status = ProbeStatus.PASS,
                    title = "完全一致 ($exitTz)",
                    detail = "系统 $localId 与出口时区一致",
                    localTz = localId,
                    localUtc = utcStr,
                    localLang = langTag
                )
            }
        }

        val diffLabel = if (exitOffsetMin != null) {
            val diffH = abs(exitOffsetMin - localOffsetMin) / 60.0
            val formatted = if (diffH % 1.0 == 0.0) "${diffH.toInt()}h" else String.format(Locale.US, "%.1fh", diffH)
            " ($formatted)"
        } else {
            ""
        }

        return TimezoneComparison(
            status = ProbeStatus.WARN,
            title = "跨时区差异$diffLabel",
            detail = "本机 $localId ≠ 出口 $exitTz（日常用 AI 影响小；Google 改区/注册/支付高危）",
            localTz = localId,
            localUtc = utcStr,
            localLang = langTag
        )
    }

    /** 解析 Surge `/v1/policy_groups` JSON */
    fun parseSurgePolicyGroups(json: JSONObject): List<PolicyGroup> {
        val groups = mutableListOf<PolicyGroup>()
        val keys = json.keys()
        while (keys.hasNext()) {
            val name = keys.next()
            val arr: JSONArray = json.optJSONArray(name) ?: continue
            if (arr.length() == 0) continue
            val all = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val item = arr.opt(i)
                when (item) {
                    is String -> if (item.isNotBlank()) all.add(item)
                    is JSONObject -> item.optString("name").takeIf { it.isNotBlank() }?.let { all.add(it) }
                }
            }
            if (all.isNotEmpty()) {
                groups.add(PolicyGroup(name = name, now = "", count = all.size, all = all))
            }
        }
        return groups
    }

    fun isPrivateIp(ip: String): Boolean {
        return Regex("^10\\.").containsMatchIn(ip) ||
            Regex("^192\\.168\\.").containsMatchIn(ip) ||
            Regex("^172\\.(1[6-9]|2\\d|3[01])\\.").containsMatchIn(ip) ||
            Regex("^127\\.").containsMatchIn(ip) ||
            Regex("^169\\.254\\.").containsMatchIn(ip) ||
            Regex("^100\\.(6[4-9]|[7-9]\\d|1[01]\\d|12[0-7])\\.").containsMatchIn(ip) ||
            Regex("^(fc|fd|fe80:|::1)", RegexOption.IGNORE_CASE).containsMatchIn(ip)
    }
}
