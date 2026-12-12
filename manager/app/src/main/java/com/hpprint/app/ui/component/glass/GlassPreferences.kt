package com.hpprint.app.ui.component.glass

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.hpprint.app.ui.component.rememberTintBackdrop
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference

/**
 * 原 `OverlayDropdownPreference` 的玻璃化替代：
 * 背景改为原版柔光玻璃，弹出/收起动画由 [GlassDropdownPreference] 内建的 Miuix 动效驱动。
 *
 * 保持与原组件一致的参数，业务侧只需替换 import。
 */
@Composable
fun OverlayDropdownPreference(
    title: String,
    items: List<String>,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true,
    startAction: (@Composable () -> Unit)? = null,
) {
    GlassDropdownPreference(
        onSelectedIndexChange = onSelectedIndexChange,
        items = items,
        selectedIndex = selectedIndex,
        title = title,
        backdrop = rememberTintBackdrop(),
        modifier = modifier,
        enabled = enabled,
        summary = summary,
        startAction = startAction,
    )
}
