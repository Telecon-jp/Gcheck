package com.telecon.gcheck.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.telecon.gcheck.ui.theme.GcheckColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiscoverTab(
    state: MainUiState,
    vm: MainViewModel
) {
    val env = state.networkEnv

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = GcheckColors.Slate800,
        border = BorderStroke(1.dp, GcheckColors.BorderCard)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Android 网络与本地端口发现",
                    color = GcheckColors.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Button(
                    onClick = { vm.refreshNetworkEnv() },
                    enabled = !state.discoverLoading,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GcheckColors.PrimaryBlue,
                        contentColor = Color.White
                    )
                ) {
                    Text(if (state.discoverLoading) "扫描中…" else "重新扫描", fontSize = 13.sp)
                }
            }

            if (env != null) {
                // 1. 系统网络与 VPN 状态
                DiscoverBlock(
                    title = "当前链路与 VPN 状态",
                    body = buildString {
                        append(if (env.vpnActive) "已检测到活跃系统 VPN / TUN 通道" else "未检测到活跃 VPN 通道")
                        if (env.transports.isNotEmpty()) {
                            append("\n网络传输：${env.transports.joinToString(" + ")}")
                        }
                        append("\n系统 HTTP 代理：${env.systemProxy ?: "未设置"}")
                    },
                    highlightGreen = env.vpnActive
                )

                // 2. 本地监听代理端口
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = GcheckColors.DeepSlate,
                    border = BorderStroke(1.dp, GcheckColors.BorderSubtle)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            "本机常见代理端口 (127.0.0.1)",
                            color = GcheckColors.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        if (env.localPorts.isEmpty()) {
                            Text(
                                "未发现本机开放的常见代理端口（若代理 App 走 TUN 模式，在综合体检留空代理即可直接检测）。",
                                color = GcheckColors.Slate400,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                env.localPorts.forEach { hit ->
                                    AssistChip(
                                        onClick = { vm.useDiscoveredPort(hit) },
                                        label = { Text(":${hit.port} · ${hit.label}", fontSize = 12.sp) },
                                        colors = AssistChipDefaults.assistChipColors(
                                            containerColor = GcheckColors.Slate800,
                                            labelColor = GcheckColors.GreenText
                                        ),
                                        border = BorderStroke(1.dp, GcheckColors.Green.copy(alpha = 0.45f))
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("点击任意端口标签即可带入「综合体检」", color = GcheckColors.Slate400, fontSize = 11.sp)
                        }
                    }
                }

                // 3. 控制接口发现
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = GcheckColors.DeepSlate,
                    border = BorderStroke(1.dp, GcheckColors.BorderSubtle)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Clash / Surge 控制接口",
                                color = GcheckColors.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (env.controller != null) {
                                OutlinedButton(
                                    onClick = { vm.jumpToControllerSweep() },
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, GcheckColors.PrimaryBlue),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = GcheckColors.PrimaryBlueHover)
                                ) {
                                    Text("去分组遍历", fontSize = 12.sp)
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = env.controller?.let {
                                "已发现 ${it.type.uppercase()} 控制接口：${it.base}（${it.version}）"
                            } ?: "未在本机探测到开放的 Clash (9090+) 或 Surge (6171) 控制端口。如需自动遍历，请在代理 App 中开启外部控制端口，或在「分组遍历」填入局域网控制地址。",
                            color = if (env.controller != null) GcheckColors.GreenText else GcheckColors.Slate400,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                    }
                }

                // 4. Android 分应用代理提醒
                DiscoverBlock(
                    title = "Android 使用提示（分应用代理与沙盒说明）",
                    body = "• 若代理 App 开启了「分应用代理 / 绕过列表」，请确认未将 gcheck 排除在代理之外，否则检测的是直连网络。\n• 出于 Android 安全沙盒限制，本应用不会且无法读取其他 App 的配置文件或进程列表，所有探测仅在本地发起、零数据上报。",
                    highlightGreen = false
                )
            }
        }
    }
}

@Composable
private fun DiscoverBlock(title: String, body: String, highlightGreen: Boolean) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = GcheckColors.DeepSlate,
        border = BorderStroke(
            1.dp,
            if (highlightGreen) GcheckColors.Green.copy(alpha = 0.4f) else GcheckColors.BorderSubtle
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = title,
                color = if (highlightGreen) GcheckColors.GreenText else GcheckColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = body,
                color = GcheckColors.Slate400,
                fontSize = 12.sp,
                lineHeight = 18.sp
            )
        }
    }
}
