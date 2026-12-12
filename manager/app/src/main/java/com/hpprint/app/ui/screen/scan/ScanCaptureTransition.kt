package com.hpprint.app.ui.screen.scan

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min

/** 参考 docmode：45% 黑遮罩；进入/停顿/退出各 500ms。 */
private const val SCRIM_ALPHA = 0.45f
private const val PHASE_MS = 500

/** 与 Android 默认 AccelerateDecelerateInterpolator 一致（animIn 原版不设插值器）。 */
private val AccelerateDecelerate = Easing { t -> (cos((t + 1f) * PI) / 2.0 + 0.5).toFloat() }

/**
 * 拍照定格转场的数据：
 * - [bitmap] 已经是按检测四边形矫正后的页面；
 * - [startQuad] 为屏幕坐标下的 8 个点（检测框在屏幕上的位置）；
 * - [maxWidthPx]/[maxHeightPx] 为定格后居中矩形的最大尺寸；
 * - [thumbRect] 为左下角缩略图在屏幕上的矩形（收缩终点）。
 */
data class CaptureTransitionState(
    val bitmap: Bitmap,
    val startQuad: FloatArray,
    val maxWidthPx: Float,
    val maxHeightPx: Float,
    val thumbRect: RectF,
)

/**
 * 复刻 docmode 的三段式转场：
 * 1. animIn：页面从检测四边形连续形变到居中矩形（AccelerateDecelerate，500ms），遮罩半程到位；
 * 2. 定格停顿 500ms；
 * 3. animOut：矩形收缩到左下缩略图（FastOutSlowIn，500ms），带圆角与比例内缩，遮罩淡出。
 */
@Composable
fun ScanCaptureTransition(
    state: CaptureTransitionState,
    modifier: Modifier = Modifier,
    onFinished: () -> Unit,
) {
    val tIn = remember(state) { Animatable(0f) }
    val tOut = remember(state) { Animatable(0f) }
    var phase by remember(state) { mutableIntStateOf(0) }

    LaunchedEffect(state) {
        phase = 0
        tIn.animateTo(1f, tween(PHASE_MS, easing = AccelerateDecelerate))
        phase = 1
        delay(PHASE_MS.toLong())
        phase = 2
        tOut.animateTo(1f, tween(PHASE_MS, easing = FastOutSlowInEasing))
        onFinished()
    }

    Canvas(modifier = modifier) {
        val bmp = state.bitmap
        val bw = bmp.width.toFloat()
        val bh = bmp.height.toFloat()
        val maxW = state.maxWidthPx
        val maxH = state.maxHeightPx
        val endW: Float
        val endH: Float
        if (bw / bh < maxW / maxH) {
            endH = maxH
            endW = bw * maxH / bh
        } else {
            endW = maxW
            endH = bh * maxW / bw
        }
        val cx = size.width / 2f
        val cy = size.height / 2f
        val endRect = floatArrayOf(
            cx - endW / 2f, cy - endH / 2f,
            cx + endW / 2f, cy - endH / 2f,
            cx + endW / 2f, cy + endH / 2f,
            cx - endW / 2f, cy + endH / 2f,
        )

        val scrim = when (phase) {
            0 -> SCRIM_ALPHA * min(1f, tIn.value * 2f)
            1 -> SCRIM_ALPHA
            else -> SCRIM_ALPHA * (1f - tOut.value)
        }
        drawRect(Color.Black.copy(alpha = scrim))

        val quad: FloatArray
        var radius = 0f
        var inset = 0f
        if (phase < 2) {
            val p = if (phase == 0) tIn.value else 1f
            quad = FloatArray(8) { i -> state.startQuad[i] + (endRect[i] - state.startQuad[i]) * p }
        } else {
            val o = tOut.value
            val tr = state.thumbRect
            val l = endRect[0] + (tr.left - endRect[0]) * o
            val tp = endRect[1] + (tr.top - endRect[1]) * o
            val r = endRect[2] + (tr.right - endRect[2]) * o
            val b = endRect[5] + (tr.bottom - endRect[5]) * o
            quad = floatArrayOf(l, tp, r, tp, r, b, l, b)
            radius = min(r - l, b - tp) / 2f * o
            inset = abs((r - l) - (b - tp)) / 2f * o
        }

        drawIntoCanvas { canvas ->
            val nc = canvas.nativeCanvas
            val save = nc.save()
            if (phase == 2) {
                val l = quad[0]
                val tp = quad[1]
                val r = quad[4]
                val b = quad[5]
                val path = Path()
                if (r - l > b - tp) {
                    path.addRoundRect(l + inset, tp, r - inset, b, radius, radius, Path.Direction.CW)
                } else {
                    path.addRoundRect(l, tp + inset, r, b - inset, radius, radius, Path.Direction.CW)
                }
                nc.clipPath(path)
            }
            val matrix = Matrix()
            matrix.setPolyToPoly(
                floatArrayOf(0f, 0f, bw, 0f, bw, bh, 0f, bh), 0,
                quad, 0, 4,
            )
            nc.concat(matrix)
            nc.drawBitmap(bmp, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            nc.restoreToCount(save)
        }
    }
}
