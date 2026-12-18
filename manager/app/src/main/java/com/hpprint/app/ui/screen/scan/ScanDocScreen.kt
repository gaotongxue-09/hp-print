package com.hpprint.app.ui.screen.scan

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton as MaterialIconButton
import androidx.compose.material3.HorizontalDivider as MaterialHorizontalDivider
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.round
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.animation.EnterTransition
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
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
import com.hpprint.app.ui.component.material.OffsetAnchoredExpressiveMenu
import com.hpprint.app.ui.component.material.trackPressPosition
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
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
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassPopupDefaults
import top.yukonga.miuix.kmp.glass.GlassPopupItem
import top.yukonga.miuix.kmp.utils.MiuixPopupUtils.Companion.PopupLayout
import java.io.File

/**
 * 裁切中的底图。首次裁切直接用已显示的预览图（[owned] = false，预览区仍持有它）；
 * 再次裁切时解码的是未裁剪原图（[owned] = true，退出裁切后需要回收）。
 */
private class PageCrop(val bitmap: Bitmap, val index: Int, val owned: Boolean = false)

/**
 * 裁剪确认后的过渡状态：新图先按裁剪框在原图中的位置与大小出现，
 * 再用 320ms 动画放大铺满预览区，避免整屏硬切。
 */
private class CropZoom(
    val bitmap: Bitmap,
    val oldWidth: Int,
    val oldHeight: Int,
    /** 裁剪框宽度占原图宽度的比例。 */
    val cropWidthFraction: Float,
    /** 裁剪框中心相对原图中心的偏移比例（-0.5..0.5）。 */
    val centerXFraction: Float,
    val centerYFraction: Float,
)

