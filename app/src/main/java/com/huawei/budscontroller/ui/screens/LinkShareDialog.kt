package com.huawei.budscontroller.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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

/** 按圆屏边长等比计算的弹窗尺寸（dp），抽成纯函数便于单元测试校验圆内安全显示。 */
internal data class LinkDialogMetrics(
    val screenDp: Float,
    val cardPaddingH: Float,
    val cardPaddingV: Float,
    val itemSpacing: Float,
    val cornerRadius: Float,
    val titleFont: Float,
    val urlFont: Float,
    val codeFont: Float,
    val buttonWidth: Float,
    val buttonHeight: Float,
    val buttonFont: Float
) {
    val cardWidth: Float get() = buttonWidth + cardPaddingH * 2f
    val radius: Float get() = screenDp / 2f
    /** 「打开浏览器」「复制网址」并排两个小按钮，均分按钮区宽度。 */
    val halfButtonWidth: Float get() = (buttonWidth - itemSpacing) / 2f
    val halfButtonFont: Float get() = screenDp * 0.044f

    /** 估算弹窗内容总高度（最坏情况按 urlLines 行网址计算）。 */
    fun estimatedContentHeight(urlLines: Int, hasCode: Boolean): Float {
        val titleLine = titleFont * 1.2f
        val urlHeight = urlLines * urlFont * 1.28f
        val codeBlock = if (hasCode) codeFont * 1.2f else 0f
        val items = if (hasCode) 5 else 4
        val spacingTotal = itemSpacing * (items - 1)
        return cardPaddingV * 2f + titleLine + urlHeight + codeBlock + spacingTotal + buttonHeight * 2f
    }

    /** 内容区域（按钮宽度 × 内容高度）最外角到圆心的距离，用于与半径比较。 */
    fun contentCornerDistance(urlLines: Int, hasCode: Boolean): Float {
        val halfW = buttonWidth / 2f
        val halfH = estimatedContentHeight(urlLines, hasCode) / 2f
        return kotlin.math.sqrt(halfW * halfW + halfH * halfH)
    }
}

internal fun linkDialogMetrics(screenDp: Float): LinkDialogMetrics {
    val base = screenDp
    return LinkDialogMetrics(
        screenDp = base,
        cardPaddingH = base * 0.046f,
        cardPaddingV = base * 0.036f,
        itemSpacing = base * 0.016f,
        cornerRadius = base * 0.105f,
        titleFont = base * 0.056f,
        urlFont = base * 0.040f,
        codeFont = base * 0.052f,
        buttonWidth = base * 0.60f,
        buttonHeight = base * 0.135f,
        buttonFont = base * 0.048f
    )
}

/**
 * 通用分享链接弹窗：展示标题、完整网址（可选提取码），
 * 提供「打开浏览器」「复制网址」两个独立按钮与「取消」按钮。
 *
 * 所有尺寸按圆屏实际边长等比计算、字号抵消系统字体缩放，
 * 并且允许长网址换行完整显示，确保在任意密度/分辨率的圆屏上都完整显示、不被裁切。
 */
@Composable
fun LinkShareDialog(
    title: String,
    url: String,
    onDismiss: () -> Unit,
    extractCode: String = "",
    copyLabel: String = "复制网址"
) {
    val context = LocalContext.current
    val noOpInteraction = remember { MutableInteractionSource() }
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(0.1f)

    fun fontSp(dpValue: Float): TextUnit = (dpValue / fontScale).sp

    val hasCode = extractCode.isNotBlank()
    fun copyUrlToClipboard() {
        val shareText = if (hasCode) "$url 提取码：$extractCode" else url
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(title, shareText))
        Toast.makeText(
            context,
            if (hasCode) "已复制分享链接和提取码" else "已复制网址",
            Toast.LENGTH_SHORT
        ).show()
    }
    fun openInBrowser() {
        try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            onDismiss()
        } catch (_: Exception) {
            Toast.makeText(
                context,
                "未找到浏览器，请先点击「复制网址」",
                Toast.LENGTH_LONG
            ).show()
        }
    }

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
        // 圆屏实际尺寸（dp）：按比例计算所有尺寸，避免写死 dp 在不同密度设备上溢出
        val metrics = linkDialogMetrics(minOf(maxWidth.value, maxHeight.value))
        val cardPaddingH = metrics.cardPaddingH
        val cardPaddingV = metrics.cardPaddingV
        val itemSpacing = metrics.itemSpacing
        val cornerRadius = metrics.cornerRadius
        val titleFont = metrics.titleFont
        val urlFont = metrics.urlFont
        val codeFont = metrics.codeFont
        val buttonWidth = metrics.buttonWidth
        val buttonHeight = metrics.buttonHeight
        val buttonFont = metrics.buttonFont

        Column(
            modifier = Modifier
                .width(metrics.cardWidth.dp)
                .clip(RoundedCornerShape(cornerRadius.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(cornerRadius.dp)
                )
                // 消费卡片内的点击，避免穿透到遮罩导致误关
                .clickable(interactionSource = noOpInteraction, indication = null, onClick = {})
                .verticalScroll(rememberScrollState())
                .padding(horizontal = cardPaddingH.dp, vertical = cardPaddingV.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(itemSpacing.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = fontSp(titleFont),
                    lineHeight = fontSp(titleFont * 1.2f),
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = url,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = fontSp(urlFont),
                    lineHeight = fontSp(urlFont * 1.28f)
                ),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                softWrap = true,
                overflow = TextOverflow.Visible
            )
            if (extractCode.isNotBlank()) {
                Text(
                    text = "提取码：$extractCode",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = fontSp(codeFont),
                        lineHeight = fontSp(codeFont * 1.2f),
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false
                )
            }
            Row(
                modifier = Modifier.width(buttonWidth.dp),
                horizontalArrangement = Arrangement.spacedBy(itemSpacing.dp)
            ) {
                LinkDialogButton(
                    text = "打开浏览器",
                    widthDp = metrics.halfButtonWidth,
                    heightDp = buttonHeight,
                    fontSizeDp = metrics.halfButtonFont,
                    onClick = { openInBrowser() }
                )
                LinkDialogButton(
                    text = copyLabel,
                    widthDp = metrics.halfButtonWidth,
                    heightDp = buttonHeight,
                    fontSizeDp = metrics.halfButtonFont,
                    onClick = { copyUrlToClipboard() }
                )
            }
            LinkDialogButton(
                text = "取消",
                widthDp = buttonWidth,
                heightDp = buttonHeight,
                fontSizeDp = buttonFont,
                onClick = onDismiss
            )
        }
    }
}

/** 弹窗内按圆屏比例绘制的轻量胶囊按钮，文字强制单行并按需缩小。 */
@Composable
private fun LinkDialogButton(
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
