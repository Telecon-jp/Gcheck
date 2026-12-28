package com.telecon.gcheck.core

import com.telecon.gcheck.model.CfAiPlatformResult
import com.telecon.gcheck.model.CfPageResult
import com.telecon.gcheck.model.CheckOptions
import com.telecon.gcheck.model.CheckReport
import com.telecon.gcheck.model.DnsLeakResult
import com.telecon.gcheck.model.EnvCheckReport
import com.telecon.gcheck.model.GeminiProbeResult
import com.telecon.gcheck.model.GoogleProbeResult
import com.telecon.gcheck.model.GoogleSample
import com.telecon.gcheck.model.IpInfo
import com.telecon.gcheck.model.IpQuality
import com.telecon.gcheck.model.Ipv6LeakResult
import com.telecon.gcheck.model.ProbeStatus
import com.telecon.gcheck.model.YoutubeProbeResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.security.SecureRandom
import java.util.Locale

object ProbeEngine {

    private val rng = SecureRandom()

    private fun randomHex32(): String {
        val bytes = ByteArray(16)
        rng.nextBytes(bytes)
        val sb = StringBuilder(32)
        for (b in bytes) {
            sb.append(String.format(Locale.US, "%02x", b.toInt() and 0xFF))
        }
        return sb.toString()
    }

