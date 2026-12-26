package com.hpprint.app.ui.component.miuix

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.hpprint.app.BuildConfig
import com.hpprint.app.R
import com.hpprint.app.ui.component.dialog.LoadingDialogHandle
import com.hpprint.app.ui.component.glass.GlassDialogActionButton
import com.hpprint.app.ui.component.glass.GlassDialogHost
import com.hpprint.app.ui.component.glass.glassMotionNode
import com.hpprint.app.ui.util.getBugreportFile
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** 无按压高亮的 Indication，用于去掉弹窗行点击时的灰色背景框。 */
private object NoIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = NoIndicationNode()

    override fun hashCode(): Int = "NoIndication".hashCode()

    override fun equals(other: Any?): Boolean = other === this
}

private class NoIndicationNode : Modifier.Node()

/**
 * 发送日志：居中玻璃对话框（两套界面风格共用）。
 */
@Composable
fun SendLogDialog(
    show: Boolean,
    onDismissRequest: () -> Unit,
    loadingDialog: LoadingDialogHandle,
    backdrop: Backdrop? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val logSavedText = stringResource(R.string.log_saved)
    val sendLogText = stringResource(R.string.send_log)
    val exportBugreportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/gzip")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            loadingDialog.show()
            context.contentResolver.openOutputStream(uri)?.use { output ->
                getBugreportFile(context).inputStream().use {
                    it.copyTo(output)
                }
            }
            loadingDialog.hide()
            withContext(Dispatchers.Main) {
                Toast.makeText(context, logSavedText, Toast.LENGTH_SHORT).show()
            }
        }
    }
    GlassDialogHost(
        show = show,
        title = stringResource(R.string.send_log),
        backdrop = backdrop,
        onDismissRequest = onDismissRequest,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 关闭 Miuix 默认按压指示，去掉点击这两行时出现的灰色背景框
            CompositionLocalProvider(LocalIndication provides NoIndication) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    ArrowPreference(
                        modifier = Modifier.glassMotionNode(key = "dialog_pref_save", horizontalOnly = true, pressEffect = false),
                        title = stringResource(id = R.string.save_log),
                        startAction = {
                            Icon(
                                Icons.Rounded.Save,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 12.dp),
                                tint = colorScheme.onSurface,
                            )
                        },
                        onClick = {
                            val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH_mm")
                            val current = LocalDateTime.now().format(formatter)
                            exportBugreportLauncher.launch("HP_Print_bugreport_${current}.txt.gz")
                            onDismissRequest()
                        },
                    )
                    ArrowPreference(
                        modifier = Modifier.glassMotionNode(key = "dialog_pref_send", horizontalOnly = true, pressEffect = false),
                        title = stringResource(id = R.string.send_log),
                        startAction = {
                            Icon(
                                Icons.Rounded.Share,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 12.dp),
                                tint = colorScheme.onSurface,
                            )
                        },
                        onClick = {
                            scope.launch {
                                onDismissRequest()
                                val bugreport = loadingDialog.withLoading {
                                    withContext(Dispatchers.IO) {
                                        getBugreportFile(context)
                                    }
                                }

                                val uri: Uri = FileProvider.getUriForFile(
                                    context,
                                    "${BuildConfig.APPLICATION_ID}.fileprovider",
                                    bugreport,
                                )

                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    setDataAndType(uri, "application/gzip")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }

                                context.startActivity(
                                    Intent.createChooser(shareIntent, sendLogText)
                                )
                            }
                        },
                    )
                }
            }
            GlassDialogActionButton(
                text = stringResource(id = android.R.string.cancel),
                onClick = onDismissRequest,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
            )
        }
    }
}
