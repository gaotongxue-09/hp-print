package com.hpprint.app.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hpprint.app.ui.theme.LocalLiquidGlassEnabled
import com.hpprint.app.ui.util.LocalPageBackdrop
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.material.EdgeStroke
import top.yukonga.miuix.kmp.material.GlassColorBlendMode
import top.yukonga.miuix.kmp.material.GlassEdgeStrokes
import top.yukonga.miuix.kmp.material.GlassMaterial
import top.yukonga.miuix.kmp.material.GlassMaterials
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.material.GlassShadows
import top.yukonga.miuix.kmp.material.edgeStroke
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

/**
 * 玻璃多选胶囊按钮：未选中为柔光玻璃 + 主题高光描边；
 * 选中为与弹窗主按钮同色的实心主色胶囊，叠加同款高光描边。按压缩放反馈。
 */
@Composable
fun GlassChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = MiuixTheme.colorScheme
    val isDark = palette.background.luminance() < 0.5f
    val shape = remember { GlassShape(999.dp, smoothing = 0f) }
    val backdrop = LocalPageBackdrop.current ?: rememberTintBackdrop()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        label = "glassChipPress",
    )
    val stroke = GlassEdgeStrokes.forTheme(isDark)
    val surfaceModifier = if (selected) {
        // 选中态：与弹窗主按钮同色的实心主色胶囊，叠加同款高光描边。
        Modifier
            .clip(shape)
            .background(palette.primary)
            .edgeStroke(shape = shape, stroke = stroke)
    } else {
        // 未选中态：柔光玻璃 + 云母灰着色，保留高光描边。
        Modifier.pageControlSurface(
            backdrop = backdrop,
            shape = shape,
            material = tintedGlass(
                base = GlassMaterials.puredThinGlass(isDark),
                tint = palette.surfaceContainerHigh,
                alpha = 0.55f,
            ),
            stroke = stroke,
            fallback = Modifier
                .clip(shape)
                .background(palette.surfaceContainerHigh),
        )
    }
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(surfaceModifier)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) palette.onPrimary else palette.onSurface,
            maxLines = 1,
        )
    }
}

/** 在玻璃材质上叠加一层半透明着色（云母/主色），保留原有柔光与高光层。 */
private fun tintedGlass(base: GlassMaterial, tint: Color, alpha: Float): GlassMaterial =
    base.copy(
        blurRadius = 0.dp,
        first = base.first.copy(
            color = tint.copy(alpha = alpha),
            mode = GlassColorBlendMode.SrcOver,
        ),
    )

@Composable
internal fun Modifier.pageControlSurface(
    backdrop: Backdrop?,
    shape: GlassShape,
    material: GlassMaterial,
    stroke: EdgeStroke,
    fallback: Modifier = Modifier,
): Modifier {
    val liquid = LocalLiquidGlassEnabled.current
    val surface = glassPanel(
        backdrop = backdrop,
        shape = shape,
        material = if (liquid) material.copy(blurRadius = 20.dp) else material,
        stroke = stroke.takeIf { backdrop != null },
        shadow = GlassShadows.Float,
        shading = false,
        fallback = fallback,
    )
    return surface.then(
        Modifier.hyperLiquidGlass(
            shape = shape,
            cornerRadius = 20.dp,
            enabled = liquid,
        )
    )
}
