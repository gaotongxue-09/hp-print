package com.hpprint.app.ui.screen.scan

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.hpprint.app.data.ipp.PrinterScan
import com.hpprint.app.data.ipp.ScanSettingsStore
import com.hpprint.app.data.repository.PrinterRepositoryImpl
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBox
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.ContactPage
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hpprint.app.R
import com.hpprint.app.data.scan.core.BitmapUtil
import com.hpprint.app.data.scan.core.Doc
import com.hpprint.app.data.scan.core.DocDetector
import com.hpprint.app.data.scan.core.DocStore
import com.hpprint.app.data.scan.core.Perspective
import com.hpprint.app.data.scan.core.Quad
import com.hpprint.app.data.scan.core.ScanOutputFormat
import com.hpprint.app.ui.LocalUiMode
import com.hpprint.app.ui.UiMode
import com.hpprint.app.ui.component.glass.GlassPageTopAppBar
import com.hpprint.app.ui.component.material.ExpressiveScaffold
import com.hpprint.app.ui.component.material.SegmentedColumn
import com.hpprint.app.ui.component.material.SegmentedListItem
import com.hpprint.app.ui.component.material.expressiveTopAppBarColors
import com.hpprint.app.ui.navigation3.Navigator
import com.hpprint.app.ui.navigation3.PrintFile
import com.hpprint.app.ui.navigation3.Route
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.utils.overScrollVertical
import com.hpprint.app.ui.util.scrollEndVibration
import com.hpprint.app.ui.theme.LocalEnableBlur
import com.hpprint.app.ui.util.BlurredBar
import com.hpprint.app.ui.util.rememberBlurBackdrop
import androidx.compose.ui.graphics.Color
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.File
import java.io.FileOutputStream
import com.hpprint.app.ui.component.glass.pageNestedScroll
import com.hpprint.app.ui.component.glass.rememberPageScrollBehavior

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanPager(
    navigator: Navigator,
    bottomInnerPadding: Dp,
    isCurrentPage: Boolean = true,
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    // 文档扫描统一走弹窗取景
    var showScanDialog by remember { mutableStateOf(false) }

    // 能力已知且明确没有任何输入源（无平板、无送稿器）时才隐藏「从打印机扫描」与扫描设置。
    val printers by PrinterRepositoryImpl.getInstance().printers.collectAsState()
    val defaultPrinter = printers.firstOrNull { it.isDefault } ?: printers.firstOrNull()
    val scanCaps = defaultPrinter?.caps?.scan
    val showPrinterScan = !(scanCaps?.known == true && !scanCaps.platen && !scanCaps.adf)

    val scanFromPrinter: () -> Unit = {
        val printer = PrinterRepositoryImpl.getInstance().default()
        if (printer == null) {
            Toast.makeText(context, context.getString(R.string.hp_no_printer), Toast.LENGTH_SHORT).show()
        } else {
            coroutineScope.launch {
                Toast.makeText(context, context.getString(R.string.hp_scanning), Toast.LENGTH_SHORT).show()
                val settings = ScanSettingsStore.loadFor(printer.caps.scan)
                Log.d(
                    "HpScan",
                    "从打印机扫描: dpi=${settings.dpi} color=${settings.colorMode} duplex=${settings.duplex} " +
                        "format=${settings.format} capsKnown=${printer.caps.scan.known} " +
                        "adf=${printer.caps.scan.adf} adfDuplex=${printer.caps.scan.adfDuplex}",
                )
                val pages = PrinterScan.scanPages(
                    ip = printer.ip,
                    settings = settings,
                    capsWidth = printer.caps.scan.maxWidth,
                    capsHeight = printer.caps.scan.maxHeight,
                )
                val paths = withContext(Dispatchers.IO) { saveScanPages(context, pages) }
                if (paths.isNotEmpty()) {
                    // 一次扫描可能出多页（送稿器），统一进扫描结果页翻页查看/保存/打印
                    navigator.push(Route.ScanResult(paths))
                } else {
                    Toast.makeText(context, context.getString(R.string.hp_scan_failed), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // 相册选图与手机相机扫描共用同一条链路：检测四角 → 透视校正 → 存进文档 → 打开多页编辑器
    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val docId = withContext(Dispatchers.IO) {
                    runCatching {
                        val store = DocStore.get(context)
                        val src = BitmapUtil.decodeUri(context, uri) ?: return@runCatching null
                        val quad = DocDetector.detect(src)
                        val warped = Perspective.warpBitmap(
                            src,
                            quad ?: Quad.insetRect(src.width.toFloat(), src.height.toFloat()),
                        )
                        val doc = store.createDoc(type = Doc.TYPE_PHOTO)
                        val page = store.addPage(doc, warped)
                        if (warped !== src) src.recycle()
                        runCatching { if (!warped.isRecycled) warped.recycle() }
                        if (page == null) {
                            store.deleteDoc(doc)
                            null
                        } else {
                            doc.id
                        }
                    }.getOrNull()
                }
                if (docId == null) {
                    Toast.makeText(context, context.getString(R.string.hp_scan_failed), Toast.LENGTH_SHORT).show()
                } else {
                    navigator.push(Route.ScanDoc(docId))
                }
            }
        }
    }



    val onNewDoc = { showScanDialog = true }
    val onOpenHistory = { navigator.push(Route.ScanHistory) }
    val onIdPhoto = { navigator.push(Route.IdPhoto) }
    val onCertScan = { navigator.push(Route.CertScan) }

    when (LocalUiMode.current) {
        UiMode.Miuix -> ScanMiuix(
            bottomInnerPadding = bottomInnerPadding,
            showPrinterScan = showPrinterScan,
            onGallery = { galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            onScanFromPrinter = scanFromPrinter,
            onNewDoc = onNewDoc,
            onOpenHistory = onOpenHistory,
            onIdPhoto = onIdPhoto,
            onCertScan = onCertScan,
        )

        UiMode.Material -> ScanMaterial(
            bottomInnerPadding = bottomInnerPadding,
            showPrinterScan = showPrinterScan,
            onGallery = { galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            onScanFromPrinter = scanFromPrinter,
            onNewDoc = onNewDoc,
            onOpenHistory = onOpenHistory,
            onIdPhoto = onIdPhoto,
            onCertScan = onCertScan,
        )
    }

    if (showScanDialog) {
        ScanCaptureDialog(
            onDismiss = { showScanDialog = false },
            onOpenDoc = { id ->
                showScanDialog = false
                navigator.push(Route.ScanDoc(id))
            },
        )
    }
}

/**
 * 把一次扫描得到的多页落成临时文件，返回扫描结果页要展示的路径。
 *
 * 输出格式为 PDF 时把全部页合成**一份** PDF（送稿器扫多页文档的正常预期）；
 * 输出 JPEG 时逐页落盘，文件名带页序号避免毫秒级时间戳重复。
 */
private fun saveScanPages(context: android.content.Context, pages: List<ByteArray>): List<String> {
    if (pages.isEmpty()) return emptyList()
    val dir = File(context.cacheDir, "scans")
    dir.mkdirs()
    val wantPdf = ScanSettingsStore.load().format == ScanOutputFormat.PDF
    val stamp = "${System.currentTimeMillis()}-${pages.size}"
    return runCatching {
        if (wantPdf) {
            val out = ScanOutputFormat.toPdf(pages) ?: return emptyList()
            val f = File(dir, "scan-$stamp.pdf")
            FileOutputStream(f).use { it.write(out) }
            listOf(f.absolutePath)
        } else {
            pages.mapIndexedNotNull { index, bytes ->
                // 源已是 JPEG：补写 EOI 后直接落盘，避免全尺寸解码再编码（更快、更清晰）。
                val fixed = ScanOutputFormat.repairJpeg(bytes)
                val out = if (ScanOutputFormat.isJpeg(fixed)) fixed else (ScanOutputFormat.toJpeg(fixed) ?: return@mapIndexedNotNull null)
                val f = File(dir, "scan-$stamp-${index + 1}.jpg")
                FileOutputStream(f).use { it.write(out) }
                f.absolutePath
            }
        }
    }.getOrDefault(emptyList())
}

@Composable
private fun ScanMiuix(
    bottomInnerPadding: Dp,
    showPrinterScan: Boolean,
    onGallery: () -> Unit,
    onScanFromPrinter: () -> Unit,
    onNewDoc: () -> Unit,
    onOpenHistory: () -> Unit,
    onIdPhoto: () -> Unit,
    onCertScan: () -> Unit,
) {
    val scrollBehavior = rememberPageScrollBehavior()
    val enableBlur = LocalEnableBlur.current
    val backdrop = rememberBlurBackdrop(enableBlur)
    Scaffold(
        topBar = {
            GlassPageTopAppBar(
                title = stringResource(R.string.hp_scan_title),
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
            )
        },
        popupHost = { },
        contentWindowInsets = WindowInsets.systemBars.add(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)
                .fillMaxSize()
                .scrollEndVibration()
                .overScrollVertical()
                .pageNestedScroll(scrollBehavior)
                .padding(horizontal = 12.dp),
            contentPadding = innerPadding,
            overscrollEffect = null,
        ) {
            item {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(top = 12.dp),
                ) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        ArrowPreference(
                            title = stringResource(R.string.hp_scan_from_gallery),
                            summary = stringResource(R.string.hp_photos_hint),
                            startAction = { Icon(Icons.Rounded.PhotoLibrary, stringResource(R.string.hp_scan_from_gallery), modifier = Modifier.padding(end = 12.dp), tint = MiuixTheme.colorScheme.onBackground) },
                            onClick = onGallery,
                        )
                        if (showPrinterScan) {
                            ArrowPreference(
                                title = stringResource(R.string.hp_scan_from_printer),
                                summary = stringResource(R.string.hp_scan_from_printer_hint),
                                startAction = { Icon(Icons.Rounded.DocumentScanner, stringResource(R.string.hp_scan_from_printer), modifier = Modifier.padding(end = 12.dp), tint = MiuixTheme.colorScheme.onBackground) },
                                onClick = onScanFromPrinter,
                            )
                        }
                    }

                    Card(modifier = Modifier.fillMaxWidth()) {
                        ArrowPreference(
                            title = stringResource(R.string.hp_scan_multi_title),
                            summary = stringResource(R.string.hp_scan_multi_hint),
                            startAction = { Icon(Icons.Rounded.DocumentScanner, stringResource(R.string.hp_scan_multi_title), modifier = Modifier.padding(end = 12.dp), tint = MiuixTheme.colorScheme.onBackground) },
                            onClick = onNewDoc,
                        )
                    }

                    Card(modifier = Modifier.fillMaxWidth()) {
                        ArrowPreference(
                            title = stringResource(R.string.hp_scan_history),
                            summary = stringResource(R.string.hp_scan_history_hint),
                            startAction = { Icon(Icons.Rounded.History, stringResource(R.string.hp_scan_history), modifier = Modifier.padding(end = 12.dp), tint = MiuixTheme.colorScheme.onBackground) },
                            onClick = onOpenHistory,
                        )
                    }

                    Card(modifier = Modifier.fillMaxWidth()) {
                        ArrowPreference(
                            title = stringResource(R.string.hp_id_photo),
                            summary = stringResource(R.string.hp_id_photo_hint),
                            startAction = { Icon(Icons.Rounded.AccountBox, stringResource(R.string.hp_id_photo), modifier = Modifier.padding(end = 12.dp), tint = MiuixTheme.colorScheme.onBackground) },
                            onClick = onIdPhoto,
                        )
                        ArrowPreference(
                            title = stringResource(R.string.hp_cert_scan_title),
                            summary = stringResource(R.string.hp_cert_scan_hint),
                            startAction = { Icon(Icons.Rounded.Badge, stringResource(R.string.hp_cert_scan_title), modifier = Modifier.padding(end = 12.dp), tint = MiuixTheme.colorScheme.onBackground) },
                            onClick = onCertScan,
                        )
                    }

                    Spacer(Modifier.height(bottomInnerPadding))
                }
            }
        }
    }
}

