package com.huawei.budscontroller.ui.screens

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 校验链接弹窗在 466×466 圆屏（不同 density）与 454 圆屏下都完整显示：
 * 按钮长文案单行不溢出，内容四角始终落在圆内。
 */
class LinkDialogMetricsTest {
    // 466px 圆屏按 density 2.58/2.5/2.0/1.875/1.8 换算的 dp 边长，以及 454px 圆屏
    private val screenSizes = listOf(176f, 180f, 186.4f, 227f, 233f, 248.5f, 259f)

    @Test
    fun buttonTextFitsOnSingleLine() {
        // 并排两个小按钮：最长 5 个汉字「打开浏览器」；「取消」单独占满整行
        for (size in screenSizes) {
            val m = linkDialogMetrics(size)
            val halfLabel = "打开浏览器"
            val halfTextWidth = halfLabel.length * m.halfButtonFont
            assertTrue(
                "screen=$size textWidth=$halfTextWidth buttonWidth=${m.halfButtonWidth}",
                halfTextWidth <= m.halfButtonWidth - 8f
            )
            val cancelWidth = 2 * m.buttonFont
            assertTrue(
                "screen=$size cancelWidth=$cancelWidth buttonWidth=${m.buttonWidth}",
                cancelWidth <= m.buttonWidth - 8f
            )
        }
    }

    @Test
    fun contentStaysInsideCircularScreen() {
        for (size in screenSizes) {
            val m = linkDialogMetrics(size)
            // 官网链接 54 字符：按 3 行换行估算
            val official = m.contentCornerDistance(urlLines = 3, hasCode = false)
            assertTrue("screen=$size dist=$official radius=${m.radius}", official <= m.radius * 0.97f)
            // 蓝奏云弹窗：3 行链接 + 提取码
            val lanzou = m.contentCornerDistance(urlLines = 3, hasCode = true)
            assertTrue("screen=$size dist=$lanzou radius=${m.radius}", lanzou <= m.radius * 0.97f)
            // 极端情况：长链接占 4 行 + 提取码也不超出圆屏
            val worst = m.contentCornerDistance(urlLines = 4, hasCode = true)
            assertTrue("screen=$size dist=$worst radius=${m.radius}", worst <= m.radius * 0.99f)
        }
    }

    @Test
    fun cardWidthStaysInsideScreen() {
        for (size in screenSizes) {
            val m = linkDialogMetrics(size)
            assertTrue("screen=$size card=${m.cardWidth}", m.cardWidth <= size * 0.80f)
        }
    }
}
