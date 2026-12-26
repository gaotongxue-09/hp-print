package com.hpprint.app.ui.screen.scan

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hpprint.app.R
import com.hpprint.app.data.scan.core.Doc
import com.hpprint.app.data.scan.core.DocStore
import com.hpprint.app.data.scan.core.ScanOutputFormat
import com.hpprint.app.ui.LocalUiMode
import com.hpprint.app.ui.UiMode
import com.hpprint.app.ui.component.glass.GlassPageIconButton
import com.hpprint.app.ui.component.glass.GlassPageTopAppBar
import com.hpprint.app.ui.component.material.ExpressiveScaffold
import com.hpprint.app.ui.navigation3.LocalNavigator
import com.hpprint.app.ui.navigation3.PrintFile
import com.hpprint.app.ui.navigation3.Route
import com.hpprint.app.ui.theme.LocalEnableBlur
import com.hpprint.app.ui.theme.isInDarkTheme
import com.hpprint.app.ui.util.rememberBlurBackdrop
import com.hpprint.app.ui.util.rememberEdgeHaptic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** MIUI 媒体编辑器风格强调色，与文档扫描页保持一致。 */
private val ScanAccent = Color(0xFFFABB06)
private val ScanAccentContent = Color(0xFF1A1A1A)

/** 扫描输出 PDF 时的落盘后缀判断（结果页要按格式走不同的预览/保存逻辑）。 */
private fun isPdfPath(path: String): Boolean = path.endsWith(".pdf", ignoreCase = true)

/** 预览图按需降采样：300dpi 整页 A4 全尺寸解码一张就要 35MB，翻页时很容易 OOM。 */
private fun decodePreview(path: String, maxSide: Int = 1600): Bitmap? = runCatching {
    if (isPdfPath(path)) {
        return ScanOutputFormat.pdfFirstPage(File(path).readBytes())
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    val longest = maxOf(bounds.outWidth, bounds.outHeight)
    var sample = 1
    while (longest / (sample * 2) >= maxSide) {
        sample *= 2
    }
    BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
}.getOrNull()

/** 底部缩略图条用的小图（粗降采样即可）。 */
private fun decodeThumb(path: String): Bitmap? = runCatching {
    if (isPdfPath(path)) {
        ScanOutputFormat.pdfFirstPage(File(path).readBytes())
    } else {
        BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = 8 })
    }
}.getOrNull()

