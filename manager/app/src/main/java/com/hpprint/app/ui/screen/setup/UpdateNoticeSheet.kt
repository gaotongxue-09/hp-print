package com.hpprint.app.ui.screen.setup

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.hpprint.app.R
import com.hpprint.app.ui.LocalUiMode
import com.hpprint.app.ui.UiMode
import com.hpprint.app.ui.component.glass.GlassDialogActionButton
import com.hpprint.app.ui.component.material.ExpressiveDialog
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 项目仓库地址：点击蓝字直接跳到 GitHub。 */
private const val GITHUB_REPO_URL = "https://github.com/gaotongxue-09/hp-print"

/** 必须逐字输入的确认句（简/繁/英文界面各自对应文案）。 */
private val CONFIRM_PHRASES = setOf(
    "我已阅读并同意以上条款",
    "我已閱讀並同意以上條款",
    "I have read and agree to the terms above",
)

private val LinkBlue = Color(0xFF1E88E5)

/**
 * 更新后首次启动的条款确认弹窗。
 *
 * 外观与全应用其它弹窗一致（[ExpressiveDialog]：Miuix 走玻璃弹窗、Material 走 M3 AlertDialog），
 * 但刻意做成"不可关闭"：返回键被吞掉、没有关闭按钮；
 * 只有在输入框里逐字输入确认句后，「继续」才可点击。
 *
 * 确认句同时以可点击的方式展示在输入框上方，点一下即复制到剪贴板，
 * 用户长按输入框粘贴即可，避免手动输入整句（中文输入法下容易输错）。
 */
@Composable
fun UpdateNoticeSheet(onAccept: () -> Unit) {
    val miuix = LocalUiMode.current == UiMode.Miuix
    val onSurface = if (miuix) MiuixTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface
    val primary = if (miuix) MiuixTheme.colorScheme.primary else MaterialTheme.colorScheme.primary
    val onPrimary = if (miuix) MiuixTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimary
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val clipboard = remember(context) { context.getSystemService(ClipboardManager::class.java) }

    var input by remember { mutableStateOf("") }
    val accepted = input.trim() in CONFIRM_PHRASES
    val confirmPhrase = stringResource(R.string.hp_update_notice_input_hint)
    val copiedHint = stringResource(R.string.hp_update_notice_copied)
    val copyHint = stringResource(R.string.hp_update_notice_copy_hint)

    // 必须确认后才能继续：返回键不关闭弹窗。
    BackHandler(enabled = true) { }

    // 点空白处（弹窗内正文 / 弹窗外）只收起键盘并让输入框失焦，不关闭弹窗。
    val releaseFocus = { focusManager.clearFocus() }

    ExpressiveDialog(
        onDismissRequest = { releaseFocus() },
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = true),
        title = {
            NoticeText(
                text = stringResource(R.string.hp_update_notice_title),
                color = onSurface,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .imePadding()
                    .pointerInput(Unit) {
                        // 点击正文空白区域：输入框失焦、键盘收起（否则光标会一直留在输入框里）
                        detectTapGestures(onTap = { releaseFocus() })
                    },
            ) {
                Column(
                    modifier = Modifier
                        .heightIn(max = 260.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    NoticeText(
                        text = stringResource(R.string.hp_update_notice_body),
                        color = onSurface.copy(alpha = 0.85f),
                        fontSize = 14.sp,
                    )
                    NoticeText(
                        text = stringResource(R.string.hp_update_notice_star),
                        color = LinkBlue,
                        fontSize = 14.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { runCatching { uriHandler.openUri(GITHUB_REPO_URL) } },
                    )
                    NoticeText(
                        text = stringResource(R.string.hp_update_notice_reminder),
                        color = onSurface.copy(alpha = 0.85f),
                        fontSize = 14.sp,
                    )
                }
                Spacer(Modifier.height(16.dp))
                // 确认句：点一下复制到剪贴板，长按输入框即可粘贴
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(primary.copy(alpha = 0.10f))
                        .clickable {
                            clipboard?.setPrimaryClip(ClipData.newPlainText("", confirmPhrase))
                            Toast.makeText(context, copiedHint, Toast.LENGTH_SHORT).show()
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    NoticeText(
                        text = confirmPhrase,
                        color = primary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.size(8.dp))
                    NoticeText(
                        text = copyHint,
                        color = primary.copy(alpha = 0.75f),
                        fontSize = 12.sp,
                    )
                    Spacer(Modifier.size(4.dp))
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = copyHint,
                        tint = primary.copy(alpha = 0.75f),
                        modifier = Modifier.size(16.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
                BasicTextField(
                    value = input,
                    onValueChange = { input = it },
                    singleLine = true,
                    textStyle = TextStyle(fontSize = 15.sp, color = onSurface),
                    cursorBrush = SolidColor(primary),
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(onSurface.copy(alpha = 0.06f))
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                        ) {
                            if (input.isEmpty()) {
                                NoticeText(
                                    text = confirmPhrase,
                                    color = onSurface.copy(alpha = 0.38f),
                                    fontSize = 15.sp,
                                )
                            }
                            inner()
                        }
                    },
                )
            }
        },
        confirmButton = {
            if (miuix) {
                // 在弹窗内容作用域内读取输入状态，保证按钮随输入实时启停
                val ready = input.trim() in CONFIRM_PHRASES
                GlassDialogActionButton(
                    text = stringResource(R.string.hp_update_notice_continue),
                    onClick = { if (ready) onAccept() },
                    modifier = Modifier.fillMaxWidth(),
                    role = GlassDialogButtonRole.Primary,
                    enabled = ready,
                )
            } else {
                // 用颜色表达「可用/不可用」，不再用 Modifier.alpha：
                // 实测玻璃弹窗里的按钮继承不到父级 alpha，两种状态看起来完全一样。
                val container by animateColorAsState(
                    targetValue = if (accepted) primary else primary.copy(alpha = 0.14f),
                    label = "noticeConfirmContainer",
                )
                val content by animateColorAsState(
                    targetValue = if (accepted) onPrimary else primary.copy(alpha = 0.6f),
                    label = "noticeConfirmContent",
                )
                // 按钮恒可点击，点击时再校验输入：避免状态没刷新时"看起来能点但点不动"。
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(50))
                        .background(container)
                        .clickable { if (input.trim() in CONFIRM_PHRASES) onAccept() }
                        .padding(vertical = 13.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    NoticeText(
                        text = stringResource(R.string.hp_update_notice_continue),
                        color = content,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        },
    )
}

/** 跟随界面风格选择文本组件，避免在 Miuix 模式下拿到 Material 的默认配色。 */
@Composable
private fun NoticeText(
    text: String,
    color: Color,
    fontSize: androidx.compose.ui.unit.TextUnit,
    fontWeight: FontWeight? = null,
    modifier: Modifier = Modifier,
) {
    if (LocalUiMode.current == UiMode.Miuix) {
        MiuixText(text = text, color = color, fontSize = fontSize, fontWeight = fontWeight, modifier = modifier)
    } else {
        Text(text = text, color = color, fontSize = fontSize, fontWeight = fontWeight, modifier = modifier)
    }
}
