package com.hpprint.app.ui.screen.scan

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.PointF
import android.util.Size
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.hpprint.app.R
import com.hpprint.app.data.scan.camera.ScanQuality
import com.hpprint.app.data.scan.camera.ScanTier
import com.hpprint.app.data.scan.core.BitmapUtil
import com.hpprint.app.data.scan.core.DocDetector
import com.hpprint.app.data.scan.core.DocStore
import com.hpprint.app.data.scan.core.Perspective
import com.hpprint.app.data.scan.core.Quad
import com.hpprint.app.ui.LocalUiMode
import com.hpprint.app.ui.UiMode
import com.hpprint.app.ui.component.PillSegmentedTabRow
import com.hpprint.app.ui.component.glass.GlassDialogActionButton
import com.hpprint.app.ui.component.glass.GlassDialogHost
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import com.hpprint.app.ui.component.material.ExpressiveDialog
import androidx.compose.material3.TextButton
import com.hpprint.app.ui.navigation3.LocalNavigator
import com.hpprint.app.ui.navigation3.Route
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.min
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import android.graphics.RectF
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned

private class CropState(
    val bitmap: Bitmap,
    val quad: Quad?,
)

/**
 * 相机文档扫描：实时边缘检测 + 拍摄后四角微调 + 多页追加。
 * 扫描结果写入 [DocStore]，完成后进入多页文档页。
 *
 * [dialogMode] 为 true 时换成弹窗外壳：取景画面按 4:3 完整显示（不裁切），
 * 只保留「单页/多页」与快门、完成，清晰度固定为最高档；
 * 收起弹窗与打开文档交给宿主的 [onClose] / [onOpenDoc]。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanCameraScreen(
    initialDocId: String = "",
    dialogMode: Boolean = false,
    onClose: (() -> Unit)? = null,
    onOpenDoc: ((String) -> Unit)? = null,
) {
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val store = remember { DocStore.get(context) }

    var docId by remember { mutableStateOf(initialDocId) }
    var pageCount by remember { mutableIntStateOf(0) }
    var multiMode by remember { mutableStateOf(false) }
    var autoCrop by remember { mutableStateOf(true) }
    var flashOn by remember { mutableStateOf(false) }
    var settingsExpanded by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf(ScanFilter.Original) }
    var zoomRatio by remember { mutableFloatStateOf(1f) }
    var camera by remember { mutableStateOf<androidx.camera.core.Camera?>(null) }
    // 弹窗形态不提供清晰度选项，固定最高档
    var tier by remember { mutableStateOf(if (dialogMode) ScanTier.ULTRA else ScanQuality.load(context)) }
    var busy by remember { mutableStateOf(false) }
    var overlayQuad by remember { mutableStateOf<Quad?>(null) }
    var frameSize by remember { mutableStateOf(IntArray(2)) }
    var crop by remember { mutableStateOf<CropState?>(null) }
    var captureTransition by remember { mutableStateOf<CaptureTransitionState?>(null) }
    var lastShot by remember { mutableStateOf<Bitmap?>(null) }
    val thumbRect = remember { RectF() }
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var previewUseCase by remember { mutableStateOf<Preview?>(null) }
    var cropViewRef by remember { mutableStateOf<QuadCropView?>(null) }

    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val captureExecutor = remember { Executors.newSingleThreadExecutor() }
    val busyFlag = remember { AtomicBoolean(false) }
    val lastAnalysis = remember { longArrayOf(0L) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { ok ->
        granted = ok
        if (!ok) {
            Toast.makeText(context, context.getString(R.string.hp_scan_camera_permission), Toast.LENGTH_LONG).show()
            if (dialogMode) onClose?.invoke() else navigator.pop()
        }
    }

    LaunchedEffect(Unit) {
        if (granted) return@LaunchedEffect
        permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    fun currentDocOrCreate(): com.hpprint.app.data.scan.core.Doc? {
        if (docId.isNotBlank()) store.findDoc(docId)?.let { return it }
        val doc = store.createDoc()
        docId = doc.id
        return doc
    }

    fun addPage(doc: com.hpprint.app.data.scan.core.Doc, bitmap: Bitmap) {
        store.addPage(doc, bitmap)
        pageCount = doc.pages.size
    }

    fun finishToDoc() {
        val id = docId
        if (dialogMode) {
            // 弹窗形态：由宿主收起弹窗，需要时再打开文档页，避免闪回列表
            if (id.isBlank() || onOpenDoc == null) onClose?.invoke() else onOpenDoc(id)
            return
        }
        if (id.isBlank()) {
            navigator.pop()
            return
        }
        val below = navigator.backStack.getOrNull(navigator.backStackSize() - 2)
        if (below is Route.ScanDoc && below.docId == id) navigator.pop()
        else navigator.replace(Route.ScanDoc(id))
    }

    fun importFromAlbum(uris: List<android.net.Uri>) {
        if (uris.isEmpty()) return
        busy = true
        scope.launch {
            val doc = currentDocOrCreate() ?: run { busy = false; return@launch }
            val added = withContext(Dispatchers.IO) {
                var ok = 0
                for (uri in uris) {
                    val bmp = runCatching { BitmapUtil.decodeUri(context, uri) }.getOrNull() ?: continue
                    try {
                        val quad = if (autoCrop) DocDetector.detect(bmp) else null
                        val warped = Perspective.warpBitmap(
                            bmp, quad ?: Quad.insetRect(bmp.width.toFloat(), bmp.height.toFloat())
                        )
                        store.addPage(doc, warped)
                        if (warped !== bmp) warped.recycle()
                        ok++
                    } catch (_: Throwable) {
                        // 单张失败不影响其余图片
                    } finally {
                        runCatching { if (!bmp.isRecycled) bmp.recycle() }
                    }
                }
                ok
            }
            pageCount = doc.pages.size
            busy = false
            if (added > 0) {
                Toast.makeText(context, context.getString(R.string.hp_scan_imported, added), Toast.LENGTH_SHORT).show()
                if (!multiMode) finishToDoc()
            }
        }
    }

    val albumLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> if (!uris.isNullOrEmpty()) importFromAlbum(uris) }

    // 相机绑定
    LaunchedEffect(granted, tier) {
        if (!granted) return@LaunchedEffect
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            runCatching {
                val provider = future.get()
                val preview = Preview.Builder().build()
                val captureBuilder = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                ScanQuality.sizeFor(context, tier)?.let { captureBuilder.setMaxResolution(it) }
                val capture = captureBuilder.build()
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setTargetResolution(Size(1280, 720))
                    .build()
                analysis.setAnalyzer(analysisExecutor) { proxy ->
                    try {
                        if (!autoCrop || busyFlag.get()) return@setAnalyzer
                        val now = System.currentTimeMillis()
                        if (now - lastAnalysis[0] < 260L) return@setAnalyzer
                        lastAnalysis[0] = now
                        val upright = yPlaneToBitmap(proxy) ?: return@setAnalyzer
                        // 统一走 DocDetector：内部优先原生模型，取不到再回退纯 Kotlin 检测，
                        // 避免原生返回空时永远不出引导框。
                        val quad = DocDetector.detect(upright)
                        val size = intArrayOf(upright.width, upright.height)
                        upright.recycle()
                        ContextCompat.getMainExecutor(context).execute {
                            frameSize = size
                            overlayQuad = quad
                        }
                    } catch (_: Throwable) {
                    } finally {
                        proxy.close()
                    }
                }
                provider.unbindAll()
                val bound = provider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    capture,
                    analysis,
                )
                camera = bound
                zoomRatio = bound.cameraInfo.zoomState.value?.zoomRatio ?: 1f
                imageCapture = capture
                previewUseCase = preview
                capture.flashMode =
                    if (flashOn) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
            }.onFailure {
                Toast.makeText(context, context.getString(R.string.hp_scan_failed), Toast.LENGTH_LONG).show()
            }
        }, ContextCompat.getMainExecutor(context))
    }

    DisposableEffect(Unit) {
        onDispose {
            // 非阻塞解绑，避免 provider 尚未就绪时阻塞主线程导致 ANR
            runCatching {
                val future = ProcessCameraProvider.getInstance(context)
                future.addListener(
                    { runCatching { future.get().unbindAll() } },
                    ContextCompat.getMainExecutor(context),
                )
            }
            analysisExecutor.shutdown()
            captureExecutor.shutdown()
        }
    }

    LaunchedEffect(pageCount) {
        if (initialDocId.isNotBlank() && pageCount == 0) {
            pageCount = store.findDoc(initialDocId)?.pages?.size ?: 0
        }
    }

    fun shoot() {
        val capture = imageCapture ?: return
        if (busy || crop != null || captureTransition != null) return
        busy = true
        busyFlag.set(true)
        overlayQuad = null
        capture.takePicture(captureExecutor, object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                val bmp = try {
                    jpegToBitmap(image)
                } catch (_: Throwable) {
                    null
                } finally {
                    image.close()
                }
                if (bmp == null) {
                    busy = false
                    busyFlag.set(false)
                    ContextCompat.getMainExecutor(context).execute {
                        Toast.makeText(context, context.getString(R.string.hp_scan_failed), Toast.LENGTH_SHORT).show()
                    }
                    return
                }
                // 检测/滤镜/矫正任何一步抛错（含 OOM）都只提示失败，不让整页崩掉
                try {
                    val quad = if (autoCrop) DocDetector.detect(bmp) else null
                    val filtered = ScanFilterProcessor.apply(bmp, filter)
                    if (filtered !== bmp) bmp.recycle()
                    val fw = filtered.width
                    val fh = filtered.height
                    val pageQuad = quad ?: Quad.insetRect(fw.toFloat(), fh.toFloat())
                    val warped = Perspective.warpBitmap(filtered, pageQuad)
                    if (warped !== filtered) filtered.recycle()
                    // 检测框映射到屏幕坐标（FIT，不裁切），作为转场起点
                    val dm = context.resources.displayMetrics
                    val vw = dm.widthPixels.toFloat()
                    val vh = dm.heightPixels.toFloat()
                    val scale = min(vw / fw, vh / fh)
                    val dx = (vw - fw * scale) / 2f
                    val dy = (vh - fh * scale) / 2f
                    val pts = pageQuad.points()
                    val startQuad = floatArrayOf(
                        pts[0].x * scale + dx, pts[0].y * scale + dy,
                        pts[1].x * scale + dx, pts[1].y * scale + dy,
                        pts[2].x * scale + dx, pts[2].y * scale + dy,
                        pts[3].x * scale + dx, pts[3].y * scale + dy,
                    )
                    ContextCompat.getMainExecutor(context).execute {
                        busy = false
                        busyFlag.set(false)
                        if (dialogMode) {
                            // 弹窗内没有相册缩略图，跳过飞入转场，直接落页
                            val doc = currentDocOrCreate()
                            if (doc == null) {
                                runCatching { warped.recycle() }
                            } else {
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        store.addPage(doc, warped)
                                        // 已落盘，及时释放大图内存（最高清晰度可达 12MP）
                                        runCatching { if (!warped.isRecycled) warped.recycle() }
                                    }
                                    pageCount = doc.pages.size
                                    if (!multiMode) finishToDoc()
                                }
                            }
                        } else {
                            val density = context.resources.displayMetrics.density
                            captureTransition = CaptureTransitionState(
                                bitmap = warped,
                                startQuad = startQuad,
                                maxWidthPx = 305.445312f * density,
                                maxHeightPx = 363.632812f * density,
                                thumbRect = RectF(thumbRect),
                            )
                        }
                    }
                } catch (_: Throwable) {
                    runCatching { if (!bmp.isRecycled) bmp.recycle() }
                    busy = false
                    busyFlag.set(false)
                    ContextCompat.getMainExecutor(context).execute {
                        Toast.makeText(context, context.getString(R.string.hp_scan_failed), Toast.LENGTH_SHORT).show()
                    }
                }
            }

            override fun onError(exception: ImageCaptureException) {
                busy = false
                busyFlag.set(false)
                ContextCompat.getMainExecutor(context).execute {
                    Toast.makeText(context, context.getString(R.string.hp_scan_failed), Toast.LENGTH_SHORT).show()
                }
            }
        })
    }

    fun confirmCrop() {
        val state = crop ?: return
        val doc = currentDocOrCreate() ?: return
        val view = cropViewRef
        val quad = view?.getQuad() ?: state.quad
            ?: Quad.insetRect(state.bitmap.width.toFloat(), state.bitmap.height.toFloat())
        busy = true
        scope.launch {
            val ok = try {
                withContext(Dispatchers.IO) {
                    val warped = Perspective.warpBitmap(state.bitmap, quad, 2600)
                    store.addPage(doc, warped)
                    if (warped !== state.bitmap) warped.recycle()
                }
                true
            } catch (_: Throwable) {
                false
            }
            pageCount = doc.pages.size
            crop = null
            busy = false
            if (!ok) {
                Toast.makeText(context, context.getString(R.string.hp_scan_failed), Toast.LENGTH_SHORT).show()
            } else if (!multiMode) {
                finishToDoc()
            }
        }
    }

    // 弹窗外壳：交给各主题原生弹窗承载取景（Miuix GlassDialog / Material AlertDialog）
    if (dialogMode) {
        val currentCrop = crop
        val body: @Composable () -> Unit = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    // 单页/多页切换时高度变化平滑过渡，不出现硬跳
                    .animateContentSize(tween(220)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        // 正常画面是竖版：按 3:4 完整显示，不再横置
                        .aspectRatio(3f / 4f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.Black),
                ) {
                    if (currentCrop == null) {
                        CameraPreviewWithOverlay(
                            granted = granted,
                            previewUseCase = previewUseCase,
                            overlayQuad = overlayQuad,
                            frameSize = frameSize,
                            fill = true,
                            modifier = Modifier.fillMaxSize(),
                        )
                        // 闪光灯：画面右上角
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp)
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.38f))
                                .clickable {
                                    flashOn = !flashOn
                                    imageCapture?.flashMode =
                                        if (flashOn) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (flashOn) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                                contentDescription = stringResource(
                                    if (flashOn) R.string.hp_scan_flash_on else R.string.hp_scan_flash_off
                                ),
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    } else {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                QuadCropView(ctx).also { v ->
                                    v.setImage(currentCrop.bitmap, currentCrop.quad)
                                    cropViewRef = v
                                }
                            },
                            update = { v ->
                                if (v.getBitmap() !== currentCrop.bitmap) {
                                    v.setImage(currentCrop.bitmap, currentCrop.quad)
                                }
                            },
                        )
                    }
                }

                AnimatedVisibility(
                    visible = currentCrop == null,
                    enter = fadeIn(tween(160)) + expandVertically(tween(200)),
                    exit = fadeOut(tween(120)) + shrinkVertically(tween(160)),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // 单页/多页：与扫描历史页顶栏一致的分段切换
                        PillSegmentedTabRow(
                            tabs = listOf(
                                stringResource(R.string.hp_scan_mode_single),
                                stringResource(R.string.hp_scan_mode_multi),
                            ),
                            selectedIndex = if (multiMode) 1 else 0,
                            onSelect = { multiMode = it == 1 },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp, bottom = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // 相册：只在「多页」出现，显示已扫描页缩略图 + 灰罩 + 张数
                            if (multiMode) {
                                ScanGalleryThumb(
                                    path = store.findDoc(docId)?.pages?.lastOrNull()?.file?.path,
                                    count = pageCount,
                                    onClick = { onOpenDoc?.invoke(docId) },
                                )
                            } else {
                                Spacer(Modifier.width(52.dp))
                            }
                            ScanDialogShutter(busy = busy) { shoot() }
                            Spacer(Modifier.width(52.dp))
                        }
                        // 底部按钮只在「多页」下出现：单页拍完即结束
                        AnimatedVisibility(
                            visible = multiMode,
                            enter = fadeIn(tween(160)) + expandVertically(tween(200)),
                            exit = fadeOut(tween(120)) + shrinkVertically(tween(160)),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                when (LocalUiMode.current) {
                                    UiMode.Miuix -> {
                                        GlassDialogActionButton(
                                            text = stringResource(R.string.hp_cancel),
                                            onClick = { onClose?.invoke() },
                                            modifier = Modifier.weight(1f),
                                        )
                                        Spacer(Modifier.width(20.dp))
                                        GlassDialogActionButton(
                                            text = stringResource(R.string.hp_ok),
                                            onClick = { finishToDoc() },
                                            modifier = Modifier.weight(1f),
                                            role = GlassDialogButtonRole.Primary,
                                        )
                                    }

                                    UiMode.Material -> {
                                        TextButton(
                                            onClick = { onClose?.invoke() },
                                            modifier = Modifier.weight(1f),
                                        ) { Text(stringResource(R.string.hp_cancel)) }
                                        TextButton(
                                            onClick = { finishToDoc() },
                                            modifier = Modifier.weight(1f),
                                        ) { Text(stringResource(R.string.hp_ok)) }
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }

        when (LocalUiMode.current) {
            UiMode.Miuix -> GlassDialogHost(
                show = true,
                title = stringResource(R.string.hp_scan_multi_title),
                onDismissRequest = { onClose?.invoke() },
                content = { body() },
            )

            UiMode.Material -> ExpressiveDialog(
                onDismissRequest = { onClose?.invoke() },
                title = { Text(stringResource(R.string.hp_scan_multi_title)) },
                text = { body() },
                confirmButton = {},
            )
        }
        return
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        when {
            crop != null -> {
                val state = crop!!
                Column(modifier = Modifier.fillMaxSize()) {
                    CropTopBar(
                        title = stringResource(R.string.hp_scan_confirm),
                        onBack = {
                            crop = null
                        },
                    )
                    AndroidView(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        factory = { ctx ->
                            QuadCropView(ctx).also { v ->
                                v.setImage(state.bitmap, state.quad)
                                cropViewRef = v
                            }
                        },
                        update = { v ->
                            if (v.getBitmap() !== state.bitmap) v.setImage(state.bitmap, state.quad)
                        },
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 16.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CapsuleButton(stringResource(R.string.hp_scan_rotate)) {
                            cropViewRef?.rotate90()
                        }
                        CapsuleButton(stringResource(R.string.hp_scan_reset)) {
                            cropViewRef?.resetQuad()
                        }
                        CapsuleButton(stringResource(R.string.hp_scan_retake)) {
                            crop = null
                        }
                        CapsuleButtonPrimary(stringResource(R.string.hp_scan_confirm)) {
                            confirmCrop()
                        }
                    }
                    Spacer(Modifier.height(WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()))
                }
            }

            else -> {
                val zoomState = camera?.cameraInfo?.zoomState?.value
                val minZoom = zoomState?.minZoomRatio ?: 1f
                val maxZoom = zoomState?.maxZoomRatio ?: 1f
                val zoomOptions = buildList {
                    if (minZoom <= 0.6f) add(0.6f)
                    add(1f)
                    if (maxZoom >= 2f) add(2f)
                }
                val zoomLabels = zoomOptions.map {
                    when {
                        it < 1f -> "0.6"
                        it > 1f -> "2"
                        else -> "1x"
                    }
                }
                val selectedZoomIndex = zoomOptions
                    .indexOfFirst { kotlin.math.abs(it - zoomRatio) < 0.05f }
                    .coerceAtLeast(0)
                val filterOptions = listOf(ScanFilter.Original, ScanFilter.BlackWhite, ScanFilter.Enhance)
                val filterLabels = listOf(
                    stringResource(R.string.hp_scan_filter_original),
                    stringResource(R.string.hp_scan_filter_bw),
                    stringResource(R.string.hp_scan_filter_enhance),
                )
                val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

                Box(modifier = Modifier.fillMaxSize()) {
                    CameraPreviewWithOverlay(
                        granted = granted,
                        previewUseCase = previewUseCase,
                        overlayQuad = overlayQuad,
                        frameSize = frameSize,
                        modifier = Modifier.fillMaxSize(),
                    )

                    // 点击取景区收起设置面板（不拦截控件区域）
                    if (settingsExpanded) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) { settingsExpanded = false },
                        )
                    }

                    ScanCameraTopBar(
                        flashOn = flashOn,
                        detected = overlayQuad != null && autoCrop,
                        expanded = settingsExpanded,
                        onFlash = {
                            flashOn = !flashOn
                            imageCapture?.flashMode =
                                if (flashOn) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
                        },
                        onToggleSettings = { settingsExpanded = !settingsExpanded },
                        modifier = Modifier.align(Alignment.TopCenter),
                    )

                    ScanTopSettingsPanel(
                        expanded = settingsExpanded,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = statusTop + 60.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CaptureSettingChip(
                                text = stringResource(
                                    if (multiMode) R.string.hp_scan_mode_multi else R.string.hp_scan_mode_single
                                ),
                                active = multiMode,
                                modifier = Modifier.weight(1f),
                            ) { multiMode = !multiMode }

                            ScanQualityChip(
                                tier = tier,
                                modifier = Modifier.weight(1f),
                            ) { picked ->
                                tier = picked
                                ScanQuality.save(context, picked)
                            }

                            CaptureSettingChip(
                                text = stringResource(
                                    if (autoCrop) R.string.hp_scan_auto_crop_on else R.string.hp_scan_auto_crop_off
                                ),
                                active = autoCrop,
                                modifier = Modifier.weight(1f),
                            ) {
                                autoCrop = !autoCrop
                                if (!autoCrop) overlayQuad = null
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        ScanFilterStrip(
                            labels = filterLabels,
                            selectedIndex = filterOptions.indexOf(filter),
                            onSelect = { filter = filterOptions[it] },
                        )
                    }

                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(Color.Black)
                            .padding(horizontal = 20.dp)
                            .padding(top = 10.dp),
                    ) {
                        // 实时引导：只提示把文档放进取景框，识别状态用边框颜色表达
                        CaptureHintRow(
                            text = stringResource(R.string.hp_scan_guide_doc),
                            active = overlayQuad != null && autoCrop,
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .padding(bottom = 8.dp),
                        )
                        ScanZoomStrip(
                            labels = zoomLabels,
                            selectedIndex = selectedZoomIndex,
                            onSelect = { index ->
                                val ratio = zoomOptions[index]
                                camera?.cameraControl?.setZoomRatio(ratio)
                                zoomRatio = ratio
                            },
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 10.dp, end = 10.dp, top = 16.dp, bottom = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CaptureAlbumButton(
                                label = stringResource(R.string.hp_scan_album_short),
                                modifier = Modifier.onGloballyPositioned { coords ->
                                    val r = coords.boundsInRoot()
                                    thumbRect.set(r.left, r.top, r.right, r.bottom)
                                },
                                thumbnail = lastShot,
                            ) { albumLauncher.launch(arrayOf("image/*")) }

                            ScanShutter(busy = busy) { shoot() }

                            CaptureDoneBadge(
                                count = pageCount,
                                label = stringResource(R.string.hp_scan_done),
                            ) { finishToDoc() }
                        }

                        Spacer(Modifier.height(navBottom))
                    }
                }
            }
        }

        // 处理期间不再蒙一层「处理中」遮罩：飞入转场与已拍结果本身就是反馈
        captureTransition?.let { st ->
            ScanCaptureTransition(
                state = st,
                modifier = Modifier.fillMaxSize(),
                onFinished = {
                    captureTransition = null
                    lastShot = st.bitmap
                    val doc = currentDocOrCreate()
                    if (doc != null) {
                        scope.launch {
                            withContext(Dispatchers.IO) { store.addPage(doc, st.bitmap) }
                            pageCount = doc.pages.size
                            if (!multiMode) finishToDoc()
                        }
                    }
                },
            )
        }
    }
}

/**
 * 文档扫描弹窗：以 App 自身的弹窗样式承载相机取景，扫描完成后可打开多页文档。
 * 相机逻辑与全屏取景页共用 [ScanCameraScreen]，这里只负责弹窗容器与收起。
 */
