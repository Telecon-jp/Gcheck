package com.telecon.gcheck.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.telecon.gcheck.model.MainTab
import com.telecon.gcheck.ui.theme.GcheckColors

@Composable
fun GcheckApp(vm: MainViewModel = viewModel()) {
    val state by vm.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.toastMessage) {
        val msg = state.toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        vm.clearToast()
    }

    Scaffold(
        containerColor = GcheckColors.DeepSlate,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            TopBar(state = state, onRefreshEnv = { vm.refreshNetworkEnv() })
            TabSwitcher(activeTab = state.activeTab, onSelect = { vm.selectTab(it) })

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (state.activeTab) {
                    MainTab.SINGLE -> SingleTab(state, vm)
                    MainTab.SWEEP -> SweepTab(state, vm)
                    MainTab.BATCH -> BatchTab(state, vm)
                    MainTab.DISCOVER -> DiscoverTab(state, vm)
                }

                ResultsSection(state = state, vm = vm)
                GuideFooter()
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun TopBar(
    state: MainUiState,
    onRefreshEnv: () -> Unit
) {
    val vpnActive = state.networkEnv?.vpnActive == true
    val pillText = state.networkEnv?.summaryPill ?: "检测链路…"

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = GcheckColors.DeepSlate
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(GcheckColors.PrimaryBlue),
                    contentAlignment = Alignment.Center
                ) {
                    Text("G", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "gcheck",
                            color = GcheckColors.TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = GcheckColors.Slate800,
                            border = BorderStroke(1.dp, GcheckColors.BorderStrong)
                        ) {
                            Text(
                                text = "Android",
                                color = GcheckColors.Slate400,
                                fontSize = 10.sp,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "AI 视角 · 网络隐形泄漏体检",
                        color = GcheckColors.Slate400,
                        fontSize = 11.sp
                    )
                }
            }

            Surface(
                onClick = onRefreshEnv,
                shape = RoundedCornerShape(999.dp),
                color = if (vpnActive) GcheckColors.GreenBg else GcheckColors.Slate800,
                border = BorderStroke(
                    1.dp,
                    if (vpnActive) GcheckColors.Green.copy(alpha = 0.45f) else GcheckColors.BorderStrong
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (vpnActive) GcheckColors.Green else GcheckColors.Slate400)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = pillText,
                        color = if (vpnActive) GcheckColors.GreenText else GcheckColors.TextSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun TabSwitcher(
    activeTab: MainTab,
    onSelect: (MainTab) -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp),
        shape = RoundedCornerShape(10.dp),
        color = GcheckColors.Slate800,
        border = BorderStroke(1.dp, GcheckColors.BorderCard)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            MainTab.entries.forEach { tab ->
                val sel = tab == activeTab
                Surface(
                    onClick = { onSelect(tab) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp),
                    color = if (sel) GcheckColors.PrimaryBlue else Color.Transparent
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tab.title,
                            color = if (sel) Color.White else GcheckColors.Slate400,
                            fontSize = 12.sp,
                            fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideFooter() {
    var open by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { open = !open },
        shape = RoundedCornerShape(12.dp),
        color = GcheckColors.Slate800,
        border = BorderStroke(1.dp, GcheckColors.BorderCard)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "判读说明 & 隐私安全边界",
                    color = GcheckColors.TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = if (open) "收起 ▴" else "展开 ▾",
                    color = GcheckColors.Slate400,
                    fontSize = 12.sp
                )
            }
            if (open) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "• 通用检测：排查出口机房/住宅归属、系统时区差异、IPv6 双栈送中、递归 DNS 泄漏与 UDP/STUN 公网暴露。\n" +
                        "• 平台视角：Google 核对 302 Location，YouTube 解析 INNERTUBE_CONTEXT_GL，Claude / ChatGPT 读取 cdn-cgi/trace 并检测分流分叉。\n" +
                        "• 隐私边界：零遥测、零数据上报、不带 Cookie、不登录任何账号；所有探测仅从你的手机本地直接发起。\n" +
                        "• 账号归属地：节点全绿但 Gemini 仍报错时，请登录浏览器访问 policies.google.com/terms 核对 Google 账号关联国家。",
                    color = GcheckColors.Slate400,
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
            }
        }
    }
}