    suspend fun probeIp(proxy: String? = null, timeoutSec: Long = 18): IpInfo = withContext(Dispatchers.IO) {
        try {
            val client = HttpClientFactory.build(proxyUrl = proxy, followRedirects = true, timeoutSec = timeoutSec)
            val req = Request.Builder()
                .url("https://ipinfo.io/json")
                .header("User-Agent", HttpClientFactory.USER_AGENT)
                .build()
            client.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful || text.isBlank()) {
                    return@withContext IpInfo(err = "HTTP ${resp.code}")
                }
                val j = JSONObject(text)
                IpInfo(
                    ip = j.optString("ip").takeIf { it.isNotBlank() },
                    city = j.optString("city"),
                    region = j.optString("region"),
                    country = j.optString("country"),
                    org = j.optString("org"),
                    loc = j.optString("loc"),
                    timezone = j.optString("timezone")
                )
            }
        } catch (e: Exception) {
            IpInfo(err = e.message ?: "请求失败")
        }
    }

    suspend fun probeIpQuality(proxy: String? = null): IpQuality = withContext(Dispatchers.IO) {
        try {
            val client = HttpClientFactory.build(proxyUrl = proxy, followRedirects = true, timeoutSec = 12)
            val url = "http://ip-api.com/json/?fields=status,message,countryCode,isp,org,as,mobile,proxy,hosting,query"
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful || text.isBlank()) {
                    return@withContext IpQuality(ok = false, err = "HTTP ${resp.code}")
                }
                val j = JSONObject(text)
                if (j.optString("status") != "success") {
                    return@withContext IpQuality(ok = false, err = j.optString("message", "接口限流或失败"))
                }
                val isProxy = j.optBoolean("proxy", false)
                val isHosting = j.optBoolean("hosting", false)
                val isMobile = j.optBoolean("mobile", false)
                val (kind, label, risk) = when {
                    isProxy -> Triple("proxy", "已知代理 / VPN 出口", "high")
                    isHosting -> Triple("datacenter", "机房 / 数据中心 IP", "medium")
                    isMobile -> Triple("mobile", "移动蜂窝网络", "low")
                    else -> Triple("residential", "住宅 / 商宽 ISP", "low")
                }
                IpQuality(
                    ok = true,
                    ip = j.optString("query").takeIf { it.isNotBlank() },
                    country = j.optString("countryCode"),
                    isp = j.optString("isp"),
                    org = j.optString("org"),
                    asn = j.optString("as"),
                    hosting = isHosting,
                    proxy = isProxy,
                    mobile = isMobile,
                    kind = kind,
                    label = label,
                    risk = risk
                )
            }
        } catch (e: Exception) {
            IpQuality(ok = false, err = e.message ?: "请求失败")
        }
    }

    suspend fun probeIpv6Leak(proxy: String? = null): Ipv6LeakResult = coroutineScope {
        val hasProxy = Parsers.parseProxyUri(proxy) != null
        val v4Deferred = async(Dispatchers.IO) {
            try {
                val url = if (hasProxy) "https://1.1.1.1/cdn-cgi/trace" else "https://www.cloudflare.com/cdn-cgi/trace"
                val family = if (hasProxy) HttpClientFactory.IpFamily.AUTO else HttpClientFactory.IpFamily.IPV4_ONLY
                val client = HttpClientFactory.build(proxyUrl = proxy, timeoutSec = 8, ipFamily = family)
                val req = Request.Builder().url(url).build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) Parsers.parseCfTrace(resp.body?.string()) else null
                }
            } catch (_: Exception) {
                null
            }
        }
        val v6Deferred = async(Dispatchers.IO) {
            try {
                val url = if (hasProxy) "https://[2606:4700:4700::1111]/cdn-cgi/trace" else "https://www.cloudflare.com/cdn-cgi/trace"
                val family = if (hasProxy) HttpClientFactory.IpFamily.AUTO else HttpClientFactory.IpFamily.IPV6_ONLY
                val client = HttpClientFactory.build(proxyUrl = proxy, timeoutSec = 6, ipFamily = family)
                val req = Request.Builder().url(url).build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) Parsers.parseCfTrace(resp.body?.string()) else null
                }
            } catch (_: Exception) {
                null
            }
        }

        val v4 = v4Deferred.await()
        val v6 = v6Deferred.await()

        if (v6 == null) {
            return@coroutineScope Ipv6LeakResult(
                ok = true,
                v4 = v4,
                v6 = null,
                leak = false,
                status = ProbeStatus.PASS,
                verdict = "无 IPv6 通道（不会发生 IPv6 泄漏）"
            )
        }

        val v4Loc = v4?.loc.orEmpty()
        val v6Loc = v6.loc.orEmpty()
        when {
            v6Loc == "CN" -> Ipv6LeakResult(
                ok = true,
                v4 = v4,
                v6 = v6,
                leak = true,
                status = ProbeStatus.FAIL,
                verdict = "严重泄漏：IPv6 暴露为中国大陆 (${v6.ip})，访问 Google/AI 会被双栈送中"
            )
            v4Loc.isNotEmpty() && v6Loc.isNotEmpty() && v4Loc != v6Loc -> Ipv6LeakResult(
                ok = true,
                v4 = v4,
                v6 = v6,
                leak = true,
                status = ProbeStatus.WARN,
                verdict = "双栈地区不一致：IPv4 在 $v4Loc，IPv6 在 $v6Loc (${v6.ip})"
            )
            else -> Ipv6LeakResult(
                ok = true,
                v4 = v4,
                v6 = v6,
                leak = false,
                status = ProbeStatus.PASS,
                verdict = "双栈一致（IPv6 位于 ${v6Loc.ifEmpty { "未知" }}，未见泄漏）"
            )
        }
    }

    suspend fun probeDnsLeak(proxy: String? = null, exitCountry: String = ""): DnsLeakResult = withContext(Dispatchers.IO) {
        try {
            val rand = randomHex32()
            val client = HttpClientFactory.build(proxyUrl = proxy, timeoutSec = 10)
            val req = Request.Builder().url("http://$rand.edns.ip-api.com/json").build()
            client.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful || text.isBlank()) {
                    return@withContext DnsLeakResult(ok = false, status = ProbeStatus.SKIP, err = "HTTP ${resp.code}")
                }
                val j = JSONObject(text)
                val dns = j.optJSONObject("dns")
                val dnsIp = dns?.optString("ip").orEmpty()
                val dnsGeo = dns?.optString("geo").orEmpty()
                if (dnsIp.isBlank() && dnsGeo.isBlank()) {
                    return@withContext DnsLeakResult(ok = false, status = ProbeStatus.SKIP, err = "DNS 接口未返回解析节点信息")
                }
                val isCn = Regex("\\bChina\\b|中国", RegexOption.IGNORE_CASE).containsMatchIn(dnsGeo) &&
                    !Regex("Hong Kong|Macau|Taiwan", RegexOption.IGNORE_CASE).containsMatchIn(dnsGeo)
                val isHk = Regex("\\bHong Kong\\b|香港", RegexOption.IGNORE_CASE).containsMatchIn(dnsGeo)

                when {
                    isCn && exitCountry.isNotBlank() && exitCountry != "CN" -> DnsLeakResult(
                        ok = true,
                        ip = dnsIp,
                        geo = dnsGeo,
                        leak = true,
                        status = ProbeStatus.FAIL,
                        verdict = "疑似 DNS 泄漏：出口在 $exitCountry，但 DNS 解析落在中国大陆 ($dnsGeo)"
                    )
                    isHk && exitCountry.isNotBlank() && exitCountry !in setOf("HK", "CN", "MO") -> DnsLeakResult(
                        ok = true,
                        ip = dnsIp,
                        geo = dnsGeo,
                        leak = false,
                        status = ProbeStatus.WARN,
                        verdict = "DNS 出口在香港 ($dnsGeo)，与代理出口 ($exitCountry) 跨区"
                    )
                    else -> DnsLeakResult(
                        ok = true,
                        ip = dnsIp,
                        geo = dnsGeo,
                        leak = false,
                        status = ProbeStatus.PASS,
                        verdict = if (dnsGeo.isNotBlank()) "DNS 出口：$dnsGeo ($dnsIp)" else "DNS IP：$dnsIp"
                    )
                }
            }
        } catch (e: Exception) {
            DnsLeakResult(ok = false, status = ProbeStatus.SKIP, err = e.message ?: "DNS 探测超时")
        }
    }

    suspend fun probeGoogle(proxy: String? = null, samples: Int = 3): GoogleProbeResult = withContext(Dispatchers.IO) {
        val count = samples.coerceIn(1, 5)
        val client = HttpClientFactory.build(proxyUrl = proxy, followRedirects = false, timeoutSec = 18)
        val out = mutableListOf<GoogleSample>()
        for (i in 0 until count) {
            try {
                val req = Request.Builder()
                    .url("https://www.google.com/")
                    .header("User-Agent", HttpClientFactory.USER_AGENT)
                    .build()
                client.newCall(req).execute().use { resp ->
                    val code = resp.code.toString()
                    val location = resp.header("Location").orEmpty().trim()
                    out.add(
                        GoogleSample(
                            ok = true,
                            code = code,
                            location = location,
                            region = Parsers.googleRegionFromLocation(location)
                        )
                    )
                }
            } catch (e: Exception) {
                out.add(GoogleSample(ok = false, note = e.message ?: "请求失败"))
            }
        }

        val hk = out.count { it.region?.region == "香港" }
        val cn = out.count { it.region?.region == "中国" }
        val us = out.count { it.ok && (it.code == "200" || it.region?.region == "全球（未被重定向）") }
        val failed = out.count { !it.ok }

        val (guess, status) = when {
            hk + cn > 0 && hk + cn >= us -> (if (hk >= cn) "香港/中国" else "中国") to ProbeStatus.WARN
            hk + cn > 0 -> "抖动（偶发跳香港）" to ProbeStatus.WARN
            us > 0 -> "全球（未被重定向）" to ProbeStatus.PASS
            else -> null to ProbeStatus.FAIL
        }

        GoogleProbeResult(
            hk = hk + cn,
            us = us,
            failed = failed,
            total = count,
            guess = guess,
            status = status,
            samples = out
        )
    }

    suspend fun probeYoutube(proxy: String? = null): YoutubeProbeResult = withContext(Dispatchers.IO) {
        val t0 = System.currentTimeMillis()
        try {
            val client = HttpClientFactory.build(proxyUrl = proxy, followRedirects = true, timeoutSec = 20)
            val req = Request.Builder()
                .url("https://www.youtube.com/premium")
                .header("User-Agent", HttpClientFactory.USER_AGENT)
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val code = resp.code.toString()
                val parsed = Parsers.parseYoutubePremiumHtml(body, code)
                YoutubeProbeResult(
                    ok = true,
                    code = code,
                    timeSec = (System.currentTimeMillis() - t0) / 1000.0,
                    gl = parsed.gl,
                    unavailable = parsed.unavailable,
                    status = parsed.status,
                    verdict = parsed.verdict
                )
            }
        } catch (e: Exception) {
            YoutubeProbeResult(ok = false, status = ProbeStatus.FAIL, err = e.message ?: "请求失败")
        }
    }

    suspend fun probeGemini(proxy: String? = null): GeminiProbeResult = withContext(Dispatchers.IO) {
        val t0 = System.currentTimeMillis()
        try {
            val client = HttpClientFactory.build(proxyUrl = proxy, followRedirects = false, timeoutSec = 25)
            val req = Request.Builder()
                .url("https://gemini.google.com/app")
                .header("User-Agent", HttpClientFactory.USER_AGENT)
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val code = resp.code.toString()
                val blocked = Regex(
                    "not available in your country|isn't available|not supported in your|Gemini isn't available",
                    RegexOption.IGNORE_CASE
                ).containsMatchIn(body)
                val status = when {
                    blocked -> ProbeStatus.WARN
                    code == "200" || code == "302" -> ProbeStatus.PASS
                    else -> ProbeStatus.FAIL
                }
                GeminiProbeResult(
                    ok = true,
                    code = code,
                    timeSec = (System.currentTimeMillis() - t0) / 1000.0,
                    bytes = body.length,
                    blocked = blocked,
                    status = status
                )
            }
        } catch (e: Exception) {
            GeminiProbeResult(ok = false, status = ProbeStatus.FAIL, err = e.message ?: "请求失败")
        }
    }

    suspend fun probeCfAiPlatform(
        proxy: String?,
        name: String,
        traceUrl: String,
        pageUrl: String,
        checkPage: Boolean
    ): CfAiPlatformResult = withContext(Dispatchers.IO) {
        val trace = try {
            val client = HttpClientFactory.build(proxyUrl = proxy, followRedirects = true, timeoutSec = 14)
            val req = Request.Builder()
                .url(traceUrl)
                .header("User-Agent", HttpClientFactory.USER_AGENT)
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) Parsers.parseCfTrace(resp.body?.string()) else null
            }
        } catch (_: Exception) {
            null
        }

        val page: CfPageResult? = if (checkPage) {
            val t0 = System.currentTimeMillis()
            try {
                val client = HttpClientFactory.build(proxyUrl = proxy, followRedirects = false, timeoutSec = 16)
                val req = Request.Builder()
                    .url(pageUrl)
                    .header("User-Agent", HttpClientFactory.USER_AGENT)
                    .build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    val code = resp.code.toString()
                    val cfMitigated = resp.header("cf-mitigated").orEmpty()
                    val location = resp.header("Location").orEmpty()
                    val cfChallenge = Regex("challenge", RegexOption.IGNORE_CASE).containsMatchIn(cfMitigated) ||
                        Regex("Just a moment|cf-browser-verification|Enable JavaScript and cookies to continue", RegexOption.IGNORE_CASE)
                            .containsMatchIn(body)
                    val regionBlocked = Regex(
                        "App unavailable|not available in your country|unsupported_country|access denied|region is not supported",
                        RegexOption.IGNORE_CASE
                    ).containsMatchIn(body)
                    CfPageResult(
                        ok = true,
                        code = code,
                        timeSec = (System.currentTimeMillis() - t0) / 1000.0,
                        cfChallenge = cfChallenge,
                        regionBlocked = regionBlocked,
                        location = location
                    )
                }
            } catch (e: Exception) {
                CfPageResult(ok = false, err = e.message ?: "页面探测失败")
            }
        } else {
            null
        }

        if (trace == null && (page == null || !page.ok)) {
            return@withContext CfAiPlatformResult(
                ok = false,
                name = name,
                status = ProbeStatus.FAIL,
                verdict = "无法连接或超时",
                trace = null,
                page = page
            )
        }

        val loc = trace?.loc
        val status: ProbeStatus
        val verdict: String
        when {
            loc != null && loc in Parsers.RESTRICTED_AI_REGIONS -> {
                status = ProbeStatus.FAIL
                verdict = "受限地区 ($loc) · 登录封号/拦截高危"
            }
            page?.regionBlocked == true -> {
                status = ProbeStatus.FAIL
                verdict = "页面提示地区不可用${if (loc != null) " ($loc)" else ""}"
            }
            page?.cfChallenge == true -> {
                status = ProbeStatus.PASS
                verdict = "地区正常 (${loc ?: "?"}) · 入口有 CF 验证盾（浏览器过盾即可）"
            }
            page?.code == "403" -> {
                status = ProbeStatus.WARN
                verdict = "硬拦截 HTTP 403${if (loc != null) " ($loc)" else ""}（可能 IP 被拉黑）"
            }
            page != null && page.ok && !Regex("^[23]\\d\\d$").matches(page.code) -> {
                status = ProbeStatus.WARN
                verdict = "入口异常 HTTP ${page.code}${if (loc != null) " ($loc)" else ""}"
            }
            loc != null -> {
                status = ProbeStatus.PASS
                verdict = "地区正常 ($loc)${if (page?.ok == true) " · HTTP ${page.code}" else ""}"
            }
            else -> {
                status = ProbeStatus.PASS
                verdict = "可访问"
            }
        }

        CfAiPlatformResult(
            ok = true,
            name = name,
            loc = loc,
            ip = trace?.ip,
            colo = trace?.colo,
            warp = trace?.warp,
            status = status,
            verdict = verdict,
            trace = trace,
            page = page
        )
    }

    suspend fun probeClaude(proxy: String?, checkPage: Boolean = true): CfAiPlatformResult =
        probeCfAiPlatform(
            proxy = proxy,
            name = "Claude",
            traceUrl = "https://claude.ai/cdn-cgi/trace",
            pageUrl = "https://claude.ai/login",
            checkPage = checkPage
        )

    suspend fun probeChatgpt(proxy: String?, checkPage: Boolean = true): CfAiPlatformResult =
        probeCfAiPlatform(
            proxy = proxy,
            name = "ChatGPT",
            traceUrl = "https://chatgpt.com/cdn-cgi/trace",
            pageUrl = "https://chatgpt.com/",
            checkPage = checkPage
        )

    suspend fun checkEnvLeaks(proxy: String? = null): EnvCheckReport = coroutineScope {
        val t0 = System.currentTimeMillis()
        val ipDef = async { probeIp(proxy) }
        val qDef = async { probeIpQuality(proxy) }
        val v6Def = async { probeIpv6Leak(proxy) }

        val ip = ipDef.await()
        val ipQuality = qDef.await()
        val ipv6 = v6Def.await()

        val dnsDef = async { probeDnsLeak(proxy, ip.country) }
        val stunDef = async { StunWebRtcProbe.probe(exitIp = ip.ip) }

        val dns = dnsDef.await()
        val stun = stunDef.await()
        val tz = Parsers.compareTimezoneAndLocale(ip.timezone, ip.country)

        EnvCheckReport(
            proxy = proxy.orEmpty(),
            ip = ip,
            ipQuality = ipQuality,
            timezone = tz,
            ipv6 = ipv6,
            dns = dns,
            stun = stun,
            elapsedSec = (System.currentTimeMillis() - t0) / 1000.0,
            timestamp = System.currentTimeMillis()
        )
    }

    suspend fun checkOne(proxy: String? = null, opts: CheckOptions = CheckOptions()): CheckReport = coroutineScope {
        val t0 = System.currentTimeMillis()
        val cleanProxy = proxy?.trim().orEmpty()

        val ipDef = async { probeIp(cleanProxy) }
        val qDef = async { if (opts.ipQuality) probeIpQuality(cleanProxy) else IpQuality(skipped = true) }
        val googleDef = async { probeGoogle(cleanProxy, opts.samples) }
        val ytDef = async { if (opts.youtube) probeYoutube(cleanProxy) else YoutubeProbeResult(skipped = true, status = ProbeStatus.SKIP) }
        val geminiDef = async { if (opts.gemini) probeGemini(cleanProxy) else GeminiProbeResult(skipped = true, status = ProbeStatus.SKIP) }
        val claudeDef = async { if (opts.claude) probeClaude(cleanProxy, opts.deepPage) else CfAiPlatformResult(skipped = true, name = "Claude", status = ProbeStatus.SKIP) }
        val chatgptDef = async { if (opts.chatgpt) probeChatgpt(cleanProxy, opts.deepPage) else CfAiPlatformResult(skipped = true, name = "ChatGPT", status = ProbeStatus.SKIP) }
        val ipv6Def = async { if (opts.ipv6) probeIpv6Leak(cleanProxy) else Ipv6LeakResult(skipped = true, status = ProbeStatus.SKIP) }

        val ip = ipDef.await()
        val ipQuality = qDef.await()
        val google = googleDef.await()
        val youtube = ytDef.await()
        val gemini = geminiDef.await()
        val claude = claudeDef.await()
        val chatgpt = chatgptDef.await()
        val ipv6 = ipv6Def.await()

        val dns = if (opts.dns) probeDnsLeak(cleanProxy, ip.country) else DnsLeakResult(skipped = true, status = ProbeStatus.SKIP)

        val split = Parsers.analyzeRouteSplit(
            ipAddr = ip.ip,
            ipCountry = ip.country,
            claudeIp = if (claude.skipped) null else claude.ip,
            claudeLoc = if (claude.skipped) null else claude.loc,
            chatgptIp = if (chatgpt.skipped) null else chatgpt.ip,
            chatgptLoc = if (chatgpt.skipped) null else chatgpt.loc
        )

        val elapsed = (System.currentTimeMillis() - t0) / 1000.0
        val ipCountry = ip.country.ifBlank { "未知" }
        val googleSay = google.guess ?: "未能判定"

        val issues = mutableListOf<String>()
        var level = ProbeStatus.PASS

        if (google.hk > 0) {
            level = ProbeStatus.WARN
            issues.add(if (ipCountry == "US") "Google 判为$googleSay（IP库为美国）" else "Google 判为$googleSay")
        } else if (google.us == 0) {
            level = ProbeStatus.FAIL
            issues.add("Google 探测失败")
        }

        if (!youtube.skipped && youtube.status == ProbeStatus.WARN) {
            if (level == ProbeStatus.PASS) level = ProbeStatus.WARN
            issues.add("YouTube 疑似送中")
        }
        if (!claude.skipped && (claude.status == ProbeStatus.FAIL || claude.status == ProbeStatus.WARN)) {
            if (level == ProbeStatus.PASS) level = ProbeStatus.WARN
            issues.add("Claude ${if (claude.status == ProbeStatus.FAIL) "受限" else "拦截"}")
        }
        if (!chatgpt.skipped && (chatgpt.status == ProbeStatus.FAIL || chatgpt.status == ProbeStatus.WARN)) {
            if (level == ProbeStatus.PASS) level = ProbeStatus.WARN
            issues.add("ChatGPT ${if (chatgpt.status == ProbeStatus.FAIL) "受限" else "拦截"}")
        }
        if (split.diverged) {
            if (level == ProbeStatus.PASS) level = ProbeStatus.WARN
            issues.add("多平台分流跨区分叉")
        }
        if (!ipv6.skipped && ipv6.leak) {
            if (level == ProbeStatus.PASS) level = ProbeStatus.WARN
            issues.add("IPv6 泄漏")
        }
        if (!dns.skipped && dns.leak) {
            if (level == ProbeStatus.PASS) level = ProbeStatus.WARN
            issues.add("DNS 泄漏")
        }

        val verdict = when {
            level == ProbeStatus.FAIL -> "探测失败（节点不通或超时）"
            issues.isNotEmpty() -> issues.joinToString(" · ")
            else -> buildString {
                append("所测平台视角均正常")
                if (gemini.ok && (gemini.code == "200" || gemini.code == "302") && !gemini.blocked) {
                    append(" · Gemini 匿名页可访问")
                }
            }
        }

        CheckReport(
            label = opts.label.ifBlank { cleanProxy.ifBlank { "当前系统/VPN" } },
            proxy = cleanProxy,
            ip = ip,
            ipQuality = ipQuality,
            ipv6 = ipv6,
            dns = dns,
            google = google,
            youtube = youtube,
            gemini = gemini,
            claude = claude,
            chatgpt = chatgpt,
            split = split,
            ipCountry = ipCountry,
            googleSay = googleSay,
            level = level,
            verdict = verdict,
            elapsedSec = elapsed
        )
    }
}
