package com.hpprint.app.ui.screen.scan

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hpprint.app.R
import com.hpprint.app.data.scan.core.BitmapUtil
import com.hpprint.app.ui.navigation3.LocalNavigator
import com.hpprint.app.ui.navigation3.PrintFile
import com.hpprint.app.ui.navigation3.Route
import com.hpprint.app.ui.util.DocumentRectify
import com.hpprint.app.ui.util.ScanSaver
import com.hpprint.app.ui.util.rememberEdgeHaptic
import com.hpprint.app.ui.viewmodel.ScanViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 参考 MIUI 媒体编辑器的强调色。 */
private val ScanAccent = Color(0xFFF2C24E)
private val ScanAccentContent = Color(0xFF1A1A1A)

private fun scanTimestampName(): String =
    "扫描_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())

/** 判断扫描结果是否为 PDF（打印机扫描可配置输出 PDF）。 */
private fun isPdfSource(context: android.content.Context, source: String): Boolean {
    if (source.endsWith(".pdf", ignoreCase = true)) return true
    if (!source.startsWith("content://")) return false
    val mime = runCatching { context.contentResolver.getType(Uri.parse(source)) }.getOrNull()
    return mime == "application/pdf"
}

/** 渲染 PDF 首页作为预览图（扫描配置为 PDF 时使用）。 */
private fun loadPdfFirstPage(context: android.content.Context, source: String): Bitmap? = runCatching {
    val bytes = if (source.startsWith("content://")) {
        context.contentResolver.openInputStream(Uri.parse(source))?.use { it.readBytes() }
    } else {
        java.io.File(source).readBytes()
    } ?: return@runCatching null
    val temp = java.io.File.createTempFile("scan_preview", ".pdf", context.cacheDir)
    try {
        temp.writeBytes(bytes)
        android.os.ParcelFileDescriptor.open(temp, android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            android.graphics.pdf.PdfRenderer(pfd).use { renderer ->
                if (renderer.pageCount <= 0) return@runCatching null
                val page = renderer.openPage(0)
                val scale = (1600f / page.width.coerceAtLeast(1)).coerceAtMost(1f)
                val w = (page.width * scale).toInt().coerceAtLeast(1)
                val h = (page.height * scale).toInt().coerceAtLeast(1)
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                bmp.eraseColor(android.graphics.Color.WHITE)
                page.render(bmp, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                page.close()
                bmp
            }
        }
    } finally {
        runCatching { temp.delete() }
    }
}.getOrNull()

@Composable
fun ScanPreviewScreen(imageUri: String, autoRectify: Boolean = true) {
    val viewModel = viewModel<ScanViewModel>()
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    val isPdf = remember(imageUri) { isPdfSource(context, imageUri) }

    val bitmap = remember(imageUri) {
        runCatching {
            if (isPdf) {
                loadPdfFirstPage(context, imageUri)
            } else if (imageUri.startsWith("content://")) {
                context.contentResolver.openInputStream(Uri.parse(imageUri))?.use { BitmapFactory.decodeStream(it) }
            } else {
                BitmapFactory.decodeFile(imageUri)
            }
        }.getOrNull()
    }

    // 对齐 HP PageLift：自动检测文档四角并透视校正；检测失败/无清晰边界时保留原图。
    // 打印机扫描件（autoRectify=false）与 PDF 页面本身已是平整文档，直接展示原图。
    val displayBitmap by produceState<Bitmap?>(initialValue = bitmap, bitmap) {
        value = bitmap
        if (isPdf || !autoRectify) return@produceState
        val src = bitmap ?: return@produceState
        val corrected = withContext(Dispatchers.Default) {
            runCatching {
                DocumentRectify.detectCorners(src)?.let { corners -> DocumentRectify.rectify(src, corners) }
            }.getOrNull()
        }
        if (corrected != null) value = corrected
    }

    // 旋转只在显示层生效：源图保持不变，再点一次即可转回。
    var rotation by remember(imageUri) { mutableIntStateOf(0) }
    val rotatedBitmap = remember(displayBitmap) {
        displayBitmap?.let { runCatching { BitmapUtil.rotate(it, 180f) }.getOrNull() }
    }
    val shown = if (rotation == 180) rotatedBitmap ?: displayBitmap else displayBitmap

    val scanName = remember { scanTimestampName() }
    val canAct = displayBitmap != null || isPdf

    val onSave = {
        if (isPdf) {
            val saved = ScanSaver.savePdf(context, imageUri, "$scanName.pdf") ?: imageUri
            viewModel.save(scanName, saved)
            navigator.pop()
        } else {
            val bmp = shown
            if (bmp != null) {
                val saved = ScanSaver.saveBitmap(context, bmp, "$scanName.jpg") ?: imageUri
                viewModel.save(scanName, saved)
                navigator.pop()
            }
        }
    }
    val onBack = { navigator.pop() }
    val onPrint = {
        val target = shown
        if (!isPdf && rotation == 180 && target != null) {
            // 旋转后的内容需要先落盘，打印链路才能拿到与预览一致的图片。
            val dir = File(context.cacheDir, "print").apply { mkdirs() }
            val file = File(dir, "scan_${System.currentTimeMillis()}.jpg")
            val uri = if (BitmapUtil.saveJpeg(target, file)) file.absolutePath else imageUri
            navigator.push(
                Route.PrintSetup(
                    files = listOf(PrintFile(kind = "IMAGE", sourceUri = uri, title = scanName)),
                    webUrl = "",
                ),
            )
        } else {
            navigator.push(
                Route.PrintSetup(
                    files = listOf(
                        PrintFile(
                            kind = if (isPdf) "PDF" else "IMAGE",
                            sourceUri = imageUri,
                            title = scanName,
                        ),
                    ),
                    webUrl = "",
                ),
            )
        }
    }
    val onRotate = { rotation = if (rotation == 180) 0 else 180 }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            ),
    ) {
        ScanTopBar(
            canAct = canAct,
            onBack = onBack,
            onSave = onSave,
            onPrint = onPrint,
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            val bmp = shown
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = stringResource(R.string.hp_scan_open_failed),
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                )
            }
        }
        if (!isPdf && shown != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RotateTile(active = rotation == 180, onClick = onRotate)
            }
        }
        Spacer(
            Modifier.height(
                WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp,
            ),
        )
    }
}

@Composable
private fun ScanTopBar(
    canAct: Boolean,
    onBack: () -> Unit,
    onSave: () -> Unit,
    onPrint: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.Rounded.Close, contentDescription = null)
        }
        Spacer(Modifier.weight(1f))
        TextButton(onClick = onSave, enabled = canAct) {
            Text(
                text = stringResource(R.string.hp_save),
                fontWeight = FontWeight.Medium,
            )
        }
        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(Icons.Rounded.MoreVert, contentDescription = null)
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.hp_print_button)) },
                    enabled = canAct,
                    onClick = {
                        menuOpen = false
                        onPrint()
                    },
                )
            }
        }
    }
}

@Composable
private fun RotateTile(active: Boolean, onClick: () -> Unit) {
    val haptic = rememberEdgeHaptic()
    val contentColor = if (active) ScanAccentContent else MaterialTheme.colorScheme.onBackground
    Column(
        modifier = Modifier
            .size(84.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(
                if (active) ScanAccent else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.06f),
            )
            .clickable {
                haptic()
                onClick()
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Outlined.RotateRight,
            contentDescription = null,
            tint = contentColor,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.hp_scan_rotate_180),
            fontSize = 12.sp,
            color = contentColor,
        )
    }
}
