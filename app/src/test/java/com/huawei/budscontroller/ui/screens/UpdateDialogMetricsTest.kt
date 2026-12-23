package com.huawei.budscontroller.ui.screens

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 校验更新询问弹窗在 466×466 / 454 圆屏各种 density 下：
 * 按钮文字单行完整不溢出，正文最多 4 行时卡片四角仍在圆内，不会被圆屏裁切。
 */
class UpdateDialogMetricsTest {
    private val screenSizes = listOf(176f, 180f, 186.4f, 227f, 233f, 248.5f, 259f)

    @Test
    fun buttonLabelsFitOnSingleLine() {
        val labels = listOf("立即更新", "保存安装包", "取消")
        for (size in screenSizes) {
            val m = updatePromptMetrics(size)
            for (label in labels) {
                val textWidth = label.length * m.buttonFont
                assertTrue(
                    "screen=$size label=$label textWidth=$textWidth buttonWidth=${m.buttonWidth}",
                    textWidth <= m.buttonWidth - 8f
                )
            }
        }
    }

    @Test
    fun dialogStaysInsideCircularScreenEvenWithFourBodyLines() {
        for (size in screenSizes) {
            val m = updatePromptMetrics(size)
            for (lines in 1..4) {
                val dist = m.contentCornerDistance(lines)
                assertTrue(
                    "screen=$size lines=$lines dist=$dist radius=${m.radius}",
                    dist <= m.radius * 0.97f
                )
            }
        }
    }

    @Test
    fun cardWidthFitsInsideScreen() {
        for (size in screenSizes) {
            val m = updatePromptMetrics(size)
            assertTrue("screen=$size card=${m.cardWidth}", m.cardWidth <= size * 0.80f)
        }
    }
}
