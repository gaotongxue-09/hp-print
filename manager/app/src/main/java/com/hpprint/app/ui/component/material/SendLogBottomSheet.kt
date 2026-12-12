package com.hpprint.app.ui.component.material

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import com.hpprint.app.ui.component.dialog.rememberLoadingDialog
import com.hpprint.app.ui.component.miuix.SendLogDialog

/**
 * Material 界面下的发送日志入口。
 *
 * 与 Miuix 界面保持一致的居中玻璃对话框（用户确认：两套界面共用同款玻璃弹窗），
 * 保留原签名以避免改动调用方。保存成功提示由对话框内部 Toast 承担，
 * 因此这里不再使用 [snackbarHostState]。
 */
@Composable
fun SendLogBottomSheet(
    onDismiss: () -> Unit,
    snackbarHostState: SnackbarHostState,
) {
    val loadingDialog = rememberLoadingDialog()
    SendLogDialog(
        show = true,
        onDismissRequest = onDismiss,
        loadingDialog = loadingDialog,
    )
}
