package com.huawei.budscontroller.ui.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.huawei.budscontroller.data.AncLevel
import com.huawei.budscontroller.data.AncMode
import com.huawei.budscontroller.ui.components.FastButton
import com.huawei.budscontroller.ui.components.SmoothWearList
import com.huawei.budscontroller.ui.theme.SubtleText

/** 降噪控制：模式 + 等级（耳夹开放式不支持时给出说明） */
@Composable
fun NoiseScreen(
    mode: AncMode,
    level: AncLevel,
    supported: Boolean = true,
    onMode: (AncMode) -> Unit,
    onLevel: (AncLevel) -> Unit
) {
    SmoothWearList {
        item {
            Text(
                "降噪控制",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
            )
        }
        if (!supported) {
            item {
                Text(
                    "当前为耳夹开放式耳机，不支持主动降噪。\nFreeClip 采用开放设计，可保持环境感知。",
                    style = MaterialTheme.typography.labelMedium,
                    color = SubtleText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
                )
            }
        } else {
            item {
                Text(
                    "保持耳机佩戴，设置会立即同步",
                    style = MaterialTheme.typography.labelSmall,
                    color = SubtleText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
                )
            }
            item {
                Text("降噪模式", style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary)
            }
            AncMode.entries.forEach { m ->
                item {
                    FastButton(
                        onClick = { onMode(m) },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                    ) {
                        Text("${m.label}${if (m == mode) "  ✓" else ""}")
                    }
                }
            }
            item {
                Text("降噪等级", style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 8.dp))
            }
            AncLevel.entries.forEach { lv ->
                item {
                    FastButton(
                        onClick = { onLevel(lv) },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                    ) {
                        Text("${lv.label}${if (lv == level) "  ✓" else ""}")
                    }
                }
            }
        }
    }
}