/**
 * 扫描结果页：打印机扫描（含送稿器多页）出图后的统一落点。
 *
 * 结构与 [ScanDocScreen] 一致：玻璃大标题顶栏 + 圆角预览画布（右下角页码）+ 多页缩略图条
 * + 底部工具条（保存 / 打印 / 删除），Miuix 与 Material 两套风格各自成立。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanResultScreen(pages: List<String>) {
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var pageList by remember(pages) { mutableStateOf(pages) }
    var saving by remember { mutableStateOf(false) }
    var printing by remember { mutableStateOf(false) }

    if (pageList.isEmpty()) {
        // 全部删完：直接回到上一页，避免留下空白结果页（不能在组合期间直接 pop）
        LaunchedEffect(Unit) { navigator.pop() }
        return
    }

    val pagerState = rememberPagerState(pageCount = { pageList.size })
    // 命名与其它扫描入口保持一致：扫描_20261212_101500
    val baseName = remember {
        "扫描_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
    }

    val index = pagerState.currentPage.coerceIn(0, pageList.lastIndex)
    // 删掉当前页后页码可能越界，先拉回最后一页再渲染
    LaunchedEffect(pageList.size) {
        if (pagerState.currentPage > pageList.lastIndex) {
            pagerState.scrollToPage(pageList.lastIndex)
        }
    }

    // 保存：整份扫描落成一个多页文档，与手机相机扫描共用同一个编辑器（ScanDocScreen）。
    // 历史分类跟随扫描设置里的导出格式：JPEG → 图片扫描，PDF → 文档扫描。
    val onSaveAll = {
        if (!saving && !printing) {
            saving = true
            scope.launch {
                val docId = withContext(Dispatchers.IO) {
                    runCatching {
                        val store = DocStore.get(context)
                        val pdfOutput = pageList.any { isPdfPath(it) }
                        val doc = store.createDoc(
                            name = baseName,
                            type = if (pdfOutput) Doc.TYPE_DOC else Doc.TYPE_PHOTO,
                        )
                        var added = 0
                        for (path in pageList) {
                            if (isPdfPath(path)) {
                                val bytes = runCatching { File(path).readBytes() }.getOrNull() ?: continue
                                ScanOutputFormat.pdfPagesToBitmaps(bytes).forEach { bmp ->
                                    if (store.addPage(doc, bmp) != null) added++
                                    bmp.recycle()
                                }
                            } else {
                                if (store.importPageFile(doc, File(path)) != null) added++
                            }
                        }
                        if (added == 0) {
                            store.deleteDoc(doc)
                            null
                        } else {
                            doc.id
                        }
                    }.getOrNull()
                }
                saving = false
                if (docId == null) {
                    Toast.makeText(context, context.getString(R.string.hp_scan_failed), Toast.LENGTH_SHORT).show()
                } else {
                    // 已经收进文档的缓存页可以清掉（JPEG 页是移动，PDF 原件留在这里）
                    pageList.forEach { runCatching { File(it).delete() } }
                    Toast.makeText(context, context.getString(R.string.hp_scan_saved), Toast.LENGTH_SHORT).show()
                    navigator.replace(Route.ScanDoc(docId))
                }
            }
        }
    }

    // 打印统一走「打印文档」：把本次扫描的全部页合成一份缓存 PDF，一份作业多页，
    // 避免逐页 image 作业被打印机当成照片逐张出纸。
    val onPrint = {
        if (!saving && !printing) {
            printing = true
            scope.launch {
                val pdf = withContext(Dispatchers.IO) {
                    val single = pageList.singleOrNull()?.takeIf { isPdfPath(it) }
                    if (single != null) {
                        File(single)
                    } else {
                        val bytes = pageList.mapNotNull { path ->
                            runCatching { File(path).readBytes() }.getOrNull()
                        }
                        val out = if (bytes.isEmpty()) null else ScanOutputFormat.toPdf(bytes)
                        if (out == null) {
                            null
                        } else {
                            val dir = File(context.cacheDir, "print").apply { mkdirs() }
                            File(dir, "scan_${System.currentTimeMillis()}.pdf").apply { writeBytes(out) }
                        }
                    }
                }
                printing = false
                if (pdf == null) {
                    Toast.makeText(context, context.getString(R.string.hp_scan_failed), Toast.LENGTH_SHORT).show()
                } else {
                    navigator.push(
                        Route.PrintSetup(
                            files = listOf(
                                PrintFile(kind = "PDF", sourceUri = Uri.fromFile(pdf).toString(), title = baseName),
                            ),
                            webUrl = "",
                        ),
                    )
                }
            }
        }
    }

    val onDeletePage = {
        val target = pagerState.currentPage.coerceIn(0, pageList.lastIndex)
        val removed = pageList[target]
        // 顺手清掉缓存里的临时件，避免反复扫描把 cacheDir/scans 撑大
        runCatching { File(removed).delete() }
        pageList = pageList.filterIndexed { i, _ -> i != target }
    }

    val canAct = !saving && !printing
    val content: @Composable (PaddingValues) -> Unit = { innerPadding ->
        val isMiuix = LocalUiMode.current == UiMode.Miuix
        val surface = if (isMiuix) MiuixTheme.colorScheme.surface else MaterialTheme.colorScheme.surface
        val outline = if (isMiuix) MiuixTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant
        val canvasBg = if (isInDarkTheme()) Color(0xFF1B1C1E) else Color(0xFFF1F2F4)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(surface),
        ) {
            // 预览画布：圆角浅底 + 整页纸张，右下角页码（对齐文档扫描页）
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(canvasBg),
                contentAlignment = Alignment.Center,
            ) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    key = { pageList[it] },
                ) { pageIndex ->
                    val path = pageList.getOrNull(pageIndex)
                    val bmp = remember(path) { path?.let { decodePreview(it) } }
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize().padding(10.dp),
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.hp_scan_failed),
                                color = if (isMiuix) MiuixTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                                else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                            )
                        }
                    }
                }
                if (pageList.size > 1) {
                    Text(
                        text = "${index + 1} / ${pageList.size}",
                        color = ScanAccentContent,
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

            // 多页时给出缩略图条，可直接点选页码
            if (pageList.size > 1) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(pageList, key = { _, path -> path }) { i, path ->
                        ResultThumb(
                            path = path,
                            index = i,
                            selected = i == index,
                            onClick = { scope.launch { pagerState.animateScrollToPage(i) } },
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
            }

            // 底部工具条：保存 / 打印 / 删除
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ResultToolItem(
                    icon = Icons.Rounded.Save,
                    label = stringResource(R.string.hp_save),
                    enabled = canAct,
                ) { onSaveAll() }
                ResultToolItem(
                    icon = Icons.Outlined.Print,
                    label = stringResource(R.string.hp_print_button),
                    enabled = canAct,
                ) { onPrint() }
                ResultToolItem(
                    icon = Icons.Outlined.Delete,
                    label = stringResource(R.string.hp_delete),
                    // 只剩一页时不允许删，避免留下空白结果页
                    enabled = canAct && pageList.size > 1,
                ) { onDeletePage() }
            }

            Spacer(
                Modifier.height(
                    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() +
                        WindowInsets.captionBar.asPaddingValues().calculateBottomPadding(),
                ),
            )
        }
    }

    val title = stringResource(R.string.hp_scan_preview)
    val onBack = { navigator.pop() }
    when (LocalUiMode.current) {
        UiMode.Miuix -> ResultMiuix(title, onBack, content)
        UiMode.Material -> ResultMaterial(title, onBack, content)
    }

    if (saving || printing) {
        // 保存/合成打印文档时给一个跟随主题的转圈，避免以为页面卡住
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            when (LocalUiMode.current) {
                UiMode.Miuix -> InfiniteProgressIndicator(color = MiuixTheme.colorScheme.onBackground)
                UiMode.Material -> LoadingIndicator(color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
private fun ResultMiuix(
    title: String,
    onBack: () -> Unit,
    content: @Composable (PaddingValues) -> Unit,
) {
    val backdrop = rememberBlurBackdrop(LocalEnableBlur.current)
    Scaffold(
        topBar = {
            GlassPageTopAppBar(
                title = title,
                backdrop = backdrop,
                navigationIcon = {
                    GlassPageIconButton(onClick = onBack) {
                        Icon(MiuixIcons.Symbol.Back.toImageVector(), null, tint = MiuixTheme.colorScheme.onBackground)
                    }
                },
            )
        },
        popupHost = { },
        contentWindowInsets = WindowInsets.systemBars.add(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Horizontal),
    ) { inner ->
        Box(modifier = if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier) {
            content(inner)
        }
    }
}

@Composable
private fun ResultMaterial(
    title: String,
    onBack: () -> Unit,
    content: @Composable (PaddingValues) -> Unit,
) {
    ExpressiveScaffold(
        topBar = {
            GlassPageTopAppBar(
                title = title,
                navigationIcon = {
                    GlassPageIconButton(onClick = onBack) {
                        Icon(MiuixIcons.Symbol.Back.toImageVector(), null, tint = MiuixTheme.colorScheme.onBackground)
                    }
                },
            )
        },
        contentWindowInsets = WindowInsets.safeDrawing
            .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
    ) { inner ->
        content(inner)
    }
}

@Composable
private fun ResultThumb(
    path: String,
    index: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val bmp = remember(path) { decodeThumb(path) }
    val isMiuix = LocalUiMode.current == UiMode.Miuix
    val surface = if (isMiuix) MiuixTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceVariant
    val outline = if (isMiuix) MiuixTheme.colorScheme.outline else MaterialTheme.colorScheme.outline
    Box(
        modifier = Modifier
            .size(width = 56.dp, height = 74.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(surface)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) ScanAccent else outline,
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
private fun ResultToolItem(
    icon: ImageVector,
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val isMiuix = LocalUiMode.current == UiMode.Miuix
    val tint = if (isMiuix) MiuixTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurface
    val contentColor = tint.copy(alpha = if (enabled) 1f else 0.38f)
    val haptic = rememberEdgeHaptic()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val iconScale by animateFloatAsState(if (pressed) 0.86f else 1f, label = "resultToolScale")
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = {
                    if (enabled) {
                        haptic()
                        onClick()
                    }
                },
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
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
