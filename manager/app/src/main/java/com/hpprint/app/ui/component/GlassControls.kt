package com.hpprint.app.ui.component

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.material.EdgeStroke
import top.yukonga.miuix.kmp.material.GlassEdgeStrokes
import top.yukonga.miuix.kmp.material.GlassMaterial
import top.yukonga.miuix.kmp.material.GlassMaterials
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.material.GlassShadows
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 纯色 [Backdrop]：只提供一层稳定底色，不录制页面内容，因此不会被采样环牵连。
 *
 * 声明 `isCoordinatesDependent = false`：它的输出与绘制位置无关，不需要任何布局坐标。
 */
class TintBackdrop(private val color: Color) : Backdrop {

    override val isCoordinatesDependent: Boolean = false

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
        downscaleFactor: Float,
    ) {
        drawRect(color)
    }
}

/** 页面底色作为玻璃采样源（页面本身就是纯色底，采样结果与真实背景一致）。 */
@Composable
fun rememberTintBackdrop(): Backdrop {
    val tint = MiuixTheme.colorScheme.surface
    return remember(tint) { TintBackdrop(tint) }
}

/**
 * 胶囊控件的玻璃底（搜索框等）。
 *
 * 与分段条同款材质：`puredThinGlass` + 主题描边，`shading = false`（主体由材质层提供）。
 * 调用方需把控件自身背景设为透明，否则会盖住这层玻璃。
 */
@Composable
fun Modifier.glassPill(
    backdrop: Backdrop?,
    cornerRadius: Dp = 999.dp,
): Modifier {
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val shape = remember(cornerRadius) { GlassShape(cornerRadius, smoothing = 0f) }
    return pageControlSurface(
        backdrop = backdrop,
        shape = shape,
        material = GlassMaterials.puredThinGlass(isDark),
        stroke = GlassEdgeStrokes.forTheme(isDark),
        fallback = Modifier.clip(shape).background(MiuixTheme.colorScheme.surfaceContainerHigh),
    )
}

@Composable
internal fun Modifier.pageControlSurface(
    backdrop: Backdrop?,
    shape: GlassShape,
    material: GlassMaterial,
    stroke: EdgeStroke,
    fallback: Modifier = Modifier,
): Modifier = glassPanel(
    backdrop = backdrop,
    shape = shape,
    material = material,
    stroke = stroke.takeIf { backdrop != null },
    shadow = GlassShadows.Float,
    shading = false,
    fallback = fallback,
)
