package com.hpprint.app.ui.component.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.hpprint.app.R
import com.hpprint.app.ui.component.glass.GlassDialogActionButton
import com.hpprint.app.ui.component.glass.GlassDialogHost
import com.hpprint.app.ui.component.glass.glassMotionNode
import com.hpprint.app.ui.component.markdown.MarkdownContent
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.theme.MiuixTheme
@Composable
fun LoadingDialogMiuix(
    showDialog: MutableState<Boolean>,
) {
    GlassDialogHost(
        show = showDialog.value,
        onDismissRequest = { },
    ) {
        // Consume the back gesture before the dialog's own handler
        val navEventState = rememberNavigationEventState(NavigationEventInfo.None)
        NavigationBackHandler(
            state = navEventState,
            isBackEnabled = true,
            onBackCompleted = { },
        )
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.CenterStart
        ) {
            Row(
                modifier = Modifier.glassMotionNode(key = "dialog_loading", pressEffect = true),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Start,
            ) {
                InfiniteProgressIndicator(
                    color = MiuixTheme.colorScheme.onBackground
                )
                Text(
                    modifier = Modifier.padding(start = 12.dp),
                    text = stringResource(R.string.processing),
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
fun ConfirmDialogMiuix(
    visuals: ConfirmDialogVisuals,
    confirm: () -> Unit,
    dismiss: () -> Unit,
    showDialog: MutableState<Boolean>
) {
    GlassDialogHost(
        show = showDialog.value,
        title = visuals.title,
        modifier = Modifier.windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top)),
        onDismissRequest = {
            dismiss()
            showDialog.value = false
        },
    ) {
        Layout(
            content = {
                visuals.content?.let { content ->
                    // 长文本/富文本允许纵向滚动，仅横向拖动；纯文本可任意方向拖动
                    val bodyDrag = if (visuals.isMarkdown || visuals.isHtml) {
                        Modifier.glassMotionNode(key = "dialog_body", horizontalOnly = true, pressEffect = false)
                    } else {
                        Modifier.glassMotionNode(key = "dialog_body", pressEffect = true)
                    }
                    Box(Modifier.heightIn(max = 320.dp).then(bodyDrag)) {
                        when {
                            visuals.isMarkdown -> MarkdownContent(content = content, isMarkdown = true)
                            visuals.isHtml -> MarkdownContent(content = content, isMarkdown = false)
                            else -> Text(text = content)
                        }
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(top = 12.dp)
                ) {
                    GlassDialogActionButton(
                        text = visuals.dismiss ?: stringResource(id = android.R.string.cancel),
                        onClick = {
                            dismiss()
                            showDialog.value = false
                        },
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(20.dp))
                    GlassDialogActionButton(
                        text = visuals.confirm ?: stringResource(id = android.R.string.ok),
                        onClick = {
                            confirm()
                            showDialog.value = false
                        },
                        modifier = Modifier.weight(1f),
                        role = GlassDialogButtonRole.Primary,
                    )
                }
            }
        ) { measurables, constraints ->
            if (measurables.size != 2) {
                val button = measurables[0].measure(constraints)
                layout(constraints.maxWidth, button.height) {
                    button.place(0, 0)
                }
            } else {
                val button = measurables[1].measure(constraints)
                val lazyList = measurables[0].measure(constraints.copy(maxHeight = constraints.maxHeight - button.height))
                layout(constraints.maxWidth, lazyList.height + button.height) {
                    lazyList.place(0, 0)
                    button.place(0, lazyList.height)
                }
            }
        }
    }
}
