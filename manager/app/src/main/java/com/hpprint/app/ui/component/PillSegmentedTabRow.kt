package com.hpprint.app.ui.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text as MaterialText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.hpprint.app.ui.LocalUiMode
import com.hpprint.app.ui.UiMode
import top.yukonga.miuix.kmp.glass.GlassSegmentedTabRow
import top.yukonga.miuix.kmp.glass.GlassSegmentedTabRowDefaults
import com.hpprint.app.ui.util.LocalPageBackdrop

/**
 * 胶囊分段选择：Miuix 使用原版 [GlassSegmentedTabRow]（柔光玻璃 + 描边 + 阴影），
 * Material 模式使用 M3 分段按钮。
 */
@Composable
fun PillSegmentedTabRow(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (tabs.isEmpty()) return
    val index = selectedIndex.coerceIn(0, tabs.lastIndex)
    if (LocalUiMode.current == UiMode.Material) {
        MaterialSegmentedTabRow(tabs, index, onSelect, modifier)
        return
    }
    val backdrop = LocalPageBackdrop.current ?: rememberTintBackdrop()

    val trackModifier = modifier.pageControlSurface(
        backdrop = backdrop,
        shape = GlassSegmentedTabRowDefaults.shape(),
        material = GlassSegmentedTabRowDefaults.material(),
        stroke = GlassSegmentedTabRowDefaults.stroke(),
    )

    GlassSegmentedTabRow(
        tabs = tabs,
        selectedIndex = index,
        onSelect = onSelect,
        backdrop = backdrop,
        modifier = trackModifier,
        surfaceAlpha = 0f,
        shadow = null,
        trackColor = Color.Transparent,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MaterialSegmentedTabRow(
    tabs: List<String>,
    index: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    SingleChoiceSegmentedButtonRow(modifier = modifier.fillMaxWidth()) {
        tabs.forEachIndexed { i, label ->
            SegmentedButton(
                selected = i == index,
                onClick = { onSelect(i) },
                shape = SegmentedButtonDefaults.itemShape(index = i, count = tabs.size),
            ) {
                MaterialText(label)
            }
        }
    }
}
