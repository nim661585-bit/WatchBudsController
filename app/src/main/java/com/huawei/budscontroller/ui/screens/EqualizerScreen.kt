package com.huawei.budscontroller.ui.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.huawei.budscontroller.data.EqPreset
import com.huawei.budscontroller.ui.components.FastButton
import com.huawei.budscontroller.ui.components.SmoothWearList
import com.huawei.budscontroller.ui.theme.SubtleText

/** 音效 EQ */
@Composable
fun EqualizerScreen(
    current: EqPreset,
    supported: List<EqPreset> = EqPreset.entries.toList(),
    onSelect: (EqPreset) -> Unit
) {
    SmoothWearList {
        item {
            Text(
                "音效 EQ",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
            )
        }
        item {
            Text(
                "不同型号支持的音效可能不同",
                style = MaterialTheme.typography.labelSmall,
                color = SubtleText,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
            )
        }
        supported.forEach { preset ->
            item {
                FastButton(
                    onClick = { onSelect(preset) },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                ) {
                    Text("${preset.label}${if (preset == current) "  ✓" else ""}")
                }
            }
        }
    }
}
