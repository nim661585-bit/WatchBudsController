package com.huawei.budscontroller.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import kotlin.math.sqrt

/** 更新询问弹窗尺寸（按圆屏边长等比计算），供单元测试校验圆内完整显示。 */
internal data class UpdatePromptMetrics(
    val screenDp: Float,
    val cardWidth: Float,
    val cardPaddingH: Float,
    val cardPaddingV: Float,
    val itemSpacing: Float,
    val cornerRadius: Float,
    val titleFont: Float,
    val versionFont: Float,
    val bodyFont: Float,
    val buttonWidth: Float,
    val buttonHeight: Float,
    val buttonFont: Float
) {
    val radius: Float get() = screenDp / 2f

    /** 弹窗内容总高度（正文最多按 bodyLines 行估算）。 */
    fun estimatedContentHeight(bodyLines: Int): Float =
        cardPaddingV * 2f +
            titleFont * 1.2f +
            versionFont * 1.25f +
            bodyLines * bodyFont * 1.26f +
            itemSpacing * 4f +
            buttonHeight * 2f

    /** 弹窗最外角到圆心的距离，必须小于圆屏半径并留出安全边距。 */
    fun contentCornerDistance(bodyLines: Int): Float {
        val halfW = cardWidth / 2f
        val halfH = estimatedContentHeight(bodyLines) / 2f
        return sqrt(halfW * halfW + halfH * halfH)
    }
}

internal fun updatePromptMetrics(screenDp: Float): UpdatePromptMetrics {
    val base = screenDp
    return UpdatePromptMetrics(
        screenDp = base,
        cardWidth = base * 0.68f,
        cardPaddingH = base * 0.040f,
        cardPaddingV = base * 0.032f,
        itemSpacing = base * 0.014f,
        cornerRadius = base * 0.105f,
        titleFont = base * 0.052f,
        versionFont = base * 0.040f,
        bodyFont = base * 0.038f,
        buttonWidth = base * 0.60f,
        buttonHeight = base * 0.125f,
        buttonFont = base * 0.048f
    )
}

/**
 * 更新询问弹窗：用于「发现新版本，是否更新」与「下载完成，是否保存安装包」。
 * 所有尺寸按圆屏边长等比缩放、按钮文字强制单行，保证在圆形屏幕上按钮完整显示不被裁切。
 */
@Composable
fun UpdatePromptDialog(
    title: String,
    versionText: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val noOpInteraction = remember { MutableInteractionSource() }
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(0.1f)

    fun fontSp(dpValue: Float): TextUnit = (dpValue / fontScale).sp

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.80f))
            .clickable(
                interactionSource = noOpInteraction,
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.Center
    ) {
        val m = updatePromptMetrics(minOf(maxWidth.value, maxHeight.value))
        Column(
            modifier = Modifier
                .width(m.cardWidth.dp)
                .clip(RoundedCornerShape(m.cornerRadius.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(m.cornerRadius.dp)
                )
                .clickable(interactionSource = noOpInteraction, indication = null, onClick = {})
                .padding(horizontal = m.cardPaddingH.dp, vertical = m.cardPaddingV.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(m.itemSpacing.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = fontSp(m.titleFont),
                    lineHeight = fontSp(m.titleFont * 1.2f),
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = versionText,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = fontSp(m.versionFont),
                    lineHeight = fontSp(m.versionFont * 1.25f),
                    fontWeight = FontWeight.Medium
                ),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = message,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = fontSp(m.bodyFont),
                    lineHeight = fontSp(m.bodyFont * 1.26f)
                ),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )
            UpdatePromptButton(
                text = confirmLabel,
                widthDp = m.buttonWidth,
                heightDp = m.buttonHeight,
                fontSizeDp = m.buttonFont,
                onClick = onConfirm
            )
            UpdatePromptButton(
                text = "取消",
                widthDp = m.buttonWidth,
                heightDp = m.buttonHeight,
                fontSizeDp = m.buttonFont,
                onClick = onDismiss
            )
        }
    }
}

/** 弹窗内按圆屏比例绘制的轻量胶囊按钮，文字强制单行完整显示。 */
@Composable
private fun UpdatePromptButton(
    text: String,
    widthDp: Float,
    heightDp: Float,
    fontSizeDp: Float,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(0.1f)
    val shape = RoundedCornerShape((heightDp / 2f).dp)
    Box(
        modifier = Modifier
            .width(widthDp.dp)
            .height(heightDp.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.10f))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                shape = shape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = (fontSizeDp / fontScale).sp,
                lineHeight = (fontSizeDp * 1.15f / fontScale).sp,
                fontWeight = FontWeight.Medium
            ),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Visible
        )
    }
}