/** MIUI 媒体编辑器风格强调色。 */
private val ScanYellow = Color(0xFFFABB06)
private val ScanYellowContent = Color(0xFF1A1A1A)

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
    // 三个工具图标的选项弹层：同一时刻只允许一个展开
    var rotateMenu by remember { mutableStateOf(false) }
    var filterMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    // 玻璃弹层的锚点（窗口坐标）：弹层渲染在页面根部，需要工具图标的位置
    var rotateAnchor by remember { mutableStateOf(Rect.Zero) }
    var filterAnchor by remember { mutableStateOf(Rect.Zero) }
    var moreAnchor by remember { mutableStateOf(Rect.Zero) }
    var askDelete by remember { mutableStateOf(false) }
    // 「添加页面」统一走弹窗取景
    var showScanCapture by remember { mutableStateOf(false) }
    // 就地裁切：直接在已加载的预览图上叠加裁切框，不再额外解码整图
    var cropRect by remember { mutableStateOf(Rect.Zero) }
    // 进入/退出裁切的缩放过渡：0 = 整页视图，1 = 裁切框视图
    val cropEnter = remember { Animatable(0f) }
    var cropEnterScale by remember { mutableFloatStateOf(1f) }
    var cropEnterCenter by remember { mutableStateOf(Offset.Zero) }
    // 预览画布尺寸：裁剪确认后的缩放过渡按它把新图从裁剪框位置放大铺满
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var cropZoom by remember { mutableStateOf<CropZoom?>(null) }
    val cropZoomProgress = remember { Animatable(0f) }
    // 松手后延迟提交：给用户 1 秒的继续调整/其他操作窗口，期间有任何操作都会取消
    var cropCommitJob by remember { mutableStateOf<Job?>(null) }
    // 裁切期间把屏幕左右边缘的手势让给应用，拖动边缘手柄不会被系统返回抢走
    val rootView = LocalView.current
    val cropDensity = LocalDensity.current
    DisposableEffect(crop != null) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (crop != null) {
                rootView.post {
                    if (crop == null) return@post
                    val w = rootView.width
                    val h = rootView.height
                    val edge = (48 * cropDensity.density).toInt().coerceAtLeast(1)
                    if (w > 0 && h > 0) {
                        runCatching {
                            rootView.systemGestureExclusionRects = listOf(
                                android.graphics.Rect(0, 0, edge, h),
                                android.graphics.Rect(w - edge, 0, w, h),
                            )
                        }
                    }
                }
            } else {
                runCatching { rootView.systemGestureExclusionRects = emptyList() }
            }
        }
        onDispose {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching { rootView.systemGestureExclusionRects = emptyList() }
            }
        }
    }
    LaunchedEffect(cropZoom) {
        val zoom = cropZoom ?: return@LaunchedEffect
        cropZoomProgress.snapTo(0f)
        cropZoomProgress.animateTo(1f, tween(320))
        if (cropZoom === zoom) {
            cropZoom = null
            // 等过渡层彻底移除后再回收；若这张图已经交给预览区，就不能再回收
            delay(120)
            if (preview !== zoom.bitmap) runCatching { zoom.bitmap.recycle() }
        }
    }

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

    /** 取消待执行的裁切提交（切页、旋转、滤镜、退出裁切等操作前都要调用）。 */
    fun cancelCropCommit() {
        cropCommitJob?.cancel()
        cropCommitJob = null
    }

    fun closeMenus() {
        rotateMenu = false
        filterMenu = false
        moreMenu = false
    }

    /** 立即退出裁切（切页、旋转、滤镜、删除等场景），底图是预览位图，不做回收。 */
    fun closeCrop() {
        cancelCropCommit()
        val state = crop
        crop = null
        scope.launch { cropEnter.snapTo(0f) }
        // 原图底图是本页解码出来的，等一帧画完再回收，避免画布还在用它
        if (state != null && state.owned) {
            scope.launch {
                delay(120)
                runCatching { state.bitmap.recycle() }
            }
        }
    }

    /** 再点一次「裁切」：先缩放回整页尺寸，再卸载裁切层。 */
    fun exitCrop() {
        cancelCropCommit()
        val state = crop ?: return
        scope.launch {
            cropEnter.animateTo(0f, tween(200))
            crop = null
            if (state.owned) {
                delay(80)
                runCatching { state.bitmap.recycle() }
            }
        }
    }

    fun setFilter(filter: Int) {
        val page = doc.pages.getOrNull(index) ?: return
        if (crop != null) closeCrop()
        page.filter = filter
        store.persist()
        reload()
    }

    fun rotatePage(degrees: Float) {
        val page = doc.pages.getOrNull(index) ?: return
        if (crop != null) closeCrop()
        busy = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                val src = BitmapUtil.decodeFile(page.file.path, 2600) ?: return@withContext false
                val out = BitmapUtil.rotate(src, degrees)
                if (out !== src) src.recycle()
                val saved = BitmapUtil.saveJpeg(out, page.file)
                out.recycle()
                if (saved) {
                    // 旋转即重置裁切基准：旧原图与裁切矩形都基于旋转前的画面，必须作废
                    val origin = page.origin
                    page.origin = null
                    page.crop = null
                    if (origin != null && origin != page.file) runCatching { origin.delete() }
                    store.persist()
                }
                saved
            }
            busy = false
            if (ok) reload()
        }
    }

    /**
     * 进入裁切：
     * ① 没裁切过的页面直接用已显示的预览图当底图，并放大到裁切框；
     * ② 裁切过的页面解码未裁剪原图当底图，预览显示整张原图、框停在上次裁切的位置，
     *    这样可以把框往外拉回原始尺寸，也可以继续往里缩。
     */
    fun openCrop() {
        if (busy) return
        cancelCropCommit()
        val page = doc.pages.getOrNull(index) ?: return
        val originFile = page.origin?.takeIf { it.exists() }
        if (originFile == null) {
            val bmp = preview ?: return
            if (bmp.isRecycled) return
            val w = bmp.width.toFloat()
            val h = bmp.height.toFloat()
            val rect = Rect(w * 0.02f, h * 0.02f, w * 0.98f, h * 0.98f)
            cropRect = rect
            // 过渡目标：裁切框刚好铺满预览区
            cropEnterScale = (w / (rect.width).coerceAtLeast(1f)).coerceIn(1f, 4f)
            cropEnterCenter = Offset(
                (rect.center.x / w) - 0.5f,
                (rect.center.y / h) - 0.5f,
            )
            crop = PageCrop(bmp, index)
            scope.launch {
                cropEnter.snapTo(0f)
                cropEnter.animateTo(1f, tween(260))
            }
            return
        }
        busy = true
        scope.launch {
            val src = withContext(Dispatchers.IO) { BitmapUtil.decodeFile(originFile.path, 2600) }
            busy = false
            if (src == null) return@launch
            val w = src.width.toFloat()
            val h = src.height.toFloat()
            val saved = page.crop
            cropRect = if (saved != null && saved.size == 4) {
                Rect(
                    (saved[0] * w).coerceIn(0f, w - 1f),
                    (saved[1] * h).coerceIn(0f, h - 1f),
                    (saved[2] * w).coerceIn(1f, w),
                    (saved[3] * h).coerceIn(1f, h),
                )
            } else {
                Rect(0f, 0f, w, h)
            }
            // 整图视图：不放大到裁切框，框外的画面要能看见
            cropEnterScale = 1f
            cropEnterCenter = Offset.Zero
            crop = PageCrop(src, index, owned = true)
            cropEnter.snapTo(0f)
        }
    }

    /** 松手即完成：按当前裁切框从原图精确裁剪写回，不阻塞界面，再用缩放动画铺满预览区。 */
    fun applyCrop() {
        val state = crop ?: return
        val page = doc.pages.getOrNull(index) ?: run { crop = null; return }
        val bmp = state.bitmap
        val w = bmp.width.toFloat()
        val h = bmp.height.toFloat()
        val left = cropRect.left.coerceIn(0f, w - 1f)
        val top = cropRect.top.coerceIn(0f, h - 1f)
        val right = cropRect.right.coerceIn(left + 1f, w)
        val bottom = cropRect.bottom.coerceIn(top + 1f, h)
        val nl = left / w
        val nt = top / h
        val nr = right / w
        val nb = bottom / h
        // 框选范围没变化时不写盘：裁切过的页面恢复成原始画面，没裁切过的直接退出
        if (nl <= 0.001f && nt <= 0.001f && nr >= 0.999f && nb >= 0.999f) {
            if (page.origin != null) {
                crop = null
                scope.launch {
                    cropEnter.snapTo(0f)
                    withContext(Dispatchers.IO) { store.restoreOriginal(doc, index) }
                    reload()
                }
                if (state.owned) {
                    scope.launch {
                        delay(120)
                        runCatching { state.bitmap.recycle() }
                    }
                }
            } else {
                exitCrop()
            }
            return
        }
        val cropWidthFraction = (nr - nl).coerceIn(0.05f, 1f)
        val centerXFraction = (nl + nr) / 2f - 0.5f
        val centerYFraction = (nt + nb) / 2f - 0.5f
        crop = null
        scope.launch {
            cropEnter.snapTo(0f)
            val cropped = withContext(Dispatchers.IO) {
                // 首次裁切先把当前页存一份原图基准，之后每次都从原图裁，避免反复裁损失画质
                val origin = store.ensureOrigin(doc, index) ?: return@withContext null
                val out = cropPageRegion(origin, nl, nt, nr, nb) ?: return@withContext null
                val ok = store.applyCropResult(
                    doc, index, out, origin,
                    floatArrayOf(nl, nt, nr, nb),
                )
                if (!ok) {
                    out.recycle()
                    return@withContext null
                }
                out
            } ?: return@launch
            // 直接把裁剪结果当作当前预览：避免过渡层与旧预览双图叠加造成抽搐
            preview = cropped
            cropZoom = CropZoom(
                bitmap = cropped,
                oldWidth = w.toInt(),
                oldHeight = h.toInt(),
                cropWidthFraction = cropWidthFraction,
                centerXFraction = centerXFraction,
                centerYFraction = centerYFraction,
            )
            reload()
            if (state.owned) {
                delay(120)
                runCatching { state.bitmap.recycle() }
            }
        }
    }

    /** 松手后停顿 1 秒再提交：期间再次拖动或做其它操作都会取消并重新计时。 */
    fun scheduleCropCommit() {
        cancelCropCommit()
        cropCommitJob = scope.launch {
            delay(1000)
            cropCommitJob = null
            applyCrop()
        }
    }

    fun deletePage() {
        if (crop != null) closeCrop()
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
        closeMenus()
        cancelCropCommit()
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

    fun printDoc() {
        closeMenus()
        cancelCropCommit()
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
                // 打印链路统一用 file:// URI：绝对路径在预览/渲染侧走 contentResolver 会打不开
                navigator.push(
                    Route.PrintSetup(
                        files = listOf(
                            PrintFile("PDF", Uri.fromFile(File(path)).toString(), doc.name),
                        ),
                    ),
                )
            }
        }
    }

    val content: @Composable (PaddingValues) -> Unit = { innerPadding ->
        val uiMode = LocalUiMode.current
        val surface = if (uiMode == UiMode.Miuix) MiuixTheme.colorScheme.surface
        else MaterialTheme.colorScheme.surface
        val canvasBg = if (isInDarkTheme()) Color(0xFF1B1C1E) else Color(0xFFF1F2F4)
        val outline = if (uiMode == UiMode.Miuix) MiuixTheme.colorScheme.outline
        else MaterialTheme.colorScheme.outlineVariant
        val currentFilter = doc.pages.getOrNull(index)?.filter ?: Filters.ORIGINAL
        // 工具条弹层选项：弹层渲染在页面根部，列表在这里统一构造
        val rotateItems = listOf(
            ScanMenuItem(
                label = stringResource(R.string.hp_scan_rotate_90),
                onClick = { rotatePage(90f) },
            ),
            ScanMenuItem(
                label = stringResource(R.string.hp_scan_rotate_180),
                onClick = { rotatePage(180f) },
            ),
        )
        val filterItems = Filters.all.map { f ->
            ScanMenuItem(
                label = stringResource(filterLabel(f)),
                selected = currentFilter == f,
                onClick = { setFilter(f) },
            )
        }
        val moreItems = listOf(
            ScanMenuItem(
                label = stringResource(R.string.hp_scan_export_pdf),
                onClick = { export(pdf = true) },
            ),
            ScanMenuItem(
                label = stringResource(R.string.hp_scan_export_images),
                onClick = { export(pdf = false) },
            ),
            ScanMenuItem(
                label = stringResource(R.string.hp_scan_ocr_title),
                onClick = { navigator.push(Route.ScanOcr(doc.id)) },
            ),
        )

        // 弹层柔光玻璃的采样源：录制页面内容；不支持模糊时退回纯色底
        val popupBlur = rememberBlurBackdrop(LocalEnableBlur.current && uiMode == UiMode.Miuix)
        Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (popupBlur != null) Modifier.layerBackdrop(popupBlur) else Modifier),
        ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(surface),
        ) {
            // 预览画布：浅色底 + 白色纸张，对齐小米媒体编辑器；裁剪直接在本区域完成
            // 裁切态加大画布边距，让裁切框与手柄远离屏幕边缘的返回手势区；
            // 内边距固定，保证进出裁切时图片尺寸连续、不跳动
            val inCrop = crop != null
            val imagePad = 12.dp
            val canvasHPad by animateDpAsState(
                targetValue = if (inCrop) 26.dp else 14.dp,
                animationSpec = tween(220),
                label = "cropCanvasHPad",
            )
            val canvasVPad by animateDpAsState(
                targetValue = if (inCrop) 12.dp else 8.dp,
                animationSpec = tween(220),
                label = "cropCanvasVPad",
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = canvasHPad, vertical = canvasVPad)
                    .clip(RoundedCornerShape(22.dp))
                    .background(canvasBg)
                    .onSizeChanged { canvasSize = it },
                contentAlignment = Alignment.Center,
            ) {
                val p = preview
                val cropTarget = crop
                if (cropTarget != null) {
                    // 就地裁剪：底图 + 叠加裁切框，进入时放大到裁切框，退出时缩回整页
                    val bmpW = cropTarget.bitmap.width.toFloat()
                    val bmpH = cropTarget.bitmap.height.toFloat()
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clipToBounds()
                            .graphicsLayer {
                                val pad = imagePad.toPx()
                                val availW = (size.width - pad * 2f).coerceAtLeast(1f)
                                val availH = (size.height - pad * 2f).coerceAtLeast(1f)
                                val fit = min(availW / bmpW, availH / bmpH)
                                val dw = bmpW * fit
                                val dh = bmpH * fit
                                val progress = cropEnter.value
                                val s = 1f + (cropEnterScale - 1f) * progress
                                scaleX = s
                                scaleY = s
                                translationX = -cropEnterCenter.x * dw * s * progress
                                translationY = -cropEnterCenter.y * dh * s * progress
                            },
                    ) {
                        Image(
                            bitmap = cropTarget.bitmap.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(imagePad),
                        )
                        CropOverlay(
                            bitmap = cropTarget.bitmap,
                            rect = cropRect,
                            onRectChange = { cropRect = it },
                            onDragStart = { cancelCropCommit() },
                            onCommit = { scheduleCropCommit() },
                            modifier = Modifier.fillMaxSize().padding(imagePad).clipToBounds(),
                        )
                    }
                } else if (p != null && !p.isRecycled && cropZoom == null) {
                    // 裁剪过渡期间只画过渡层，两层同时缩放会互相打架出现抽搐
                    Image(
                        bitmap = p.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().padding(imagePad),
                    )
                }
                // 裁剪结果过渡：新图先落在裁剪框的位置与大小，再放大铺满预览区
                val zoom = cropZoom
                if (zoom != null && canvasSize.width > 0 && canvasSize.height > 0 && !zoom.bitmap.isRecycled) {
                    val padPx = with(LocalDensity.current) { 12.dp.toPx() }
                    val availW = (canvasSize.width - padPx * 2f).coerceAtLeast(1f)
                    val availH = (canvasSize.height - padPx * 2f).coerceAtLeast(1f)
                    val fitOld = min(availW / zoom.oldWidth, availH / zoom.oldHeight)
                    val fitNew = min(availW / zoom.bitmap.width, availH / zoom.bitmap.height)
                    val startScale = (
                        (zoom.cropWidthFraction * zoom.oldWidth * fitOld) /
                            (zoom.bitmap.width * fitNew)
                        ).coerceIn(0.1f, 1f)
                    val offsetX = zoom.centerXFraction * zoom.oldWidth * fitOld
                    val offsetY = zoom.centerYFraction * zoom.oldHeight * fitOld
                    Image(
                        bitmap = zoom.bitmap.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp)
                            .graphicsLayer {
                                val t = cropZoomProgress.value
                                val s = startScale + (1f - startScale) * t
                                scaleX = s
                                scaleY = s
                                translationX = offsetX * (1f - t)
                                translationY = offsetY * (1f - t)
                                alpha = t
                            },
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

            // 页面缩略图（裁切时也保留，方便直接切页）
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
                        onClick = {
                            if (crop != null) closeCrop()
                            index = i
                        },
                    )
                }
                item {
                    Box(
                        modifier = Modifier
                            .size(width = 56.dp, height = 74.dp)
                            .border(1.dp, outline, RoundedCornerShape(8.dp))
                            .clickable { showScanCapture = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.hp_scan_add_page))
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // 底部工具条：点图标弹出与设置页下拉一致的弹层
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
                    closeMenus()
                    // 再点一次「裁切」：缩放回整页尺寸并退出裁切
                    if (crop != null) exitCrop() else openCrop()
                }
                ScanToolPopupItem(
                    icon = Icons.Outlined.RotateRight,
                    label = stringResource(R.string.hp_scan_rotate),
                    expanded = rotateMenu,
                    onOpen = {
                        filterMenu = false
                        moreMenu = false
                        rotateMenu = true
                        cancelCropCommit()
                    },
                    onDismiss = { rotateMenu = false },
                    items = rotateItems,
                    onBounds = { rotateAnchor = it },
                )
                ScanToolPopupItem(
                    icon = Icons.Rounded.Tune,
                    label = stringResource(R.string.hp_scan_filter),
                    expanded = filterMenu,
                    onOpen = {
                        rotateMenu = false
                        moreMenu = false
                        filterMenu = true
                        cancelCropCommit()
                    },
                    onDismiss = { filterMenu = false },
                    items = filterItems,
                    onBounds = { filterAnchor = it },
                )
                ScanToolItem(
                    icon = Icons.Outlined.Print,
                    label = stringResource(R.string.hp_print_button),
                ) {
                    closeMenus()
                    printDoc()
                }
                ScanToolPopupItem(
                    icon = Icons.Rounded.MoreVert,
                    label = stringResource(R.string.hp_scan_more),
                    expanded = moreMenu,
                    onOpen = {
                        rotateMenu = false
                        filterMenu = false
                        moreMenu = true
                        cancelCropCommit()
                    },
                    onDismiss = { moreMenu = false },
                    items = moreItems,
                    onBounds = { moreAnchor = it },
                )
            }

            Spacer(
                Modifier.height(
                    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() +
                        WindowInsets.captionBar.asPaddingValues().calculateBottomPadding(),
                ),
            )
        }

            }
        // 采样层到此结束，弹层画在外层 Box 里，避免被录进自己的采样源

        // 玻璃下拉弹层：放在页面根部全屏 Box 内、采样层之外，避免参与工具条测量
        if (uiMode == UiMode.Miuix) {
            val glassBackdrop = popupBlur ?: rememberTintBackdrop()
            GlassToolMenu(
                show = rotateMenu,
                anchorBounds = rotateAnchor,
                backdrop = glassBackdrop,
                items = rotateItems,
                onDismiss = { rotateMenu = false },
            )
            GlassToolMenu(
                show = filterMenu,
                anchorBounds = filterAnchor,
                backdrop = glassBackdrop,
                items = filterItems,
                onDismiss = { filterMenu = false },
            )
            GlassToolMenu(
                show = moreMenu,
                anchorBounds = moreAnchor,
                backdrop = glassBackdrop,
                items = moreItems,
                onDismiss = { moreMenu = false },
            )
        }
        }
    }

    val title = doc.name
    when (LocalUiMode.current) {
        UiMode.Miuix -> DocMiuix(title, { navigator.pop() }, { askDelete = true }, content)
        UiMode.Material -> DocMaterial(title, { navigator.pop() }, { askDelete = true }, content)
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

    // 弹窗取景继续扫描：收起后刷新页面预览，新拍的页已追加进同一文档
    if (showScanCapture) {
        ScanCaptureDialog(
            initialDocId = doc.id,
            onDismiss = {
                showScanCapture = false
                reload()
            },
            onOpenDoc = {
                showScanCapture = false
                reload()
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

/** 只解码裁切区域（归一化矩形），避免为了裁切再整图解码；超长边限制在 2600 内。 */
private fun cropPageRegion(file: File, nl: Float, nt: Float, nr: Float, nb: Float): Bitmap? = runCatching {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, opts)
    if (opts.outWidth <= 0 || opts.outHeight <= 0) return@runCatching null
    val left = (nl * opts.outWidth).toInt().coerceIn(0, opts.outWidth - 1)
    val top = (nt * opts.outHeight).toInt().coerceIn(0, opts.outHeight - 1)
    val right = (nr * opts.outWidth).toInt().coerceIn(left + 1, opts.outWidth)
    val bottom = (nb * opts.outHeight).toInt().coerceIn(top + 1, opts.outHeight)
    val regionW = right - left
    val regionH = bottom - top
    var sample = 1
    while (max(regionW, regionH) / sample > 2600) sample *= 2
    val decoder = BitmapRegionDecoder.newInstance(file.path, false) ?: return@runCatching null
    val out = decoder.decodeRegion(
        android.graphics.Rect(left, top, right, bottom),
        BitmapFactory.Options().apply { inSampleSize = sample },
    )
    decoder.recycle()
    out
}.getOrNull()

/** 裁切框的 8 个方向手柄，[Move] 表示拖动整个框。 */
private enum class CropHandle { None, Move, TopLeft, Top, TopRight, Right, BottomRight, Bottom, BottomLeft, Left }

/** 把 [bitmap] 按 FIT 放进 [size] 后实际占用的矩形。 */
private fun fitRect(size: Size, bitmap: Bitmap): Rect {
    if (size.width <= 0f || size.height <= 0f || bitmap.width <= 0 || bitmap.height <= 0) return Rect.Zero
    val scale = min(size.width / bitmap.width, size.height / bitmap.height)
    val w = bitmap.width * scale
    val h = bitmap.height * scale
    val left = (size.width - w) / 2f
    val top = (size.height - h) / 2f
    return Rect(left, top, left + w, top + h)
}

/**
 * 预览区内的就地裁切层：遮罩 + 三分线 + 8 个手柄。
 * 拖动只更新 [rect]（图片像素坐标），松手回调 [onCommit] 由外部决定何时真正提交。
 */
@Composable
private fun CropOverlay(
    bitmap: Bitmap,
    rect: Rect,
    onRectChange: (Rect) -> Unit,
    onDragStart: () -> Unit,
    onCommit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val currentRect by rememberUpdatedState(rect)
    val changeRect by rememberUpdatedState(onRectChange)
    val startDrag by rememberUpdatedState(onDragStart)
    val commit by rememberUpdatedState(onCommit)
    val minSizePx = with(density) { 56.dp.toPx() }
    val touchPx = with(density) { 26.dp.toPx() }
    val handleLong = with(density) { 20.dp.toPx() }
    val handleThick = with(density) { 3.dp.toPx() }
    val borderPx = with(density) { 2.dp.toPx() }

    Canvas(
        modifier = modifier.pointerInput(bitmap) {
            var mode = CropHandle.None
            var scale = 1f
            var dirty = false
            detectDragGestures(
                onDragStart = { offset ->
                    startDrag()
                    val bounds = fitRect(Size(size.width.toFloat(), size.height.toFloat()), bitmap)
                    scale = if (bitmap.width > 0) bounds.width / bitmap.width else 0f
                    dirty = false
                    if (scale > 0f) {
                        val p = Offset((offset.x - bounds.left) / scale, (offset.y - bounds.top) / scale)
                        val r = currentRect
                        val tol = touchPx / scale
                        val nearLeft = abs(p.x - r.left) <= tol
                        val nearRight = abs(p.x - r.right) <= tol
                        val nearTop = abs(p.y - r.top) <= tol
                        val nearBottom = abs(p.y - r.bottom) <= tol
                        mode = when {
                            nearLeft && nearTop -> CropHandle.TopLeft
                            nearRight && nearTop -> CropHandle.TopRight
                            nearLeft && nearBottom -> CropHandle.BottomLeft
                            nearRight && nearBottom -> CropHandle.BottomRight
                            nearLeft -> CropHandle.Left
                            nearRight -> CropHandle.Right
                            nearTop -> CropHandle.Top
                            nearBottom -> CropHandle.Bottom
                            r.contains(p) -> CropHandle.Move
                            else -> CropHandle.None
                        }
                    } else {
                        mode = CropHandle.None
                    }
                },
                onDrag = { change, dragAmount ->
                    change.consume()
                    if (mode == CropHandle.None || scale <= 0f) return@detectDragGestures
                    val dx = dragAmount.x / scale
                    val dy = dragAmount.y / scale
                    val r = currentRect
                    val bw = bitmap.width.toFloat()
                    val bh = bitmap.height.toFloat()
                    val minPx = (minSizePx / scale).coerceAtMost(min(bw, bh) / 2f)
                    var left = r.left
                    var top = r.top
                    var right = r.right
                    var bottom = r.bottom
                    if (mode == CropHandle.Move) {
                        val w = right - left
                        val h = bottom - top
                        left = (left + dx).coerceIn(0f, (bw - w).coerceAtLeast(0f))
                        top = (top + dy).coerceIn(0f, (bh - h).coerceAtLeast(0f))
                        right = left + w
                        bottom = top + h
                    } else {
                        if (mode == CropHandle.Left || mode == CropHandle.TopLeft || mode == CropHandle.BottomLeft) {
                            left = (left + dx).coerceIn(0f, right - minPx)
                        }
                        if (mode == CropHandle.Right || mode == CropHandle.TopRight || mode == CropHandle.BottomRight) {
                            right = (right + dx).coerceIn(left + minPx, bw)
                        }
                        if (mode == CropHandle.Top || mode == CropHandle.TopLeft || mode == CropHandle.TopRight) {
                            top = (top + dy).coerceIn(0f, bottom - minPx)
                        }
                        if (mode == CropHandle.Bottom || mode == CropHandle.BottomLeft || mode == CropHandle.BottomRight) {
                            bottom = (bottom + dy).coerceIn(top + minPx, bh)
                        }
                    }
                    changeRect(Rect(left, top, right, bottom))
                    dirty = true
                },
                onDragEnd = { if (dirty) commit() },
                onDragCancel = { },
            )
        },
    ) {
        if (bitmap.isRecycled) return@Canvas
        val bounds = fitRect(size, bitmap)
        if (bounds.width <= 0f || bounds.height <= 0f) return@Canvas
        val s = bounds.width / bitmap.width
        val r = Rect(
            bounds.left + rect.left * s,
            bounds.top + rect.top * s,
            bounds.left + rect.right * s,
            bounds.top + rect.bottom * s,
        )
        // 框外遮罩
        val scrim = Color.Black.copy(alpha = 0.55f)
        drawRect(scrim, Offset(bounds.left, bounds.top), Size(bounds.width, (r.top - bounds.top).coerceAtLeast(0f)))
        drawRect(scrim, Offset(bounds.left, r.bottom), Size(bounds.width, (bounds.bottom - r.bottom).coerceAtLeast(0f)))
        drawRect(scrim, Offset(bounds.left, r.top), Size((r.left - bounds.left).coerceAtLeast(0f), r.height))
        drawRect(scrim, Offset(r.right, r.top), Size((bounds.right - r.right).coerceAtLeast(0f), r.height))
        // 三分线（与页面强调色一致的黄色，半透明）
        val grid = ScanYellow.copy(alpha = 0.55f)
        val gridStroke = 1.dp.toPx()
        for (i in 1..2) {
            val x = r.left + r.width * i / 3f
            drawLine(grid, Offset(x, r.top), Offset(x, r.bottom), gridStroke)
            val y = r.top + r.height * i / 3f
            drawLine(grid, Offset(r.left, y), Offset(r.right, y), gridStroke)
        }
        // 边框与 8 个手柄（与页面强调色一致的黄色）
        drawRect(ScanYellow, r.topLeft, r.size, style = Stroke(borderPx))
        val cx = (r.left + r.right) / 2f
        val cy = (r.top + r.bottom) / 2f
        val halfLong = handleLong / 2f
        val halfThick = handleThick / 2f
        val radius = CornerRadius(halfThick)
        fun hBar(x: Float, y: Float) {
            drawRoundRect(
                ScanYellow,
                Offset(x - halfLong, y - halfThick),
                Size(handleLong, handleThick),
                radius,
            )
        }
        fun vBar(x: Float, y: Float) {
            drawRoundRect(
                ScanYellow,
                Offset(x - halfThick, y - halfLong),
                Size(handleThick, handleLong),
                radius,
            )
        }
        hBar(r.left, r.top)
        hBar(r.right, r.top)
        hBar(r.left, r.bottom)
        hBar(r.right, r.bottom)
        hBar(cx, r.top)
        hBar(cx, r.bottom)
        vBar(r.left, cy)
        vBar(r.right, cy)
    }
}

/** 工具条弹层里的一项。 */
private class ScanMenuItem(
    val label: String,
    val selected: Boolean = false,
    val onClick: () -> Unit,
)

@Composable
private fun ScanToolItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val isMiuix = LocalUiMode.current == UiMode.Miuix
    val tint = if (isMiuix) MiuixTheme.colorScheme.onBackground
    else MaterialTheme.colorScheme.onSurface
    val strongHaptic = rememberEdgeHaptic()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    // 只保留按压反馈：按下轻微缩小并降低透明度，不加底色也不变色
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = tween(90),
        label = "scanToolScale",
    )
    val alpha by animateFloatAsState(
        targetValue = if (pressed) 0.65f else 1f,
        animationSpec = tween(90),
        label = "scanToolAlpha",
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
            }
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = interaction,
                indication = null,
            ) {
                strongHaptic()
                onClick()
            }
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(22.dp),
        )
        Text(
            label,
            color = tint.copy(alpha = 0.78f),
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 带选项弹层的工具图标：弹层样式与「设置 → 界面风格」一致，
 * Miuix 用玻璃下拉（弹层本体由页面根部的 [GlassToolMenu] 渲染），Material 用分段样式的可选中菜单。
 */
@Composable
private fun ScanToolPopupItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    expanded: Boolean,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    items: List<ScanMenuItem>,
    onBounds: (Rect) -> Unit,
) {
    if (LocalUiMode.current == UiMode.Miuix) {
        val gap = with(LocalDensity.current) { 24.dp.toPx() }
        Box(
            modifier = Modifier.onGloballyPositioned { coords ->
                // 弹层贴在锚点底边向上展开：把锚点上移到图标顶部再留出间距，
                // 弹层就完整落在工具条上方，不压住图标
                val b = coords.boundsInWindow()
                onBounds(Rect(b.left, b.top - b.height - gap, b.right, b.top - gap))
            },
        ) {
            ScanToolItem(
                icon = icon,
                label = label,
                onClick = onOpen,
            )
        }
    } else {
        var anchorOffset by remember { mutableStateOf(IntOffset.Zero) }
        Box(modifier = Modifier.trackPressPosition { anchorOffset = it.round() }) {
            ScanToolItem(
                icon = icon,
                label = label,
                onClick = onOpen,
            )
            OffsetAnchoredExpressiveMenu(
                expanded = expanded,
                onDismissRequest = onDismiss,
                anchorOffset = anchorOffset,
            ) {
                items.forEachIndexed { index, item ->
                    SelectableDropdownMenuItem(
                        text = { Text(item.label) },
                        selected = item.selected,
                        onClick = {
                            onDismiss()
                            item.onClick()
                        },
                        shapes = MenuDefaults.itemShape(index = index, count = items.size),
                        selectedLeadingIcon = {
                            Icon(
                                Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(MenuDefaults.LeadingIconSize),
                            )
                        },
                    )
                }
            }
        }
    }
}

/** 与「设置 → 界面风格」同款的柔光玻璃下拉弹层，渲染在页面根部避开工具条测量。 */
@Composable
private fun BoxScope.GlassToolMenu(
    show: Boolean,
    anchorBounds: Rect,
    backdrop: Backdrop,
    items: List<ScanMenuItem>,
    onDismiss: () -> Unit,
) {
    GlassDropdownPopup(
        show = show,
        onDismissRequest = onDismiss,
        anchorBounds = anchorBounds,
        backdrop = backdrop,
    ) {
        items.forEach { item ->
            GlassPopupItem(
                text = item.label,
                onClick = {
                    onDismiss()
                    item.onClick()
                },
                selected = item.selected,
            )
        }
    }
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
