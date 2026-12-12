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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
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
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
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
import android.graphics.RectF
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned

private class CropState(
    val bitmap: Bitmap,
    val quad: Quad?,
)

/**
 * 相机文档扫描：实时边缘检测 + 拍摄后四角微调 + 多页追加。
 * 扫描结果写入 [DocStore]，完成后进入多页文档页。
 */
@Composable
fun ScanCameraScreen(initialDocId: String = "") {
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
    var tier by remember { mutableStateOf(ScanQuality.load(context)) }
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
            navigator.pop()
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
                        val density = context.resources.displayMetrics.density
                        captureTransition = CaptureTransitionState(
                            bitmap = warped,
                            startQuad = startQuad,
                            maxWidthPx = 305.445312f * density,
                            maxHeightPx = 363.632812f * density,
                            thumbRect = RectF(thumbRect),
                        )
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
                    if (granted) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                PreviewView(ctx).apply {
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                    )
                                    // 不裁切：完整显示相机画面（可能上下留黑），与 docmode 一致
                                    scaleType = PreviewView.ScaleType.FIT_CENTER
                                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                                }.also { pv -> previewUseCase?.setSurfaceProvider(pv.surfaceProvider) }
                            },
                            update = { pv -> previewUseCase?.setSurfaceProvider(pv.surfaceProvider) },
                        )
                    }

                    // 实时文档边缘提示：复刻 docmode 的黄色检测框（每次更新 alpha 1→0→1 脉冲）
                    val currentQuad = overlayQuad
                    val fw = frameSize[0]
                    val fh = frameSize[1]
                    val pulse = remember { Animatable(1f) }
                    LaunchedEffect(currentQuad) {
                        if (currentQuad != null) {
                            pulse.snapTo(1f)
                            pulse.animateTo(0f, tween(400))
                            pulse.animateTo(1f, tween(400))
                        }
                    }
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        if (currentQuad != null && fw > 0 && fh > 0) {
                            // FIT 映射，与不裁切预览保持一致
                            val scale = min(size.width / fw, size.height / fh)
                            val dx = (size.width - fw * scale) / 2f
                            val dy = (size.height - fh * scale) / 2f
                            val pts = currentQuad.points().map {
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
                        // 实时引导：未识别提示把文档放进取景框，识别到就提示可直接拍摄
                        CaptureHintRow(
                            text = stringResource(
                                if (overlayQuad != null && autoCrop) R.string.hp_scan_edge_found
                                else R.string.hp_scan_guide_doc
                            ),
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

        if (busy) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = Color.White)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.hp_scan_processing),
                        color = Color.White,
                        fontSize = 13.sp,
                    )
                }
            }
        }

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
