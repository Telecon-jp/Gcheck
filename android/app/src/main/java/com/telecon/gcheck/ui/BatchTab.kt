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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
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
fun BatchTab(
    state: MainUiState,
    vm: MainViewModel
) {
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
                    text = "批量代理检测",
                    color = GcheckColors.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Button(
                    onClick = { vm.startOrStopBatch() },
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (state.batchRunning) GcheckColors.Red else GcheckColors.PrimaryBlue,
                        contentColor = Color.White
                    )
                ) {
                    Text(if (state.batchRunning) "停止批量" else "开始批量", fontSize = 13.sp)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = state.batchInput,
                onValueChange = { vm.updateBatchInput(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(130.dp),
                placeholder = {
                    Text(
                        "每行一个代理，支持 http / socks5，如：\nhttp://127.0.0.1:7890\nsocks5://192.168.1.50:10808",
                        fontSize = 12.sp,
                        color = GcheckColors.Slate500
                    )
                },
                shape = RoundedCornerShape(8.dp),
                colors = darkFieldColors()
            )

            Spacer(modifier = Modifier.height(10.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                GcheckToggleChip("Google 302", selected = true, enabled = false, onClick = {})
                GcheckToggleChip("Claude", selected = state.btClaude, onClick = { vm.toggleBtClaude(!state.btClaude) })
                GcheckToggleChip("ChatGPT", selected = state.btChatgpt, onClick = { vm.toggleBtChatgpt(!state.btChatgpt) })
                GcheckToggleChip("YouTube", selected = state.btYoutube, onClick = { vm.toggleBtYoutube(!state.btYoutube) })
                GcheckToggleChip("Gemini", selected = state.btGemini, onClick = { vm.toggleBtGemini(!state.btGemini) })
            }

            if (state.batchHint.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(state.batchHint, color = GcheckColors.Slate400, fontSize = 12.sp)
            }

            if (state.batchRunning || state.batchProgress > 0f) {
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { state.batchProgress.coerceIn(0f, 1f) },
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
