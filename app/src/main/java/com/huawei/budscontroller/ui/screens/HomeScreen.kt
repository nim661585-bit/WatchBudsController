package com.huawei.budscontroller.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.huawei.budscontroller.data.AncMode
import com.huawei.budscontroller.data.BudsState
import com.huawei.budscontroller.data.ConnectionState
import com.huawei.budscontroller.ui.components.BatteryRings
import com.huawei.budscontroller.ui.components.ConnectionStatusRow
import com.huawei.budscontroller.ui.components.FastButton
import com.huawei.budscontroller.ui.components.FastCard
import com.huawei.budscontroller.ui.components.SectionHeader
import com.huawei.budscontroller.ui.components.SmoothWearList
import com.huawei.budscontroller.ui.theme.AccentBlue
import com.huawei.budscontroller.ui.theme.SubtleText
import com.huawei.budscontroller.ui.theme.TrackColor

/** 主屏：设备状态 + 降噪快捷切换 + 功能入口 */
@Composable
fun HomeScreen(
    state: BudsState,
    onAncSelect: (AncMode) -> Unit,
    onNavigate: (String) -> Unit
) {
    SmoothWearList {
        item {
            Text(
                text = "手表耳机控制器",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
            )
        }

        // 设备卡片
        item {
            FastCard(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                onClick = { onNavigate("info") }
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (state.name.isBlank()) "未连接耳机" else state.name,
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "${state.brand.label} · ${state.capabilities.productType.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = SubtleText
                    )
                    ConnectionStatusRow(state.connection)
                    if (state.connected || state.demo) {
                        BatteryRings(state.battery)
                    }
                }
            }
        }

        // 未连接时：连接入口
        if (!state.connected) {
            item {
                FastButton(
                    onClick = { onNavigate("scan") },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                ) {
                    Text("搜索并连接")
                }
            }
        }

        // 降噪快捷切换（耳夹开放式无主动降噪）
        if (state.capabilities.anc) {
            item { SectionHeader("降噪模式") }
            item {
                AncSegmented(
                    current = state.ancMode,
                    enabled = state.connected || state.demo,
                    showAdaptive = state.brand == com.huawei.budscontroller.data.Brand.AirPods,
                    onSelect = onAncSelect
                )
            }
        } else {
            item {
                Text(
                    text = if (state.name.isBlank()) "耳夹开放式 · 无主动降噪" else "${state.model} · 耳夹开放式（无主动降噪）",
                    style = MaterialTheme.typography.labelSmall,
                    color = SubtleText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
                )
            }
        }

        // 功能入口
        item { SectionHeader("耳机控制") }
        if (state.capabilities.anc) {
            item {
                FastButton(onClick = { onNavigate("noise") }, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                    Text("降噪控制")
                }
            }
        }
        item {
            FastButton(onClick = { onNavigate("equalizer") }, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text("音效 EQ · ${state.eqPreset.label}")
            }
        }
        item {
            FastButton(onClick = { onNavigate("gestures") }, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text("触控手势")
            }
        }
        item {
            FastButton(onClick = { onNavigate("find") }, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text("查找耳机")
            }
        }
        item { SectionHeader("更多") }
        item {
            FastButton(onClick = { onNavigate("info") }, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text("设备信息")
            }
        }
        item {
            FastButton(onClick = { onNavigate("about") }, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text("设置")
            }
        }
    }
}

/** 降噪三档分段选择器 */
@Composable
private fun AncSegmented(
    current: AncMode,
    enabled: Boolean,
    showAdaptive: Boolean = false,
    onSelect: (AncMode) -> Unit
) {
    val modes = if (showAdaptive)
        listOf(AncMode.NoiseCancellation, AncMode.Off, AncMode.Transparency, AncMode.Adaptive)
    else listOf(AncMode.NoiseCancellation, AncMode.Off, AncMode.Transparency)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(TrackColor)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        modes.forEach { mode ->
            val selected = mode == current
            val interactionSource = remember(mode) {
                androidx.compose.foundation.interaction.MutableInteractionSource()
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .background(if (selected) AccentBlue else TrackColor)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        enabled = enabled
                    ) { onSelect(mode) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = mode.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) androidx.compose.ui.graphics.Color.Black else androidx.compose.ui.graphics.Color.White,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
