package com.hpprint.app.ui.screen.scan

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.captionBar
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.animation.EnterTransition
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import com.hpprint.app.R
import com.hpprint.app.data.scan.core.BitmapUtil
import com.hpprint.app.data.scan.core.DocStore
import com.hpprint.app.data.scan.core.Exporter
import com.hpprint.app.data.scan.core.Filters
import com.hpprint.app.data.scan.core.Page
import com.hpprint.app.data.scan.core.Perspective
import com.hpprint.app.data.scan.core.Quad
import com.hpprint.app.ui.LocalUiMode
import com.hpprint.app.ui.UiMode
import com.hpprint.app.ui.component.material.ExpressiveDialog
import com.hpprint.app.ui.component.material.ExpressiveScaffold
import com.hpprint.app.ui.component.material.TopBarBackButton
import com.hpprint.app.ui.component.material.expressiveTopAppBarColors
import com.hpprint.app.ui.navigation3.LocalNavigator
import com.hpprint.app.ui.navigation3.PrintFile
import com.hpprint.app.ui.navigation3.Route
import com.hpprint.app.ui.theme.LocalEnableBlur
import com.hpprint.app.ui.theme.isInDarkTheme
import com.hpprint.app.ui.util.BlurredBar
import com.hpprint.app.ui.util.rememberBlurBackdrop
import com.hpprint.app.ui.util.rememberEdgeHaptic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.DropdownDefaults
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.popup.OverlayDropdownPopup
import com.hpprint.app.ui.component.glass.GlassPageIconButton
import com.hpprint.app.ui.component.glass.GlassPageTopAppBar
import com.hpprint.app.ui.component.glass.GlassDialogHost
import com.hpprint.app.ui.component.rememberTintBackdrop
import top.yukonga.miuix.kmp.glass.GlassDropdownPopup
import top.yukonga.miuix.kmp.glass.GlassPopupDefaults
import top.yukonga.miuix.kmp.glass.GlassPopupItem
import top.yukonga.miuix.kmp.utils.MiuixPopupUtils.Companion.PopupLayout
import java.io.File

private class PageCrop(val bitmap: Bitmap, val index: Int)

/** MIUI 媒体编辑器风格强调色。 */
private val ScanYellow = Color(0xFFFABB06)
private val ScanYellowContent = Color(0xFF1A1A1A)

/** 工具条二级面板。 */
private enum class ScanToolPanel { None, Rotate, Filter }

