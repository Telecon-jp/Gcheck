package com.telecon.gcheck.ui

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.telecon.gcheck.model.CheckReport
import com.telecon.gcheck.model.ProbeStatus
import com.telecon.gcheck.model.ResultFilter
import com.telecon.gcheck.model.ResultViewMode
import com.telecon.gcheck.ui.theme.GcheckColors
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ResultsSection(
    state: MainUiState,
    vm: MainViewModel
) {
    if (state.results.isEmpty()) return

    val context = LocalContext.current
    val filtered = remember(state.results, state.resultFilter) {
        state.results.filter { r ->
            when (state.resultFilter) {
                ResultFilter.ALL -> true
                ResultFilter.PASS -> r.level == ProbeStatus.PASS
                ResultFilter.GOOGLE -> r.google.status == ProbeStatus.PASS
                ResultFilter.CLAUDE -> !r.claude.skipped && r.claude.status == ProbeStatus.PASS
                ResultFilter.CHATGPT -> !r.chatgpt.skipped && r.chatgpt.status == ProbeStatus.PASS
                ResultFilter.WARN -> r.level == ProbeStatus.WARN || r.level == ProbeStatus.FAIL
            }
        }
    }

    val passCount = state.results.count { it.level == ProbeStatus.PASS }
    val warnCount = state.results.size - passCount

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // 工具栏
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = GcheckColors.Slate800,
            border = BorderStroke(1.dp, GcheckColors.BorderCard)
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "结果 ${state.results.size} 条 · $passCount 正常 · $warnCount 预警",
                        color = GcheckColors.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        // 视图切换
                        ResultViewMode.entries.forEach { mode ->
                            val sel = state.resultViewMode == mode
                            Surface(
                                onClick = { vm.setResultViewMode(mode) },
                                shape = RoundedCornerShape(6.dp),
                                color = if (sel) GcheckColors.PrimaryBlue else GcheckColors.DeepSlate,
                                border = BorderStroke(1.dp, if (sel) GcheckColors.PrimaryBlue else GcheckColors.BorderStrong)
                            ) {
                                Text(
                                    text = mode.label,
                                    color = if (sel) Color.White else GcheckColors.TextSecondary,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                val csv = vm.buildCsv()
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "gcheck 体检报告 CSV")
                                    putExtra(Intent.EXTRA_TEXT, csv)
                                }
                                context.startActivity(Intent.createChooser(intent, "分享 / 导出 CSV"))
                            },
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, GcheckColors.BorderStrong),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = GcheckColors.TextSecondary),
                            modifier = Modifier.height(26.dp)
                        ) {
                            Text("CSV", fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = { vm.clearResults() },
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, GcheckColors.Red.copy(alpha = 0.5f)),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = GcheckColors.RedText),
                            modifier = Modifier.height(26.dp)
                        ) {
                            Text("清空", fontSize = 11.sp)
                        }
                    }
                }

                // 筛选胶囊
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ResultFilter.entries.forEach { f ->
                        val sel = state.resultFilter == f
                        Surface(
                            onClick = { vm.setResultFilter(f) },
                            shape = RoundedCornerShape(999.dp),
                            color = if (sel) GcheckColors.PrimaryBlue.copy(alpha = 0.25f) else GcheckColors.DeepSlate,
                            border = BorderStroke(1.dp, if (sel) GcheckColors.PrimaryBlue else GcheckColors.BorderStrong)
                        ) {
                            Text(
                                text = f.label,
                                color = if (sel) GcheckColors.TextPrimary else GcheckColors.Slate400,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = GcheckColors.Slate800,
                border = BorderStroke(1.dp, GcheckColors.BorderCard)
            ) {
                Text(
                    text = "当前筛选条件下没有匹配的结果",
                    color = GcheckColors.Slate400,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else if (state.resultViewMode == ResultViewMode.CARD) {
            filtered.forEach { report ->
                ResultCard(report)
            }
        } else {
            ResultMatrixTable(filtered)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ResultCard(r: CheckReport) {
    var expanded by remember(r.id) { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded },
        shape = RoundedCornerShape(12.dp),
        color = GcheckColors.Slate800,
        border = BorderStroke(
            1.dp,
            when (r.level) {
                ProbeStatus.PASS -> GcheckColors.Green.copy(alpha = 0.35f)
                ProbeStatus.WARN -> GcheckColors.Amber.copy(alpha = 0.45f)
                else -> GcheckColors.Red.copy(alpha = 0.45f)
            }
        )
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(GcheckColors.dotColor(r.level))
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = r.label,
                        color = GcheckColors.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = String.format(Locale.US, "%.1fs", r.elapsedSec),
                    color = GcheckColors.Slate400,
                    fontSize = 11.sp
                )
            }

            // 结论条
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                color = GcheckColors.badgeBg(r.level)
            ) {
                Text(
                    text = r.verdict,
                    color = GcheckColors.textColor(r.level),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }

            // 出口 IP 行
            val ipLine = if (!r.ip.ip.isNullOrBlank()) {
                buildString {
                    append("${r.ip.ip} · ${r.ipCountry}")
                    if (r.ip.city.isNotBlank()) append(" / ${r.ip.city}")
                    if (r.ipQuality.ok) append(" · ${r.ipQuality.label}")
                }
            } else {
                "出口 IP 获取失败：${r.ip.err ?: "未知错误"}"
            }
            Text(text = ipLine, color = GcheckColors.TextSecondary, fontSize = 12.sp)

            // 平台徽章组
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PlatformPill("Google", r.googleSay, r.google.status)
                if (!r.youtube.skipped) {
                    PlatformPill("YouTube", r.youtube.gl ?: r.youtube.verdict, r.youtube.status)
                }
                if (!r.gemini.skipped) {
                    val gmVal = when {
                        r.gemini.blocked -> "地区不可用"
                        r.gemini.ok -> "HTTP ${r.gemini.code}"
                        else -> "失败"
                    }
                    PlatformPill("Gemini", gmVal, r.gemini.status)
                }
                if (!r.claude.skipped) {
                    PlatformPill("Claude", r.claude.loc ?: r.claude.verdict, r.claude.status)
                }
                if (!r.chatgpt.skipped) {
                    PlatformPill("ChatGPT", r.chatgpt.loc ?: r.chatgpt.verdict, r.chatgpt.status)
                }
                if (r.split.checked) {
                    PlatformPill(
                        "分流",
                        if (r.split.diverged) "跨区分叉" else if (r.split.multiIp) "多出口IP" else "一致",
                        r.split.status
                    )
                }
            }

            // 展开原始证据
            if (expanded) {
                HorizontalDivider(color = GcheckColors.BorderSubtle)
                EvidenceBlock(r)
            } else {
                Text(
                    text = "点击展开原始 302 与 cdn-cgi/trace 证据 ▾",
                    color = GcheckColors.Slate500,
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
private fun PlatformPill(name: String, value: String, status: ProbeStatus) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = GcheckColors.badgeBg(status),
        border = BorderStroke(1.dp, GcheckColors.dotColor(status).copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(name, color = GcheckColors.Slate400, fontSize = 11.sp)
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = value,
                color = GcheckColors.textColor(status),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun EvidenceBlock(r: CheckReport) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("原始探测证据", color = GcheckColors.Slate400, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        r.google.samples.forEachIndexed { idx, s ->
            val line = if (s.ok) {
                "Google #${idx + 1}: HTTP ${s.code}${if (s.location.isNotBlank()) " → ${s.location}" else ""}"
            } else {
                "Google #${idx + 1}: 失败 (${s.note})"
            }
            Text(line, color = GcheckColors.TextSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
        }
        if (!r.youtube.skipped) {
            Text(
                "YouTube: HTTP ${r.youtube.code} · GL=${r.youtube.gl ?: "-"} · ${r.youtube.verdict}",
                color = GcheckColors.TextSecondary,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
        }
        if (!r.claude.skipped) {
            Text(
                "Claude: loc=${r.claude.loc ?: "-"} ip=${r.claude.ip ?: "-"} colo=${r.claude.colo ?: "-"} warp=${r.claude.warp ?: "-"} · ${r.claude.verdict}",
                color = GcheckColors.TextSecondary,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
        }
        if (!r.chatgpt.skipped) {
            Text(
                "ChatGPT: loc=${r.chatgpt.loc ?: "-"} ip=${r.chatgpt.ip ?: "-"} colo=${r.chatgpt.colo ?: "-"} warp=${r.chatgpt.warp ?: "-"} · ${r.chatgpt.verdict}",
                color = GcheckColors.TextSecondary,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
        }
        if (r.split.checked) {
            Text(
                "分流分析: ${r.split.verdict}",
                color = GcheckColors.textColor(r.split.status),
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
private fun ResultMatrixTable(items: List<CheckReport>) {
    var selectedId by remember { mutableStateOf<String?>(null) }
    val scroll = rememberScrollState()

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = GcheckColors.Slate800,
        border = BorderStroke(1.dp, GcheckColors.BorderCard)
    ) {
        Column {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(scroll)
                    .padding(10.dp)
            ) {
                // 表头
                Row(modifier = Modifier.padding(vertical = 6.dp)) {
                    TableCell("节点/代理", 130, GcheckColors.Slate400, bold = true)
                    TableCell("出口 IP", 125, GcheckColors.Slate400, bold = true)
                    TableCell("Google", 86, GcheckColors.Slate400, bold = true)
                    TableCell("Claude", 68, GcheckColors.Slate400, bold = true)
                    TableCell("ChatGPT", 74, GcheckColors.Slate400, bold = true)
                    TableCell("YT", 48, GcheckColors.Slate400, bold = true)
                    TableCell("Gemini", 64, GcheckColors.Slate400, bold = true)
                    TableCell("分流", 68, GcheckColors.Slate400, bold = true)
                }
                HorizontalDivider(color = GcheckColors.BorderStrong)

                items.forEach { r ->
                    val isSel = selectedId == r.id
                    Row(
                        modifier = Modifier
                            .background(if (isSel) GcheckColors.PrimaryBlue.copy(alpha = 0.12f) else Color.Transparent)
                            .clickable { selectedId = if (isSel) null else r.id }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(modifier = Modifier.width(130.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(GcheckColors.dotColor(r.level))
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = r.label,
                                color = GcheckColors.TextPrimary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        TableCell(
                            text = if (!r.ip.ip.isNullOrBlank()) "${r.ip.ip} (${r.ipCountry})" else "失败",
                            widthDp = 125,
                            color = GcheckColors.TextSecondary
                        )
                        TableCell(
                            text = r.googleSay.take(6),
                            widthDp = 86,
                            color = GcheckColors.textColor(r.google.status),
                            bold = true
                        )
                        TableCell(
                            text = if (r.claude.skipped) "-" else (r.claude.loc ?: r.claude.status.name),
                            widthDp = 68,
                            color = GcheckColors.textColor(r.claude.status),
                            bold = true
                        )
                        TableCell(
                            text = if (r.chatgpt.skipped) "-" else (r.chatgpt.loc ?: r.chatgpt.status.name),
                            widthDp = 74,
                            color = GcheckColors.textColor(r.chatgpt.status),
                            bold = true
                        )
                        TableCell(
                            text = if (r.youtube.skipped) "-" else (r.youtube.gl ?: r.youtube.status.name),
                            widthDp = 48,
                            color = GcheckColors.textColor(r.youtube.status)
                        )
                        TableCell(
                            text = if (r.gemini.skipped) "-" else if (r.gemini.blocked) "受限" else r.gemini.code.ifBlank { "失败" },
                            widthDp = 64,
                            color = GcheckColors.textColor(r.gemini.status)
                        )
                        TableCell(
                            text = if (!r.split.checked) "-" else if (r.split.diverged) "分叉" else if (r.split.multiIp) "多IP" else "一致",
                            widthDp = 68,
                            color = GcheckColors.textColor(r.split.status)
                        )
                    }
                    HorizontalDivider(color = GcheckColors.BorderSubtle)
                }
            }

            // 选中行的原始证据抽屉
            val selectedReport = items.firstOrNull { it.id == selectedId }
            if (selectedReport != null) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    shape = RoundedCornerShape(8.dp),
                    color = GcheckColors.DeepSlate,
                    border = BorderStroke(1.dp, GcheckColors.BorderStrong)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "${selectedReport.label} · ${selectedReport.verdict}",
                            color = GcheckColors.textColor(selectedReport.level),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        EvidenceBlock(selectedReport)
                    }
                }
            } else {
                Text(
                    text = "提示：左右滑动查看全列，点击任意行可展开 302 与 trace 原始证据",
                    color = GcheckColors.Slate500,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun TableCell(text: String, widthDp: Int, color: Color, bold: Boolean = false) {
    Text(
        text = text,
        color = color,
        fontSize = 12.sp,
        fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .width(widthDp.dp)
            .padding(end = 6.dp)
    )
}
