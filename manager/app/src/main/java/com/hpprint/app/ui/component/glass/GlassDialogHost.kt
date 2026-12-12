package com.hpprint.app.ui.component.glass

import androidx.compose.material3.Text as MaterialText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.hpprint.app.ui.component.rememberTintBackdrop
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonDefaults
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.glass.GlassDialogDefaults

/**
 * 统一玻璃对话框：Miuix 0.9.5 原版 [GlassDialog]（柔光玻璃 + 描边 + 阴影 + 官方弹出动效）。
 *
 * Material 界面模式下应用没有提供 MiuixTheme，这里补一层默认 MiuixTheme，
 * 让两套界面风格都能使用同一套玻璃弹窗。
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
    val tintBackdrop = rememberTintBackdrop()
    val glassBackdrop = backdrop ?: tintBackdrop

    val body: @Composable () -> Unit = {
        GlassDialog(
            show = show,
            backdrop = glassBackdrop,
            modifier = modifier,
            title = title,
            summary = summary,
            material = GlassDialogDefaults.material(),
            stroke = GlassDialogDefaults.stroke(),
            onDismissRequest = onDismissRequest,
            onDismissFinished = onDismissFinished,
        ) {
            content()
        }
    }

    // 两套界面主题均由外层提供 MiuixTheme（MaterialHpPrintTheme 也会按明暗补一层），
    // 这里不再包默认浅色 MiuixTheme，避免深色模式被覆盖成浅色玻璃。
    body()
}

/** 玻璃对话框按钮，默认样式与原版 `GlassDialogButton` 一致。 */
@Composable
fun GlassDialogActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    role: GlassDialogButtonRole = GlassDialogButtonRole.Normal,
) {
    GlassDialogButton(
        onClick = onClick,
        modifier = modifier,
        role = role,
        colors = GlassDialogButtonDefaults.buttonColors(role),
        cornerRadius = GlassDialogButtonDefaults.CornerRadius,
        minWidth = GlassDialogButtonDefaults.MinWidth,
        minHeight = GlassDialogButtonDefaults.MinHeight,
        insideMargin = GlassDialogButtonDefaults.InsideMargin,
    ) {
        Text(text = text)
    }
}

/** Material 弹窗内容里偶尔需要 Material 文本（例如 Markdown 之外的纯文本保持原字体）。 */
@Composable
internal fun GlassDialogMaterialText(text: String) {
    MaterialText(text = text)
}
