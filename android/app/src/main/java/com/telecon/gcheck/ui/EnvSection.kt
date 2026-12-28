package com.telecon.gcheck.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.telecon.gcheck.model.EnvCheckReport
import com.telecon.gcheck.model.ProbeStatus
import com.telecon.gcheck.ui.theme.GcheckColors
import java.util.TimeZone

private data class EnvTileData(
    val status: ProbeStatus,
    val name: String,
    val value: String,
    val sub: String
)

@Composable
fun EnvSection(
    loading: Boolean,
    report: EnvCheckReport?,
    error: String?,
    onRunCheck: () -> Unit
) {
    val localTz = TimeZone.getDefault().id
    val tiles = buildTiles(loading, report, error, localTz)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = GcheckColors.Slate800,
        border = BorderStroke(1.dp, GcheckColors.BorderCard)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "环境与隐形泄漏",
                        color = GcheckColors.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "出口类型 · 时区 · IPv6 · DNS · STUN/UDP",
                        color = GcheckColors.Slate400,
                        fontSize = 12.sp
                    )
                }
                OutlinedButton(
                    onClick = onRunCheck,
                    enabled = !loading,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, GcheckColors.BorderStrong),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = GcheckColors.TextPrimary)
                ) {
                    Text(if (loading) "体检中…" else "体检环境", fontSize = 13.sp)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 前 4 项 2x2 网格
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EnvTile(tiles[0], modifier = Modifier.weight(1f))
                EnvTile(tiles[1], modifier = Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EnvTile(tiles[2], modifier = Modifier.weight(1f))
                EnvTile(tiles[3], modifier = Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(8.dp))
            // 第 5 项全宽 STUN/WebRTC 泄漏磁贴
            EnvTile(tiles[4], modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun EnvTile(data: EnvTileData, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = GcheckColors.DeepSlate,
        border = BorderStroke(
            width = 1.dp,
            color = when (data.status) {
                ProbeStatus.FAIL -> GcheckColors.Red.copy(alpha = 0.45f)
                ProbeStatus.WARN -> GcheckColors.Amber.copy(alpha = 0.45f)
                ProbeStatus.PASS -> GcheckColors.Green.copy(alpha = 0.30f)
                else -> GcheckColors.BorderSubtle
            }
        )
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(GcheckColors.dotColor(data.status))
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = data.name,
                    color = GcheckColors.Slate400,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = data.value,
                color = GcheckColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = data.sub,
                color = GcheckColors.Slate400,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun buildTiles(
    loading: Boolean,
    report: EnvCheckReport?,
    error: String?,
    localTz: String
): List<EnvTileData> {
    if (loading) {
        return listOf(
            EnvTileData(ProbeStatus.LOADING, "出口 IP", "探测中…", "查询归属与类型"),
            EnvTileData(ProbeStatus.LOADING, "时区语言", localTz, "比对出口时区…"),
            EnvTileData(ProbeStatus.LOADING, "IPv6 双栈", "探测中…", "排查双栈泄漏"),
            EnvTileData(ProbeStatus.LOADING, "DNS 出口", "探测中…", "检测递归 DNS"),
            EnvTileData(ProbeStatus.LOADING, "WebRTC / STUN", "探测中…", "排查 UDP 公网 IP 暴露")
        )
    }
    if (error != null && report == null) {
        return listOf(
            EnvTileData(ProbeStatus.FAIL, "出口 IP", "体检失败", error),
            EnvTileData(ProbeStatus.IDLE, "时区语言", localTz, "未完成比对"),
            EnvTileData(ProbeStatus.FAIL, "IPv6 双栈", "未完成", error),
            EnvTileData(ProbeStatus.FAIL, "DNS 出口", "未完成", error),
            EnvTileData(ProbeStatus.IDLE, "WebRTC / STUN", "未执行", "请重试")
        )
    }
    if (report == null) {
        return listOf(
            EnvTileData(ProbeStatus.IDLE, "出口 IP", "待检测", "住宅 / 机房归属"),
            EnvTileData(ProbeStatus.IDLE, "时区语言", localTz, "系统 vs 出口"),
            EnvTileData(ProbeStatus.IDLE, "IPv6 双栈", "待检测", "IPv6 泄漏排查"),
            EnvTileData(ProbeStatus.IDLE, "DNS 出口", "待检测", "递归 DNS 归属"),
            EnvTileData(ProbeStatus.IDLE, "WebRTC / STUN", "待检测", "UDP 真实 IP 暴露")
        )
    }

    val ip = report.ip
    val q = report.ipQuality
    val ipStatus = when {
        ip.ip.isNullOrBlank() -> ProbeStatus.FAIL
        q.ok && (q.risk == "high" || q.risk == "medium") -> ProbeStatus.WARN
        else -> ProbeStatus.PASS
    }
    val ipVal = if (!ip.ip.isNullOrBlank()) "${ip.ip} (${ip.country.ifBlank { "?" }})" else "未获取到出口 IP"
    val ipSub = if (!ip.ip.isNullOrBlank()) {
        val cityPrefix = if (ip.city.isNotBlank()) "${ip.city} · " else ""
        cityPrefix + (if (q.ok) q.label else ip.org.ifBlank { "未查 IP 类型" })
    } else {
        ip.err ?: "请检查网络/VPN 连通性"
    }

    val tz = report.timezone
    val tzTile = if (tz != null) {
        EnvTileData(tz.status, "时区语言", tz.title, tz.detail)
    } else {
        EnvTileData(ProbeStatus.IDLE, "时区语言", localTz, "未完成比对")
    }

    val v6 = report.ipv6
    val v6Val = when {
        v6.v6 != null && v6.leak -> "泄漏 (${v6.v6.loc ?: "?"})"
        v6.v6 != null -> "安全 (${v6.v6.loc ?: "一致"})"
        else -> "无 IPv6 通道"
    }

    val dns = report.dns
    val dnsVal = when {
        !dns.ok -> "未获取到"
        dns.leak -> "疑似泄漏至国内"
        dns.geo.isNotBlank() -> dns.geo.substringBefore("-").trim()
        else -> "正常"
    }
    val dnsSub = if (dns.ok) dns.verdict.ifBlank { dns.ip } else (dns.err ?: "接口暂不可达")

    val stun = report.stun
    return listOf(
        EnvTileData(ipStatus, "出口 IP", ipVal, ipSub),
        tzTile,
        EnvTileData(v6.status, "IPv6 双栈", v6Val, v6.verdict.ifBlank { "未探测" }),
        EnvTileData(if (dns.ok) dns.status else ProbeStatus.IDLE, "DNS 出口", dnsVal, dnsSub),
        EnvTileData(stun.status, "WebRTC / STUN", stun.title, stun.detail)
    )
}
