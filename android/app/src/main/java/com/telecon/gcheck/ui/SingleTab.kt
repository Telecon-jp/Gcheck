package com.telecon.gcheck.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.telecon.gcheck.ui.theme.GcheckColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SingleTab(
    state: MainUiState,
    vm: MainViewModel
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 板块 A：通用环境与泄漏
        EnvSection(
            loading = state.envLoading,
            report = state.envReport,
            error = state.envError,
            onRunCheck = { vm.runEnvCheck() }
        )

        // 板块 B：平台视角检测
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
                    Text(
                        text = "平台视角检测",
                        color = GcheckColors.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { vm.toggleWatchMode() },
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(
                                1.dp,
                                if (state.watchActive) GcheckColors.Green else GcheckColors.BorderStrong
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (state.watchActive) GcheckColors.GreenBg else Color.Transparent,
                                contentColor = if (state.watchActive) GcheckColors.GreenText else GcheckColors.TextPrimary
                            )
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (state.watchActive) GcheckColors.Green else GcheckColors.Slate400)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (state.watchActive) "停止监听" else "监听切换", fontSize = 13.sp)
                        }

                        Button(
                            onClick = { vm.runSingleCheck() },
                            enabled = !state.singleRunning,
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = GcheckColors.PrimaryBlue,
                                contentColor = Color.White
                            )
                        ) {
                            Text(if (state.singleRunning) "检测中…" else "开始体检", fontSize = 13.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = state.proxyInput,
                        onValueChange = { vm.updateProxyInput(it) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        placeholder = {
                            Text(
                                "留空走当前 VPN/TUN，如 http://127.0.0.1:7890",
                                fontSize = 12.sp,
                                color = GcheckColors.Slate500
                            )
                        },
                        shape = RoundedCornerShape(8.dp),
                        colors = darkFieldColors()
                    )
                    OutlinedButton(
                        onClick = { vm.discoverPorts() },
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, GcheckColors.BorderStrong),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 14.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = GcheckColors.TextSecondary)
                    ) {
                        Text("发现端口", fontSize = 12.sp)
                    }
                }

                if (state.discoveredPorts.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        state.discoveredPorts.forEach { hit ->
                            AssistChip(
                                onClick = { vm.updateProxyInput(hit.proxyUrl) },
                                label = { Text("${hit.proxyUrl.removePrefix("http://")} (${hit.label})", fontSize = 11.sp) },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = GcheckColors.DeepSlate,
                                    labelColor = GcheckColors.TextSecondary
                                ),
                                border = BorderStroke(1.dp, GcheckColors.BorderStrong)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text("目标平台", color = GcheckColors.Slate400, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                Spacer(modifier = Modifier.height(4.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    GcheckToggleChip(label = "Google", selected = true, enabled = false, onClick = {})
                    GcheckToggleChip(label = "YouTube", selected = state.optYoutube, onClick = { vm.toggleYoutube(!state.optYoutube) })
                    GcheckToggleChip(label = "Gemini", selected = state.optGemini, onClick = { vm.toggleGemini(!state.optGemini) })
                    GcheckToggleChip(label = "Claude", selected = state.optClaude, onClick = { vm.toggleClaude(!state.optClaude) })
                    GcheckToggleChip(label = "ChatGPT", selected = state.optChatgpt, onClick = { vm.toggleChatgpt(!state.optChatgpt) })
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GcheckToggleChip(label = "IP 纯净度", selected = state.optIpQuality, onClick = { vm.toggleIpQuality(!state.optIpQuality) })
                        GcheckToggleChip(label = "页面拦截", selected = state.optDeepPage, onClick = { vm.toggleDeepPage(!state.optDeepPage) })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("采样", color = GcheckColors.Slate400, fontSize = 12.sp)
                        Spacer(modifier = Modifier.width(6.dp))
                        listOf(1, 3, 5).forEach { n ->
                            val sel = state.optSamples == n
                            Surface(
                                onClick = { vm.updateSamples(n) },
                                shape = RoundedCornerShape(6.dp),
                                color = if (sel) GcheckColors.PrimaryBlue else GcheckColors.DeepSlate,
                                border = BorderStroke(1.dp, if (sel) GcheckColors.PrimaryBlue else GcheckColors.BorderStrong),
                                modifier = Modifier.padding(horizontal = 2.dp)
                            ) {
                                Text(
                                    text = "$n",
                                    color = if (sel) Color.White else GcheckColors.TextSecondary,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                if (state.watchActive) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = GcheckColors.GreenBg,
                        border = BorderStroke(1.dp, GcheckColors.Green.copy(alpha = 0.4f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(GcheckColors.Green)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(state.watchStatus, color = GcheckColors.GreenText, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun GcheckToggleChip(
    label: String,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        label = { Text(label, fontSize = 12.sp) },
        shape = RoundedCornerShape(8.dp),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = GcheckColors.DeepSlate,
            labelColor = GcheckColors.Slate400,
            selectedContainerColor = GcheckColors.PrimaryBlue.copy(alpha = 0.22f),
            selectedLabelColor = GcheckColors.TextPrimary,
            disabledSelectedContainerColor = GcheckColors.Slate700.copy(alpha = 0.7f),
            disabledLabelColor = GcheckColors.TextSecondary
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = enabled,
            selected = selected,
            borderColor = GcheckColors.BorderStrong,
            selectedBorderColor = GcheckColors.PrimaryBlue.copy(alpha = 0.7f)
        )
    )
}

@Composable
fun darkFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = GcheckColors.PrimaryBlue,
    unfocusedBorderColor = GcheckColors.BorderStrong,
    focusedTextColor = GcheckColors.TextPrimary,
    unfocusedTextColor = GcheckColors.TextPrimary,
    focusedContainerColor = GcheckColors.DeepSlate,
    unfocusedContainerColor = GcheckColors.DeepSlate,
    cursorColor = GcheckColors.PrimaryBlue
)
