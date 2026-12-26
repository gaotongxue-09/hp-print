@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")

package com.hpprint.app.ui.screen.scan

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Redo
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.hpprint.app.R
import com.hpprint.app.data.scan.core.BitmapUtil
import com.hpprint.app.data.scan.core.Doc
import com.hpprint.app.data.scan.core.DocStore
import com.hpprint.app.data.scan.core.Exporter
import com.hpprint.app.data.scan.core.Filters
import com.hpprint.app.data.scan.core.Page
import com.hpprint.app.ui.LocalUiMode
import com.hpprint.app.ui.UiMode
import com.hpprint.app.ui.component.glass.GlassDialogActionButton
import com.hpprint.app.ui.component.glass.GlassDialogHost
import com.hpprint.app.ui.component.glass.GlassMotionPopupGroup
import com.hpprint.app.ui.component.glass.GlassMotionSurface
import com.hpprint.app.ui.component.glass.LocalGlassMotionGroup
import com.hpprint.app.ui.component.glass.MotionGlassPopupItem
import com.hpprint.app.ui.component.glass.glassMotionInverse
import com.hpprint.app.ui.component.glass.glassMotionLeaderLayer
import com.hpprint.app.ui.component.glass.glassMotionNode
import com.hpprint.app.ui.component.glass.rememberGlassMotionGroup
import com.hpprint.app.ui.component.material.ExpressiveDialog
import com.hpprint.app.ui.component.material.ExpressiveScaffold
import com.hpprint.app.ui.component.rememberTintBackdrop
import com.hpprint.app.ui.navigation3.LocalNavigator
import com.hpprint.app.ui.navigation3.PrintFile
import com.hpprint.app.ui.navigation3.Route
import com.hpprint.app.ui.theme.LocalEnableBlur
import com.hpprint.app.ui.theme.isInDarkTheme
import com.hpprint.app.ui.util.pressShrink
import com.hpprint.app.ui.util.rememberBlurBackdrop
import com.hpprint.app.ui.util.rememberEdgeHaptic
import com.hpprint.app.ui.util.rememberMotionHaptics
import com.hpprint.app.ui.util.rememberSliderEdgeHaptics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Slider as MiuixSlider
import top.yukonga.miuix.kmp.basic.SliderDefaults
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.glass.GlassDropdownPopupContent
import top.yukonga.miuix.kmp.glass.GlassPopupAnchor
import top.yukonga.miuix.kmp.glass.GlassPopupDefaults
import top.yukonga.miuix.kmp.glass.GlassPopupSizing
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.glass.rememberGlassPopupAnchor
import top.yukonga.miuix.kmp.utils.MiuixPopupUtils
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 裁切中的底图。首次裁切直接用已显示的预览图（[owned] = false，预览区仍持有它）；
 * 再次裁切时解码的是未裁剪原图（[owned] = true，退出裁切后需要回收）。
 */
private class PageCrop(val bitmap: Bitmap, val index: Int, val owned: Boolean = false)

/** MIUI 媒体编辑器风格强调色。 */
private val ScanYellow = Color(0xFFFABB06)
private val ScanYellowContent = Color(0xFF1A1A1A)

/** 底部主标签：裁切 / 调节 / 滤镜，点击直接切换面板，不再弹层。 */
private enum class ScanTab { Crop, Adjust, Filter }

/** 裁切面板里的子工具。 */
private enum class CropSubTool { Aspect, Rotate }

/** 裁切比例选项：第一项为自由裁切，其余为固定宽高比（宽/高），同时包含横屏与竖屏尺寸。 */
private enum class CropRatio(val ratio: Float?) {
    Free(null),
    Square(1f),
    R4x3(4f / 3f),
    R3x4(3f / 4f),
    R16x9(16f / 9f),
    R9x16(9f / 16f),
    R3x2(3f / 2f),
    R2x3(2f / 3f),
    A4(210f / 297f),
    A4Landscape(297f / 210f),
    A5Landscape(210f / 148f),
}

/** 一页的编辑快照（撤销/重做用），文件副本落在缓存目录。 */
private class PageSnapshot(
    val srcFile: File,
    val srcOrigin: File?,
    val crop: FloatArray?,
    val filter: Int,
    val filterStrength: Float,
    val brightness: Float,
    val contrast: Float,
    val saturation: Float,
    val sharpness: Float,
    val rotation: Float = 0f,
) {
    var fileCopy: File? = null
    var originCopy: File? = null

    fun deleteCopies() {
        runCatching { fileCopy?.delete() }
        runCatching { originCopy?.delete() }
    }
}

private class PageHistory {
    val undo = ArrayDeque<PageSnapshot>()
    val redo = ArrayDeque<PageSnapshot>()
}

/** 弹层里的一项。 */
private class ScanMenuItem(
    val label: String,
    val selected: Boolean = false,
    val onClick: () -> Unit,
)

