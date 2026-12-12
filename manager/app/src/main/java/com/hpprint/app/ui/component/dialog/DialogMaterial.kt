package com.hpprint.app.ui.component.dialog

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.hpprint.app.ui.component.markdown.MarkdownContent

/**
 * Material 模式的加载弹窗：原生 M3 [LoadingIndicator]，不显示任何按钮。
 */
@Composable
fun LoadingDialogMaterial(
    showDialog: MutableState<Boolean>,
) {
    if (!showDialog.value) return
    Dialog(
        onDismissRequest = { },
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
        ) {
            Box(
                modifier = Modifier.padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                LoadingIndicator()
            }
        }
    }
}

/**
 * Material 模式的确认弹窗：原生 M3 [AlertDialog]。
 */
@Composable
fun ConfirmDialogMaterial(
    visuals: ConfirmDialogVisuals,
    confirm: () -> Unit,
    dismiss: () -> Unit,
    showDialog: MutableState<Boolean>
) {
    if (!showDialog.value) return
    AlertDialog(
        onDismissRequest = {
            dismiss()
            showDialog.value = false
        },
        title = { Text(visuals.title) },
        text = visuals.content?.let { content ->
            {
                Box(Modifier.heightIn(max = 320.dp)) {
                    when {
                        visuals.isMarkdown -> MarkdownContent(content = content, isMarkdown = true)
                        visuals.isHtml -> MarkdownContent(content = content, isMarkdown = false)
                        else -> Text(text = content)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    confirm()
                    showDialog.value = false
                },
            ) {
                Text(visuals.confirm ?: stringResource(id = android.R.string.ok))
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    dismiss()
                    showDialog.value = false
                },
            ) {
                Text(visuals.dismiss ?: stringResource(id = android.R.string.cancel))
            }
        },
    )
}
