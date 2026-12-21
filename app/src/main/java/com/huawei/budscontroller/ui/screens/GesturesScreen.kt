package com.huawei.budscontroller.ui.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.huawei.budscontroller.data.BudsState
import com.huawei.budscontroller.data.EarSide
import com.huawei.budscontroller.data.GestureAction
import com.huawei.budscontroller.data.GestureType
import com.huawei.budscontroller.ui.components.FastButton
import com.huawei.budscontroller.ui.components.SmoothWearList

/** 触控手势：左右耳 × 双击/三击/长按 → 选择动作 */
@Composable
fun GesturesScreen(
    state: BudsState,
    editingTarget: Pair<EarSide, GestureType>?,
    onEditTarget: (Pair<EarSide, GestureType>?) -> Unit,
    onAction: (EarSide, GestureType, GestureAction) -> Unit
) {
    SmoothWearList {
        item {
            Text(
                if (editingTarget == null) "触控手势"
                else "${editingTarget.first.label} · ${editingTarget.second.label}",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
            )
        }

        if (editingTarget == null) {
            EarSide.entries.forEach { side ->
                item {
                    Text(side.label, style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary)
                }
                GestureType.entries.forEach { type ->
                    item {
                        FastButton(
                            onClick = { onEditTarget(side to type) },
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                        ) {
                            Text("${type.label} · ${state.gesture(side, type).label}")
                        }
                    }
                }
            }
        } else {
            item {
                Text("选择动作", style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary)
            }
            GestureAction.entries.forEach { action ->
                item {
                    FastButton(
                        onClick = {
                            onAction(editingTarget.first, editingTarget.second, action)
                            onEditTarget(null)
                        },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                    ) {
                        Text(action.label)
                    }
                }
            }
        }
    }
}
