package com.hpprint.app.ui.screen.preview

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hpprint.app.R
import com.hpprint.app.data.model.hp.PrintJobKind
import com.hpprint.app.data.render.DocumentLoader
import com.hpprint.app.data.render.DocumentPages
import com.hpprint.app.data.render.HtmlRenderer
import com.hpprint.app.ui.LocalUiMode
import com.hpprint.app.ui.UiMode
import com.hpprint.app.ui.component.glass.GlassPageIconButton
import com.hpprint.app.ui.component.glass.GlassPageTopAppBar
import com.hpprint.app.ui.component.glass.pageNestedScroll
import com.hpprint.app.ui.component.glass.rememberPageScrollBehavior
import com.hpprint.app.ui.component.material.ExpressiveScaffold
import com.hpprint.app.ui.component.material.SegmentedColumn
import com.hpprint.app.ui.navigation3.LocalNavigator
import com.hpprint.app.ui.navigation3.PrintFile
import com.hpprint.app.ui.theme.LocalEnableBlur
import com.hpprint.app.ui.util.PrintDispatcher
import com.hpprint.app.ui.util.rememberBlurBackdrop
import com.hpprint.app.ui.util.scrollEndVibration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical

/**
 * 打印预览：逐页懒渲染 + 内存上限。
 *
 * 旧实现一次性渲染全部页并硬截断到 5 页，多页文档既看不全也会长时间白屏。
 * 现在按 LazyColumn 滚动位置按需渲染单页，位图进 LRU（按字节限额），
 * 页数与内存占用解耦；渲染链路复用 [DocumentLoader]，与打印同源。
 */
@Composable
fun PrintPreviewScreen(
    files: List<PrintFile>,
    webUrl: String,
    pageRange: String = "all",
    pageStart: Int = 1,
    pageEnd: Int = 1,
    paperSize: String = "A4",
    scaleToPaper: Boolean = false,
) {
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val dpi = remember { previewDpi(context) }
    val session = remember(files, webUrl, pageRange, pageStart, pageEnd, paperSize, scaleToPaper, dpi) {
        // 扫描件等历史入口以绝对路径存盘，预览统一转成 file:// URI，避免 contentResolver 打不开
        PreviewSession(
            context,
            files.map { file ->
                if (file.sourceUri.startsWith("/")) {
                    file.copy(sourceUri = Uri.fromFile(java.io.File(file.sourceUri)).toString())
                } else {
                    file
                }
            },
            webUrl, pageRange, pageStart, pageEnd, paperSize, scaleToPaper, dpi,
        )
    }

    LaunchedEffect(session) { session.open() }
    DisposableEffect(session) {
        onDispose { session.close() }
    }

    val docs = session.docs
    val loading = session.loading

    when (LocalUiMode.current) {
        UiMode.Miuix -> PrintPreviewMiuix(session, docs, loading) { navigator.pop() }
        UiMode.Material -> PrintPreviewMaterial(session, docs, loading) { navigator.pop() }
    }
}

// ===================== 渲染会话 =====================

/** 单页渲染结果 */
private sealed interface PageState {
    data object Loading : PageState
    data class Ready(val bitmap: Bitmap) : PageState
    data object Failed : PageState
}

/** 一个待预览文件：位图页（PDF/Office/文本）或单张图片页 */
private class PreviewDoc(
    val file: PrintFile,
    val pages: DocumentPages?,
    val image: Bitmap?,
    /** 实际要预览的页码（0 基，已按页码范围筛选） */
    val indices: List<Int>,
    val totalPages: Int,
    /** 网页/OFD 预览产生的临时 PDF，关闭会话时删除 */
    val tempFile: java.io.File? = null,
) {
    val usable: Boolean get() = pages != null || image != null
}

/**
 * 预览会话：持有各文件的 [DocumentPages]，按页惰性渲染并做字节限额的 LRU 缓存。
 * [DocumentPages.renderPage] 不保证线程安全（PdfRenderer 尤其不允许多页并发），用 [renderLock] 串行化。
 */