@Composable
private fun ScanMaterial(
    bottomInnerPadding: Dp,
    showPrinterScan: Boolean,
    onGallery: () -> Unit,
    onScanFromPrinter: () -> Unit,
    onNewDoc: () -> Unit,
    onOpenHistory: () -> Unit,
    onIdPhoto: () -> Unit,
    onCertScan: () -> Unit,
) {
    val scrollBehavior = rememberPageScrollBehavior()
    val backdrop = rememberLayerBackdrop()
    ExpressiveScaffold(
        topBar = {
            GlassPageTopAppBar(
                title = stringResource(R.string.hp_scan_title),
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
            )
        },
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .layerBackdrop(backdrop)
                .padding(innerPadding)
                .pageNestedScroll(scrollBehavior)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            SegmentedColumn(modifier = Modifier.fillMaxWidth()) {
                item {
                    SegmentedListItem(
                        onClick = onGallery,
                        headlineContent = { Text(stringResource(R.string.hp_scan_from_gallery)) },
                        supportingContent = { Text(stringResource(R.string.hp_photos_hint)) },
                        leadingContent = { Icon(Icons.Rounded.PhotoLibrary, stringResource(R.string.hp_scan_from_gallery)) },
                    )
                }
                if (showPrinterScan) {
                    item {
                        SegmentedListItem(
                            onClick = onScanFromPrinter,
                            headlineContent = { Text(stringResource(R.string.hp_scan_from_printer)) },
                            supportingContent = { Text(stringResource(R.string.hp_scan_from_printer_hint)) },
                            leadingContent = { Icon(Icons.Rounded.DocumentScanner, stringResource(R.string.hp_scan_from_printer)) },
                        )
                    }
                }
            }

            SegmentedColumn(modifier = Modifier.fillMaxWidth(), title = stringResource(R.string.hp_scan_multi_title)) {
                item {
                    SegmentedListItem(
                        onClick = onNewDoc,
                        headlineContent = { Text(stringResource(R.string.hp_scan_multi_title)) },
                        supportingContent = { Text(stringResource(R.string.hp_scan_multi_hint)) },
                        leadingContent = { Icon(Icons.Rounded.DocumentScanner, stringResource(R.string.hp_scan_multi_title)) },
                    )
                }
            }

            SegmentedColumn(modifier = Modifier.fillMaxWidth()) {
                item {
                    SegmentedListItem(
                        onClick = onOpenHistory,
                        headlineContent = { Text(stringResource(R.string.hp_scan_history)) },
                        supportingContent = { Text(stringResource(R.string.hp_scan_history_hint)) },
                        leadingContent = { Icon(Icons.Rounded.History, stringResource(R.string.hp_scan_history)) },
                    )
                }
            }

            SegmentedColumn(modifier = Modifier.fillMaxWidth()) {
                item {
                    SegmentedListItem(
                        onClick = onIdPhoto,
                        headlineContent = { Text(stringResource(R.string.hp_id_photo)) },
                        supportingContent = { Text(stringResource(R.string.hp_id_photo_hint)) },
                        leadingContent = { Icon(Icons.Rounded.AccountBox, stringResource(R.string.hp_id_photo)) },
                    )
                }
                item {
                    SegmentedListItem(
                        onClick = onCertScan,
                        headlineContent = { Text(stringResource(R.string.hp_cert_scan_title)) },
                        supportingContent = { Text(stringResource(R.string.hp_cert_scan_hint)) },
                        leadingContent = { Icon(Icons.Rounded.Badge, stringResource(R.string.hp_cert_scan_title)) },
                    )
                }
            }

            Spacer(
                Modifier.height(
                    bottomInnerPadding + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
                ),
            )
        }
    }
}