/** 多页扫描文档：逐页预览、裁切/调节/滤镜、旋转翻转、撤销重做、页面管理、导出/打印/OCR。 */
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
    // 当前预览位图对应的 version：用于等待新预览加载完成后再进入裁切
    var previewVersion by remember { mutableIntStateOf(-1) }
    var index by remember { mutableIntStateOf(0) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    var crop by remember { mutableStateOf<PageCrop?>(null) }
    // 裁切提交中：防止重复点击
    var cropBusy by remember { mutableStateOf(false) }
    // 预览就绪后自动进入裁切（首屏 / 切回裁切标签 / 几何变换后）
    var pendingCrop by remember { mutableStateOf(true) }
    // 底部标签与裁切子工具
    var tab by remember { mutableStateOf(ScanTab.Crop) }
    var cropSubTool by remember { mutableStateOf(CropSubTool.Aspect) }
    // 右上角「⋮」弹层
    var moreMenu by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }
    var showScanCapture by remember { mutableStateOf(false) }
    var showPageManager by remember { mutableStateOf(false) }
    // 就地裁切
    var cropRect by remember { mutableStateOf(Rect.Zero) }
    var cropRatio by remember { mutableStateOf(CropRatio.Free) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    // 旋转/拉直的待定角度（-45..45）：只做实时预览，不写盘、不裁切，
    // 离开旋转、提交裁切、保存/导出时才一次性烘焙进页面位图
    var straighten by remember { mutableFloatStateOf(0f) }
    // 滑块实时预览：拖动期间用低分辨率 + 短暂防抖，松手后落盘
    var adjusting by remember { mutableStateOf(false) }
    var editUndoRecorded by remember { mutableStateOf(false) }
    // 撤销/重做历史（按页索引）
    val histDir = remember(docId) {
        File(context.cacheDir, "scan_hist_$docId").apply { mkdirs() }
    }
    val histories = remember(docId) { mutableMapOf<Int, PageHistory>() }
    var historyVersion by remember { mutableIntStateOf(0) }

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

    DisposableEffect(Unit) {
        onDispose {
            // 页面退出时 Compose 可能仍在绘制最后一帧，此时 recycle 位图会直接闪退，交给 GC 回收。
            runCatching { histDir.deleteRecursively() }
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { version++ }

    fun reload() {
        version++
    }

    fun scheduleRecycle(bmp: Bitmap) {
        // 旧预览图不手动 recycle：绘制/动画期间内容可能仍引用旧位图，
        // 提前回收会触发 "trying to use a recycled bitmap" 闪退，交给 GC 处理。
    }

    /** 退出裁切后延迟回收底图：等画布不再引用它再回收。 */
    fun releaseCropBitmap(state: PageCrop) {
        scheduleRecycle(state.bitmap)
    }

    /**
     * 把待定角度烘焙进页面位图：旋转「未裁剪原图」并按外接矩形扩展画布，
     * 整幅内容一点不裁；裁切框会同时映射到旋转后的坐标系，因此旋转与裁切能任意顺序叠加。
     * [rectN] 为相对未裁剪原图的归一化矩形，null 时沿用页面上已有的裁切框。
     */
    suspend fun bakeRotation(pageIndex: Int, angle: Float, rectN: FloatArray?): Boolean {
        if (abs(angle) < 0.05f) return true
        if (doc.pages.getOrNull(pageIndex) == null) return false
        val rect = rectN ?: doc.pages.getOrNull(pageIndex)?.crop
        val ok = withContext(Dispatchers.IO) {
            runCatching { bakeRotationIo(store, doc, pageIndex, angle, rect) }.getOrDefault(false)
        }
        if (ok && pageIndex == index) straighten = 0f
        return ok
    }

    /** 导出/打印前把其它页遗留的待定角度一并烘焙，保证输出与预览一致。 */
    suspend fun bakePendingRotations() {
        doc.pages.forEachIndexed { i, p ->
            if (abs(p.rotation) >= 0.05f) bakeRotation(i, p.rotation, p.crop)
        }
    }

    LaunchedEffect(index, version) {
        val count = doc.pages.size
        if (count == 0) {
            preview = null
            previewVersion = version
            return@LaunchedEffect
        }
        if (index !in 0 until count) {
            // 删除页后先修正索引，避免后续按越界索引读取页面导致崩溃
            index = index.coerceIn(0, count - 1)
            return@LaunchedEffect
        }
        val page = doc.pages.getOrNull(index) ?: return@LaunchedEffect
        if (adjusting) delay(45)
        val bmp = withContext(Dispatchers.IO) {
            loadFiltered(page, if (adjusting) 1100 else 1500)
        }
        if (!isActive) {
            if (bmp != null) runCatching { bmp.recycle() }
            return@LaunchedEffect
        }
        val old = preview
        preview = bmp
        previewVersion = version
        // 预览换图后同步待定角度：烘焙过的页面角度为 0，未烘焙的页面继续按原角度显示
        straighten = page.rotation
        if (old != null && old !== bmp) scheduleRecycle(old)
        // 恢复出「有未烘焙角度」的中间态（上次没走完旋转就退出）时立刻补一次烘焙
        if (abs(page.rotation) >= 0.05f && crop == null && !adjusting) {
            if (bakeRotation(index, page.rotation, page.crop)) reload()
        }
    }

    fun closeCrop() {
        val state = crop
        crop = null
        pendingCrop = false
        if (state != null) releaseCropBitmap(state)
    }

    /** 拉直角度跟随当前页的待定角度（切页 / 撤销 / 重置后调用）。 */
    fun syncStraighten() {
        straighten = doc.pages.getOrNull(index)?.rotation ?: 0f
    }

    // ---------------- 撤销 / 重做 ----------------

    fun snapshotOf(page: Page): PageSnapshot = PageSnapshot(
        srcFile = page.file,
        srcOrigin = page.origin,
        crop = page.crop?.copyOf(),
        filter = page.filter,
        filterStrength = page.filterStrength,
        brightness = page.brightness,
        contrast = page.contrast,
        saturation = page.saturation,
        sharpness = page.sharpness,
        rotation = page.rotation,
    )

    fun pushUndo(pageIndex: Int, snap: PageSnapshot) {
        val hist = histories.getOrPut(pageIndex) { PageHistory() }
        hist.undo.addLast(snap)
        while (hist.undo.size > 12) hist.undo.removeFirst().deleteCopies()
        hist.redo.forEach { it.deleteCopies() }
        hist.redo.clear()
        historyVersion++
    }

    suspend fun recordUndo(pageIndex: Int, page: Page) {
        val snap = snapshotOf(page)
        val ok = withContext(Dispatchers.IO) { materializeSnapshot(histDir, snap) }
        if (ok) pushUndo(pageIndex, snap) else snap.deleteCopies()
    }

    fun clearHistories() {
        histories.values.forEach { h ->
            h.undo.forEach { it.deleteCopies() }
            h.redo.forEach { it.deleteCopies() }
        }
        histories.clear()
        historyVersion++
    }

    fun stepHistory(undo: Boolean) {
        if (busy || cropBusy) return
        val pageIndex = index
        val hist = histories[pageIndex] ?: return
        val snap = (if (undo) hist.undo.removeLastOrNull() else hist.redo.removeLastOrNull()) ?: return
        historyVersion++
        if (crop != null) closeCrop()
        scope.launch {
            busy = true
            try {
                val p = doc.pages.getOrNull(pageIndex) ?: return@launch
                val cur = snapshotOf(p)
                val ok = withContext(Dispatchers.IO) { materializeSnapshot(histDir, cur) }
                if (!ok) {
                    cur.deleteCopies()
                    if (undo) hist.undo.addLast(snap) else hist.redo.addLast(snap)
                    historyVersion++
                    return@launch
                }
                if (undo) hist.redo.addLast(cur) else hist.undo.addLast(cur)
                historyVersion++
                withContext(Dispatchers.IO) { applySnapshot(store, doc, pageIndex, snap) }
                syncStraighten()
                // 撤销回到"角度还没烘焙"的状态时立刻补一次烘焙，避免停在既没有裁切框也没有刻度尺的中间态
                if (abs(straighten) >= 0.05f) {
                    bakeRotation(pageIndex, straighten, doc.pages.getOrNull(pageIndex)?.crop)
                }
                if (tab == ScanTab.Crop && pageIndex == index) pendingCrop = true
                reload()
            } finally {
                busy = false
            }
        }
    }

    // ---------------- 裁切 ----------------

    /** 进入裁切：未裁切过的页面直接用预览图当底图，裁切过的页面解码原图并把框停在上次位置。 */
    fun enterCrop() {
        if (busy || cropBusy || crop != null) return
        val page = doc.pages.getOrNull(index) ?: return
        val pageIndex = index
        cropRatio = CropRatio.Free
        val originFile = page.origin?.takeIf { it.exists() }
        if (originFile == null) {
            val bmp = preview ?: return
            if (bmp.isRecycled) return
            val w = bmp.width.toFloat()
            val h = bmp.height.toFloat()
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
            crop = PageCrop(bmp, pageIndex)
            return
        }
        busy = true
        scope.launch {
            val src = withContext(Dispatchers.IO) { BitmapUtil.decodeFile(originFile.path, 2600) }
            busy = false
            if (src == null) {
                pendingCrop = false
                return@launch
            }
            if (index != pageIndex) {
                runCatching { src.recycle() }
                return@launch
            }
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
            crop = PageCrop(src, pageIndex, owned = true)
        }
    }

    /** 选择裁切比例：固定比例以当前裁切框中心为基准取能放进框内的最大矩形，并聚焦选区。 */
    fun selectCropRatio(ratio: CropRatio) {
        val state = crop ?: return
        cropRatio = ratio
        val fixed = ratio.ratio
        if (fixed == null) {
            return
        }
        val bmp = state.bitmap
        if (bmp.isRecycled) return
        val bw = bmp.width.toFloat()
        val bh = bmp.height.toFloat()
        val cur = cropRect
        if (cur.width <= 0f || cur.height <= 0f) return
        var w = cur.width
        var h = w / fixed
        if (h > cur.height) {
            h = cur.height
            w = h * fixed
        }
        val left = (cur.center.x - w / 2f).coerceIn(0f, (bw - w).coerceAtLeast(0f))
        val top = (cur.center.y - h / 2f).coerceIn(0f, (bh - h).coerceAtLeast(0f))
        cropRect = Rect(left, top, left + w, top + h)
    }

    /**
     * 提交当前裁切：先退出裁切界面（平滑缩放回整页），再在 IO 写盘。
     * 框选范围没变化时不写盘；裁切过的页面恢复整图时还原原图。
     */
    suspend fun commitCrop(reopen: Boolean = false) {
        if (cropBusy) return
        val state = crop ?: return
        val pageIndex = index
        val bmp = state.bitmap
        val w = bmp.width.toFloat()
        val h = bmp.height.toFloat()
        if (w <= 0f || h <= 0f) {
            closeCrop()
            return
        }
        // 提交前夹紧：留出最小边距，避免极小裁切框产生 0 宽高导致后续压缩/裁切崩溃
        val minPx = (min(w, h) * 0.02f).coerceIn(1f, min(w, h))
        val left = cropRect.left.coerceIn(0f, (w - minPx).coerceAtLeast(0f))
        val top = cropRect.top.coerceIn(0f, (h - minPx).coerceAtLeast(0f))
        val right = cropRect.right.coerceIn(left + minPx, w)
        val bottom = cropRect.bottom.coerceIn(top + minPx, h)
        val nl = left / w
        val nt = top / h
        val nr = right / w
        val nb = bottom / h
        val angle = straighten
        // 先退出裁切界面，再在 IO 写盘
        crop = null
        cropBusy = true
        try {
            val page = doc.pages.getOrNull(pageIndex)
            if (page == null) {
                releaseCropBitmap(state)
                return
            }
            // 有待定旋转角度时：一次写盘里完成「旋转烘焙 + 裁切框映射 + 重新裁切」
            if (abs(angle) >= 0.05f) {
                val snap = snapshotOf(page)
                val materialized = withContext(Dispatchers.IO) { materializeSnapshot(histDir, snap) }
                val ok = bakeRotation(pageIndex, angle, floatArrayOf(0f, 0f, 1f, 1f))
                if (ok) {
                    // 旋转不做裁切：rotateCrop 保持原比例，画布比例不变，裁切框继续有效
                    straighten = 0f
                    if (materialized) pushUndo(pageIndex, snap) else snap.deleteCopies()
                } else {
                    snap.deleteCopies()
                }
                if (reopen && tab == ScanTab.Crop && index == pageIndex) pendingCrop = true
                reload()
                releaseCropBitmap(state)
                return
            }
            val full = nl <= 0.001f && nt <= 0.001f && nr >= 0.999f && nb >= 0.999f
            if (full) {
                if (page.origin != null) {
                    val snap = snapshotOf(page)
                    val materialized = withContext(Dispatchers.IO) { materializeSnapshot(histDir, snap) }
                    withContext(Dispatchers.IO) { store.restoreOriginal(doc, pageIndex) }
                    if (materialized) pushUndo(pageIndex, snap) else snap.deleteCopies()
                    if (reopen && tab == ScanTab.Crop && index == pageIndex) pendingCrop = true
                    reload()
                }
                releaseCropBitmap(state)
                return
            }
            val cur = page.crop
            val same = cur != null && cur.size == 4 &&
                abs(cur[0] - nl) < 0.001f && abs(cur[1] - nt) < 0.001f &&
                abs(cur[2] - nr) < 0.001f && abs(cur[3] - nb) < 0.001f
            if (same) {
                releaseCropBitmap(state)
                return
            }
            val snap = snapshotOf(page)
            val materialized = withContext(Dispatchers.IO) { materializeSnapshot(histDir, snap) }
            val cropped = withContext(Dispatchers.IO) {
                // 首次裁切先把当前页存一份原图基准，之后每次都从原图裁，避免反复裁损失画质
                val origin = store.ensureOrigin(doc, pageIndex) ?: return@withContext null
                val out = cropPageRegion(origin, nl, nt, nr, nb) ?: return@withContext null
                val ok = store.applyCropResult(
                    doc, pageIndex, out, origin,
                    floatArrayOf(nl, nt, nr, nb),
                )
                if (!ok) {
                    out.recycle()
                    return@withContext null
                }
                out
            }
            if (cropped != null) {
                if (materialized) pushUndo(pageIndex, snap) else snap.deleteCopies()
                if (index == pageIndex) {
                    // 直接把裁剪结果当作当前预览，避免旧图残留一帧
                    val old = preview
                    preview = cropped
                    if (old != null && old !== cropped) scheduleRecycle(old)
                } else {
                    cropped.recycle()
                }
                if (reopen && tab == ScanTab.Crop && index == pageIndex) pendingCrop = true
                reload()
            } else {
                snap.deleteCopies()
            }
            releaseCropBitmap(state)
        } finally {
            cropBusy = false
        }
    }

    /** 若有未提交的裁切，先提交再执行 [action]。 */
    fun withCropCommitted(action: () -> Unit) {
        moreMenu = false
        if (crop == null) {
            action()
            return
        }
        scope.launch {
            commitCrop(reopen = false)
            action()
        }
    }

    // ---------------- 标签 / 返回 ----------------

    fun selectTab(target: ScanTab) {
        if (busy || cropBusy) return
        if (target == tab) {
            if (target == ScanTab.Crop && crop == null) {
                if (previewVersion == version && preview != null) enterCrop() else pendingCrop = true
            }
            return
        }
        val prev = tab
        tab = target
        if (prev == ScanTab.Crop && crop != null) {
            scope.launch { commitCrop(reopen = false) }
        }
        if (target == ScanTab.Crop) {
            cropSubTool = CropSubTool.Aspect
            if (previewVersion == version && preview != null && crop == null) {
                enterCrop()
            } else {
                pendingCrop = true
            }
        } else {
            pendingCrop = false
        }
    }

    /** 顶栏关闭 / 系统返回：裁切中先提交并退出裁切，再按一次才离开页面。 */
    fun handleBack() {
        when {
            moreMenu -> moreMenu = false
            showPageManager -> showPageManager = false
            cropBusy || busy -> Unit
            crop != null -> scope.launch { commitCrop(reopen = false) }
            else -> navigator.pop()
        }
    }

    // ---------------- 调节 / 滤镜 ----------------

    fun beginEdit() {
        if (busy || cropBusy) return
        adjusting = true
        if (editUndoRecorded) return
        editUndoRecorded = true
        val pageIndex = index
        val p = doc.pages.getOrNull(pageIndex) ?: return
        val snap = snapshotOf(p)
        scope.launch {
            val ok = withContext(Dispatchers.IO) { materializeSnapshot(histDir, snap) }
            if (ok) pushUndo(pageIndex, snap) else snap.deleteCopies()
        }
    }

    fun liveEdit(apply: (Page) -> Unit) {
        val p = doc.pages.getOrNull(index) ?: return
        apply(p)
        reload()
    }

    fun finishEdit() {
        if (!adjusting && !editUndoRecorded) return
        adjusting = false
        editUndoRecorded = false
        doc.pages.getOrNull(index) ?: return
        scope.launch {
            withContext(Dispatchers.IO) { store.persist() }
            reload()
        }
    }

    fun setFilter(filter: Int) {
        if (busy || cropBusy) return
        val pageIndex = index
        val p = doc.pages.getOrNull(pageIndex) ?: return
        if (p.filter == filter) return
        scope.launch {
            if (crop != null) commitCrop(reopen = false)
            val cur = doc.pages.getOrNull(pageIndex) ?: return@launch
            recordUndo(pageIndex, cur)
            withContext(Dispatchers.IO) {
                cur.filter = filter
                store.persist()
            }
            reload()
        }
    }

    /** 重置「滤镜」面板：回到原图滤镜、强度拉满。 */
    fun resetFilter() {
        if (busy || cropBusy) return
        val pageIndex = index
        val p = doc.pages.getOrNull(pageIndex) ?: return
        if (p.filter == Filters.ORIGINAL && p.filterStrength == 1f) return
        scope.launch {
            recordUndo(pageIndex, p)
            withContext(Dispatchers.IO) {
                p.filter = Filters.ORIGINAL
                p.filterStrength = 1f
                store.persist()
            }
            reload()
        }
    }

    /** 重置「调节」面板：亮度/对比度/饱和度/锐度全部归零。 */
    fun resetAdjust() {
        if (busy || cropBusy) return
        val pageIndex = index
        val p = doc.pages.getOrNull(pageIndex) ?: return
        if (p.brightness == 0f && p.contrast == 0f &&
            p.saturation == 0f && p.sharpness == 0f
        ) {
            return
        }
        scope.launch {
            recordUndo(pageIndex, p)
            withContext(Dispatchers.IO) {
                p.brightness = 0f
                p.contrast = 0f
                p.saturation = 0f
                p.sharpness = 0f
                store.persist()
            }
            reload()
        }
    }

    // ---------------- 几何变换 ----------------

    /** 旋转/翻转/校正：先提交裁切，再按当前页文件重编码并保留滤镜参数。 */
    fun applyGeometry(reopenCrop: Boolean, transform: (Bitmap) -> Bitmap) {
        if (busy || cropBusy) return
        val pageIndex = index
        scope.launch {
            if (crop != null) commitCrop(reopen = false)
            if (index != pageIndex) return@launch
            // 还有待定旋转角度时先烘焙，几何变换才对得上最终画面
            if (!bakeRotation(pageIndex, straighten, null)) return@launch
            val page = doc.pages.getOrNull(pageIndex) ?: return@launch
            busy = true
            try {
                recordUndo(pageIndex, page)
                val ok = withContext(Dispatchers.IO) {
                    val src = BitmapUtil.decodeFile(page.file.path, 2600) ?: return@withContext false
                    val out = transform(src)
                    if (out !== src) src.recycle()
                    val tmp = File(context.cacheDir, "geo_${System.nanoTime()}.jpg")
                    val saved = BitmapUtil.saveJpeg(out, tmp)
                    out.recycle()
                    if (!saved) {
                        tmp.delete()
                        return@withContext false
                    }
                    val replaced = store.replacePageFile(doc, pageIndex, tmp) != null
                    if (!replaced) tmp.delete()
                    replaced
                }
                if (ok) {
                    if (reopenCrop && tab == ScanTab.Crop && index == pageIndex) pendingCrop = true
                    reload()
                }
            } finally {
                busy = false
            }
        }
    }

    fun rotatePage(degrees: Float) {
        applyGeometry(reopenCrop = tab == ScanTab.Crop) { src -> BitmapUtil.rotateCrop(src, degrees) }
    }

    fun flipPage(horizontal: Boolean) {
        applyGeometry(reopenCrop = tab == ScanTab.Crop) { src -> BitmapUtil.flip(src, horizontal) }
    }

    /** 重置「裁切」面板：回到原始未编辑图，清空裁切框、拉直角度与比例限制。 */
    fun resetPage() {
        if (busy || cropBusy) return
        val pageIndex = index
        val page = doc.pages.getOrNull(pageIndex) ?: return
        cropRatio = CropRatio.Free
        // 还没提交过裁切（origin 为空）：只把裁切框恢复满幅、清掉待定角度，不写盘
        if (page.origin == null && page.src == null) {
            val state = crop
            if (state != null && !state.bitmap.isRecycled) {
                cropRect = Rect(
                    0f,
                    0f,
                    state.bitmap.width.toFloat(),
                    state.bitmap.height.toFloat(),
                )
            }
            page.rotation = 0f
            straighten = 0f
            scope.launch { withContext(Dispatchers.IO) { store.persist() } }
            return
        }
        // 已编辑过：优先用原始底图恢复（连旋转一起回退），否则回滚到未裁切原图
        scope.launch {
            if (crop != null) closeCrop()
            busy = true
            try {
                recordUndo(pageIndex, page)
                withContext(Dispatchers.IO) {
                    if (!store.restoreSource(doc, pageIndex)) {
                        store.restoreOriginal(doc, pageIndex)
                    }
                    page.rotation = 0f
                    page.bakedAngle = 0f
                    store.persist()
                }
                syncStraighten()
                if (tab == ScanTab.Crop && index == pageIndex) pendingCrop = true
                reload()
            } finally {
                busy = false
            }
        }
    }

    // ---------------- 页面管理 / 导出 ----------------

    fun movePage(from: Int, to: Int) {
        if (from !in doc.pages.indices || to !in doc.pages.indices || from == to) return
        if (crop != null) closeCrop()
        store.movePage(doc, from, to)
        clearHistories()
        index = when {
            index == from -> to
            from < index && to >= index -> index - 1
            from > index && to <= index -> index + 1
            else -> index
        }
        syncStraighten()
        reload()
    }

    fun removePageAt(i: Int) {
        if (i !in doc.pages.indices) return
        if (doc.pages.size <= 1) {
            showPageManager = false
            askDelete = true
            return
        }
        if (crop != null) closeCrop()
        store.removePage(doc, i)
        clearHistories()
        index = when {
            index > i -> index - 1
            index == i -> index.coerceAtMost(doc.pages.size - 1)
            else -> index
        }
        syncStraighten()
        reload()
    }

    fun openPageManager() {
        moreMenu = false
        if (busy || cropBusy) return
        if (crop != null) {
            scope.launch {
                commitCrop(reopen = false)
                showPageManager = true
            }
        } else {
            showPageManager = true
        }
    }

    fun export(pdf: Boolean) {
        moreMenu = false
        if (cropBusy || busy) return
        busy = true
        scope.launch {
            if (crop != null) commitCrop(reopen = false)
            bakePendingRotations()
            val result = withContext(Dispatchers.IO) {
                val bitmaps = doc.pages.mapNotNull { p -> loadFiltered(p, 1600) }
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
                result == null -> Toast.makeText(
                    context,
                    context.getString(R.string.hp_scan_export_failed),
                    Toast.LENGTH_SHORT,
                ).show()

                result.startsWith("images:") -> {
                    val n = result.substringAfter(':').toIntOrNull() ?: 0
                    Toast.makeText(
                        context,
                        context.getString(R.string.hp_scan_export_images_ok, n),
                        Toast.LENGTH_SHORT,
                    ).show()
                }

                else -> Toast.makeText(
                    context,
                    context.getString(R.string.hp_scan_export_ok, result),
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    fun printDoc() {
        moreMenu = false
        if (cropBusy || busy) return
        busy = true
        scope.launch {
            if (crop != null) commitCrop(reopen = false)
            bakePendingRotations()
            val path = withContext(Dispatchers.IO) {
                val bitmaps = doc.pages.mapNotNull { loadFiltered(it, 1600) }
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
                Toast.makeText(
                    context,
                    context.getString(R.string.hp_scan_export_failed),
                    Toast.LENGTH_SHORT,
                ).show()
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

    // 预览就绪后自动进入裁切（首屏 / 切回裁切标签 / 几何变换后）
    LaunchedEffect(pendingCrop, previewVersion, version, tab, index) {
        if (!pendingCrop || tab != ScanTab.Crop) return@LaunchedEffect
        if (previewVersion != version) return@LaunchedEffect
        if (crop != null || busy || cropBusy || preview == null) return@LaunchedEffect
        pendingCrop = false
        enterCrop()
    }

    // 系统返回：裁切中先提交并退出裁切，再按一次才离开页面
    BackHandler(enabled = crop != null || cropBusy || busy || moreMenu || showPageManager) { handleBack() }

    /** 画布左右滑动切页（非裁切状态）。 */
    fun selectTabOrPage(target: Int) {
        if (busy || cropBusy) return
        if (target !in doc.pages.indices || target == index) return
        moreMenu = false
        index = target
        cropRatio = CropRatio.Free
        syncStraighten()
        reload()
    }

    // 裁切预览视口：双指缩放 + 自动居中都用它，只影响绘制与命中，不写盘
    var viewScale by remember { mutableFloatStateOf(1f) }
    var viewOffX by remember { mutableFloatStateOf(0f) }
    var viewOffY by remember { mutableFloatStateOf(0f) }

    // 每次进入裁切都从「整页居中」开始
    LaunchedEffect(crop === null) {
        if (crop != null) {
            viewScale = 1f
            viewOffX = 0f
            viewOffY = 0f
        }
    }

    /**
     * 框选松手后自动居中：画面（连同裁切框）平滑平移，
     * 让框选区域落到画布正中间，框里选中的内容不变。
     */
    fun centerCropInView() {
        val bmp = crop?.bitmap ?: return
        if (bmp.isRecycled) return
        if (canvasSize.width <= 0 || canvasSize.height <= 0) return
        val bounds = fitRect(Size(canvasSize.width.toFloat(), canvasSize.height.toFloat()), bmp)
        if (bounds.width <= 0f || bounds.height <= 0f) return
        val sx = bounds.width / bmp.width
        val sy = bounds.height / bmp.height
        val center = Offset(canvasSize.width / 2f, canvasSize.height / 2f)
        val frameCenter = Offset(
            bounds.left + cropRect.center.x * sx,
            bounds.top + cropRect.center.y * sy,
        )
        val targetX = -(frameCenter.x - center.x) * viewScale
        val targetY = -(frameCenter.y - center.y) * viewScale
        val startX = viewOffX
        val startY = viewOffY
        if (abs(targetX - startX) < 1f && abs(targetY - startY) < 1f) return
        scope.launch {
            androidx.compose.animation.core.animate(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.92f, stiffness = Spring.StiffnessMediumLow),
            ) { v, _ ->
                viewOffX = startX + (targetX - startX) * v
                viewOffY = startY + (targetY - startY) * v
            }
        }
    }

    val content: @Composable (PaddingValues) -> Unit = { innerPadding ->
        val uiMode = LocalUiMode.current
        val isMiuix = uiMode == UiMode.Miuix
        val surface = if (isMiuix) MiuixTheme.colorScheme.surface else MaterialTheme.colorScheme.surface
        val onSurface = if (isMiuix) MiuixTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurface
        val soft = if (isMiuix) MiuixTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceVariant
        val canvasBg = if (isInDarkTheme()) Color(0xFF1B1C1E) else Color(0xFFF1F2F4)
        val outline = if (isMiuix) MiuixTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant
        val page = doc.pages.getOrNull(index)
        val pageCount = doc.pages.size
        val pages = doc.pages.toList()
        val currentFilter = page?.filter ?: Filters.ORIGINAL
        val canUndo = historyVersion.let { histories[index]?.undo?.isNotEmpty() == true }
        val canRedo = historyVersion.let { histories[index]?.redo?.isNotEmpty() == true }

        // 右上角「⋮」弹层项
        val moreItems = listOf(
            ScanMenuItem(stringResource(R.string.hp_scan_export_pdf)) { export(pdf = true) },
            ScanMenuItem(stringResource(R.string.hp_scan_export_images)) { export(pdf = false) },
            ScanMenuItem(stringResource(R.string.hp_print_button)) { printDoc() },
            ScanMenuItem(stringResource(R.string.hp_scan_ocr_title)) {
                withCropCommitted { navigator.push(Route.ScanOcr(doc.id)) }
            },
            ScanMenuItem(stringResource(R.string.hp_scan_pages)) { openPageManager() },
            ScanMenuItem(stringResource(R.string.hp_scan_delete_doc)) { askDelete = true },
        )

        val cropBmp = crop?.bitmap
        val inCrop = tab == ScanTab.Crop
        // 内边距固定，切换裁切/调整/滤镜时预览尺寸保持不变，避免"画面缩放"
        val canvasHPad = 16.dp
        val canvasVPad = 10.dp
        val imagePad = 6.dp
        val strongHaptic = rememberEdgeHaptic()

        val popupBlur = rememberBlurBackdrop(LocalEnableBlur.current)
        val popupBackdrop: Backdrop = popupBlur ?: rememberTintBackdrop()
        val moreAnchor = rememberGlassPopupAnchor()
        // ⋮ 按钮在窗口里的真实矩形：弹条按它定位（顶栏内部的锚点追踪拿不到正确 bounds）
        var moreBounds by remember { mutableStateOf(Rect.Zero) }
        // 弹层窗口的生命周期：收起动画播完才卸载
        val moreWindowVisible = remember { mutableStateOf(false) }

        Box(Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (popupBlur != null) Modifier.layerBackdrop(popupBlur) else Modifier),
            ) {
                Column(Modifier.fillMaxSize().padding(innerPadding)) {
                    if (!isMiuix) {
                        ScanTopBar(
                            canUndo = canUndo,
                            canRedo = canRedo,
                            onClose = { handleBack() },
                            onUndo = { stepHistory(undo = true) },
                            onRedo = { stepHistory(undo = false) },
                            onSave = { export(pdf = false) },
                            moreExpanded = moreMenu,
                            onMoreToggle = { moreMenu = !moreMenu },
                            onMoreDismiss = { moreMenu = false },
                            moreItems = moreItems,
                            tint = onSurface,
                        )
                    }

                    // 预览画布：Miuix 模式下让出玻璃顶栏高度，灰色编辑区不覆盖顶栏
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .then(
                                if (isMiuix) {
                                    Modifier.statusBarsPadding().padding(top = 56.dp)
                                } else {
                                    Modifier
                                },
                            )
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(canvasBg),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = canvasHPad, vertical = canvasVPad),
                        ) {
                            val swipeModifier = if (crop == null && pageCount > 1) {
                                Modifier.pointerInput(index, pageCount, tab) {
                                    var total = 0f
                                    val threshold = 64.dp.toPx()
                                    detectHorizontalDragGestures(
                                        onDragStart = { total = 0f },
                                        onHorizontalDrag = { change, dragAmount ->
                                            change.consume()
                                            total += dragAmount
                                        },
                                        onDragEnd = {
                                            if (total <= -threshold && index < pageCount - 1) {
                                                selectTabOrPage(index + 1)
                                            } else if (total >= threshold && index > 0) {
                                                selectTabOrPage(index - 1)
                                            }
                                            total = 0f
                                        },
                                        onDragCancel = { total = 0f },
                                    )
                                }
                            } else {
                                Modifier
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .onSizeChanged { canvasSize = it }
                                    .then(swipeModifier)
                                    // 双指缩放只改框内画面，裁切框本身不动
                                    .pointerInput(Unit) {
                                        detectTransformGestures { centroid, _, zoom, _ ->
                                            val old = viewScale
                                            val next = (old * zoom).coerceIn(1f, 4f)
                                            if (next != old) {
                                                val cx = size.width / 2f
                                                val cy = size.height / 2f
                                                viewOffX += (centroid.x - cx) * (old - next)
                                                viewOffY += (centroid.y - cy) * (old - next)
                                                viewScale = next
                                            }
                                            if (next <= 1.001f) {
                                                viewOffX = 0f
                                                viewOffY = 0f
                                            }
                                        }
                                    },
                            ) {
                                val shown = crop?.bitmap ?: preview
                                if (shown != null && !shown.isRecycled) {
                                    val shownImage = remember(shown) { shown.asImageBitmap() }
                                    // 角度必须在组合期读取，保证拖刻度时画面立刻重组、立刻切到新位置
                                    val deg = straighten
                                    // 与烘焙结果一致：旋转后按「最大内接同比例矩形」放大填满原位，
                                    // 角度一变画面就已经是裁切后的样子，不需要再点别的选项
                                    // 页面文件的比例（烘焙后会按这个比例居中裁），用于算出烘焙同样的倍数
                                    val pageAspect = preview?.takeIf { !it.isRecycled }
                                        ?.let { it.width.toFloat() / it.height }
                                        ?: (shown.width.toFloat() / shown.height)
                                    val fillScale = if (abs(deg) > 0.01f) {
                                        rotateFillScale(
                                            width = shown.width,
                                            height = shown.height,
                                            degrees = deg,
                                            pageAspect = pageAspect,
                                            boxWidth = canvasSize.width.toFloat(),
                                            boxHeight = canvasSize.height.toFloat(),
                                        )
                                    } else {
                                        1f
                                    }
                                    // 整张图（框外部分也一起）旋转，裁切框固定不动，最后只取框内那一块
                                    Canvas(Modifier.fillMaxSize()) {
                                        val bounds = fitRect(Size(size.width, size.height), shown)
                                        if (bounds.width <= 0f || bounds.height <= 0f) return@Canvas
                                        val dstOffset = IntOffset(
                                            bounds.left.roundToInt(),
                                            bounds.top.roundToInt(),
                                        )
                                        val dstSize = IntSize(
                                            bounds.width.roundToInt().coerceAtLeast(1),
                                            bounds.height.roundToInt().coerceAtLeast(1),
                                        )
                                        val srcSize = IntSize(shown.width, shown.height)
                                        clipRect(0f, 0f, size.width, size.height) {
                                            withTransform({
                                                // 平移放最外层：和裁切框用的 viewportPoint 同一套映射
                                                translate(viewOffX, viewOffY)
                                                if (abs(deg) > 0.01f) {
                                                    rotate(deg, pivot = bounds.center)
                                                    scale(
                                                        fillScale * viewScale,
                                                        fillScale * viewScale,
                                                        pivot = bounds.center,
                                                    )
                                                } else {
                                                    scale(viewScale, viewScale, pivot = bounds.center)
                                                }
                                            }) {
                                                drawImage(
                                                    image = shownImage,
                                                    srcOffset = IntOffset.Zero,
                                                    srcSize = srcSize,
                                                    dstOffset = dstOffset,
                                                    dstSize = dstSize,
                                                )
                                            }
                                        }
                                    }
                                }
                                val cropBmp = crop?.bitmap
                                // 旋转时也保留裁切框：框固定，只转画面
                                if (crop != null && cropBmp != null && !cropBmp.isRecycled) {
                                    CropOverlay(
                                        bitmap = cropBmp,
                                        rect = cropRect,
                                        aspectRatio = cropRatio.ratio,
                                        rotation = straighten,
                                        viewScale = viewScale,
                                        viewOffX = viewOffX,
                                        viewOffY = viewOffY,
                                        onRectChange = { cropRect = it },
                                        onDragStart = { },
                                        // 框选松手后，画面平滑地把框选区域移到屏幕中间
                                        onDragEnd = { centerCropInView() },
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                        }
                        // 右下角页码
                        if (pageCount > 1) {
                            Text(
                                text = stringResource(R.string.hp_scan_page_of, index + 1, pageCount),
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(10.dp)
                                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(50))
                                    .padding(horizontal = 9.dp, vertical = 4.dp),
                            )
                        }
                    }

                    // 底部功能面板 + 胶囊标签（平滑切换）
                    Column(Modifier.fillMaxWidth()) {
                        AnimatedContent(
                            targetState = tab,
                            transitionSpec = {
                                val forward = targetState.ordinal > initialState.ordinal
                                (
                                    slideInHorizontally(tween(240)) { w -> if (forward) w / 5 else -w / 5 } +
                                        fadeIn(tween(200))
                                    ) togetherWith (
                                    slideOutHorizontally(tween(200)) { w -> if (forward) -w / 5 else w / 5 } +
                                        fadeOut(tween(150))
                                    ) using SizeTransform(clip = true)
                            },
                            label = "scanPanel",
                        ) { current ->
                            when (current) {
                                ScanTab.Crop -> CropPanel(
                                    subTool = cropSubTool,
                                    onSubTool = { sub ->
                                        strongHaptic()
                                        val leavingRotate = cropSubTool == CropSubTool.Rotate &&
                                            sub != CropSubTool.Rotate
                                        cropSubTool = sub
                                        // 离开旋转工具时把角度烘焙进底图，裁切框随之映射到新坐标系
                                        if (leavingRotate && abs(straighten) >= 0.05f) {
                                            scope.launch { commitCrop(reopen = true) }
                                        }
                                    },
                                    ratio = cropRatio,
                                    onRatio = { selectCropRatio(it) },
                                    straighten = straighten,
                                    onStraighten = { v ->
                                        straighten = v
                                        // 只记在页面上，不做任何写盘；预览实时旋转
                                        doc.pages.getOrNull(index)?.rotation = v
                                    },
                                    onStraightenRelease = {
                                        scope.launch {
                                            withContext(Dispatchers.IO) { store.persist() }
                                        }
                                    },
                                    onFlipH = { flipPage(horizontal = true) },
                                    onFlipV = { flipPage(horizontal = false) },
                                    onRotate90 = { rotatePage(90f) },
                                    onReset = { resetPage() },
                                    resetEnabled = page != null && (
                                        page.origin != null ||
                                            page.src != null ||
                                            abs(page.rotation) >= 0.05f ||
                                            cropRatio != CropRatio.Free ||
                                            crop?.let {
                                                !it.bitmap.isRecycled &&
                                                    !rectIsFull(
                                                        cropRect,
                                                        it.bitmap.width.toFloat(),
                                                        it.bitmap.height.toFloat(),
                                                    )
                                            } == true
                                        ),
                                    isMiuix = isMiuix,
                                    onSurface = onSurface,
                                    outline = outline,
                                    soft = soft,
                                )

                                ScanTab.Adjust -> AdjustPanel(
                                    brightness = page?.brightness ?: 0f,
                                    contrast = page?.contrast ?: 0f,
                                    saturation = page?.saturation ?: 0f,
                                    sharpness = page?.sharpness ?: 0f,
                                    isMiuix = isMiuix,
                                    onSurface = onSurface,
                                    outline = outline,
                                    resetEnabled = page != null && (
                                        page.brightness != 0f || page.contrast != 0f ||
                                            page.saturation != 0f || page.sharpness != 0f
                                        ),
                                    onReset = { resetAdjust() },
                                    onStart = { beginEdit() },
                                    onBrightness = { v -> liveEdit { it.brightness = v } },
                                    onContrast = { v -> liveEdit { it.contrast = v } },
                                    onSaturation = { v -> liveEdit { it.saturation = v } },
                                    onSharpness = { v -> liveEdit { it.sharpness = v } },
                                    onFinish = { finishEdit() },
                                )

                                ScanTab.Filter -> FilterPanel(
                                    selected = currentFilter,
                                    strength = page?.filterStrength ?: 1f,
                                    isMiuix = isMiuix,
                                    onSurface = onSurface,
                                    outline = outline,
                                    resetEnabled = page != null && (
                                        page.filter != Filters.ORIGINAL ||
                                            page.filterStrength != 1f
                                        ),
                                    onReset = { resetFilter() },
                                    onSelect = { setFilter(it) },
                                    onStrengthStart = { beginEdit() },
                                    onStrengthChange = { v -> liveEdit { it.filterStrength = v } },
                                    onStrengthFinish = { finishEdit() },
                                )
                            }
                        }
                        ScanTabBar(
                            selected = tab,
                            onSelect = { selectTab(it) },
                            onSurface = onSurface,
                        )
                        Spacer(Modifier.fillMaxWidth().navigationBarsPadding().height(8.dp))
                    }
                }
            }

            // Miuix 顶栏渲染在内容层上方（不进入模糊内容层，避免自反馈）
            if (isMiuix) {
                ScanTopBarMiuix(
                    canUndo = canUndo,
                    canRedo = canRedo,
                    onClose = { handleBack() },
                    onUndo = { stepHistory(undo = true) },
                    onRedo = { stepHistory(undo = false) },
                    onSave = { export(pdf = false) },
                    moreExpanded = moreMenu,
                    onMoreToggle = {
                        moreMenu = !moreMenu
                        if (moreMenu) moreWindowVisible.value = true
                    },
                    onMoreBounds = { moreBounds = it },
                    tint = onSurface,
                    backdrop = popupBlur,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
                // ⋮ 弹条：与设置页同一套柔光玻璃下拉（锚点缩放 / 进出场 / 选项光斑）
                if (moreWindowVisible.value && moreBounds != Rect.Zero) {
                    MiuixPopupUtils.PopupLayout(
                        visible = moreWindowVisible,
                        enterTransition = EnterTransition.None,
                        exitTransition = ExitTransition.None,
                        enableWindowDim = false,
                        enableBackHandler = false,
                        dimEnterTransition = null,
                        dimExitTransition = null,
                        renderInRootScaffold = true,
                    ) {
                        Box(Modifier.fillMaxSize()) {
                            GlassDropdownPopupContent(
                                show = moreMenu,
                                onDismissRequest = { moreMenu = false },
                                anchorBounds = moreBounds,
                                backdrop = popupBackdrop,
                                anchor = moreAnchor,
                                sizing = GlassPopupSizing(),
                                visuals = GlassPopupDefaults.visuals(),
                                onDismissFinished = { moreWindowVisible.value = false },
                            ) {
                                GlassMotionPopupGroup {
                                    moreItems.forEachIndexed { i, item ->
                                        MotionGlassPopupItem(
                                            text = item.label,
                                            selected = item.selected,
                                            key = "scan_more_$i",
                                            onClick = {
                                                moreMenu = false
                                                item.onClick()
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            // 处理中遮罩：消费点击，防止重复操作
            if (busy || cropBusy) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown().consume()
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    when (uiMode) {
                        UiMode.Miuix -> InfiniteProgressIndicator(
                            color = MiuixTheme.colorScheme.onBackground,
                        )

                        UiMode.Material -> androidx.compose.material3.LoadingIndicator(
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }

    when (LocalUiMode.current) {
        UiMode.Miuix -> {
            val enableBlur = LocalEnableBlur.current
            val backdrop = rememberBlurBackdrop(enableBlur)
            Scaffold(
                topBar = {},
                popupHost = { },
                contentWindowInsets = WindowInsets.systemBars
                    .add(WindowInsets.displayCutout)
                    .only(WindowInsetsSides.Horizontal),
            ) { inner ->
                Box(Modifier.fillMaxSize()) {
                    Box(modifier = if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier) {
                        content(inner)
                    }
                }
            }
        }

        UiMode.Material -> {
            val backdrop = rememberLayerBackdrop()
            ExpressiveScaffold(
                topBar = {},
                contentWindowInsets = WindowInsets.systemBars
                    .add(WindowInsets.displayCutout)
                    .only(WindowInsetsSides.Horizontal),
            ) { inner ->
                Box(Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.layerBackdrop(backdrop)) {
                        content(inner)
                    }
                }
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

    if (showPageManager) {
        PageManagerDialog(
            doc = doc,
            version = version,
            index = index,
            onDismiss = { showPageManager = false },
            onSelect = { i ->
                showPageManager = false
                selectTabOrPage(i)
            },
            onMove = { from, to -> movePage(from, to) },
            onRemove = { i -> removePageAt(i) },
            onAdd = {
                showPageManager = false
                showScanCapture = true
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

// ==================== UI 组件 ====================

/**
 * Miuix 模式顶栏：与其它页面一致的玻璃顶栏。
 * 本页内容不可上下滚动，因此固定显示模糊玻璃带；不渲染滚动后才出现的圆形玻璃按钮底，
 * 所有按钮各自挂运动节点，按下/拖动时带 MIUI X 的缩放与回弹，且无灰色水波纹。
 */
@Composable
private fun ScanTopBarMiuix(
    canUndo: Boolean,
    canRedo: Boolean,
    onClose: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSave: () -> Unit,
    moreExpanded: Boolean,
    onMoreToggle: () -> Unit,
    onMoreBounds: (Rect) -> Unit,
    tint: Color,
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
) {
    val controller = LocalGlassMotionGroup.current ?: rememberGlassMotionGroup()
    CompositionLocalProvider(LocalGlassMotionGroup provides controller) {
        GlassMotionSurface(
            id = "scan_topbar",
            modifier = modifier.fillMaxWidth(),
            pressScale = 0.98f,
            contentFx = false,
            transformContent = false,
        ) {
            GlassTopAppBar(
                title = "",
                isContentScrolled = true,
                modifier = Modifier.fillMaxWidth(),
                contentModifier = Modifier.glassMotionLeaderLayer(
                    id = "scan_topbar",
                    fx = false,
                    blur = false,
                ),
                expandable = false,
                progressiveBlur = backdrop != null,
                backdrop = backdrop,
                largeTitle = "",
                subtitle = "",
                scrollBehavior = null,
                bandBrush = SolidColor(Color.Transparent),
                bandOverhang = 0.dp,
                navigationIcon = {
                    Row(
                        modifier = Modifier.padding(start = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        ScanTopIconButton(
                            icon = Icons.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.hp_cancel),
                            tint = tint,
                            motionKey = "scan_close",
                            onClick = onClose,
                        )
                        ScanTopIconButton(
                            icon = Icons.Rounded.Undo,
                            contentDescription = stringResource(R.string.hp_scan_undo),
                            tint = tint,
                            enabled = canUndo,
                            motionKey = "scan_undo",
                            onClick = onUndo,
                        )
                        ScanTopIconButton(
                            icon = Icons.Rounded.Redo,
                            contentDescription = stringResource(R.string.hp_scan_redo),
                            tint = tint,
                            enabled = canRedo,
                            motionKey = "scan_redo",
                            onClick = onRedo,
                        )
                    }
                },
                actions = {
                    Row(
                        modifier = Modifier.padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        ScanTopSaveButton(
                            label = stringResource(R.string.hp_scan_save),
                            tint = tint,
                            motionKey = "scan_save",
                            onClick = onSave,
                        )
                        ScanTopIconButton(
                            icon = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.hp_scan_more),
                            tint = tint,
                            // 记录按钮在窗口中的真实矩形，弹条按它定位与展开
                            modifier = Modifier.onGloballyPositioned { coords ->
                                onMoreBounds(coords.boundsInWindow())
                            },
                            onClick = onMoreToggle,
                        )
                    }
                },
            )
        }
    }
}

/** Material 模式顶栏（保持原有布局，按钮同样去掉灰色水波纹并加震感）。 */
@Composable
private fun ScanTopBar(
    canUndo: Boolean,
    canRedo: Boolean,
    onClose: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSave: () -> Unit,
    moreExpanded: Boolean,
    onMoreToggle: () -> Unit,
    onMoreDismiss: () -> Unit,
    moreItems: List<ScanMenuItem>,
    tint: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(56.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        ScanTopIconButton(
            icon = Icons.Rounded.ArrowBack,
            contentDescription = stringResource(R.string.hp_cancel),
            tint = tint,
            onClick = onClose,
        )
        ScanTopIconButton(
            icon = Icons.Rounded.Undo,
            contentDescription = stringResource(R.string.hp_scan_undo),
            tint = tint,
            enabled = canUndo,
            onClick = onUndo,
        )
        ScanTopIconButton(
            icon = Icons.Rounded.Redo,
            contentDescription = stringResource(R.string.hp_scan_redo),
            tint = tint,
            enabled = canRedo,
            onClick = onRedo,
        )
        Spacer(Modifier.weight(1f))
        ScanTopSaveButton(
            label = stringResource(R.string.hp_scan_save),
            tint = tint,
            onClick = onSave,
        )
        Box {
            ScanTopIconButton(
                icon = Icons.Rounded.MoreVert,
                contentDescription = stringResource(R.string.hp_scan_more),
                tint = tint,
                onClick = onMoreToggle,
            )
            DropdownMenu(
                expanded = moreExpanded,
                onDismissRequest = onMoreDismiss,
            ) {
                moreItems.forEachIndexed { i, item ->
                    SelectableDropdownMenuItem(
                        text = { Text(item.label) },
                        selected = item.selected,
                        onClick = {
                            onMoreDismiss()
                            item.onClick()
                        },
                        shapes = MenuDefaults.itemShape(i, moreItems.size),
                        selectedLeadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Check,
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

/**
 * 顶栏图标按钮：无灰色水波纹，按下时背景轻微变色并带震感；
 * 传入 [motionKey] 时接入玻璃顶栏运动系统，获得与其它页面一致的拖拽/按压回弹。
 */
@Composable
private fun ScanTopIconButton(
    icon: ImageVector,
    contentDescription: String?,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    motionKey: String? = null,
) {
    val haptic = rememberEdgeHaptic()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressedBg by animateColorAsState(
        targetValue = if (pressed && enabled) tint.copy(alpha = 0.10f) else Color.Transparent,
        animationSpec = tween(160),
        label = "scanTopIconBg",
    )
    val motionModifier = if (motionKey != null) {
        Modifier
            .glassMotionInverse("scan_topbar")
            .glassMotionNode(
                key = motionKey,
                pressEffect = true,
                pressScale = 0.94f,
                blur = false,
                spotCircle = true,
            )
    } else {
        Modifier.pressShrink()
    }
    Box(
        modifier = modifier
            .then(motionModifier)
            .size(44.dp)
            .clip(CircleShape)
            .background(pressedBg)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
            ) {
                haptic()
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint.copy(alpha = if (enabled) 1f else 0.28f),
            modifier = Modifier.size(22.dp),
        )
    }
}

/** 顶栏「保存」按钮：无灰色水波纹，按下背景变色并带震感。 */
@Composable
private fun ScanTopSaveButton(
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    motionKey: String? = null,
) {
    val haptic = rememberEdgeHaptic()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressedBg by animateColorAsState(
        targetValue = if (pressed) tint.copy(alpha = 0.10f) else Color.Transparent,
        animationSpec = tween(160),
        label = "scanSaveBg",
    )
    val motionModifier = if (motionKey != null) {
        Modifier
            .glassMotionInverse("scan_topbar")
            .glassMotionNode(
                key = motionKey,
                pressEffect = true,
                pressScale = 0.94f,
                blur = false,
                spotCircle = false,
            )
    } else {
        Modifier.pressShrink()
    }
    Box(
        modifier = modifier
            .then(motionModifier)
            .clip(RoundedCornerShape(50))
            .background(pressedBg)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = {
                    haptic()
                    onClick()
                },
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = tint,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun ScanTabBar(
    selected: ScanTab,
    onSelect: (ScanTab) -> Unit,
    onSurface: Color,
) {
    val haptic = rememberEdgeHaptic()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ScanTab.entries.forEach { tab ->
            val active = tab == selected
            val bg by animateColorAsState(
                targetValue = if (active) ScanYellow else Color.Transparent,
                animationSpec = tween(220),
                label = "scanTabBg",
            )
            val fg by animateColorAsState(
                targetValue = if (active) ScanYellowContent else onSurface.copy(alpha = 0.78f),
                animationSpec = tween(220),
                label = "scanTabFg",
            )
            Box(
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .pressShrink()
                    .clip(RoundedCornerShape(50))
                    .background(bg)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        if (!active) {
                            haptic()
                            onSelect(tab)
                        }
                    }
                    .padding(horizontal = 22.dp, vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(
                        when (tab) {
                            ScanTab.Crop -> R.string.hp_scan_crop_page
                            ScanTab.Adjust -> R.string.hp_scan_adjust
                            ScanTab.Filter -> R.string.hp_scan_filter
                        },
                    ),
                    color = fg,
                    fontSize = 14.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun CropPanel(
    subTool: CropSubTool,
    onSubTool: (CropSubTool) -> Unit,
    ratio: CropRatio,
    onRatio: (CropRatio) -> Unit,
    straighten: Float,
    onStraighten: (Float) -> Unit,
    onStraightenRelease: () -> Unit,
    onFlipH: () -> Unit,
    onFlipV: () -> Unit,
    onRotate90: () -> Unit,
    onReset: () -> Unit,
    resetEnabled: Boolean,
    isMiuix: Boolean,
    onSurface: Color,
    outline: Color,
    soft: Color,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PanelResetAction(
            enabled = resetEnabled,
            onSurface = onSurface,
            soft = soft,
            onClick = onReset,
            modifier = Modifier.padding(horizontal = 14.dp),
        )
        AnimatedContent(
            targetState = subTool,
            transitionSpec = {
                (
                    fadeIn(tween(200)) + slideInHorizontally(tween(220)) { w -> w / 8 }
                    ) togetherWith (
                    fadeOut(tween(120)) + slideOutHorizontally(tween(160)) { w -> -w / 8 }
                    ) using SizeTransform(clip = true)
            },
            label = "cropSubPanel",
        ) { sub ->
            if (sub == CropSubTool.Aspect) {
                CropRatioRow(
                    selected = ratio,
                    isMiuix = isMiuix,
                    outline = outline,
                    onSelect = onRatio,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CropTextAction(
                            label = stringResource(R.string.hp_scan_flip_h),
                            icon = {
                                Icon(
                                    imageVector = Icons.Rounded.Flip,
                                    contentDescription = null,
                                    tint = onSurface,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            onSurface = onSurface,
                            soft = soft,
                            onClick = onFlipH,
                        )
                        CropTextAction(
                            label = stringResource(R.string.hp_scan_flip_v),
                            icon = {
                                Icon(
                                    imageVector = Icons.Rounded.Flip,
                                    contentDescription = null,
                                    tint = onSurface,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .graphicsLayer { rotationZ = 90f },
                                )
                            },
                            onSurface = onSurface,
                            soft = soft,
                            onClick = onFlipV,
                        )
                        Spacer(Modifier.weight(1f))
                        CropTextAction(
                            label = "90°",
                            icon = {
                                Icon(
                                    imageVector = Icons.Rounded.RotateRight,
                                    contentDescription = null,
                                    tint = onSurface,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            onSurface = onSurface,
                            soft = soft,
                            onClick = onRotate90,
                        )
                    }
                    ScanRuler(
                        angle = straighten,
                        onAngleChange = onStraighten,
                        onRelease = onStraightenRelease,
                        onSurface = onSurface,
                        soft = soft,
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SubToolCard(
                label = stringResource(R.string.hp_scan_crop_aspect),
                selected = subTool == CropSubTool.Aspect,
                onSurface = onSurface,
                soft = soft,
                outline = outline,
                onClick = { onSubTool(CropSubTool.Aspect) },
            )
            SubToolCard(
                label = stringResource(R.string.hp_scan_rotate),
                selected = subTool == CropSubTool.Rotate,
                onSurface = onSurface,
                soft = soft,
                outline = outline,
                onClick = { onSubTool(CropSubTool.Rotate) },
            )
        }
    }
}

@Composable
private fun CropTextAction(
    label: String,
    icon: (@Composable () -> Unit)?,
    onSurface: Color,
    soft: Color,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    val haptic = rememberEdgeHaptic()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val alpha by animateFloatAsState(
        targetValue = if (enabled) 1f else 0.35f,
        animationSpec = tween(160),
        label = "cropActionAlpha",
    )
    val pressTint by animateColorAsState(
        targetValue = if (pressed && enabled) onSurface.copy(alpha = 0.12f) else Color.Transparent,
        animationSpec = tween(140),
        label = "cropActionPress",
    )
    Row(
        modifier = Modifier
            .graphicsLayer { this.alpha = alpha }
            .then(if (enabled) Modifier.pressShrink() else Modifier)
            .clip(RoundedCornerShape(50))
            .background(soft)
            .background(pressTint)
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
            ) {
                haptic()
                onClick()
            }
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        icon?.invoke()
        Text(
            text = label,
            color = onSurface,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/** 面板右上角的「重置」按钮：只重置当前面板对应的设置，无改动时置灰不可点。 */
@Composable
private fun PanelResetAction(
    enabled: Boolean,
    onSurface: Color,
    soft: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.CenterEnd,
    ) {
        CropTextAction(
            label = stringResource(R.string.hp_scan_reset),
            icon = null,
            onSurface = onSurface,
            soft = soft,
            enabled = enabled,
            onClick = onClick,
        )
    }
}

@Composable
private fun SubToolCard(
    label: String,
    selected: Boolean,
    onSurface: Color,
    soft: Color,
    outline: Color,
    onClick: () -> Unit,
) {
    val bg by animateColorAsState(
        targetValue = if (selected) ScanYellow else soft,
        animationSpec = tween(200),
        label = "subToolBg",
    )
    val fg by animateColorAsState(
        targetValue = if (selected) ScanYellowContent else onSurface,
        animationSpec = tween(200),
        label = "subToolFg",
    )
    val haptic = rememberEdgeHaptic()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressTint by animateColorAsState(
        targetValue = if (pressed) onSurface.copy(alpha = 0.12f) else Color.Transparent,
        animationSpec = tween(140),
        label = "subToolPress",
    )
    Box(
        modifier = Modifier
            .pressShrink()
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .background(pressTint)
            .border(
                width = 1.dp,
                color = if (selected) Color.Transparent else outline.copy(alpha = 0.28f),
                shape = RoundedCornerShape(14.dp),
            )
            .clickable(interactionSource = interaction, indication = null) {
                haptic()
                onClick()
            }
            .padding(horizontal = 16.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/** 角度刻度尺：横向拖动调整 -45° ~ 45° 的拉直角度。 */
@Composable
private fun ScanRuler(
    angle: Float,
    onAngleChange: (Float) -> Unit,
    onRelease: () -> Unit,
    onSurface: Color,
    soft: Color,
) {
    val currentAngle by rememberUpdatedState(angle)
    val currentOnChange by rememberUpdatedState(onAngleChange)
    val currentOnRelease by rememberUpdatedState(onRelease)
    val haptic = rememberEdgeHaptic()
    val edgeConfirm = rememberMotionHaptics()
    val pxPerDeg = with(LocalDensity.current) { 2.2.dp.toPx() }
    var lastTick by remember { mutableIntStateOf(angle.roundToInt()) }
    var lastAtLimit by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(44.dp)
                .pressShrink()
                .clip(RoundedCornerShape(14.dp))
                .background(soft)
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { lastTick = currentAngle.roundToInt() },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val next = (currentAngle + dragAmount / pxPerDeg).coerceIn(-45f, 45f)
                            currentOnChange(next)
                            val tick = next.roundToInt()
                            if (tick != lastTick) {
                                lastTick = tick
                                haptic()
                            }
                            val atLimit = next <= -45f || next >= 45f
                            if (atLimit && !lastAtLimit) edgeConfirm.confirm()
                            lastAtLimit = atLimit
                        },
                        onDragEnd = {
                            lastAtLimit = false
                            currentOnRelease()
                        },
                        onDragCancel = {
                            lastAtLimit = false
                            currentOnRelease()
                        },
                    )
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val cy = h / 2f
                val centerX = w / 2f
                val tickColor = onSurface.copy(alpha = 0.35f)
                // 刻度随角度平移：中心黄线始终指向当前角度，方向与手指一致
                for (deg in -120..120) {
                    val x = centerX + (angle - deg) * pxPerDeg
                    if (x < 4.dp.toPx() || x > w - 4.dp.toPx()) continue
                    val major = deg % 5 == 0
                    val tickH = if (major) 12.dp.toPx() else 6.dp.toPx()
                    drawLine(
                        color = tickColor,
                        start = Offset(x, cy - tickH / 2f),
                        end = Offset(x, cy + tickH / 2f),
                        strokeWidth = if (major) 1.6.dp.toPx() else 1.dp.toPx(),
                    )
                }
                drawLine(
                    color = ScanYellow,
                    start = Offset(centerX, cy - 15.dp.toPx()),
                    end = Offset(centerX, cy + 15.dp.toPx()),
                    strokeWidth = 2.5.dp.toPx(),
                )
            }
        }
        Text(
            text = "${angle.roundToInt()}°",
            color = onSurface,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            modifier = Modifier
                .padding(start = 10.dp)
                .width(42.dp),
        )
    }
}

@Composable
private fun AdjustPanel(
    brightness: Float,
    contrast: Float,
    saturation: Float,
    sharpness: Float,
    isMiuix: Boolean,
    onSurface: Color,
    outline: Color,
    resetEnabled: Boolean,
    onReset: () -> Unit,
    onStart: () -> Unit,
    onBrightness: (Float) -> Unit,
    onContrast: (Float) -> Unit,
    onSaturation: (Float) -> Unit,
    onSharpness: (Float) -> Unit,
    onFinish: () -> Unit,
) {
    val soft = if (isMiuix) MiuixTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceVariant
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PanelResetAction(
            enabled = resetEnabled,
            onSurface = onSurface,
            soft = soft,
            onClick = onReset,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AdjustCell(
                label = stringResource(R.string.hp_scan_adjust_brightness),
                value = brightness,
                range = -1f..1f,
                isMiuix = isMiuix,
                onSurface = onSurface,
                outline = outline,
                onStart = onStart,
                onChange = onBrightness,
                onFinish = onFinish,
                modifier = Modifier.weight(1f),
            )
            AdjustCell(
                label = stringResource(R.string.hp_scan_adjust_contrast),
                value = contrast,
                range = -1f..1f,
                isMiuix = isMiuix,
                onSurface = onSurface,
                outline = outline,
                onStart = onStart,
                onChange = onContrast,
                onFinish = onFinish,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AdjustCell(
                label = stringResource(R.string.hp_scan_adjust_saturation),
                value = saturation,
                range = -1f..1f,
                isMiuix = isMiuix,
                onSurface = onSurface,
                outline = outline,
                onStart = onStart,
                onChange = onSaturation,
                onFinish = onFinish,
                modifier = Modifier.weight(1f),
            )
            AdjustCell(
                label = stringResource(R.string.hp_scan_adjust_sharpness),
                value = sharpness,
                range = 0f..1f,
                isMiuix = isMiuix,
                onSurface = onSurface,
                outline = outline,
                onStart = onStart,
                onChange = onSharpness,
                onFinish = onFinish,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun AdjustCell(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    isMiuix: Boolean,
    onSurface: Color,
    outline: Color,
    onStart: () -> Unit,
    onChange: (Float) -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                color = onSurface.copy(alpha = 0.82f),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${(value * 100).roundToInt()}%",
                color = onSurface.copy(alpha = 0.55f),
                fontSize = 11.sp,
            )
        }
        ScanSlider(
            value = value,
            range = range,
            isMiuix = isMiuix,
            onStart = onStart,
            onValueChange = onChange,
            onFinish = onFinish,
            modifier = Modifier.fillMaxWidth(),
            trackColor = outline.copy(alpha = 0.25f),
        )
    }
}

@Composable
private fun ScanSlider(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    isMiuix: Boolean,
    onStart: () -> Unit,
    onValueChange: (Float) -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
    trackColor: Color = Color.White.copy(alpha = 0.25f),
    activeColor: Color = ScanYellow,
    enabled: Boolean = true,
) {
    val currentOnStart by rememberUpdatedState(onStart)
    val currentOnChange by rememberUpdatedState(onValueChange)
    val currentOnFinish by rememberUpdatedState(onFinish)
    val currentRange by rememberUpdatedState(range)
    val sliderEdge = rememberSliderEdgeHaptics()
    if (isMiuix) {
        // MIUI X 原生滑块：按压缩放 + 每步触感 + 端点确认，与打印资源页一致
        var editing by remember { mutableStateOf(false) }
        MiuixSlider(
            modifier = modifier.pressShrink(),
            value = value,
            onValueChange = {
                sliderEdge.onValueChange(it, range)
                if (!editing) {
                    editing = true
                    currentOnStart()
                }
                currentOnChange(it)
            },
            valueRange = range,
            enabled = enabled,
            onValueChangeFinished = {
                editing = false
                currentOnFinish()
            },
            hapticEffect = SliderDefaults.SliderHapticEffect.Step,
        )
        return
    }
    val thumbRadiusPx = with(LocalDensity.current) { 9.dp.toPx() }
    Canvas(
        modifier = modifier
            .height(28.dp)
            .pointerInput(Unit) {
                fun emit(x: Float, width: Float) {
                    val usable = (width - thumbRadiusPx * 2f).coerceAtLeast(1f)
                    val t = ((x - thumbRadiusPx) / usable).coerceIn(0f, 1f)
                    val span = currentRange.endInclusive - currentRange.start
                    currentOnChange(currentRange.start + t * span)
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    currentOnStart()
                    emit(down.position.x, size.width.toFloat())
                    down.consume()
                    try {
                        drag(down.id) { change ->
                            change.consume()
                            emit(change.position.x, size.width.toFloat())
                        }
                    } finally {
                        currentOnFinish()
                    }
                }
            },
    ) {
        val w = size.width
        val cy = size.height / 2f
        val trackH = 4.dp.toPx()
        val radius = 9.dp.toPx()
        val usable = (w - radius * 2f).coerceAtLeast(1f)
        val frac = ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
        val cx = radius + frac * usable
        drawRoundRect(
            color = trackColor,
            topLeft = Offset(radius, cy - trackH / 2f),
            size = Size(usable, trackH),
            cornerRadius = CornerRadius(trackH / 2f, trackH / 2f),
        )
        drawRoundRect(
            color = activeColor,
            topLeft = Offset(radius, cy - trackH / 2f),
            size = Size((cx - radius).coerceAtLeast(0f), trackH),
            cornerRadius = CornerRadius(trackH / 2f, trackH / 2f),
        )
        drawCircle(color = Color.White, radius = radius, center = Offset(cx, cy))
        drawCircle(
            color = activeColor,
            radius = radius,
            center = Offset(cx, cy),
            style = Stroke(width = 1.5.dp.toPx()),
        )
    }
}

@Composable
private fun FilterPanel(
    selected: Int,
    strength: Float,
    isMiuix: Boolean,
    onSurface: Color,
    outline: Color,
    resetEnabled: Boolean,
    onReset: () -> Unit,
    onSelect: (Int) -> Unit,
    onStrengthStart: () -> Unit,
    onStrengthChange: (Float) -> Unit,
    onStrengthFinish: () -> Unit,
) {
    val soft = if (isMiuix) MiuixTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceVariant
    val isOriginal = selected == Filters.ORIGINAL
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PanelResetAction(
            enabled = resetEnabled,
            onSurface = onSurface,
            soft = soft,
            onClick = onReset,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Filters.all.forEach { filter ->
                val active = filter == selected
                val bg by animateColorAsState(
                    targetValue = if (active) ScanYellow else soft,
                    animationSpec = tween(200),
                    label = "filterBg",
                )
                val fg by animateColorAsState(
                    targetValue = if (active) ScanYellowContent else onSurface,
                    animationSpec = tween(200),
                    label = "filterFg",
                )
                val haptic = rememberEdgeHaptic()
                val interaction = remember { MutableInteractionSource() }
                val pressed by interaction.collectIsPressedAsState()
                val pressTint by animateColorAsState(
                    targetValue = if (pressed) onSurface.copy(alpha = 0.12f) else Color.Transparent,
                    animationSpec = tween(140),
                    label = "filterPress",
                )
                Box(
                    modifier = Modifier
                        .pressShrink()
                        .height(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(bg)
                        .background(pressTint)
                        .clickable(interactionSource = interaction, indication = null) {
                            haptic()
                            onSelect(filter)
                        }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(filterLabel(filter)),
                        color = fg,
                        fontSize = 13.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.hp_scan_filter_strength),
                color = onSurface.copy(alpha = 0.8f),
                fontSize = 13.sp,
            )
            Spacer(Modifier.width(10.dp))
            ScanSlider(
                value = if (isOriginal) 1f else strength,
                range = 0f..1f,
                isMiuix = isMiuix,
                onStart = { if (!isOriginal) onStrengthStart() },
                onValueChange = { if (!isOriginal) onStrengthChange(it) },
                onFinish = { if (!isOriginal) onStrengthFinish() },
                modifier = Modifier
                    .weight(1f)
                    .graphicsLayer { alpha = if (isOriginal) 0.35f else 1f },
                trackColor = outline.copy(alpha = 0.25f),
                enabled = !isOriginal,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "${((if (isOriginal) 1f else strength) * 100).roundToInt()}%",
                color = onSurface.copy(alpha = 0.55f),
                fontSize = 12.sp,
                textAlign = TextAlign.End,
                modifier = Modifier.width(38.dp),
            )
        }
    }
}

@Composable
private fun ConfirmDeleteDoc(
    name: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    if (LocalUiMode.current == UiMode.Material) {
        ExpressiveDialog(
            onDismissRequest = onDismiss,
            confirmButton = {
                TextButton(onClick = onConfirm) {
                    Text(stringResource(R.string.hp_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.hp_cancel))
                }
            },
            title = { Text(stringResource(R.string.hp_scan_delete_doc)) },
            text = { Text(stringResource(R.string.hp_scan_delete_doc_confirm, name)) },
        )
        return
    }
    GlassDialogHost(
        show = true,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.hp_scan_delete_doc),
        summary = stringResource(R.string.hp_scan_delete_doc_confirm, name),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            GlassDialogActionButton(
                text = stringResource(R.string.hp_cancel),
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
            )
            GlassDialogActionButton(
                text = stringResource(R.string.hp_scan_delete_doc),
                onClick = onConfirm,
                modifier = Modifier.weight(1f),
                role = GlassDialogButtonRole.Primary,
            )
        }
    }
}

@Composable
private fun PageManagerDialog(
    doc: Doc,
    version: Int,
    index: Int,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
    onRemove: (Int) -> Unit,
    onAdd: () -> Unit,
) {
    if (LocalUiMode.current == UiMode.Material) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 20.dp),
            ) {
                Text(
                    text = stringResource(R.string.hp_scan_pages),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(vertical = 10.dp),
                )
                PageManagerContent(
                    doc = doc,
                    version = version,
                    index = index,
                    onSelect = onSelect,
                    onMove = onMove,
                    onRemove = onRemove,
                    onAdd = onAdd,
                )
            }
        }
        return
    }
    GlassDialogHost(
        show = true,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.hp_scan_pages),
    ) {
        PageManagerContent(
            doc = doc,
            version = version,
            index = index,
            onSelect = onSelect,
            onMove = onMove,
            onRemove = onRemove,
            onAdd = onAdd,
        )
    }
}

@Composable
private fun PageManagerContent(
    doc: Doc,
    version: Int,
    index: Int,
    onSelect: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
    onRemove: (Int) -> Unit,
    onAdd: () -> Unit,
) {
    val isMiuix = LocalUiMode.current == UiMode.Miuix
    val onSurface = if (isMiuix) MiuixTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurface
    val soft = if (isMiuix) MiuixTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceVariant
    val pages = doc.pages.toList()
    val haptic = rememberEdgeHaptic()
    val spacing = 8.dp
    val density = LocalDensity.current
    val spacePx = with(density) { spacing.toPx() }
    var rowHeightPx by remember { mutableFloatStateOf(0f) }
    // 拖拽排序：本地顺序 + 交换动画，松手后一次性写回。
    // 不能拿 pages 当 remember 的 key：它每次重组都是新列表，拖到一半就会把刚交换的顺序重置掉。
    var order by remember { mutableStateOf(pages.indices.toList()) }
    // 页面数量/内容真正变化（新增、删除、外部重排）时才重置本地顺序
    LaunchedEffect(pages.size, version) { order = pages.indices.toList() }
    var dragSlot by remember { mutableIntStateOf(-1) }
    // 被拖卡片相对起始格子的位移（跟手）
    var dragOffset by remember { mutableFloatStateOf(0f) }
    // 当前落点格子
    var dragTo by remember { mutableIntStateOf(-1) }
    // 松手换位的那一帧让位卡片直接归位，不再多播一次动画
    var snapShift by remember { mutableStateOf(false) }
    val dragScope = rememberCoroutineScope()

    // 这里必须用普通 Column：LazyColumn 不认 zIndex，被拖卡片越过其他卡片时会被后面的行盖住「消失」
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 420.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(spacing),
    ) {
            order.forEachIndexed { slot, pageIdx ->
                val page = pages[pageIdx]
                val active = pageIdx == index
                val dragging = slot == dragSlot
                val step = rowHeightPx + spacePx
                // 其余卡片整格避让：落点在下方时中间那些卡上移，落点在上方时下移
                val spouseShift = when {
                    dragSlot < 0 -> 0f
                    slot in (dragSlot + 1)..dragTo -> -step
                    slot in dragTo until dragSlot -> step
                    else -> 0f
                }
                val animatedShift by animateFloatAsState(
                    targetValue = spouseShift,
                    animationSpec = if (snapShift) {
                        tween(0)
                    } else {
                        spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium)
                    },
                    label = "pageRowShift",
                )
                val translate = if (dragging) dragOffset else animatedShift
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .zIndex(if (dragging) 1f else 0f)
                        // 先平移再画阴影：阴影层的 clip 会把「已经平移出原位置」的内容裁掉，
                        // 顺序反了就会出现「拖到一半卡片直接不见了」
                        .graphicsLayer { translationY = translate }
                        .then(
                            if (dragging) {
                                Modifier.shadow(
                                    elevation = 10.dp,
                                    shape = RoundedCornerShape(14.dp),
                                    clip = true,
                                    ambientColor = Color.Black.copy(alpha = 0.16f),
                                    spotColor = Color.Black.copy(alpha = 0.16f),
                                )
                            } else {
                                Modifier
                            },
                        )
                        .onSizeChanged { if (rowHeightPx == 0f) rowHeightPx = it.height.toFloat() }
                        .clip(RoundedCornerShape(14.dp))
                        // 抬起时保持玻璃质感：半透明底 + 提亮 + 描边，不再是实心灰
                        .background(
                            when {
                                dragging -> Color.White.copy(alpha = 0.55f)
                                active -> ScanYellow.copy(alpha = 0.16f)
                                else -> soft.copy(alpha = 0.55f)
                            },
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            haptic()
                            onSelect(pageIdx)
                        }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // 行首拖拽把手：按住拖动即可排序
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .pointerInput(pageIdx, pages.size) {
                                if (pages.size <= 1) return@pointerInput
                                detectDragGestures(
                                    onDragStart = {
                                        haptic()
                                        snapShift = false
                                        dragSlot = order.indexOf(pageIdx)
                                        dragTo = dragSlot
                                        dragOffset = 0f
                                    },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        if (dragSlot < 0) return@detectDragGestures
                                        val unit = rowHeightPx + spacePx
                                        if (unit <= 0f) return@detectDragGestures
                                        // 位移限制在列表范围内，卡片不会被拖到列表外
                                        val maxUp = -dragSlot * unit
                                        val maxDown = (order.size - 1 - dragSlot) * unit
                                        val next = (dragOffset + amount.y).coerceIn(maxUp, maxDown)
                                        dragOffset = next
                                        val target = (dragSlot + (next / unit).roundToInt())
                                            .coerceIn(0, order.size - 1)
                                        if (target != dragTo) {
                                            dragTo = target
                                            haptic()
                                        }
                                    },
                                    onDragEnd = {
                                        val fromSlot = dragSlot
                                        val toSlot = dragTo
                                        if (fromSlot >= 0 && toSlot >= 0) {
                                            // 先平滑吸附到整格再换位，松手不会错位跳一下
                                            dragScope.launch {
                                                val snapped = (toSlot - fromSlot) * (rowHeightPx + spacePx)
                                                if (abs(dragOffset - snapped) > 1f) {
                                                    androidx.compose.animation.core.animate(
                                                        initialValue = dragOffset,
                                                        targetValue = snapped,
                                                        animationSpec = tween(130),
                                                    ) { v, _ -> dragOffset = v }
                                                }
                                                if (fromSlot != toSlot) onMove(order[fromSlot], toSlot)
                                                snapShift = true
                                                dragSlot = -1
                                                dragTo = -1
                                                dragOffset = 0f
                                            }
                                        } else {
                                            dragSlot = -1
                                            dragTo = -1
                                            dragOffset = 0f
                                        }
                                    },
                                    onDragCancel = {
                                        snapShift = false
                                        dragSlot = -1
                                        dragTo = -1
                                        dragOffset = 0f
                                    },
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DragHandle,
                            contentDescription = stringResource(R.string.hp_scan_pages),
                            tint = onSurface.copy(alpha = 0.55f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    PageThumbSmall(page = page, version = version)
                    Text(
                        text = stringResource(R.string.hp_scan_page_of, pageIdx + 1, pages.size),
                        color = onSurface,
                        fontSize = 14.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        modifier = Modifier.weight(1f),
                    )
                    PageRowAction(
                        icon = Icons.Outlined.Delete,
                        label = stringResource(R.string.hp_scan_delete_page),
                        enabled = pages.size > 1,
                        tint = onSurface,
                        onClick = { onRemove(pageIdx) },
                    )
                }
            }
            // 与全站玻璃列表项一致的按压反馈：缩放 + 中心柔光
                val addInteraction = remember { MutableInteractionSource() }
                val addPressed by addInteraction.collectIsPressedAsState()
                val addScale by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = if (addPressed) 0.97f else 1f,
                    animationSpec = com.hpprint.app.ui.util.Motion.SpringPress,
                    label = "addPageScale",
                )
                val addGlow by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = if (addPressed) 1f else 0f,
                    animationSpec = tween(160),
                    label = "addPageGlow",
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            scaleX = addScale
                            scaleY = addScale
                        }
                        .clip(RoundedCornerShape(14.dp))
                        .background(soft)
                        .drawBehind {
                            if (addGlow > 0f) {
                                drawRect(
                                    brush = androidx.compose.ui.graphics.Brush.radialGradient(
                                        colors = listOf(
                                            Color.White.copy(alpha = 0.55f * addGlow),
                                            Color.Transparent,
                                        ),
                                        center = center,
                                        radius = size.maxDimension * 0.75f,
                                    ),
                                )
                            }
                        }
                        .clickable(
                            interactionSource = addInteraction,
                            indication = null,
                        ) {
                            haptic()
                            onAdd()
                        }
                        .padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = onSurface,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.hp_scan_add_page),
                        color = onSurface,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
    }
}

@Composable
private fun PageRowAction(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    tint: Color,
    onClick: () -> Unit,
) {
    val haptic = rememberEdgeHaptic()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressTint by animateColorAsState(
        targetValue = if (pressed && enabled) tint.copy(alpha = 0.12f) else Color.Transparent,
        animationSpec = tween(140),
        label = "pageRowActionPress",
    )
    Box(
        modifier = Modifier
            .size(34.dp)
            .pressShrink()
            .clip(CircleShape)
            .background(pressTint)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
            ) {
                haptic()
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint.copy(alpha = if (enabled) 0.85f else 0.25f),
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun PageThumbSmall(page: Page, version: Int) {
    // 缩略图不手动 recycle：组合销毁后绘制帧仍可能引用旧位图，交给 GC 回收
    val bmp = remember(page.file.path, version) { decodeThumb(page.file.path, 160) }
    Box(
        modifier = Modifier
            .size(width = 52.dp, height = 68.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (bmp != null && !bmp.isRecycled) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

// ==================== 裁切与辅助函数 ====================

@Composable
private fun CropRatioRow(
    selected: CropRatio,
    isMiuix: Boolean,
    outline: Color,
    onSelect: (CropRatio) -> Unit,
    modifier: Modifier = Modifier,
) {
    val onSurface = if (isMiuix) MiuixTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurface
    val haptic = rememberEdgeHaptic()
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CropRatio.entries.forEach { ratio ->
            val active = ratio == selected
            val bg by animateColorAsState(
                targetValue = if (active) ScanYellow else Color.Transparent,
                animationSpec = tween(180),
                label = "ratioBg",
            )
            val fg by animateColorAsState(
                targetValue = if (active) ScanYellowContent else onSurface,
                animationSpec = tween(180),
                label = "ratioFg",
            )
            val interaction = remember { MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            val pressTint by animateColorAsState(
                targetValue = if (pressed) onSurface.copy(alpha = 0.12f) else Color.Transparent,
                animationSpec = tween(140),
                label = "ratioPress",
            )
            Box(
                modifier = Modifier
                    .pressShrink()
                    .clip(RoundedCornerShape(50))
                    .background(bg)
                    .background(pressTint)
                    .border(
                        width = 1.dp,
                        color = if (active) Color.Transparent else outline.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(50),
                    )
                    .clickable(interactionSource = interaction, indication = null) {
                        haptic()
                        onSelect(ratio)
                    }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = cropRatioLabel(ratio),
                    color = fg,
                    fontSize = 13.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun cropRatioLabel(ratio: CropRatio): String = when (ratio) {
    CropRatio.Free -> stringResource(R.string.hp_scan_crop_free)
    CropRatio.Square -> "1:1"
    CropRatio.R4x3 -> "4:3"
    CropRatio.R3x4 -> "3:4"
    CropRatio.R16x9 -> "16:9"
    CropRatio.R9x16 -> "9:16"
    CropRatio.R3x2 -> "3:2"
    CropRatio.R2x3 -> "2:3"
    CropRatio.A4 -> "A4"
    CropRatio.A4Landscape -> stringResource(R.string.hp_scan_crop_a4_landscape)
    CropRatio.A5Landscape -> stringResource(R.string.hp_scan_crop_a5_landscape)
}

private fun filterLabel(filter: Int): Int = when (filter) {
    Filters.ENHANCE -> R.string.hp_scan_filter_enhance
    Filters.GRAY -> R.string.hp_scan_filter_gray
    Filters.BW -> R.string.hp_scan_filter_bw
    Filters.SHADOW -> R.string.hp_scan_filter_shadow
    else -> R.string.hp_scan_filter_original
}

/** 读取一页并按当前滤镜/参数渲染（调用方负责回收返回的位图）。 */
private fun loadFiltered(page: Page, max: Int): Bitmap? {
    val src = runCatching { BitmapUtil.decodeFile(page.file.path, max) }.getOrNull() ?: return null
    val out = runCatching {
        Filters.apply(
            src,
            page.filter,
            page.filterStrength,
            page.brightness,
            page.contrast,
            page.saturation,
            page.sharpness,
        )
    }.getOrNull()
    if (out == null) {
        runCatching { src.recycle() }
        return null
    }
    if (out !== src) runCatching { src.recycle() }
    return out
}

/** 把快照涉及的文件复制进历史目录，避免后续写盘覆盖原文件。 */
private fun materializeSnapshot(histDir: File, snap: PageSnapshot): Boolean {
    return try {
        histDir.mkdirs()
        val stamp = System.nanoTime()
        val fileCopy = File(histDir, "h_$stamp.jpg")
        snap.srcFile.copyTo(fileCopy, overwrite = true)
        val originCopy = snap.srcOrigin?.takeIf { it.exists() }?.let { src ->
            val dst = File(histDir, "o_$stamp.jpg")
            src.copyTo(dst, overwrite = true)
            dst
        }
        snap.fileCopy = fileCopy
        snap.originCopy = originCopy
        true
    } catch (e: Exception) {
        snap.deleteCopies()
        false
    }
}

/** 应用历史快照：写回页面文件与全部编辑参数。 */
private fun applySnapshot(store: DocStore, doc: Doc, pageIndex: Int, snap: PageSnapshot): Boolean {
    val page = doc.pages.getOrNull(pageIndex) ?: return false
    val fileCopy = snap.fileCopy ?: return false
    if (!fileCopy.exists()) return false
    val dir = store.docDir(doc)
    val stamp = System.nanoTime()
    val oldFile = page.file
    val oldOrigin = page.origin
    return try {
        val newFile = File(dir, "page_$stamp.jpg")
        fileCopy.copyTo(newFile, overwrite = true)
        val newOrigin = snap.originCopy?.takeIf { it.exists() }?.let { src ->
            val dst = File(dir, "src_$stamp.jpg")
            src.copyTo(dst, overwrite = true)
            dst
        }
        page.file = newFile
        page.origin = newOrigin
        page.crop = snap.crop?.copyOf()
        page.filter = snap.filter
        page.filterStrength = snap.filterStrength
        page.brightness = snap.brightness
        page.contrast = snap.contrast
        page.saturation = snap.saturation
        page.sharpness = snap.sharpness
        page.rotation = snap.rotation
        store.persist()
        runCatching { if (oldFile != newFile && oldFile.exists()) oldFile.delete() }
        runCatching { if (oldOrigin != null && oldOrigin != newOrigin && oldOrigin.exists()) oldOrigin.delete() }
        true
    } catch (e: Exception) {
        false
    }
}

/**
 * 把旋转角度烘焙进页面（IO）：始终从「原始未编辑底图」按累计角度重算，旋转后取最大内接同比例矩形
 * （既保持画面比例、又不会留下填色边），再按 [rectN] 归一化裁切框裁切写回。
 * 因为每次都从原图重算，二次、三次调节都不会累积裁切或降低清晰度。
 */
private fun bakeRotationIo(
    store: DocStore,
    doc: Doc,
    pageIndex: Int,
    angle: Float,
    rectN: FloatArray?,
): Boolean {
    val page = doc.pages.getOrNull(pageIndex) ?: return false
    val oldOrigin = page.origin
    val srcFile = store.ensureSrc(doc, pageIndex) ?: return false
    val srcBmp = BitmapUtil.decodeFile(srcFile.path, 2600) ?: return false
    if (srcBmp.width <= 0 || srcBmp.height <= 0) {
        runCatching { srcBmp.recycle() }
        return false
    }
    // 累计角度：page.rotation 是这一轮待定的增量，bakedAngle 是已经写进文件的角度
    val total = page.bakedAngle + angle
    // 方向键类旋转会改变长宽，回到裁剪模式时用当前页面的比例兜底
    val pageAspect = runCatching {
        val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(page.file.path, o)
        if (o.outWidth > 0 && o.outHeight > 0) o.outWidth.toFloat() / o.outHeight.toFloat() else 0f
    }.getOrDefault(0f)
    val rotated = try {
        val rc = BitmapUtil.rotateCrop(srcBmp, total)
        // 旋转后保持与上一次裁剪一致的比例
        if (pageAspect > 0f) BitmapUtil.cropCenterAspect(rc, pageAspect) else rc
    } catch (e: Exception) {
        runCatching { srcBmp.recycle() }
        return false
    }
    if (rotated !== srcBmp) runCatching { srcBmp.recycle() }
    val nw = rotated.width.toFloat()
    val nh = rotated.height.toFloat()
    val r = rectN?.takeIf { it.size == 4 } ?: floatArrayOf(0f, 0f, 1f, 1f)
    val nl = r[0].coerceIn(0f, 1f)
    val nt = r[1].coerceIn(0f, 1f)
    val nr = r[2].coerceIn(0f, 1f)
    val nb = r[3].coerceIn(0f, 1f)
    val full = nl <= 0.001f && nt <= 0.001f && nr >= 0.999f && nb >= 0.999f
    val dir = store.docDir(doc)
    val stamp = System.nanoTime()
    if (full) {
        // 满幅：旋转结果直接作为页面文件，origin 保持为空
        val tmp = File(dir, "rot_$stamp.jpg")
        if (!BitmapUtil.saveJpeg(rotated, tmp)) {
            runCatching { rotated.recycle() }
            tmp.delete()
            return false
        }
        runCatching { rotated.recycle() }
        if (store.replacePageFile(doc, pageIndex, tmp) == null) {
            tmp.delete()
            return false
        }
    } else {
        // 有裁切框：旋转后的满幅图作为新的裁切基准，再按归一化框裁切
        val originNew = File(dir, "src_$stamp.jpg")
        if (!BitmapUtil.saveJpeg(rotated, originNew)) {
            runCatching { rotated.recycle() }
            originNew.delete()
            return false
        }
        val left = (nl * nw).toInt().coerceIn(0, rotated.width - 1)
        val top = (nt * nh).toInt().coerceIn(0, rotated.height - 1)
        val right = (nr * nw).toInt().coerceIn(left + 1, rotated.width)
        val bottom = (nb * nh).toInt().coerceIn(top + 1, rotated.height)
        val cropped = runCatching {
            Bitmap.createBitmap(rotated, left, top, right - left, bottom - top)
        }.getOrNull()
        if (cropped == null) {
            runCatching { rotated.recycle() }
            originNew.delete()
            return false
        }
        val ok = store.applyCropResult(
            doc, pageIndex, cropped, originNew,
            floatArrayOf(nl, nt, nr, nb),
        )
        if (cropped !== rotated) runCatching { cropped.recycle() }
        runCatching { rotated.recycle() }
        if (!ok) {
            originNew.delete()
            return false
        }
    }
    // replacePageFile / applyCropResult 之后页面对象可能已是新的，重新取一次
    val pageAfter = doc.pages.getOrNull(pageIndex)
    pageAfter?.rotation = 0f
    pageAfter?.bakedAngle = total
    pageAfter?.src = srcFile
    store.persist()
    if (oldOrigin != null && oldOrigin.exists() && oldOrigin != pageAfter?.origin) {
        runCatching { oldOrigin.delete() }
    }
    return true
}

private fun decodeThumb(path: String, req: Int): Bitmap? {
    val f = File(path)
    if (!f.exists()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    val long = max(bounds.outWidth, bounds.outHeight)
    while (long / sample > req * 2) sample *= 2
    val opts = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.RGB_565
    }
    return runCatching { BitmapFactory.decodeFile(path, opts) }.getOrNull()
}

/** 按归一化区域从原图文件裁切（长边不超过 2600）。 */
private fun cropPageRegion(file: File, nl: Float, nt: Float, nr: Float, nb: Float): Bitmap? {
    if (!file.exists()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    val fw = bounds.outWidth
    val fh = bounds.outHeight
    if (fw <= 0 || fh <= 0) return null
    val left = (nl.coerceIn(0f, 1f) * fw).toInt().coerceIn(0, fw - 1)
    val top = (nt.coerceIn(0f, 1f) * fh).toInt().coerceIn(0, fh - 1)
    val right = (nr.coerceIn(0f, 1f) * fw).toInt().coerceIn(left + 1, fw)
    val bottom = (nb.coerceIn(0f, 1f) * fh).toInt().coerceIn(top + 1, fh)
    val long = max(right - left, bottom - top)
    var sample = 1
    while (long / sample > 2600) sample *= 2
    return try {
        val region = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            BitmapRegionDecoder.newInstance(file.path)
        } else {
            @Suppress("DEPRECATION")
            BitmapRegionDecoder.newInstance(file.path, false)
        } ?: return null
        val out = region.decodeRegion(
            android.graphics.Rect(left, top, right, bottom),
            BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            },
        )
        region.recycle()
        out
    } catch (e: Exception) {
        null
    }
}

/** 把位图按等比居中方式放进容器，返回绘制区域。 */
private fun fitRect(container: Size, bitmap: Bitmap): Rect {
    if (container.width <= 0f || container.height <= 0f || bitmap.width <= 0 || bitmap.height <= 0) {
        return Rect.Zero
    }
    val scale = min(container.width / bitmap.width, container.height / bitmap.height)
    val w = bitmap.width * scale
    val h = bitmap.height * scale
    val left = (container.width - w) / 2f
    val top = (container.height - h) / 2f
    return Rect(left, top, left + w, top + h)
}

/** 视口变换：在「底图 Fit 后的屏幕坐标」上再叠加缩放与平移，画面和裁切框共用同一套。 */
private fun viewportPoint(p: Offset, center: Offset, scale: Float, offX: Float, offY: Float): Offset =
    Offset(
        center.x + (p.x - center.x) * scale + offX,
        center.y + (p.y - center.y) * scale + offY,
    )

private fun viewportRect(r: Rect, center: Offset, scale: Float, offX: Float, offY: Float): Rect {
    val tl = viewportPoint(Offset(r.left, r.top), center, scale, offX, offY)
    val br = viewportPoint(Offset(r.right, r.bottom), center, scale, offX, offY)
    return Rect(tl, br)
}

/**
 * 旋转实时预览的放大系数：把旋转后的画面按「最大内接同比例矩形」放大回原来的位置，
 * 与 [BitmapUtil.rotateCrop] + [BitmapUtil.cropCenterAspect] 烘焙出来的结果的视觉尺寸一致。
 * 这样拖动刻度时画面就已经是裁切后的样子，松手/切工具都不会再跳一下。
 */
private fun rotateFillScale(
    width: Int,
    height: Int,
    degrees: Float,
    pageAspect: Float,
    boxWidth: Float,
    boxHeight: Float,
): Float {
    if (width <= 0 || height <= 0) return 1f
    val deg = ((degrees % 360f) + 360f) % 360f
    if (deg < 0.01f) return 1f
    // 等价到 (-45, 45]：整 90° 旋转只交换宽高，不需要放大
    var d = deg
    if (d > 315f) d -= 360f
    if (abs(d) < 0.01f) return 1f
    if (abs(d) > 45f) d = 90f - abs(d)
    val rad = Math.toRadians(abs(d).toDouble())
    val sinA = abs(sin(rad))
    val cosA = abs(cos(rad))
    if (sinA < 1e-4 || cosA < 1e-4) return 1f
    val w = width.toDouble()
    val h = height.toDouble()
    val sideLong = max(w, h)
    val sideShort = min(w, h)
    val cw: Double
    val ch: Double
    if (sideShort <= 2.0 * sinA * cosA * sideLong || abs(sinA - cosA) < 1e-10) {
        val x = 0.5 * sideShort
        if (w >= h) {
            cw = x / sinA
            ch = x / cosA
        } else {
            cw = x / cosA
            ch = x / sinA
        }
    } else {
        val cos2 = cosA * cosA - sinA * sinA
        cw = (w * cosA - h * sinA) / cos2
        ch = (h * cosA - w * sinA) / cos2
    }
    if (cw <= 0.0 || ch <= 0.0) return 1f
    // 与烘焙一致：内接矩形再按页面比例居中裁一次
    val aspect = if (pageAspect > 0.01f) pageAspect.toDouble() else w / h
    var rectW = cw
    var rectH = ch
    if (rectW / rectH > aspect) rectW = rectH * aspect else rectH = rectW / aspect
    if (rectW <= 0.0 || rectH <= 0.0) return 1f
    // 烘焙后的图会按同一容器做 Fit，这里用两个 Fit 系数之比换算出放大倍数
    if (boxWidth <= 0f || boxHeight <= 0f) return (w / rectW).toFloat().coerceIn(1f, 3f)
    val fitBefore = min(boxWidth / w, boxHeight / h)
    val fitAfter = min(boxWidth / rectW, boxHeight / rectH)
    if (fitBefore <= 0.0) return 1f
    return (fitAfter / fitBefore).toFloat().coerceIn(1f, 3f)
}

private enum class CropHandle {
    None, Move, TopLeft, TopRight, BottomLeft, BottomRight, Left, Top, Right, Bottom,
}

/**
 * 裁切框叠加层：在 [rect]（位图坐标）上绘制暗色遮罩、九宫格与手柄，
 * 支持拖动四角/四边改变大小与拖动内部移动，固定比例时保持宽高比。
 */
@Composable
private fun CropOverlay(
    bitmap: Bitmap,
    rect: Rect,
    aspectRatio: Float?,
    rotation: Float = 0f,
    viewScale: Float = 1f,
    viewOffX: Float = 0f,
    viewOffY: Float = 0f,
    onRectChange: (Rect) -> Unit,
    onDragStart: () -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentRect by rememberUpdatedState(rect)
    val currentAspect by rememberUpdatedState(aspectRatio)
    val currentOnChange by rememberUpdatedState(onRectChange)
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    // 视口（缩放 + 平移）与画面同步，框才会一直贴在它选中的那块内容上
    val currentViewScale by rememberUpdatedState(viewScale)
    val currentOffX by rememberUpdatedState(viewOffX)
    val currentOffY by rememberUpdatedState(viewOffY)
    val density = LocalDensity.current
    val touchPx = with(density) { 30.dp.toPx() }
    // 最小裁切边长：不小于 48dp，也不小于短边的 6%，避免拖成 0 宽高后提交崩溃
    val minSizePx = remember(density, bitmap) {
        val short = min(bitmap.width, bitmap.height).toFloat().coerceAtLeast(1f)
        max(with(density) { 48.dp.toPx() }, short * 0.06f).coerceAtMost(short)
    }
    var mode by remember { mutableStateOf(CropHandle.None) }
    var workingRect by remember { mutableStateOf(Rect.Zero) }
    val bounceScope = rememberCoroutineScope()

    Box(
        modifier = modifier
            .pointerInput(bitmap) {
            detectDragGestures(
                onDragStart = { pos ->
                    val bounds = fitRect(Size(size.width.toFloat(), size.height.toFloat()), bitmap)
                    val r = currentRect
                    if (bounds.width <= 0f || bounds.height <= 0f || r.width <= 0f || r.height <= 0f) {
                        mode = CropHandle.None
                        return@detectDragGestures
                    }
                    val sx = bounds.width / bitmap.width
                    val sy = bounds.height / bitmap.height
                    // 加上视口变换后再做命中判定，缩放/平移过的画面也能精确抓到边和角
                    val fitted = Rect(
                        bounds.left + r.left * sx,
                        bounds.top + r.top * sy,
                        bounds.left + r.right * sx,
                        bounds.top + r.bottom * sy,
                    )
                    val selRect = viewportRect(
                        fitted,
                        Offset(size.width / 2f, size.height / 2f),
                        currentViewScale,
                        currentOffX,
                        currentOffY,
                    )
                    val cx = selRect.left
                    val cy = selRect.top
                    val cw = selRect.width
                    val ch = selRect.height
                    val x = pos.x
                    val y = pos.y
                    val inside = x in cx..(cx + cw) && y in cy..(cy + ch)
                    val nearLeft = abs(x - cx) <= touchPx
                    val nearRight = abs(x - (cx + cw)) <= touchPx
                    val nearTop = abs(y - cy) <= touchPx
                    val nearBottom = abs(y - (cy + ch)) <= touchPx
                    val nearX = x in (cx - touchPx)..(cx + cw + touchPx)
                    val nearY = y in (cy - touchPx)..(cy + ch + touchPx)
                    mode = when {
                        nearLeft && nearTop -> CropHandle.TopLeft
                        nearRight && nearTop -> CropHandle.TopRight
                        nearLeft && nearBottom -> CropHandle.BottomLeft
                        nearRight && nearBottom -> CropHandle.BottomRight
                        nearLeft && nearY -> CropHandle.Left
                        nearRight && nearY -> CropHandle.Right
                        nearTop && nearX -> CropHandle.Top
                        nearBottom && nearX -> CropHandle.Bottom
                        inside -> CropHandle.Move
                        else -> CropHandle.None
                    }
                    if (mode != CropHandle.None) {
                        workingRect = r
                        currentOnDragStart()
                    }
                },
                onDrag = { change, dragAmount ->
                    if (mode == CropHandle.None) return@detectDragGestures
                    change.consume()
                    val bounds = fitRect(Size(size.width.toFloat(), size.height.toFloat()), bitmap)
                    if (bounds.width <= 0f || bounds.height <= 0f) return@detectDragGestures
                    val sx = bounds.width / bitmap.width
                    val sy = bounds.height / bitmap.height
                    val bw = bitmap.width.toFloat()
                    val bh = bitmap.height.toFloat()
                    val vs = currentViewScale.coerceAtLeast(0.01f)
                    val dx = dragAmount.x / (sx * vs)
                    val dy = dragAmount.y / (sy * vs)
                    val base = workingRect
                    val next: Rect = if (mode == CropHandle.Move) {
                        val nw = base.width
                        val nh = base.height
                        val l = (base.left + dx).coerceIn(0f, (bw - nw).coerceAtLeast(0f))
                        val t = (base.top + dy).coerceIn(0f, (bh - nh).coerceAtLeast(0f))
                        Rect(l, t, l + nw, t + nh)
                    } else {
                        var l = base.left
                        var t = base.top
                        var r = base.right
                        var b = base.bottom
                        when (mode) {
                            CropHandle.Left, CropHandle.TopLeft, CropHandle.BottomLeft -> l += dx
                            CropHandle.Right, CropHandle.TopRight, CropHandle.BottomRight -> r += dx
                            else -> Unit
                        }
                        when (mode) {
                            CropHandle.Top, CropHandle.TopLeft, CropHandle.TopRight -> t += dy
                            CropHandle.Bottom, CropHandle.BottomLeft, CropHandle.BottomRight -> b += dy
                            else -> Unit
                        }
                        val fixed = currentAspect
                        if (fixed == null) {
                            safeCropClamp(l, t, r, b, bw, bh, minSizePx)
                        } else {
                            constrainAspect(mode, l, t, r, b, fixed, bw, bh, minSizePx)
                        }
                    }
                    workingRect = next
                    currentOnChange(next)
                },
                onDragEnd = {
                    if (mode != CropHandle.None) {
                        mode = CropHandle.None
                        currentOnDragEnd()
                        // 拖到极小尺寸：弹簧回弹到「短边 20% 居中」，避免框小到看不清/误操作
                        val bwS = bitmap.width.toFloat()
                        val bhS = bitmap.height.toFloat()
                        val minW = bwS * 0.2f
                        val minH = bhS * 0.2f
                        val r0 = currentRect
                        if (r0.width < minW || r0.height < minH) {
                            val tw = r0.width.coerceIn(minW, bwS)
                            val th = r0.height.coerceIn(minH, bhS)
                            val target = Rect(
                                left = ((bwS - tw) / 2f).coerceAtLeast(0f),
                                top = ((bhS - th) / 2f).coerceAtLeast(0f),
                                right = ((bwS + tw) / 2f).coerceAtMost(bwS),
                                bottom = ((bhS + th) / 2f).coerceAtMost(bhS),
                            )
                            bounceScope.launch {
                                androidx.compose.animation.core.animate(
                                    initialValue = 0f,
                                    targetValue = 1f,
                                    animationSpec = androidx.compose.animation.core.spring(
                                        dampingRatio = 0.62f,
                                        stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow,
                                    ),
                                ) { v, _ ->
                                    val cur = Rect(
                                        r0.left + (target.left - r0.left) * v,
                                        r0.top + (target.top - r0.top) * v,
                                        r0.right + (target.right - r0.right) * v,
                                        r0.bottom + (target.bottom - r0.bottom) * v,
                                    )
                                    currentOnChange(cur)
                                }
                            }
                        }
                    }
                },
                onDragCancel = {
                    if (mode != CropHandle.None) {
                        mode = CropHandle.None
                        currentOnDragEnd()
                    }
                },
            )
        },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val raw = fitRect(Size(size.width, size.height), bitmap)
            if (raw.width <= 0f || raw.height <= 0f) return@Canvas
            val sx = raw.width / bitmap.width
            val sy = raw.height / bitmap.height
            // 框跟着画面一起缩放/平移，框外的暗色遮罩也按画面位置走
            val center = Offset(size.width / 2f, size.height / 2f)
            val vs = currentViewScale
            val bounds = viewportRect(raw, center, vs, currentOffX, currentOffY)
            val sel = viewportRect(
                Rect(
                    raw.left + rect.left * sx,
                    raw.top + rect.top * sy,
                    raw.left + rect.right * sx,
                    raw.top + rect.bottom * sy,
                ),
                center,
                vs,
                currentOffX,
                currentOffY,
            )
            val dim = Color.Black.copy(alpha = 0.55f)
            // 选区外暗色遮罩
            drawRect(
                color = dim,
                topLeft = Offset(bounds.left, bounds.top),
                size = Size(bounds.width, (sel.top - bounds.top).coerceAtLeast(0f)),
            )
            drawRect(
                color = dim,
                topLeft = Offset(bounds.left, sel.bottom),
                size = Size(bounds.width, (bounds.bottom - sel.bottom).coerceAtLeast(0f)),
            )
            drawRect(
                color = dim,
                topLeft = Offset(bounds.left, sel.top),
                size = Size((sel.left - bounds.left).coerceAtLeast(0f), sel.height),
            )
            drawRect(
                color = dim,
                topLeft = Offset(sel.right, sel.top),
                size = Size((bounds.right - sel.right).coerceAtLeast(0f), sel.height),
            )
            // 选区边框与九宫格
            drawRect(
                color = Color.White,
                topLeft = sel.topLeft,
                size = sel.size,
                style = Stroke(width = 2.dp.toPx()),
            )
            val guide = Color.White.copy(alpha = 0.45f)
            val guideW = 1.dp.toPx()
            for (i in 1..2) {
                val gx = sel.left + sel.width * i / 3f
                drawLine(guide, Offset(gx, sel.top), Offset(gx, sel.bottom), guideW)
                val gy = sel.top + sel.height * i / 3f
                drawLine(guide, Offset(sel.left, gy), Offset(sel.right, gy), guideW)
            }
            // 四角与四边手柄
            val hr = 6.dp.toPx()
            val ring = 1.5.dp.toPx()
            val handles = listOf(
                sel.topLeft,
                sel.topRight,
                sel.bottomLeft,
                sel.bottomRight,
                Offset(sel.left, sel.center.y),
                Offset(sel.right, sel.center.y),
                Offset(sel.center.x, sel.top),
                Offset(sel.center.x, sel.bottom),
            )
            handles.forEach { p ->
                drawCircle(color = Color.White, radius = hr + ring, center = p)
                drawCircle(color = ScanYellow, radius = hr, center = p)
            }
        }
    }
}

/** 裁切框是否已经等于整幅画面（用于判断「裁切」面板还有没有可重置的内容）。 */
private fun rectIsFull(rect: Rect, width: Float, height: Float): Boolean =
    width > 0f && height > 0f &&
        rect.left <= 1f && rect.top <= 1f &&
        rect.right >= width - 1f && rect.bottom >= height - 1f

/**
 * 自由裁切的安全夹紧：始终保证框在画面内、宽高不小于 [minSize]，
 * 且不会出现 coerceIn 上下界颠倒（极小尺寸时那会直接抛异常导致闪退）。
 */
private fun safeCropClamp(
    l0: Float,
    t0: Float,
    r0: Float,
    b0: Float,
    bw: Float,
    bh: Float,
    minSize: Float,
): Rect {
    val minW = minSize.coerceIn(1f, bw)
    val minH = minSize.coerceIn(1f, bh)
    var l = l0.coerceIn(0f, bw)
    var r = r0.coerceIn(0f, bw)
    var t = t0.coerceIn(0f, bh)
    var b = b0.coerceIn(0f, bh)
    if (r - l < minW) {
        r = (l + minW).coerceAtMost(bw)
        l = (r - minW).coerceAtLeast(0f)
    }
    if (b - t < minH) {
        b = (t + minH).coerceAtMost(bh)
        t = (b - minH).coerceAtLeast(0f)
    }
    if (r <= l) r = (l + 1f).coerceAtMost(bw)
    if (b <= t) b = (t + 1f).coerceAtMost(bh)
    return Rect(l, t, r, b)
}

/** 固定宽高比约束：角手柄以对角为锚点，边手柄以另一边中心为锚点。 */
private fun constrainAspect(
    handle: CropHandle,
    l0: Float,
    t0: Float,
    r0: Float,
    b0: Float,
    aspect: Float,
    bw: Float,
    bh: Float,
    minSize: Float,
): Rect {
    val corner = handle == CropHandle.TopLeft || handle == CropHandle.TopRight ||
        handle == CropHandle.BottomLeft || handle == CropHandle.BottomRight
    if (corner) {
        val anchorX = if (handle == CropHandle.TopLeft || handle == CropHandle.BottomLeft) r0 else l0
        val anchorY = if (handle == CropHandle.TopLeft || handle == CropHandle.TopRight) b0 else t0
        val dirX = if (handle == CropHandle.TopLeft || handle == CropHandle.BottomLeft) -1f else 1f
        val dirY = if (handle == CropHandle.TopLeft || handle == CropHandle.TopRight) -1f else 1f
        val maxW = if (dirX < 0f) anchorX else bw - anchorX
        val maxH = if (dirY < 0f) anchorY else bh - anchorY
        var w = abs(r0 - l0)
        var h = abs(b0 - t0)
        if (w / h > aspect) w = h * aspect else h = w / aspect
        if (w < minSize) {
            w = minSize
            h = w / aspect
        }
        if (h < minSize) {
            h = minSize
            w = h * aspect
        }
        if (w > maxW) {
            w = maxW
            h = w / aspect
        }
        if (h > maxH) {
            h = maxH
            w = h * aspect
        }
        val l = if (dirX < 0f) anchorX - w else anchorX
        val t = if (dirY < 0f) anchorY - h else anchorY
        return Rect(
            l.coerceIn(0f, bw),
            t.coerceIn(0f, bh),
            (l + w).coerceIn(0f, bw),
            (t + h).coerceIn(0f, bh),
        )
    }
    if (handle == CropHandle.Left || handle == CropHandle.Right) {
        val anchorX = if (handle == CropHandle.Left) r0 else l0
        val maxW = if (handle == CropHandle.Left) anchorX else bw - anchorX
        val cy = (t0 + b0) / 2f
        // 宽度由被拖动的那条边决定，高度按比例联动并保持垂直居中
        var w = abs(r0 - l0).coerceAtLeast(minSize)
        var h = w / aspect
        if (w > maxW) {
            w = maxW
            h = w / aspect
        }
        if (h > bh) {
            h = bh
            w = h * aspect
        }
        val t = (cy - h / 2f).coerceIn(0f, (bh - h).coerceAtLeast(0f))
        val l = if (handle == CropHandle.Left) anchorX - w else anchorX
        return Rect(
            l.coerceIn(0f, bw),
            t,
            (l + w).coerceIn(0f, bw),
            (t + h).coerceIn(0f, bh),
        )
    }
    // Top / Bottom
    val anchorY = if (handle == CropHandle.Top) b0 else t0
    val maxH = if (handle == CropHandle.Top) anchorY else bh - anchorY
    val cx = (l0 + r0) / 2f
    // 高度由被拖动的那条边决定，宽度按比例联动并保持水平居中
    var h = abs(b0 - t0).coerceAtLeast(minSize)
    var w = h * aspect
    if (h > maxH) {
        h = maxH
        w = h * aspect
    }
    if (w > bw) {
        w = bw
        h = w / aspect
    }
    val l = (cx - w / 2f).coerceIn(0f, (bw - w).coerceAtLeast(0f))
    val t = if (handle == CropHandle.Top) anchorY - h else anchorY
    return Rect(
        l,
        t.coerceIn(0f, bh),
        (l + w).coerceIn(0f, bw),
        (t + h).coerceIn(0f, bh),
    )
}