private class PreviewSession(
    private val context: Context,
    private val files: List<PrintFile>,
    private val webUrl: String,
    private val pageRange: String,
    private val pageStart: Int,
    private val pageEnd: Int,
    private val paperSize: String,
    private val scaleToPaper: Boolean,
    private val dpi: Int,
) {
    /** 图片页的解码目标宽度（像素）：与文档页同宽，铺满屏宽时像素密度一致。 */
    private val targetWidth: Int = (dpi * 8.27f).toInt()
    private val renderLock = Mutex()
    private val cacheBytes = (Runtime.getRuntime().maxMemory() / 8)
        .coerceIn(48L shl 20, 128L shl 20)
        .toInt()
    private val cache = object : LruCache<Long, Bitmap>(cacheBytes) {
        override fun sizeOf(key: Long, value: Bitmap): Int = value.allocationByteCount
    }
    /** 退场后的资源释放不能绑定在组合作用域上（会被立即取消），用独立域排队。 */
    private val closeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var closed = false

    var docs by mutableStateOf<List<PreviewDoc>>(emptyList())
        private set
    var loading by mutableStateOf(true)
        private set

    /** 依次打开每个文件，打开一个就更新一次列表，避免全部加载完才出内容。 */
    suspend fun open() {
        withContext(Dispatchers.IO) {
            val loaded = mutableListOf<PreviewDoc>()
            try {
                files.forEach { file ->
                    loaded += runCatching { openDoc(file) }.getOrElse {
                        PreviewDoc(file, null, null, emptyList(), 0)
                    }
                    docs = loaded.toList()
                }
                loading = false
            } finally {
                // 页面在加载过程中被退出：已打开的文档就地释放，避免句柄泄漏
                if (closed) {
                    loaded.forEach { closeDoc(it) }
                    loaded.clear()
                }
            }
        }
    }

    private fun closeDoc(doc: PreviewDoc) {
        runCatching { doc.pages?.close() }
        doc.tempFile?.let { runCatching { it.delete() } }
    }

    /**
     * 打开一个文件的预览。
     *
     * 原则：预览展示的就是打印实际发送的 PDF，保证「预览即所得」。
     * 1) 网页：离屏 WebView 出 PDF（与打印前置转换一致）；
     * 2) 「打印照片」入口：打印就是原图直传，预览直接显示原图；
     * 3) Office/文本/图片(文档入口)/OFD：调打印链路同一套转换生成 PDF 再逐页渲染；
     * 4) PDF 与 HTML：直接交给 [DocumentLoader]（HTML 内部同样先转 PDF）；
     * 5) 仍失败（URI 不可随机读、文件名丢了扩展名）：落一份带正确扩展名的副本再试。
     */
    private suspend fun openDoc(file: PrintFile): PreviewDoc {
        val kind = runCatching { PrintJobKind.valueOf(file.kind) }.getOrDefault(PrintJobKind.PDF)

        if (kind == PrintJobKind.WEB) {
            val url = webUrl.ifBlank { file.sourceUri }
            val pdf = HtmlRenderer.toPdfFileFromUrl(context, url)
            return loadPdfDoc(file, pdf, owned = true)
        }
        if (kind == PrintJobKind.IMAGE && file.fromPhotoEntry) {
            val bmp = decodeImage(context, file.sourceUri, targetWidth)
            return if (bmp != null) PreviewDoc(file, null, bmp, listOf(0), 1) else unavailable(file)
        }

        // 与打印同源：打印时本地生成 PDF 的类型，预览也先转成同一份 PDF
        val generated = PrintDispatcher.previewPdfFor(context, kind, file.sourceUri, paperSize, scaleToPaper)
        if (generated != null) return loadPdfDoc(file, generated, owned = true)

        val mime = mimeOf(kind)
        val direct = runCatching {
            DocumentLoader.load(context, Uri.parse(file.sourceUri), mime, dpi)
        }.getOrNull()
        if (direct != null) {
            return PreviewDoc(file, direct, null, indicesOf(direct.pageCount), direct.pageCount)
        }

        // 兜底：有些供应商 URI 不能随机读，或文件名丢了扩展名，复制成规范扩展名的副本再解析
        val copy = copyToCache(file.sourceUri, extensionOf(kind)) ?: return unavailable(file)
        val pages = runCatching {
            DocumentLoader.load(context, Uri.fromFile(copy), mime, dpi)
        }.getOrNull()
        if (pages == null) {
            runCatching { copy.delete() }
            return unavailable(file)
        }
        return PreviewDoc(file, pages, null, indicesOf(pages.pageCount), pages.pageCount, copy)
    }

    private suspend fun loadPdfDoc(file: PrintFile, pdf: java.io.File, owned: Boolean): PreviewDoc {
        val pages = runCatching {
            DocumentLoader.load(context, Uri.fromFile(pdf), "application/pdf", dpi)
        }.getOrNull()
        if (pages == null) {
            if (owned) runCatching { pdf.delete() }
            return unavailable(file)
        }
        return PreviewDoc(file, pages, null, indicesOf(pages.pageCount), pages.pageCount, pdf.takeIf { owned })
    }

    private fun unavailable(file: PrintFile) = PreviewDoc(file, null, null, emptyList(), 0)

    private fun mimeOf(kind: PrintJobKind): String? = when (kind) {
        PrintJobKind.PDF -> "application/pdf"
        PrintJobKind.HTML -> "text/html"
        PrintJobKind.TEXT -> "text/plain"
        else -> null
    }

    private fun extensionOf(kind: PrintJobKind): String = when (kind) {
        PrintJobKind.PDF -> "pdf"
        PrintJobKind.DOCX -> "docx"
        PrintJobKind.XLSX -> "xlsx"
        PrintJobKind.PPTX -> "pptx"
        PrintJobKind.HTML -> "html"
        PrintJobKind.TEXT -> "txt"
        PrintJobKind.IMAGE -> "jpg"
        else -> "bin"
    }

    private fun copyToCache(sourceUri: String, ext: String): java.io.File? = runCatching {
        val target = java.io.File.createTempFile("hp_preview_src", ".$ext", context.cacheDir)
        val input = context.contentResolver.openInputStream(Uri.parse(sourceUri)) ?: run {
            target.delete()
            return null
        }
        input.use { src -> target.outputStream().use { src.copyTo(it) } }
        target
    }.getOrNull()

    /** 页码范围与打印设置保持一致：自定义范围只预览 pageStart..pageEnd，奇偶页只预览对应页。 */
    private fun indicesOf(total: Int): List<Int> {
        if (total <= 0) return emptyList()
        return when (pageRange) {
            "custom" -> {
                val s = pageStart.coerceIn(1, total)
                val e = pageEnd.coerceIn(s, total)
                (s - 1..e - 1).toList()
            }
            "odd" -> (0 until total).filter { it % 2 == 0 }
            "even" -> (0 until total).filter { it % 2 == 1 }
            else -> (0 until total).toList()
        }
    }

    /** 渲染（或命中缓存）一页。失败返回 [PageState.Failed]，不抛异常。 */
    suspend fun loadPage(docIndex: Int, pageIndex: Int): PageState {
        val key = (docIndex.toLong() shl 32) or (pageIndex.toLong() and 0xffffffffL)
        return withContext(Dispatchers.IO) {
            renderLock.withLock {
                if (closed) return@withLock PageState.Failed
                cache.get(key)?.let { return@withLock PageState.Ready(it) }
                val doc = docs.getOrNull(docIndex) ?: return@withLock PageState.Failed
                val bmp = when {
                    doc.image != null -> doc.image
                    doc.pages != null -> runCatching { doc.pages.renderPage(pageIndex) }.getOrNull()
                    else -> null
                } ?: return@withLock PageState.Failed
                cache.put(key, bmp)
                PageState.Ready(bmp)
            }
        }
    }

    /**
     * 关闭会话。必须在 [renderLock] 内释放 PdfRenderer：
     * 若上一帧的渲染还在进行中就直接 close，native 层会崩溃。
     * 因此这里投递到独立的 IO 域排队执行，不阻塞退场动画。
     */
    fun close() {
        closed = true
        closeScope.launch {
            renderLock.withLock {
                docs.forEach { closeDoc(it) }
                docs = emptyList()
                cache.evictAll()
            }
        }
    }
}

