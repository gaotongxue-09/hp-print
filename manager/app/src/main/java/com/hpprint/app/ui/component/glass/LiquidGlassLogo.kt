package com.hpprint.app.ui.component.glass

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hpprint.app.R

/**
 * 柔光玻璃 Logo：只渲染图形本体，不套圆形玻璃底盘。
 *
 * 以 [logoRes] 的 alpha 作为蒙版，填充半透明白色玻璃渐变 + 顶部高光 + 流动反光，
 * 外侧仅保留一层极淡的纯白柔光，呈现透明、无色的柔光玻璃质感。
 */
@Composable
fun LiquidGlassLogo(
    modifier: Modifier = Modifier,
    size: Dp = 140.dp,
    logoRes: Int = R.drawable.ic_hp_logo,
) {
    val transition = rememberInfiniteTransition(label = "softGlassGlyph")
    val shimmer by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "shimmer",
    )
    val breath by transition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "breath",
    )

    // 用矢量图生成「只有外缘」的白色描边位图：放大一份减去原尺寸
    val context = LocalContext.current
    val density = LocalDensity.current
    val rimBitmap = remember(logoRes, size, density) {
        val px = with(density) { (size * 0.64f).roundToPx() }
        if (px <= 0) return@remember null
        val drawable = context.getDrawable(logoRes) ?: return@remember null
        val glyph = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val glyphCanvas = Canvas(glyph)
        drawable.setBounds(0, 0, px, px)
        drawable.setTint(android.graphics.Color.WHITE)
        drawable.draw(glyphCanvas)

        val rim = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val rimCanvas = Canvas(rim)
        val scale = 1.045f
        val inset = px * (scale - 1f) / 2f
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFilterBitmap = true }
        rimCanvas.drawBitmap(glyph, null, RectF(-inset, -inset, px + inset, px + inset), fillPaint)
        val punchPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            isFilterBitmap = true
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
        }
        rimCanvas.drawBitmap(glyph, 0f, 0f, punchPaint)
        rim.asImageBitmap()
    }

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        // 图形轮廓的柔光：把图形本体复制一份模糊放大，形成贴合形状的白色光晕
        Box(
            modifier = Modifier
                .fillMaxSize(0.64f)
                .graphicsLayer {
                    scaleX = 1.08f * breath
                    scaleY = 1.08f * breath
                    alpha = 0.55f
                }
                .blur(14.dp),
        ) {
            Image(
                painter = painterResource(logoRes),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                colorFilter = ColorFilter.tint(Color.White),
            )
        }

        // 外侧柔和辉光：无实体底盘，只在图形周围溢出一点纯白柔光
        Box(
            modifier = Modifier
                .fillMaxSize(0.92f)
                .graphicsLayer {
                    scaleX = breath
                    scaleY = breath
                }
                .drawBehind {
                    val center = Offset(this.size.width / 2f, this.size.height / 2f)
                    val radius = this.size.minDimension * 0.5f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.16f),
                                Color.White.copy(alpha = 0.05f),
                                Color.Transparent,
                            ),
                            center = center,
                            radius = radius,
                        ),
                        radius = radius,
                        center = center,
                    )
                },
        )

        // 清晰轮廓：用图形本体做「放大减原尺寸」，只保留外缘 1~2dp 的白色亮边
        rimBitmap?.let { rim ->
            Image(
                bitmap = rim,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize(0.64f)
                    .graphicsLayer { alpha = 0.92f },
            )
        }

        // 图形本体：半透明白色玻璃渐变 + 顶部高光 + 流动反光
        Box(
            modifier = Modifier
                .fillMaxSize(0.64f)
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen),
        ) {
            Image(
                painter = painterResource(logoRes),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                colorFilter = ColorFilter.tint(Color.White),
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind {
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.86f),
                                    Color.White.copy(alpha = 0.56f),
                                    Color.White.copy(alpha = 0.34f),
                                ),
                            ),
                            blendMode = BlendMode.SrcIn,
                        )
                    },
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind {
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.55f),
                                    Color.Transparent,
                                ),
                                start = Offset(0f, 0f),
                                end = Offset(this.size.width * 0.85f, this.size.height * 0.85f),
                            ),
                            blendMode = BlendMode.SrcIn,
                        )
                    },
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = 0.35f }
                    .drawBehind {
                        val travel = (shimmer - 0.5f) * this.size.width * 1.6f
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.95f),
                                    Color.Transparent,
                                ),
                                start = Offset(travel - this.size.width * 0.3f, 0f),
                                end = Offset(travel + this.size.width * 0.3f, this.size.height),
                            ),
                            blendMode = BlendMode.SrcIn,
                        )
                    },
            )
        }
    }
}
