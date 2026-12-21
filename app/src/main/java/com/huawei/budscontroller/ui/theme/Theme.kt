package com.huawei.budscontroller.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material3.MaterialTheme

/** 主题色（华为风格：湖蓝主色 + 深空灰底） */
val AccentBlue = Color(0xFF6CB6FF)
val AccentGreen = Color(0xFF4FC3A1)
val AccentAmber = Color(0xFFFFB74D)
val AccentRed = Color(0xFFFF6B6B)
val ConnectedGreen = AccentGreen
val TrackColor = Color(0xFF3A3A3F)
val SubtleText = Color(0xFF9AA0A6)

fun batteryColor(percent: Int): Color = when {
    percent >= 60 -> AccentBlue
    percent >= 30 -> AccentAmber
    else -> AccentRed
}

/**
 * 使用 Wear Material 3 默认深色主题。
 * 默认主题即为深色，符合手表 OLED 省电与可读性要求。
 */
@Composable
fun BudsTheme(content: @Composable () -> Unit) {
    MaterialTheme(content = content)
}