/**
 * 预览 dpi：按屏幕宽度换算（A4 宽 8.27 英寸），整页铺满屏宽时仍然清晰；
 * 上限 200 防止大屏上单页位图过大。
 */
private fun previewDpi(context: Context): Int =
    (context.resources.displayMetrics.widthPixels / 8.27f).toInt().coerceIn(96, 200)

/** 图片按目标宽度采样解码，避免手机原图整张进内存。 */
private fun decodeImage(context: Context, uri: String, targetWidth: Int): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    openStream(context, uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0) return null
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= targetWidth && sample < 8) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    openStream(context, uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
}.getOrNull()

private fun openStream(context: Context, uri: String) =
    context.contentResolver.openInputStream(Uri.parse(uri))

// ===================== Miuix =====================

@Composable
private fun PrintPreviewMiuix(
    session: PreviewSession,
    docs: List<PreviewDoc>,
    loading: Boolean,
    onBack: () -> Unit,
) {
    val enableBlur = LocalEnableBlur.current
    val backdrop = rememberBlurBackdrop(enableBlur)
    val scrollBehavior = rememberPageScrollBehavior()
    Scaffold(
        topBar = {
            GlassPageTopAppBar(
                title = stringResource(R.string.hp_preview),
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    GlassPageIconButton(onClick = onBack) {
                        Icon(MiuixIcons.Symbol.Back.toImageVector(), null, tint = MiuixTheme.colorScheme.onBackground)
                    }
                },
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
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 12.dp,
                bottom = innerPadding.calculateBottomPadding() + 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            overscrollEffect = null,
        ) {
            docs.forEachIndexed { docIndex, doc ->
                item(key = "doc-$docIndex") {
                    val label = doc.headerLabel()
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            MiuixText(
                                text = doc.file.displayTitle(),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.onBackground,
                            )
                            if (label.isNotEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                MiuixText(
                                    text = label,
                                    fontSize = 12.sp,
                                    color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                                )
                            }
                        }
                    }
                }
                if (!doc.usable) {
                    item(key = "doc-$docIndex-unavailable") {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            MiuixText(
                                text = stringResource(R.string.hp_preview_unavailable),
                                fontSize = 13.sp,
                                color = MiuixTheme.colorScheme.onBackground,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                } else {
                    items(doc.indices, key = { "p-$docIndex-$it" }) { pageIndex ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            PageBitmap(
                                session = session,
                                docIndex = docIndex,
                                pageIndex = pageIndex,
                                modifier = Modifier.padding(8.dp),
                            )
                        }
                    }
                }
            }
            if (loading) {
                item(key = "loading") { LoadingRow() }
            }
            item(key = "bottom") { BottomSpacer() }
        }
    }
}