@Composable
fun ScanCaptureDialog(
    initialDocId: String = "",
    onDismiss: () -> Unit,
    onOpenDoc: ((String) -> Unit)? = null,
) {
    // 原生弹窗自带窗口与关闭逻辑，这里不再套一层平台 Dialog
    ScanCameraScreen(
        initialDocId = initialDocId,
        dialogMode = true,
        onClose = onDismiss,
        onOpenDoc = onOpenDoc,
    )
}

@Composable
private fun CropTopBar(
    title: String,
    onBack: () -> Unit,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding())
            .height(68.dp)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconPill(icon = Icons.Rounded.ArrowBack, contentDescription = null, onClick = onBack)
        Spacer(Modifier.width(16.dp))
        Text(
            text = title,
            color = Color.White,
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        trailing?.invoke()
    }
}

@Composable
private fun IconPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .background(Color.Black.copy(alpha = 0.35f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription, tint = Color.White, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun CapsuleButton(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .background(Color.White.copy(alpha = 0.14f), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
    ) {
        Text(text, color = Color.White, fontSize = 13.sp)
    }
}

@Composable
private fun CapsuleButtonPrimary(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .background(Color(0xFFFABB06), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 9.dp),
    ) {
        Text(text, color = Color.Black, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

/** 弹窗形态的强调色，与文档页的扫描黄保持一致。 */
private val ScanDialogAccent = Color(0xFFFABB06)
private val ScanDialogAccentContent = Color(0xFF1A1A1A)

/** 快门左侧的「相册」按钮：显示本轮已扫描页的缩略图，盖灰罩并标出张数。 */
@Composable
private fun ScanGalleryThumb(path: String?, count: Int, onClick: () -> Unit) {
    val thumb = remember(path) {
        path?.let { p ->
            runCatching {
                BitmapFactory.decodeFile(
                    p,
                    BitmapFactory.Options().apply { inSampleSize = 4 },
                )
            }.getOrNull()
        }
    }
    Box(
        modifier = Modifier
            .size(52.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black.copy(alpha = 0.22f))
            .clickable(enabled = thumb != null) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        if (thumb != null) {
            Image(
                bitmap = thumb.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            // 灰色遮罩
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.35f)),
            )
            Text(
                text = count.toString(),
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.PhotoLibrary,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.7f),
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/** 取景画面 + 实时文档边缘检测框（FIT 映射，完整显示不裁切）。 */
@Composable
private fun CameraPreviewWithOverlay(
    granted: Boolean,
    previewUseCase: Preview?,
    overlayQuad: Quad?,
    frameSize: IntArray,
    modifier: Modifier = Modifier,
    fill: Boolean = false,
) {
    if (granted) {
        AndroidView(
            modifier = modifier,
            factory = { ctx ->
                PreviewView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    // 弹窗里铺满取景框（FILL_CENTER 裁切铺满不留黑边），全屏取景仍完整显示
                    scaleType = if (fill) PreviewView.ScaleType.FILL_CENTER
                    else PreviewView.ScaleType.FIT_CENTER
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                }.also { pv -> previewUseCase?.setSurfaceProvider(pv.surfaceProvider) }
            },
            update = { pv -> previewUseCase?.setSurfaceProvider(pv.surfaceProvider) },
        )
    }

    // 实时文档边缘提示：复刻 docmode 的黄色检测框（每次更新 alpha 1→0→1 脉冲）
    val fw = frameSize[0]
    val fh = frameSize[1]
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(overlayQuad) {
        if (overlayQuad != null) {
            pulse.snapTo(1f)
            pulse.animateTo(0f, tween(400))
            pulse.animateTo(1f, tween(400))
        }
    }
    Canvas(modifier = modifier) {
        if (overlayQuad != null && fw > 0 && fh > 0) {
            // 与预览保持同一映射：铺满用 CENTER_CROP，完整显示用 FIT
            val scale = if (fill) max(size.width / fw, size.height / fh)
            else min(size.width / fw, size.height / fh)
            val dx = (size.width - fw * scale) / 2f
            val dy = (size.height - fh * scale) / 2f
            val pts = overlayQuad.points().map {
                Offset(it.x * scale + dx, it.y * scale + dy)
            }
            val path = Path().apply {
                moveTo(pts[0].x, pts[0].y)
                for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
                close()
            }
            val a = pulse.value
            drawPath(path, Color(0xFFFFCE16).copy(alpha = 0.06f * a))
            drawPath(path, Color(0xFFFFCE16).copy(alpha = a), style = Stroke(1.82.dp.toPx()))
            // 四角圆点：与证件扫描取景页保持一致的识别反馈
            for (pt in pts) drawCircle(Color.White.copy(alpha = a), 3.5.dp.toPx(), pt)
        }
    }
}

/** 弹窗内的快门：浅色卡片上用深色环 + 卡片色内圈，避免白色快门看不见。 */
@Composable
internal fun ScanDialogShutter(busy: Boolean, onClick: () -> Unit) {
    val cs = MiuixTheme.colorScheme
    Box(
        modifier = Modifier
            .size(64.dp)
            .clip(CircleShape)
            .background(cs.onSurface.copy(alpha = if (busy) 0.35f else 1f))
            .clickable(enabled = !busy, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(cs.surface),
        )
    }
}

/** 弹窗内的胶囊操作按钮（旋转 / 重置 / 重拍 / 确认 / 相册）。 */
@Composable
internal fun ScanDialogAction(
    text: String,
    primary: Boolean,
    onClick: () -> Unit,
) {
    val cs = MiuixTheme.colorScheme
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (primary) ScanDialogAccent else cs.secondaryContainer)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (primary) ScanDialogAccentContent else cs.onSecondaryContainer,
            fontSize = 13.sp,
            maxLines = 1,
        )
    }
}

/** 只取 Y 通道（本身就是灰度），再按 sensor 方向旋正 */
private fun yPlaneToBitmap(proxy: ImageProxy): Bitmap? {
    val plane = proxy.planes.getOrNull(0) ?: return null
    val w = proxy.width
    val h = proxy.height
    if (w <= 0 || h <= 0) return null
    val buffer = plane.buffer
    val bytes = ByteArray(buffer.remaining())
    buffer.rewind()
    buffer.get(bytes)

    val rowStride = plane.rowStride
    val pixelStride = plane.pixelStride
    if (rowStride <= 0) return null

    val pixels = IntArray(w * h)
    for (y in 0 until h) {
        val rowStart = y * rowStride
        for (x in 0 until w) {
            val idx = rowStart + x * pixelStride
            if (idx >= bytes.size) continue
            val v = bytes[idx].toInt() and 0xFF
            pixels[y * w + x] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
    }
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    bmp.setPixels(pixels, 0, w, 0, 0, w, h)

    val rotation = proxy.imageInfo.rotationDegrees
    return if (rotation != 0) {
        val r = BitmapUtil.rotate(bmp, rotation.toFloat())
        if (r !== bmp) bmp.recycle()
        r
    } else bmp
}

private fun jpegToBitmap(image: ImageProxy): Bitmap? {
    val buffer = image.planes[0].buffer
    val bytes = ByteArray(buffer.remaining())
    buffer.rewind()
    buffer.get(bytes)
    val opts = BitmapFactory.Options().apply {
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    var bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null

    // JPEG 像素方向由 EXIF 记录；EXIF 缺失时再退回 CameraX 的 rotationDegrees
    val exifDegrees = runCatching {
        java.io.ByteArrayInputStream(bytes).use { input ->
            when (ExifInterface(input).getAttributeInt(
                ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL
            )) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        }
    }.getOrDefault(0)
    val rotation = if (exifDegrees != 0) exifDegrees else image.imageInfo.rotationDegrees
    if (rotation != 0) {
        val r = BitmapUtil.rotate(bmp, rotation.toFloat())
        if (r !== bmp) bmp.recycle()
        bmp = r
    }

    val long = max(bmp.width, bmp.height)
    val cap = 2600
    if (long > cap) {
        val k = cap.toFloat() / long
        val nb = Bitmap.createScaledBitmap(
            bmp, (bmp.width * k).toInt(), (bmp.height * k).toInt(), true
        )
        if (nb !== bmp) bmp.recycle()
        bmp = nb
    }
    return bmp
}

