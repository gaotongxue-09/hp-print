package com.hpprint.app.ui.util

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import com.hpprint.app.ui.LocalUiMode
import com.hpprint.app.ui.UiMode

/**
 * 参考项目 HyperGlass 1.2.3 的动效参数，全项目唯一来源。
 *
 * 只作用于 Miuix 界面模式；Material 界面保持原有表现。
 */
internal object Motion {
    /** 玻璃弹窗三通道（背景模糊 / 内容缩放 / 底栏透明度）共用的缓动。 */
    val EaseGlass = CubicBezierEasing(0.12f, 0.38f, 0.2f, 1f)

    /** 牌堆折叠 / 展开弹簧。 */
    val SpringDeck: SpringSpec<Float> = spring(0.62f, 400f)

    /** 同上，用于 Offset 等非 Float 值。 */
    val SpringDeckOffset: SpringSpec<Offset> = spring(0.62f, 400f)

    /** 开关子内容展开 / 收起（尺寸）。 */
    val SpringReveal: SpringSpec<IntSize> = spring(0.62f, 400f)

    /** 按压 / 回弹共用弹簧。 */
    val SpringPress: SpringSpec<Float> = spring(0.62f, 520f)

    /** 按下时的缩放（参考项目按下缩放 0.95）。 */
    const val PressScale = 0.95f
}

/**
 * 统一触感入口。
 *
 * 全部走 [View.performHapticFeedback]，由系统「触感反馈」开关统一控制，
 * 不再用 Vibrator 直接驱动马达绕过系统设置。仅在 Miuix 界面模式下生效。
 */
@Stable
class MotionHaptics internal constructor(private val view: View?) {

    /** 列表滚动到临界点：系统 CLOCK_TICK（参考实现常量 4）。 */
    fun edge() {
        view?.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    /** 吸附 / 端点确认：系统 SEGMENT_TICK（参考实现常量 23）。 */
    fun confirm() {
        view?.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
    }
}

@Composable
fun rememberMotionHaptics(): MotionHaptics {
    val view = LocalView.current
    val enabled = LocalUiMode.current == UiMode.Miuix
    return remember(view, enabled) { MotionHaptics(if (enabled) view else null) }
}

/**
 * 滑块端点确认触感：到达最小 / 最大值时触发一次，离开端点后复位，
 * 避免在端点上反复拖动时连震。
 */
@Stable
class SliderEdgeHaptics internal constructor(private val haptics: MotionHaptics) {
    private var fired = false

    fun onValueChange(value: Float, range: ClosedFloatingPointRange<Float>) {
        if (value <= range.start || value >= range.endInclusive) {
            if (!fired) {
                fired = true
                haptics.confirm()
            }
        } else {
            fired = false
        }
    }
}

@Composable
fun rememberSliderEdgeHaptics(): SliderEdgeHaptics {
    val haptics = rememberMotionHaptics()
    return remember(haptics) { SliderEdgeHaptics(haptics) }
}

/**
 * 按住缩小、松手弹簧回弹（参考实现里滑块按下是缩小，不是放大）。
 *
 * 只通过 [PointerEventPass.Initial] 观察按压，不消费事件，
 * 滑块自身的拖动、开关键盘的点击都不受影响。
 */
fun Modifier.pressShrink(scale: Float = Motion.PressScale): Modifier = composed {
    var pressed by remember { mutableStateOf(false) }
    val animated by animateFloatAsState(
        targetValue = if (pressed) scale else 1f,
        animationSpec = Motion.SpringPress,
        label = "pressShrink",
    )
    this
        .graphicsLayer {
            scaleX = animated
            scaleY = animated
        }
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val nowPressed = event.changes.any { it.pressed }
                    if (pressed != nowPressed) pressed = nowPressed
                }
            }
        }
}
