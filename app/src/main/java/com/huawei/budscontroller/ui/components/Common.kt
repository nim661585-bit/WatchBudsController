package com.huawei.budscontroller.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.huawei.budscontroller.data.BatteryInfo
import com.huawei.budscontroller.data.ConnectionState
import com.huawei.budscontroller.ui.theme.ConnectedGreen
import com.huawei.budscontroller.ui.theme.batteryColor
import com.huawei.budscontroller.ui.theme.TrackColor
import com.huawei.budscontroller.ui.theme.SubtleText

/** 单个电量环（纯 Canvas 绘制，兼容性最好） */
@Composable
fun BatteryRing(
    percent: Int?,
    label: String,
    modifier: Modifier = Modifier
) {
    val trackColor = TrackColor
    val ringColor = percent?.let { batteryColor(it) } ?: trackColor
    Box(modifier = modifier.size(60.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 6.dp.toPx()
            val inset = stroke / 2
            val topLeft = Offset(inset, inset)
            val diameter = size.minDimension - stroke
            val arcSize = androidx.compose.ui.geometry.Size(diameter, diameter)
            // 底环
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke)
            )
            // 电量弧
            if (percent != null) {
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = 360f * (percent.coerceIn(0, 100) / 100f),
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = percent?.let { "$it%" } ?: "—",
                style = MaterialTheme.typography.labelMedium
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = SubtleText
            )
        }
    }
}

/** 三环电量：左耳 / 右耳 / 充电盒 */
@Composable
fun BatteryRings(battery: BatteryInfo) {
    Row(
        modifier = Modifier.padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BatteryRing(battery.left, "左耳")
        BatteryRing(battery.right, "右耳")
        BatteryRing(battery.case, "充电盒")
    }
}

/** 连接状态行 */
@Composable
fun ConnectionStatusRow(state: ConnectionState) {
    val (text, color) = when (state) {
        ConnectionState.Connected -> "已连接" to ConnectedGreen
        ConnectionState.Connecting -> "连接中…" to SubtleText
        ConnectionState.Disconnected -> "未连接" to SubtleText
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Canvas(modifier = Modifier.size(8.dp)) {
            drawCircle(color = color)
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            modifier = Modifier.padding(start = 6.dp)
        )
    }
}

/**
 * 轻量手表按钮。
 *
 * 不启用按压水波纹、阴影和颜色动画；滚动与点击时只做必要的背景与文字绘制。
 * 保留 46dp 最小触控高度和无障碍按钮语义，避免为了性能牺牲可点性。
 */
@Composable
fun FastButton(
    onClick: () -> Unit,
    text: String = "",
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
    content: (@Composable () -> Unit)? = null
) {
    val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val container = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.10f)
    val foreground = if (selected) Color.Black else MaterialTheme.colorScheme.onSurface
    Box(
        modifier = modifier
            .heightIn(min = 46.dp)
            .clip(RoundedCornerShape(23.dp))
            .background(if (enabled) container else container.copy(alpha = 0.38f))
            .border(
                width = 1.dp,
                color = if (selected) Color.Transparent else MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                shape = RoundedCornerShape(23.dp)
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 10.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        if (content != null) {
            content()
        } else {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                color = if (enabled) foreground else foreground.copy(alpha = 0.5f),
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** 轻量设备卡片：保留圆角、边框和点击区域，不使用多层 Surface 动画。 */
@Composable
fun FastCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.10f))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                shape = RoundedCornerShape(18.dp)
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(12.dp)
            .fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content
    )
}

/** 区块标题 */
@Composable
fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(vertical = 6.dp)
    )
}
