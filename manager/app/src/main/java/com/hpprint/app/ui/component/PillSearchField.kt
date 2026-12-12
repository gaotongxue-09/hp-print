package com.hpprint.app.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search as MaterialSearch
import androidx.compose.material3.Icon as MaterialIcon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text as MaterialText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.hpprint.app.ui.LocalUiMode
import com.hpprint.app.ui.UiMode
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.Search
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.hpprint.app.ui.util.LocalPageBackdrop

/**
 * 胶囊搜索框：结构与 HyperIsland 的 PageSearchField 一致
 * （44dp 最小高度、16dp 左右内边距、10dp 图标间距、22dp 圆角、IME 搜索键收起键盘）。
 * Material 模式使用 M3 搜索框。
 */
@Composable
fun PillSearchField(
    label: String,
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (LocalUiMode.current == UiMode.Material) {
        MaterialPillSearchField(label, query, onQueryChange, modifier)
        return
    }
    val colors = MiuixTheme.colorScheme
    val textStyle = MiuixTheme.textStyles.body1
    val focusManager = LocalFocusManager.current
    val backdrop = LocalPageBackdrop.current ?: rememberTintBackdrop()
    val surface = Modifier.glassPill(backdrop, cornerRadius = 22.dp)

    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        textStyle = textStyle.copy(color = colors.onSurface),
        cursorBrush = SolidColor(colors.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        decorationBox = { field ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .then(surface)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val hintColor = colors.onSurfaceVariantSummary
                Icon(MiuixIcons.Basic.Search, contentDescription = null, tint = hintColor)
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) Text(label, color = hintColor, style = textStyle)
                    field()
                }
            }
        },
    )
}

@Composable
private fun MaterialPillSearchField(
    label: String,
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = { MaterialText(label) },
        leadingIcon = { MaterialIcon(Icons.Rounded.MaterialSearch, contentDescription = null) },
        singleLine = true,
        shape = RoundedCornerShape(22.dp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
    )
}