// ===================== Material =====================

@Composable
private fun PrintPreviewMaterial(
    session: PreviewSession,
    docs: List<PreviewDoc>,
    loading: Boolean,
    onBack: () -> Unit,
) {
    val scrollBehavior = rememberPageScrollBehavior()
    val backdrop = rememberLayerBackdrop()
    ExpressiveScaffold(
        topBar = {
            GlassPageTopAppBar(
                title = stringResource(R.string.hp_preview),
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    GlassPageIconButton(onClick = onBack) {
                        Icon(MiuixIcons.Symbol.Back.toImageVector(), null, tint = MiuixTheme.colorScheme.onBackground)
                    }
                },
            )
        },
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .layerBackdrop(backdrop)
                .padding(innerPadding)
                .scrollEndVibration()
                .pageNestedScroll(scrollBehavior)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 13.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            docs.forEachIndexed { docIndex, doc ->
                item(key = "doc-$docIndex") {
                    val label = doc.headerLabel()
                    Column(modifier = Modifier.padding(start = 4.dp, end = 4.dp)) {
                        Text(
                            text = doc.file.displayTitle(),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        if (label.isNotEmpty()) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                if (!doc.usable) {
                    item(key = "doc-$docIndex-unavailable") {
                        SegmentedColumn(modifier = Modifier.fillMaxWidth()) {
                            item {
                                Text(
                                    text = stringResource(R.string.hp_preview_unavailable),
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(16.dp),
                                )
                            }
                        }
                    }
                } else {
                    items(doc.indices, key = { "p-$docIndex-$it" }) { pageIndex ->
                        SegmentedColumn(modifier = Modifier.fillMaxWidth()) {
                            item {
                                PageBitmap(
                                    session = session,
                                    docIndex = docIndex,
                                    pageIndex = pageIndex,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                    }
                }
            }
            if (loading) {
                item(key = "loading") { LoadingRow() }
            }
            item(key = "bottom") { BottomSpacer() }
        }
    }
}

// ===================== 公共部分 =====================

/** 单页：进入可见区才渲染，滚出后由 LazyColumn 回收组合、位图留在 LRU 里。 */
@Composable
private fun PageBitmap(
    session: PreviewSession,
    docIndex: Int,
    pageIndex: Int,
    modifier: Modifier = Modifier,
) {
    val state by produceState<PageState>(PageState.Loading, docIndex, pageIndex) {
        value = session.loadPage(docIndex, pageIndex)
    }
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        when (val current = state) {
            PageState.Loading -> PreviewLoading(
                modifier = Modifier.fillMaxWidth().height(180.dp),
            )

            PageState.Failed -> Box(
                modifier = Modifier.fillMaxWidth().height(120.dp),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = stringResource(R.string.hp_preview_unavailable),
                    style = TextStyle(fontSize = 13.sp, color = Color.Gray),
                )
            }

            is PageState.Ready -> {
                Image(
                    bitmap = current.bitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth(),
                )
                // 页码固定在该页左下角
                PageNumberBadge(
                    pageNumber = pageIndex + 1,
                    modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
                )
            }
        }
    }
}

@Composable
private fun PageNumberBadge(pageNumber: Int, modifier: Modifier = Modifier) {
    BasicText(
        text = pageNumber.toString(),
        style = TextStyle(color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
private fun LoadingRow() {
    PreviewLoading(modifier = Modifier.fillMaxWidth().height(56.dp))
}

/** 加载指示器与其余页面保持一致：Miuix 用无限循环进度，Material 用 M3 LoadingIndicator。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PreviewLoading(modifier: Modifier = Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        when (LocalUiMode.current) {
            UiMode.Miuix -> InfiniteProgressIndicator(color = MiuixTheme.colorScheme.onBackground)
            UiMode.Material -> LoadingIndicator(color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun BottomSpacer() {
    Spacer(
        Modifier.height(
            WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() +
                WindowInsets.captionBar.asPaddingValues().calculateBottomPadding(),
        ),
    )
}

private fun PrintFile.displayTitle(): String =
    title.ifBlank { sourceUri.substringAfterLast('/').ifBlank { "Document" } }

@Composable
private fun PreviewDoc.headerLabel(): String = if (!usable) {
    ""
} else if (indices.size >= totalPages) {
    stringResource(R.string.hp_preview_total_pages, totalPages)
} else {
    stringResource(
        R.string.hp_preview_range_pages,
        (indices.firstOrNull() ?: 0) + 1,
        (indices.lastOrNull() ?: 0) + 1,
        totalPages,
    )
}
