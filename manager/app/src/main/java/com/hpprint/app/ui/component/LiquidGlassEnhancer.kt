package com.hpprint.app.ui.component

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * HyperLight 风格液态玻璃增强层：
 * - 动态斜向流光与内部折射带
 * - 顶部/边缘高光描边
 * - 手指按下后的触摸光斑与邻近辉光
 * - 按压震动反馈
 *
 * 只绘制覆盖层，不消费指针事件，不影响原有点击、滚动与拖动。
 */
@Composable
fun Modifier.hyperLiquidGlass(
    shape: Shape,
    cornerRadius: Dp = 20.dp,
    enabled: Boolean = true,
): Modifier {
    if (!enabled) return this
    val view = LocalView.current
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val accent = MiuixTheme.colorScheme.primary
    var touch by remember { mutableStateOf<Offset?>(null) }
    var pressed by remember { mutableStateOf(false) }

    val transition = rememberInfiniteTransition(label = "liquidGlassFlow")
    val flow by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "liquidGlassFlowValue",
    )

    val watchPointer = Modifier.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull()
                if (change == null) continue
                if (change.pressed) {
                    if (!pressed) {
                        pressed = true
                        view.performHapticFeedback(
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                HapticFeedbackConstants.CLOCK_TICK
                            } else {
                                HapticFeedbackConstants.VIRTUAL_KEY
                            }
                        )
                    }
                    touch = change.position
                } else {
                    if (pressed) {
                        pressed = false
                        touch = null
                    }
                }
            }
        }
    }

    return this
        .then(watchPointer)
        .drawBehind {
            val outline = shape.createOutline(size, layoutDirection, this)
            val path = when (outline) {
                is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
                is Outline.Generic -> outline.path
                else -> Path().apply {
                    addRoundRect(
                        androidx.compose.ui.geometry.RoundRect(
                            rect = androidx.compose.ui.geometry.Rect(Offset.Zero, size),
                            cornerRadius = CornerRadius(cornerRadius.toPx()),
                        )
                    )
                }
            }
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@drawBehind

            clipPath(path) {
                // 1. 斜向流动高光：模拟液态玻璃表面缓慢流动的折射亮带。
                val sweep = (flow * 2.2f - 0.6f) * w
                val band = w * 0.42f
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = if (isDark) 0.11f else 0.22f),
                            Color.White.copy(alpha = if (isDark) 0.03f else 0.07f),
                            Color.Transparent,
                        ),
                        start = Offset(sweep - band, 0f),
                        end = Offset(sweep + band, h),
                    ),
                    size = size,
                )

                // 2. 顶部与左侧内折射带，让边缘呈现玻璃厚度。
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (isDark) 0.18f else 0.34f),
                            Color.Transparent,
                            accent.copy(alpha = if (isDark) 0.10f else 0.06f),
                        ),
                        startY = 0f,
                        endY = h,
                    ),
                    topLeft = Offset(0f, 0f),
                    size = Size(w, h * 0.55f),
                )

                // 3. 触摸光斑与邻近辉光。
                val touchPos = touch
                if (pressed && touchPos != null) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (isDark) 0.32f else 0.52f),
                                accent.copy(alpha = 0.22f),
                                Color.Transparent,
                            ),
                            center = touchPos,
                            radius = size.minDimension * 1.15f,
                        ),
                        radius = size.minDimension * 1.15f,
                        center = touchPos,
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.42f),
                                Color.Transparent,
                            ),
                            center = touchPos,
                            radius = 54.dp.toPx(),
                        ),
                        radius = 54.dp.toPx(),
                        center = touchPos,
                    )
                }
            }

            // 4. 边缘高光描边：顶部更亮，底部柔和衰减。
            val strokeWidth = 1.15.dp.toPx()
            val outlinePath = when (outline) {
                is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
                is Outline.Rectangle -> Path().apply { addRect(outline.rect) }
                is Outline.Generic -> outline.path
            }
            drawPath(
                path = outlinePath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (isDark) 0.50f else 0.82f),
                        Color.White.copy(alpha = if (isDark) 0.10f else 0.18f),
                        accent.copy(alpha = if (isDark) 0.22f else 0.16f),
                    ),
                    startY = 0f,
                    endY = h,
                ),
                style = Stroke(width = strokeWidth),
            )
        }
}