/** 多页扫描文档：逐页预览、滤镜、旋转、裁切、删除，导出/打印/OCR。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanDocScreen(docId: String) {
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { DocStore.get(context) }
    val doc = remember(docId) { store.findDoc(docId) }

    if (doc == null) {
        LaunchedEffect(Unit) { navigator.pop() }
        return
    }

    var version by remember { mutableIntStateOf(0) }
    var index by remember { mutableIntStateOf(0) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    var crop by remember { mutableStateOf<PageCrop?>(null) }
    var showExport by remember { mutableStateOf(false) }
    var panel by remember { mutableStateOf(ScanToolPanel.None) }
    var exportMounted by remember { mutableStateOf(false) }
    LaunchedEffect(showExport) {
        if (showExport) {
            exportMounted = true
        } else {
            kotlinx.coroutines.delay(220)
            exportMounted = false
        }
    }
    // 导出弹层锚点：只取「导出」按钮自身，菜单从按钮左上角向上展开，不遮挡操作图标
    var exportButtonBounds by remember { mutableStateOf(Rect.Zero) }
    val exportAnchorBounds = remember(exportButtonBounds) {
        if (exportButtonBounds.isEmpty) {
            Rect.Zero
        } else {
            Rect(
                left = exportButtonBounds.left,
                top = exportButtonBounds.top,
                right = exportButtonBounds.right,
                bottom = exportButtonBounds.top,
            )
        }
    }
    var askDelete by remember { mutableStateOf(false) }
    var cropViewRef by remember { mutableStateOf<QuadCropView?>(null) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { version++ }

    val pageCount = doc.pages.size
    // 快照：doc.pages 是普通 MutableList，直接交给 LazyRow 时删除页会让布局仍按旧索引导航而越界闪退
    val pagesSnapshot = doc.pages.toList()

    LaunchedEffect(index, version) {
        val count = doc.pages.size
        if (count == 0) {
            preview = null
            return@LaunchedEffect
        }
        if (index !in 0 until count) {
            // 删除页后先修正索引，避免后续按越界索引读取页面导致崩溃
            index = index.coerceIn(0, count - 1)
            return@LaunchedEffect
        }
        val page = doc.pages.getOrNull(index) ?: return@LaunchedEffect
        preview = withContext(Dispatchers.IO) { loadFiltered(page, 1500) }
    }

    fun reload() {
        version++
    }

    fun setFilter(filter: Int) {
        val page = doc.pages.getOrNull(index) ?: return
        page.filter = filter
        store.persist()
        reload()
    }

    fun rotatePage(degrees: Float) {
        val page = doc.pages.getOrNull(index) ?: return
        busy = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                val src = BitmapUtil.decodeFile(page.file.path, 2600) ?: return@withContext false
                val out = BitmapUtil.rotate(src, degrees)
                if (out !== src) src.recycle()
                val saved = BitmapUtil.saveJpeg(out, page.file)
                out.recycle()
                saved
            }
            busy = false
            if (ok) reload()
        }
    }

    fun openCrop() {
        val page = doc.pages.getOrNull(index) ?: return
        busy = true
        scope.launch {
            val bmp = withContext(Dispatchers.IO) { BitmapUtil.decodeFile(page.file.path, 2600) }
            busy = false
            if (bmp != null) crop = PageCrop(bmp, index)
        }
    }

    fun deletePage() {
        if (pageCount <= 1) {
            askDelete = true
            return
        }
        val safe = index.coerceIn(0, doc.pages.size - 1)
        store.removePage(doc, safe)
        index = (safe - 1).coerceAtLeast(0)
        reload()
    }

    fun export(pdf: Boolean) {
        showExport = false
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                val bitmaps = doc.pages.mapNotNull { p -> loadFiltered(p, 2200) }
                if (bitmaps.isEmpty()) return@withContext null
                val out: String? = if (pdf) {
                    Exporter.savePdfToDownloads(context, bitmaps, doc.name)
                } else {
                    val n = Exporter.saveImagesToGallery(context, bitmaps, "HPPrint")
                    if (n > 0) "images:$n" else null
                }
                bitmaps.forEach { it.recycle() }
                out
            }
            busy = false
            when {
                result == null -> Toast.makeText(context, context.getString(R.string.hp_scan_export_failed), Toast.LENGTH_SHORT).show()
                result.startsWith("images:") -> {
                    val n = result.substringAfter(':').toIntOrNull() ?: 0
                    Toast.makeText(context, context.getString(R.string.hp_scan_export_images_ok, n), Toast.LENGTH_SHORT).show()
                }
                else -> Toast.makeText(context, context.getString(R.string.hp_scan_export_ok, result), Toast.LENGTH_LONG).show()
            }
        }
    }

    fun printDoc() {        showExport = false
        busy = true
        scope.launch {
            val path = withContext(Dispatchers.IO) {
                val bitmaps = doc.pages.mapNotNull { loadFiltered(it, 2200) }
                if (bitmaps.isEmpty()) return@withContext null
                val dir = File(context.cacheDir, "print")
                dir.mkdirs()
                val out = File(dir, "doc_${doc.id}.pdf")
                val ok = Exporter.exportPdf(bitmaps, out)
                bitmaps.forEach { it.recycle() }
                if (ok) out.absolutePath else null
            }
            busy = false
            if (path == null) {
                Toast.makeText(context, context.getString(R.string.hp_scan_export_failed), Toast.LENGTH_SHORT).show()
            } else {
                navigator.push(Route.PrintSetup(files = listOf(PrintFile("PDF", path, doc.name))))
            }
        }
    }

    if (crop != null) {
        val target = crop!!
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .padding(top = WindowInsets.systemBars.asPaddingValues().calculateTopPadding()),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DarkIconButton(Icons.Rounded.ArrowBack) {
                    crop = null
                }
                Text(
                    text = stringResource(R.string.hp_scan_crop_page),
                    color = Color.White,
                    fontSize = 17.sp,
                    modifier = Modifier.weight(1f).padding(start = 12.dp),
                )
                Capsule(stringResource(R.string.hp_scan_rotate), dark = true) { cropViewRef?.rotate90() }
                Spacer(Modifier.width(8.dp))
                Capsule(stringResource(R.string.hp_scan_reset), dark = true) { cropViewRef?.resetQuad() }
                Spacer(Modifier.width(8.dp))
                Capsule(stringResource(R.string.hp_scan_confirm), dark = false) {
                    val quad = cropViewRef?.getQuad()
                    if (quad != null) {
                        busy = true
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                val warped = Perspective.warpBitmap(target.bitmap, quad, 2600)
                                store.replacePage(doc, target.index, warped)
                                if (warped !== target.bitmap) warped.recycle()
                            }
                            crop = null
                            busy = false
                            reload()
                        }
                    }
                }
            }
            AndroidView(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                factory = { ctx ->
                    QuadCropView(ctx).also { v ->
                        v.setImage(target.bitmap, null)
                        cropViewRef = v
                    }
                },
            )
            Spacer(Modifier.height(WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 12.dp))
        }
        return
    }

    val content: @Composable (PaddingValues) -> Unit = { innerPadding ->
        val uiMode = LocalUiMode.current
        val surface = if (uiMode == UiMode.Miuix) MiuixTheme.colorScheme.surface
        else MaterialTheme.colorScheme.surface
        val canvasBg = if (isInDarkTheme()) Color(0xFF1B1C1E) else Color(0xFFF1F2F4)
        val outline = if (uiMode == UiMode.Miuix) MiuixTheme.colorScheme.outline
        else MaterialTheme.colorScheme.outlineVariant
        val currentFilter = doc.pages.getOrNull(index)?.filter ?: Filters.ORIGINAL

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(surface),
        ) {
            // 预览画布：浅色底 + 白色纸张，对齐小米媒体编辑器
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(canvasBg),
                contentAlignment = Alignment.Center,
            ) {
                val p = preview
                if (p != null && !p.isRecycled) {
                    Image(
                        bitmap = p.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().padding(12.dp),
                    )
                }
                if (pageCount > 0) {
                    Text(
                        text = "${index + 1} / $pageCount",
                        color = ScanYellowContent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(12.dp)
                            .background(Color.White.copy(alpha = 0.92f), RoundedCornerShape(50))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            // 页面缩略图
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(pagesSnapshot, key = { _, page -> page.file.path }) { i, page ->
                    PageThumb(
                        page = page,
                        index = i,
                        selected = i == index,
                        version = version,
                        onClick = { index = i },
                    )
                }
                item {
                    Box(
                        modifier = Modifier
                            .size(width = 56.dp, height = 74.dp)
                            .border(1.dp, outline, RoundedCornerShape(8.dp))
                            .clickable { navigator.push(Route.ScanCamera(doc.id)) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.hp_scan_add_page))
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // 二级面板：旋转 / 滤镜
            when (panel) {
                ScanToolPanel.Rotate -> Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ScanChip(stringResource(R.string.hp_scan_rotate_90), selected = false) {
                        panel = ScanToolPanel.None
                        rotatePage(90f)
                    }
                    ScanChip(stringResource(R.string.hp_scan_rotate_180), selected = false) {
                        panel = ScanToolPanel.None
                        rotatePage(180f)
                    }
                }

                ScanToolPanel.Filter -> Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Filters.all.forEach { f ->
                        FilterPill(
                            text = stringResource(filterLabel(f)),
                            selected = currentFilter == f,
                            onClick = { setFilter(f) },
                        )
                    }
                }

                ScanToolPanel.None -> Unit
            }

            // 底部工具条
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ScanToolItem(
                    icon = Icons.Outlined.Crop,
                    label = stringResource(R.string.hp_scan_crop_page),
                ) {
                    panel = ScanToolPanel.None
                    openCrop()
                }
                ScanToolItem(
                    icon = Icons.Outlined.RotateRight,
                    label = stringResource(R.string.hp_scan_rotate),
                    active = panel == ScanToolPanel.Rotate,
                ) {
                    panel = if (panel == ScanToolPanel.Rotate) ScanToolPanel.None else ScanToolPanel.Rotate
                }
                ScanToolItem(
                    icon = Icons.Rounded.Tune,
                    label = stringResource(R.string.hp_scan_filter),
                    active = panel == ScanToolPanel.Filter,
                ) {
                    panel = if (panel == ScanToolPanel.Filter) ScanToolPanel.None else ScanToolPanel.Filter
                }
                ScanToolItem(
                    icon = Icons.Outlined.Print,
                    label = stringResource(R.string.hp_print_button),
                ) {
                    panel = ScanToolPanel.None
                    printDoc()
                }
                ScanToolItem(
                    icon = Icons.Rounded.MoreVert,
                    label = stringResource(R.string.hp_scan_more),
                    modifier = Modifier.onGloballyPositioned { exportButtonBounds = it.boundsInWindow() },
                ) {
                    panel = ScanToolPanel.None
                    showExport = true
                }
            }

            Spacer(
                Modifier.height(
                    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() +
                        WindowInsets.captionBar.asPaddingValues().calculateBottomPadding(),
                ),
            )
        }
    }

    val overlay: @Composable androidx.compose.foundation.layout.BoxScope.(top.yukonga.miuix.kmp.blur.Backdrop?) -> Unit = { pageBackdrop ->
        if (LocalUiMode.current == UiMode.Miuix && exportMounted) {
            GlassDropdownPopup(
                show = showExport,
                onDismissRequest = { showExport = false },
                anchorBounds = exportAnchorBounds,
                backdrop = pageBackdrop ?: rememberTintBackdrop(),
                visuals = GlassPopupDefaults.visuals(),
            ) {
                ExportMenuItems(
                    onPdf = { showExport = false; export(pdf = true) },
                    onImages = { showExport = false; export(pdf = false) },
                    onPrint = { showExport = false; printDoc() },
                    onOcr = { showExport = false; navigator.push(Route.ScanOcr(doc.id)) },
                    onDeletePage = { showExport = false; deletePage() },
                )
            }
        }
    }

    val title = doc.name
    when (LocalUiMode.current) {
        UiMode.Miuix -> DocMiuix(title, { navigator.pop() }, { askDelete = true }, content, overlay)
        UiMode.Material -> DocMaterial(title, { navigator.pop() }, { askDelete = true }, content, overlay)
    }

    if (LocalUiMode.current == UiMode.Material && showExport) {
        ExportBottomSheet(
            onDismiss = { showExport = false },
            onPdf = { showExport = false; export(pdf = true) },
            onImages = { showExport = false; export(pdf = false) },
            onPrint = { showExport = false; printDoc() },
            onOcr = { showExport = false; navigator.push(Route.ScanOcr(doc.id)) },
            onDeletePage = { showExport = false; deletePage() },
        )
    }

    if (busy) {
        // 旋转/打印处理中：环形转圈，跟随主题黑白（不铺底色）
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            when (LocalUiMode.current) {
                UiMode.Miuix -> InfiniteProgressIndicator(
                    color = MiuixTheme.colorScheme.onBackground,
                )

                UiMode.Material -> LoadingIndicator(
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }

    if (askDelete) {
        ConfirmDeleteDoc(
            name = doc.name,
            onDismiss = { askDelete = false },
            onConfirm = {
                askDelete = false
                store.deleteDoc(doc)
                navigator.pop()
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DocMiuix(
    title: String,
    onBack: () -> Unit,
    onDelete: () -> Unit,
    content: @Composable (PaddingValues) -> Unit,
    overlay: @Composable androidx.compose.foundation.layout.BoxScope.(top.yukonga.miuix.kmp.blur.Backdrop?) -> Unit = {},
) {
    val enableBlur = LocalEnableBlur.current
    val backdrop = rememberBlurBackdrop(enableBlur)
    val blurActive = backdrop != null
    val barColor = if (blurActive) Color.Transparent else MiuixTheme.colorScheme.surface
    Scaffold(
        topBar = {
            GlassPageTopAppBar(
                title = title,
                backdrop = backdrop,
                navigationIcon = {
                    GlassPageIconButton(onClick = onBack) {
                        Icon(MiuixIcons.Back, null, tint = MiuixTheme.colorScheme.onBackground)
                    }
                },
                actions = {
                    GlassPageIconButton(onClick = onDelete) {
                        Icon(Icons.Outlined.Delete, null, tint = MiuixTheme.colorScheme.onBackground)
                    }
                },
            )
        },
        popupHost = { },
        contentWindowInsets = WindowInsets.systemBars.add(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal),
    ) { inner ->
        Box(Modifier.fillMaxSize()) {
            Box(modifier = if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier) {
                content(inner)
            }
            overlay(backdrop)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DocMaterial(
    title: String,
    onBack: () -> Unit,
    onDelete: () -> Unit,
    content: @Composable (PaddingValues) -> Unit,
    overlay: @Composable androidx.compose.foundation.layout.BoxScope.(top.yukonga.miuix.kmp.blur.Backdrop?) -> Unit = {},
) {
    val backdrop = rememberLayerBackdrop()
    ExpressiveScaffold(
        topBar = {
            GlassPageTopAppBar(
                title = title,
                backdrop = backdrop,
                navigationIcon = {
                    GlassPageIconButton(onClick = onBack) {
                        Icon(MiuixIcons.Back, null, tint = MiuixTheme.colorScheme.onBackground)
                    }
                },
                actions = {
                    GlassPageIconButton(onClick = onDelete) {
                        Icon(
                            Icons.Outlined.Delete,
                            contentDescription = stringResource(R.string.hp_scan_delete_doc),
                            tint = MiuixTheme.colorScheme.onBackground,
                        )
                    }
                },
            )
        },
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
    ) { inner ->
        Box(Modifier.fillMaxSize()) {
            Box(modifier = Modifier.layerBackdrop(backdrop)) {
                content(inner)
            }
            overlay(backdrop)
        }
    }
}

@Composable
private fun FilterPill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isMiuix = LocalUiMode.current == UiMode.Miuix
    val soft = if (isMiuix) MiuixTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant
    val onSoft = if (isMiuix) MiuixTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    val container = if (selected) ScanYellow else soft
    val contentColor = if (selected) ScanYellowContent else onSoft
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(container)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = contentColor,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun PageThumb(page: Page, index: Int, selected: Boolean, version: Int, onClick: () -> Unit) {
    val bmp = remember(page.file.path, version) {
        runCatching {
            BitmapFactory.decodeFile(
                page.file.path,
                BitmapFactory.Options().apply { inSampleSize = 8 },
            )
        }.getOrNull()
    }
    val isMiuix = LocalUiMode.current == UiMode.Miuix
    val surface = if (isMiuix) MiuixTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceVariant
    val outline = if (isMiuix) MiuixTheme.colorScheme.outline else MaterialTheme.colorScheme.outline
    Box(
        modifier = Modifier
            .size(width = 56.dp, height = 74.dp)
            .background(surface, RoundedCornerShape(8.dp))
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) ScanYellow else outline,
                shape = RoundedCornerShape(8.dp),
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().padding(3.dp),
            )
        }
        Text(
            text = "${index + 1}",
            color = Color.White,
            fontSize = 9.sp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(3.dp)
                .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                .padding(horizontal = 4.dp, vertical = 1.dp),
        )
    }
}

@Composable
private fun ScanToolItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    val isMiuix = LocalUiMode.current == UiMode.Miuix
    val normalTint = if (isMiuix) MiuixTheme.colorScheme.onBackground
    else MaterialTheme.colorScheme.onSurface
    val contentColor = if (active) ScanYellowContent else normalTint
    val strongHaptic = rememberEdgeHaptic()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val iconScale by animateFloatAsState(if (pressed) 0.86f else 1f, label = "scanToolScale")
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (active) ScanYellow else Color.Transparent)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = {
                    strongHaptic()
                    onClick()
                },
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = contentColor,
            modifier = Modifier.size(22.dp).scale(iconScale),
        )
        Spacer(Modifier.height(3.dp))
        Text(
            label,
            color = contentColor,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ScanChip(text: String, selected: Boolean = false, onClick: () -> Unit) {
    val isMiuix = LocalUiMode.current == UiMode.Miuix
    val soft = if (isMiuix) MiuixTheme.colorScheme.secondaryContainer
    else MaterialTheme.colorScheme.surfaceVariant
    val onSoft = if (isMiuix) MiuixTheme.colorScheme.onSecondaryContainer
    else MaterialTheme.colorScheme.onSurfaceVariant
    val haptic = rememberEdgeHaptic()
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) ScanYellow else soft)
            .clickable {
                haptic()
                onClick()
            }
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(
            text = text,
            color = if (selected) ScanYellowContent else onSoft,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun ExportMenuItems(
    onPdf: () -> Unit,
    onImages: () -> Unit,
    onPrint: () -> Unit,
    onOcr: () -> Unit,
    onDeletePage: () -> Unit,
) {
    GlassPopupItem(text = stringResource(R.string.hp_scan_export_pdf), onClick = onPdf)
    GlassPopupItem(text = stringResource(R.string.hp_scan_export_images), onClick = onImages)
    GlassPopupItem(text = stringResource(R.string.hp_scan_export_print), onClick = onPrint)
    GlassPopupItem(text = stringResource(R.string.hp_scan_ocr_title), onClick = onOcr)
    GlassPopupItem(text = stringResource(R.string.hp_scan_delete_page), onClick = onDeletePage)
}

@Composable
private fun DarkIconButton(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .background(Color.White.copy(alpha = 0.14f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun Capsule(text: String, dark: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .background(
                if (dark) Color.White.copy(alpha = 0.14f) else Color(0xFFFABB06),
                RoundedCornerShape(50),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(text, color = if (dark) Color.White else Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

/** Material 模式的导出菜单：M3 底部弹窗。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExportBottomSheet(
    onDismiss: () -> Unit,
    onPdf: () -> Unit,
    onImages: () -> Unit,
    onPrint: () -> Unit,
    onOcr: () -> Unit,
    onDeletePage: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = stringResource(R.string.hp_scan_export),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp),
            )
            ExportSheetItem(
                icon = Icons.Rounded.PictureAsPdf,
                label = stringResource(R.string.hp_scan_export_pdf),
                onClick = onPdf,
            )
            ExportSheetItem(
                icon = Icons.Rounded.Image,
                label = stringResource(R.string.hp_scan_export_images),
                onClick = onImages,
            )
            ExportSheetItem(
                icon = Icons.Outlined.Print,
                label = stringResource(R.string.hp_scan_export_print),
                onClick = onPrint,
            )
            ExportSheetItem(
                icon = Icons.Rounded.TextFields,
                label = stringResource(R.string.hp_scan_ocr_title),
                onClick = onOcr,
            )
            ExportSheetItem(
                icon = Icons.Outlined.Delete,
                label = stringResource(R.string.hp_scan_delete_page),
                onClick = onDeletePage,
            )
        }
    }
}

@Composable
private fun ExportSheetItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun ConfirmDeleteDoc(name: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val message = stringResource(R.string.hp_scan_delete_doc_confirm, name)
    val strongHaptic = rememberEdgeHaptic()
    fun tap(action: () -> Unit): () -> Unit = {
        strongHaptic()
        action()
    }
    when (LocalUiMode.current) {
        UiMode.Miuix -> GlassDialogHost(
            show = true,
            title = stringResource(R.string.hp_scan_delete_doc),
            onDismissRequest = onDismiss,
            content = {
                MiuixText(text = message)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    MiuixTextButton(
                        text = stringResource(R.string.hp_cancel),
                        onClick = tap(onDismiss),
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(20.dp))
                    MiuixTextButton(
                        text = stringResource(R.string.hp_ok),
                        onClick = tap(onConfirm),
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                    )
                }
            },
        )
        UiMode.Material -> ExpressiveDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.hp_scan_delete_doc)) },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = tap(onConfirm)) { Text(stringResource(R.string.hp_ok)) }
            },
            dismissButton = {
                TextButton(onClick = tap(onDismiss)) { Text(stringResource(R.string.hp_cancel)) }
            },
        )
    }
}

private fun filterLabel(filter: Int): Int = when (filter) {
    Filters.ENHANCE -> R.string.hp_scan_filter_enhance
    Filters.GRAY -> R.string.hp_scan_filter_gray
    Filters.BW -> R.string.hp_scan_filter_bw
    Filters.SHADOW -> R.string.hp_scan_filter_shadow
    else -> R.string.hp_scan_filter_original
}

private fun loadFiltered(page: Page, max: Int): Bitmap? {
    val src = BitmapUtil.decodeFile(page.file.path, max) ?: return null
    val out = Filters.apply(src, page.filter)
    if (out !== src) src.recycle()
    return out
}
