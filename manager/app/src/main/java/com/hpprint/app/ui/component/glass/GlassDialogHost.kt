package com.hpprint.app.ui.component.glass

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hpprint.app.ui.util.LocalPageBackdrop
import com.hpprint.app.ui.util.rememberEdgeHaptic
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.layout.DialogDefaults
import top.yukonga.miuix.kmp.theme.LocalContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 全局弹窗玻璃采样源（Miuix 模式下由主界面提供，Material 模式为 null）。 */
val LocalGlassDialogBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/** 弹窗按钮节点序号：保证同一弹窗内多个按钮各自独立成节点。 */
private val dialogButtonSeq = java.util.concurrent.atomic.AtomicLong(0)

/**
 * 统一玻璃对话框：直接使用 Miuix 官方 [GlassDialog]，材质、描边、几何与动效全部沿用官方默认值。
 * 传入 `backdrop` 或由 [LocalGlassDialogBackdrop] 提供采样源时呈现官方柔光玻璃效果。
 *
 * 标题与摘要改为在内容槽内自绘（字号、字重、颜色、间距与官方一致），
 * 与正文、按钮一起注册为弹窗运动组的节点，可互相带动、也可被拖动。
 */
@Composable
fun GlassDialogHost(
    show: Boolean,
    onDismissRequest: () -> Unit = {},
    modifier: Modifier = Modifier,
    title: String? = null,
    summary: String? = null,
    backdrop: Backdrop? = null,
    onDismissFinished: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val controller = rememberGlassMotionGroup()
    LaunchedEffect(show) {
        if (!show) controller.reset()
    }
    CompositionLocalProvider(LocalGlassMotionGroup provides controller) {
        GlassDialog(
            show = show,
            backdrop = backdrop ?: LocalPageBackdrop.current ?: LocalGlassDialogBackdrop.current,
            modifier = modifier,
            title = null,
            summary = null,
            onDismissRequest = onDismissRequest,
            onDismissFinished = onDismissFinished,
        ) {
            // 弹窗内容位于独立窗口的组合中，外层 CompositionLocal 不会穿透，需在内部再提供一次
            CompositionLocalProvider(LocalGlassMotionGroup provides controller) {
                if (title != null) {
                    Text(
                        text = title,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                            .glassMotionNode(id = "dialog_title", pressEffect = true),
                        color = DialogDefaults.titleColor(),
                        fontSize = MiuixTheme.textStyles.title4.fontSize,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                    )
                }
                if (summary != null) {
                    Text(
                        text = summary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                            .glassMotionNode(id = "dialog_summary", pressEffect = true),
                        color = DialogDefaults.summaryColor(),
                        fontSize = MiuixTheme.textStyles.body1.fontSize,
                        textAlign = TextAlign.Center,
                    )
                }
                content()
            }
        }
    }
}

/**
 * 官方玻璃对话框按钮 [GlassDialogButton] 的薄封装：
 * 外观、配色、圆角、尺寸与按压态全部使用官方默认值，仅保留点击震动与调用方兼容的参数签名。
 * 按钮自动注册为弹窗运动组节点，可被文字带动，也可拖动并影响其他元素。
 */
@Composable
fun GlassDialogActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    role: GlassDialogButtonRole = GlassDialogButtonRole.Normal,
    enabled: Boolean = true,
) {
    val haptic = rememberEdgeHaptic()
    val nodeId = remember { "dialog_btn_${dialogButtonSeq.incrementAndGet()}" }
    GlassDialogButton(
        onClick = {
            haptic()
            onClick()
        },
        modifier = modifier.glassMotionNode(key = nodeId, pressEffect = true),
        enabled = enabled,
        role = role,
    ) {
        Text(
            text = text,
            color = LocalContentColor.current,
        )
    }
}
