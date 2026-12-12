package com.hpprint.app.ui.screen.about

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 一条引用项目信息（名称 + 一句介绍 + 链接）。 */
@Immutable
data class ReferenceInfo(
    val name: String,
    val description: String,
    val url: String,
)

/**
 * 关于页卡片堆叠容器。
 *
 * [stacked] 为 true 时相邻卡片上下叠压，后一张盖住前一张的下边缘，形成参照 HyperLight
 * 首页的「卡片错位堆叠」观感；为 false 时按 [spacing] 正常留白排列。
 *
 * 采用自定义 [Layout]：按顺序摆放子项，后摆放的卡片自然绘制在上层，无需额外 zIndex。
 */
@Composable
internal fun StackedCardColumn(
    stacked: Boolean,
    modifier: Modifier = Modifier,
    spacing: Dp = 12.dp,
    overlap: Dp = 16.dp,
    content: @Composable () -> Unit,
) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val placeables = measurables.map { it.measure(constraints) }
        val gap = if (stacked) -overlap.roundToPx() else spacing.roundToPx()
        val positions = ArrayList<Int>(placeables.size)
        var y = 0
        placeables.forEach { placeable ->
            positions.add(y)
            y += placeable.height + gap
        }
        val height = if (placeables.isEmpty()) {
            0
        } else {
            (positions.last() + placeables.last().height).coerceAtLeast(0)
        }
        layout(constraints.maxWidth, height) {
            placeables.forEachIndexed { index, placeable ->
                placeable.placeRelative(0, positions[index])
            }
        }
    }
}
