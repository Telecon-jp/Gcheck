package com.telecon.gcheck.model

enum class ProbeStatus {
    PASS,
    WARN,
    FAIL,
    SKIP,
    IDLE,
    LOADING
}

enum class MainTab(val title: String) {
    SINGLE("综合体检"),
    SWEEP("分组遍历"),
    BATCH("批量代理"),
    DISCOVER("发现环境")
}

enum class ResultFilter(val label: String) {
    ALL("全部"),
    PASS("正常"),
    GOOGLE("Google"),
    CLAUDE("Claude"),
    CHATGPT("ChatGPT"),
    WARN("异常")
}

enum class ResultViewMode(val label: String) {
    CARD("卡片"),
    MATRIX("矩阵")
}

data class CfTrace(
    val ip: String? = null,
    val loc: String? = null,
    val colo: String? = null,
    val warp: String? = null,
    val tls: String? = null,
    val http: String? = null
)

data class IpInfo(
    val ip: String? = null,
    val city: String = "",
    val region: String = "",
    val country: String = "",
    val org: String = "",
    val loc: String = "",
    val timezone: String = "",
    val err: String? = null
)

data class IpQuality(
    val ok: Boolean = false,
    val skipped: Boolean = false,
    val ip: String? = null,
    val country: String = "",
    val isp: String = "",
    val org: String = "",
    val asn: String = "",
    val hosting: Boolean = false,
    val proxy: Boolean = false,
    val mobile: Boolean = false,
    val kind: String = "",
    val label: String = "",
    val risk: String = "low",
    val err: String? = null
)

data class TimezoneComparison(
    val status: ProbeStatus,
    val title: String,
    val detail: String,
    val localTz: String,
    val localUtc: String,
    val localLang: String
)

data class Ipv6LeakResult(
    val ok: Boolean = false,
    val skipped: Boolean = false,
    val v4: CfTrace? = null,
    val v6: CfTrace? = null,
    val leak: Boolean = false,
    val status: ProbeStatus = ProbeStatus.SKIP,
    val verdict: String = ""
)

data class DnsLeakResult(
    val ok: Boolean = false,
    val skipped: Boolean = false,
    val ip: String = "",
    val geo: String = "",
    val leak: Boolean = false,
    val status: ProbeStatus = ProbeStatus.SKIP,
    val verdict: String = "",
    val err: String? = null
)

data class StunLeakResult(
    val status: ProbeStatus = ProbeStatus.IDLE,
    val title: String = "待检测",
    val detail: String = "UDP / STUN 真实 IP 暴露",
    val publicIps: List<String> = emptyList(),
    val localIps: List<String> = emptyList()
)

data class EnvCheckReport(
    val proxy: String = "",
    val ip: IpInfo = IpInfo(),
    val ipQuality: IpQuality = IpQuality(),
    val timezone: TimezoneComparison? = null,
    val ipv6: Ipv6LeakResult = Ipv6LeakResult(),
    val dns: DnsLeakResult = DnsLeakResult(),
    val stun: StunLeakResult = StunLeakResult(),
    val elapsedSec: Double = 0.0,
    val timestamp: Long = System.currentTimeMillis()
)

data class GoogleRegion(
    val region: String,
    val host: String
)

data class GoogleSample(
    val ok: Boolean,
    val code: String = "",
    val location: String = "",
    val region: GoogleRegion? = null,
    val note: String? = null
)

data class GoogleProbeResult(
    val hk: Int = 0,
    val us: Int = 0,
    val failed: Int = 0,
    val total: Int = 0,
    val guess: String? = null,
    val status: ProbeStatus = ProbeStatus.FAIL,
    val samples: List<GoogleSample> = emptyList()
)

data class YoutubeProbeResult(
    val ok: Boolean = false,
    val skipped: Boolean = false,
    val code: String = "",
    val timeSec: Double = 0.0,
    val gl: String? = null,
    val unavailable: Boolean = false,
    val status: ProbeStatus = ProbeStatus.SKIP,
    val verdict: String = "",
    val err: String? = null
)

