package com.hpprint.app.ui.util

import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import com.hpprint.app.ui.LocalUiMode
import com.hpprint.app.ui.UiMode

/**
 * 页面上下滑动到临界点时的触感反馈，对齐参考项目 HyperGlass 的实现：
 *
 * - 只有滚动已经到顶 / 到底（本次滚动无法再被消费）才触发一次；
 * - 同一方向持续拖动只触发一次，反向立刻复位，正常滚动也会复位；
 * - 走系统 [android.view.View.performHapticFeedback]（CLOCK_TICK），
 *   跟随系统「触感反馈」开关，不再绕过系统直接驱动马达；
 * - 仅在 Miuix 界面模式下生效。
 */
fun Modifier.scrollEndVibration(): Modifier = composed {
    val haptics = rememberMotionHaptics()
    val connection = remember(haptics) { ScrollEdgeHapticConnection(haptics) }
    this.nestedScroll(connection)
}

private class ScrollEdgeHapticConnection(
    private val haptics: MotionHaptics,
) : NestedScrollConnection {

    // 顶部 / 底部各自的一次性标记：同一方向只触发一次，反向或离开临界点立刻复位
    private var topFired = false
    private var bottomFired = false

    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset {
        handle(available.y)
        return Offset.Zero
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        handle(available.y)
        return Velocity.Zero
    }

    private fun handle(availableY: Float) {
        when {
            // 已到顶仍继续下拉
            availableY > 0f -> {
                bottomFired = false
                if (!topFired) {
                    topFired = true
                    haptics.edge()
                }
            }
            // 已到底仍继续上拉
            availableY < 0f -> {
                topFired = false
                if (!bottomFired) {
                    bottomFired = true
                    haptics.edge()
                }
            }
            // 正常滚动，离开临界点
            else -> {
                topFired = false
                bottomFired = false
            }
        }
    }
}
