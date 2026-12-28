package com.telecon.gcheck.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.telecon.gcheck.ui.theme.GcheckColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SweepTab(
    state: MainUiState,
    vm: MainViewModel
) {
    var groupMenuOpen by remember { mutableStateOf(false) }
    var leakMenuOpen by remember { mutableStateOf(false) }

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
                    text = "策略组遍历",
                    color = GcheckColors.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { vm.autoDetectController() },
                        enabled = !state.sweepRunning,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, GcheckColors.BorderStrong),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = GcheckColors.TextPrimary)
                    ) {
                        Text("探测接口", fontSize = 13.sp)
                    }
                    Button(
                        onClick = { vm.startOrStopSweep() },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (state.sweepRunning) GcheckColors.Red else GcheckColors.PrimaryBlue,
                            contentColor = Color.White
                        )
                    ) {
                        Text(if (state.sweepRunning) "中止并还原" else "开始遍历", fontSize = 13.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                color = GcheckColors.DeepSlate,
                border = BorderStroke(1.dp, GcheckColors.BorderSubtle)
            ) {
                Text(
                    text = "支持本机或局域网 Clash / Mihomo / FlClash / sing-box (clash_api) 与 Surge HTTP API，完成后自动还原原节点。\n" +
                        "Android 提示：FlClash / Clash Meta 等需在配置或覆写中开启 external-controller (如 127.0.0.1:9090)；若仅用无控制接口的 VPN，建议去「综合体检」开「监听切换」。",
                    color = GcheckColors.Slate400,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    modifier = Modifier.padding(10.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 控制地址 & 密钥
            OutlinedTextField(
                value = state.ctrlBase,
                onValueChange = { vm.updateCtrlBase(it) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("控制地址", fontSize = 12.sp) },
                placeholder = { Text("http://127.0.0.1:9090", fontSize = 12.sp, color = GcheckColors.Slate500) },
                shape = RoundedCornerShape(8.dp),
                colors = darkFieldColors()
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = state.ctrlSecret,
                    onValueChange = { vm.updateCtrlSecret(it) },
                    modifier = Modifier.weight(1.2f),
                    singleLine = true,
                    label = { Text("密钥 (Secret/X-Key)", fontSize = 12.sp) },
                    placeholder = { Text("无密钥留空", fontSize = 12.sp, color = GcheckColors.Slate500) },
                    shape = RoundedCornerShape(8.dp),
                    colors = darkFieldColors()
                )
                OutlinedTextField(
                    value = state.mixedPort,
                    onValueChange = { vm.updateMixedPort(it) },
                    modifier = Modifier.weight(0.8f),
                    singleLine = true,
                    label = { Text("混合端口", fontSize = 12.sp) },
                    placeholder = { Text("留空走VPN", fontSize = 12.sp, color = GcheckColors.Slate500) },
                    shape = RoundedCornerShape(8.dp),
                    colors = darkFieldColors()
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 读取与选择策略组
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    OutlinedButton(
                        onClick = { if (state.groups.isNotEmpty()) groupMenuOpen = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, GcheckColors.BorderStrong),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = GcheckColors.DeepSlate,
                            contentColor = GcheckColors.TextPrimary
                        )
                    ) {
                        val cur = state.groups.firstOrNull { it.name == state.selectedGroup }
                        Text(
                            text = cur?.let { "${it.name} (${it.count})" } ?: "请先读取分组",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 13.sp
                        )
                    }
                    DropdownMenu(
                        expanded = groupMenuOpen,
                        onDismissRequest = { groupMenuOpen = false }
                    ) {
                        state.groups.forEach { g ->
                            val tag = if (g.selectable) "" else " [${g.type}不可手切]"
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "${g.name} (${g.count})$tag · 当前: ${g.now.ifBlank { "-" }}",
                                        fontSize = 13.sp,
                                        color = if (g.selectable) GcheckColors.TextPrimary else GcheckColors.Slate400
                                    )
                                },
                                onClick = {
                                    vm.selectGroup(g.name)
                                    groupMenuOpen = false
                                }
                            )
                        }
                    }
                }
                OutlinedButton(
                    onClick = { vm.loadGroups() },
                    enabled = !state.sweepRunning,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, GcheckColors.BorderStrong),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = GcheckColors.TextPrimary)
                ) {
                    Text("读取分组", fontSize = 13.sp)
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 联动兜底分组
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = state.alsoLeak,
                    onCheckedChange = { vm.toggleAlsoLeak(it) },
                    colors = CheckboxDefaults.colors(checkedColor = GcheckColors.PrimaryBlue)
                )
                Text("联动兜底分组", color = GcheckColors.TextSecondary, fontSize = 12.sp)
                Spacer(modifier = Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f)) {
                    OutlinedButton(
                        onClick = { if (state.groups.isNotEmpty()) leakMenuOpen = true },
                        enabled = state.alsoLeak && state.groups.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, GcheckColors.BorderStrong),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = GcheckColors.DeepSlate,
                            contentColor = GcheckColors.TextSecondary
                        )
                    ) {
                        Text(
                            text = state.leakGroup.ifBlank { "自动识别兜底组" },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 12.sp
                        )
                    }
                    DropdownMenu(
                        expanded = leakMenuOpen,
                        onDismissRequest = { leakMenuOpen = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("自动识别", fontSize = 13.sp) },
                            onClick = {
                                vm.selectLeakGroup("")
                                leakMenuOpen = false
                            }
                        )
                        state.groups.forEach { g ->
                            DropdownMenuItem(
                                text = { Text("${g.name} (${g.count})", fontSize = 13.sp) },
                                onClick = {
                                    vm.selectLeakGroup(g.name)
                                    leakMenuOpen = false
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                GcheckToggleChip("Google 302", selected = true, enabled = false, onClick = {})
                GcheckToggleChip("Claude", selected = state.swClaude, onClick = { vm.toggleSwClaude(!state.swClaude) })
                GcheckToggleChip("ChatGPT", selected = state.swChatgpt, onClick = { vm.toggleSwChatgpt(!state.swChatgpt) })
                GcheckToggleChip("YouTube", selected = state.swYoutube, onClick = { vm.toggleSwYoutube(!state.swYoutube) })
                GcheckToggleChip("Gemini", selected = state.swGemini, onClick = { vm.toggleSwGemini(!state.swGemini) })
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(state.sweepHint, color = GcheckColors.Slate400, fontSize = 12.sp)

            if (state.sweepRunning || state.sweepProgress > 0f) {
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { state.sweepProgress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp),
                    color = GcheckColors.PrimaryBlue,
                    trackColor = GcheckColors.DeepSlate
                )
            }
        }
    }
}
