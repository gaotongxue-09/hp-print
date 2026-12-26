package com.hpprint.app.ui.component

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput

private const val MaxPreviewScale = 6f
/** 小于该倍数视为未放大：不拦截单指拖动，松手后自动吸附回 1 倍。 */
private const val MinZoomedScale = 1.02f

/** 卡片内预览的缩放/平移状态：缩放以双指中心为焦点，平移范围限制在纸张边界内。 */
@Stable
class PreviewZoomState {
    var scale by mutableFloatStateOf(1f)
        internal set
    var offset by mutableStateOf(Offset.Zero)
        internal set

    /** 内容未缩放时的像素尺寸，由预览画布通过 onSizeChanged 写入。 */
    var contentSize by mutableStateOf(Size.Zero)
        internal set
}

@Composable
fun rememberPreviewZoomState(): PreviewZoomState = remember { PreviewZoomState() }

/**
 * 预览区域手势：双指缩放、放大后单指拖动查看细节。
 * 未放大时单指手势不消费事件，竖向滑动仍交给外层列表滚动。
 */
fun Modifier.previewTransform(state: PreviewZoomState): Modifier = pointerInput(state) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        do {
            val event = awaitPointerEvent()
            val pressed = event.changes.count { it.pressed }
            if (pressed == 0) break
            val pan = event.calculatePan()
            val viewport = Size(size.width.toFloat(), size.height.toFloat())
            if (pressed > 1) {
                val old = state.scale
                val next = (old * event.calculateZoom()).coerceIn(1f, MaxPreviewScale)
                val centroid = event.calculateCentroid(useCurrent = false)
                val center = Offset(viewport.width / 2f, viewport.height / 2f)
                val ratio = next / old
                state.scale = next
                state.offset = clampPreviewOffset(
                    offset = pan + (centroid - center) * (1f - ratio) + state.offset * ratio,
                    scale = next,
                    viewport = viewport,
                    content = state.contentSize,
                )
                event.changes.forEach { it.consume() }
            } else if (state.scale > MinZoomedScale) {
                if (pan != Offset.Zero) {
                    state.offset = clampPreviewOffset(
                        offset = state.offset + pan,
                        scale = state.scale,
                        viewport = viewport,
                        content = state.contentSize,
                    )
                    event.changes.forEach { it.consume() }
                }
            }
        } while (true)
        // 松手后若几乎回到 1 倍，吸附复位，避免残留微小缩放挡住外层滚动。
        if (state.scale < MinZoomedScale) {
            state.scale = 1f
            state.offset = Offset.Zero
        }
    }
}

private fun clampPreviewOffset(offset: Offset, scale: Float, viewport: Size, content: Size): Offset {
    if (scale <= 1f) return Offset.Zero
    val maxX = ((content.width * scale - viewport.width) / 2f).coerceAtLeast(0f)
    val maxY = ((content.height * scale - viewport.height) / 2f).coerceAtLeast(0f)
    return Offset(offset.x.coerceIn(-maxX, maxX), offset.y.coerceIn(-maxY, maxY))
}