data class GeminiProbeResult(
    val ok: Boolean = false,
    val skipped: Boolean = false,
    val code: String = "",
    val timeSec: Double = 0.0,
    val bytes: Int = 0,
    val blocked: Boolean = false,
    val status: ProbeStatus = ProbeStatus.SKIP,
    val err: String? = null
)

data class CfPageResult(
    val ok: Boolean = false,
    val code: String = "",
    val timeSec: Double = 0.0,
    val cfChallenge: Boolean = false,
    val regionBlocked: Boolean = false,
    val location: String = "",
    val err: String? = null
)

data class CfAiPlatformResult(
    val ok: Boolean = false,
    val skipped: Boolean = false,
    val name: String = "",
    val loc: String? = null,
    val ip: String? = null,
    val colo: String? = null,
    val warp: String? = null,
    val status: ProbeStatus = ProbeStatus.SKIP,
    val verdict: String = "",
    val trace: CfTrace? = null,
    val page: CfPageResult? = null
)

data class RoutePoint(
    val name: String,
    val ip: String,
    val loc: String
)

data class RouteSplitResult(
    val checked: Boolean = false,
    val diverged: Boolean = false,
    val multiIp: Boolean = false,
    val points: List<RoutePoint> = emptyList(),
    val status: ProbeStatus = ProbeStatus.SKIP,
    val verdict: String = ""
)

data class CheckOptions(
    val samples: Int = 3,
    val gemini: Boolean = true,
    val youtube: Boolean = true,
    val claude: Boolean = true,
    val chatgpt: Boolean = true,
    val deepPage: Boolean = true,
    val ipQuality: Boolean = true,
    val ipv6: Boolean = false,
    val dns: Boolean = false,
    val label: String = ""
)

data class CheckReport(
    val id: String = "${System.currentTimeMillis()}-${(1000..9999).random()}",
    val label: String,
    val proxy: String,
    val ip: IpInfo,
    val ipQuality: IpQuality = IpQuality(skipped = true),
    val ipv6: Ipv6LeakResult = Ipv6LeakResult(skipped = true),
    val dns: DnsLeakResult = DnsLeakResult(skipped = true),
    val google: GoogleProbeResult,
    val youtube: YoutubeProbeResult = YoutubeProbeResult(skipped = true),
    val gemini: GeminiProbeResult = GeminiProbeResult(skipped = true),
    val claude: CfAiPlatformResult = CfAiPlatformResult(skipped = true, name = "Claude"),
    val chatgpt: CfAiPlatformResult = CfAiPlatformResult(skipped = true, name = "ChatGPT"),
    val split: RouteSplitResult = RouteSplitResult(),
    val ipCountry: String,
    val googleSay: String,
    val level: ProbeStatus,
    val verdict: String,
    val exitMeasured: Boolean? = null,
    val elapsedSec: Double,
    val timestamp: Long = System.currentTimeMillis()
)

data class ControllerHit(
    val type: String, // "clash" or "surge"
    val base: String,
    val version: String,
    val meta: Boolean = false,
    val requiresAuth: Boolean = false
)

data class ControllerConfigs(
    val mixedPort: Int? = null,
    val port: Int? = null,
    val socksPort: Int? = null,
    val tun: Boolean? = null,
    val mode: String? = null
)

data class PolicyGroup(
    val name: String,
    val now: String,
    val count: Int,
    val all: List<String>,
    val type: String = "Selector",
    val selectable: Boolean = true
)

data class GroupsResponse(
    val type: String,
    val groups: List<PolicyGroup>,
    val configs: ControllerConfigs?,
    val leakGuess: String?
)

data class LocalPortHit(
    val port: Int,
    val label: String,
    val proxyUrl: String
)

data class AndroidNetworkEnv(
    val vpnActive: Boolean,
    val transports: List<String>,
    val systemProxy: String?,
    val localPorts: List<LocalPortHit>,
    val controller: ControllerHit?,
    val summaryPill: String
)
