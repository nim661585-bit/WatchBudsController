package com.huawei.budscontroller.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.remember
import androidx.wear.compose.foundation.requestFocusOnHierarchyActive
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.foundation.rotary.rotaryScrollable

/**
 * 手表端轻量滚动列表。
 *
 * 不使用 ScalingLazyColumn 的逐项缩放/透明效果，避免滚轮高速输入时产生额外布局与图层开销。
 * 通过 rotaryScrollable 保留 Wear OS 表冠和旋转边框的连续滚动能力。
 */
@Composable
fun SmoothWearList(
    modifier: Modifier = Modifier,
    content: LazyListScope.() -> Unit
) {
    val state = rememberLazyListState()
    val focusRequester = remember { FocusRequester() }
    // 关闭每次滚轮刻度触发的振动，避免低端手表在连续滚动时被系统触觉反馈拖慢。
    val rotaryBehavior = RotaryScrollableDefaults.behavior(state, hapticFeedbackEnabled = false)

    LazyColumn(
        state = state,
        modifier = modifier
            .fillMaxSize()
            .requestFocusOnHierarchyActive()
            .rotaryScrollable(rotaryBehavior, focusRequester),
        contentPadding = PaddingValues(start = 10.dp, top = 42.dp, end = 10.dp, bottom = 24.dp),
        content = content
    )
}
