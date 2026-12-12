package com.hpprint.app.ui.screen.resources

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Print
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hpprint.app.data.resource.PhotoLineArt
import com.hpprint.app.data.resource.RenderExtras
import com.hpprint.app.data.resource.ResourceCatalog
import com.hpprint.app.data.resource.ResourceControl
import com.hpprint.app.data.resource.ResourceDefaults
import com.hpprint.app.data.resource.ResourceExporter
import com.hpprint.app.data.resource.ResourceParams
import com.hpprint.app.data.resource.ResourceRenderers
import com.hpprint.app.data.resource.ResourceStore
import com.hpprint.app.data.resource.ResourceTool
import com.hpprint.app.ui.LocalUiMode
import com.hpprint.app.ui.UiMode
import com.hpprint.app.ui.component.glass.GlassPageIconButton
import com.hpprint.app.ui.component.glass.GlassPageTopAppBar
import com.hpprint.app.ui.component.material.ExpressiveScaffold
import com.hpprint.app.ui.component.material.SegmentedColumn
import com.hpprint.app.ui.navigation3.PrintFile
import com.hpprint.app.ui.theme.LocalEnableBlur
import com.hpprint.app.ui.util.rememberBlurBackdrop
import com.hpprint.app.ui.util.rememberEdgeHaptic
import com.hpprint.app.ui.util.scrollEndVibration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import com.hpprint.app.ui.component.glass.pageNestedScroll
import com.hpprint.app.ui.component.glass.rememberPageScrollBehavior

/** 三级页：单个打印资源的编辑、预览、导出与打印。 */
@Composable
fun PrintResourceToolScreen(
    toolId: String,
    onBack: () -> Unit,
    onPrint: (PrintFile) -> Unit,
) {
    val context = LocalContext.current
    val haptic = rememberEdgeHaptic()
    val hapticFeedback = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val tool = ResourceCatalog.tool(toolId)
    val controls = remember(toolId) { ResourceDefaults.controls(toolId) }
    var params by remember(toolId) { mutableStateOf(ResourceStore.load(context, toolId)) }
    var fills by remember(toolId) { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var activeColor by remember(toolId) { mutableStateOf(0xFF4A90E2.toInt()) }
    var photo by remember(toolId) { mutableStateOf<Bitmap?>(null) }
    var photoUri by remember(toolId) { mutableStateOf<Uri?>(null) }
    var processing by remember(toolId) { mutableStateOf(false) }
    var fullscreen by remember { mutableStateOf(false) }
    val extras = RenderExtras(photo = photo, fills = fills)

    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) photoUri = uri
    }

    LaunchedEffect(toolId) {
        ResourceStore.markRecent(context, toolId)
    }

    LaunchedEffect(photoUri, params["threshold"], toolId) {
        val uri = photoUri
        if (toolId != "photo") return@LaunchedEffect
        if (uri == null) {
            photo = null
            processing = false
            return@LaunchedEffect
        }
        processing = true
        // 拖动阈值时防抖，避免每次都重新解码整张照片。
        delay(250)
        val threshold = params["threshold"]?.toIntOrNull() ?: 18
        val result = withContext(Dispatchers.IO) { PhotoLineArt.process(context, uri, threshold) }
        photo = result
        processing = false
        if (result == null) {
            Toast.makeText(context, "这张照片无法生成线稿，请换一张试试", Toast.LENGTH_SHORT).show()
        }
    }

    fun updateParams(key: String, value: String) {
        val next = params.toMutableMap().apply { put(key, value) }
        // 切换版式时若行列还是默认的 10×8 / 14×6，就同步互换，避免横版格子排不满一页。
        if (key == "orientation" && params[key] != value) {
            val cols = next["cols"]?.toIntOrNull()
            val rows = next["rows"]?.toIntOrNull()
            if (cols == 10 && rows == 8) {
                next["cols"] = "14"
                next["rows"] = "6"
            } else if (cols == 14 && rows == 6) {
                next["cols"] = "10"
                next["rows"] = "8"
            }
        }
        params = next
        ResourceStore.save(context, toolId, params)
    }

    fun toast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    fun doSaveImage() {
        haptic()
        scope.launch {
            val jpeg = params["format"] == "JPEG"
            val uri = withContext(Dispatchers.IO) {
                ResourceExporter.saveImage(context, toolId, params, extras, jpeg)
            }
            toast(if (uri != null) "已保存到相册" else "保存失败，请检查存储空间")
        }
    }

    fun doSavePdf() {
        haptic()
        scope.launch {
            val uri = withContext(Dispatchers.IO) {
                ResourceExporter.savePdf(context, toolId, params, extras)
            }
            toast(if (uri != null) "已保存 PDF" else "保存失败，请检查存储空间")
        }
    }

    fun doShare() {
        haptic()
        scope.launch {
            val file = withContext(Dispatchers.IO) {
                ResourceExporter.cachePdf(context, toolId, params, extras)
            }
            runCatching { ResourceExporter.share(context, file, "application/pdf") }
                .onFailure { toast("分享失败") }
        }
    }

    fun doPrint() {
        haptic()
        scope.launch {
            val file = withContext(Dispatchers.IO) {
                ResourceExporter.cachePdf(context, toolId, params, extras)
            }
            onPrint(
                PrintFile(
                    kind = "PDF",
                    sourceUri = ResourceExporter.uriOf(context, file).toString(),
                    title = tool.name,
                ),
            )
        }
    }

    val refreshEnabled = toolId in setOf("kousuan", "wordsearch", "sudoku", "maze", "mandala")
    val resetEnabled = toolId in setOf("color", "mandala")
    val interactive = toolId == "color" || toolId == "mandala"
    val photoTool = toolId == "photo"
    // 未选照片时不显示空白预览，改为引导入口；此时导出/打印/分享不可用。
    val photoEmpty = photoTool && photoUri == null && !processing
    val actionsEnabled = !processing && !photoEmpty
    val pickPhotoAction: () -> Unit = {
        haptic()
        pickPhoto.launch("image/*")
    }

    val additionalActions = mutableListOf<Pair<String, () -> Unit>>()
    if (refreshEnabled) {
        additionalActions += "重新生成" to {
            haptic()
            updateParams("seed", ((params["seed"]?.toIntOrNull() ?: 1) + 1).toString())
        }
    }
    if (resetEnabled) {
        additionalActions += "重置填色" to {
            haptic()
            fills = emptyMap()
        }
    }
    if (photoTool) {
        additionalActions += (if (photo == null) "从相册选择照片" else "重新选择照片") to pickPhotoAction
    }

    fun openPreview() {
        hapticFeedback.performHapticFeedback(HapticFeedbackType.VirtualKey)
        fullscreen = true
    }

    fun fillAt(x: Float, y: Float) {
        if (!interactive) return
        val id = ResourceRenderers.hitTest(toolId, ResourceParams(params), x, y)
        if (id != null) {
            haptic()
            fills = fills + (id to activeColor)
        }
    }

    val onValue: (String, String) -> Unit = { key, value -> updateParams(key, value) }
    val onToggleMulti: (ResourceControl.Multi, String) -> Unit = { control, option ->
        val current = (params[control.key] ?: control.defaultValue)
            .split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toMutableSet()
        if (!current.add(option) && current.size > 1) {
            current.remove(option)
        }
        updateParams(control.key, current.joinToString(","))
    }

    if (LocalUiMode.current == UiMode.Miuix) {
        ResourceToolMiuix(
            tool = tool,
            controls = controls,
            params = params,
            extras = extras,
            processing = processing,
            photoEmpty = photoEmpty,
            actionsEnabled = actionsEnabled,
            onPickPhoto = pickPhotoAction,
            interactive = interactive,
            activeColor = activeColor,
            onActiveColor = { activeColor = it },
            onFill = { x, y -> fillAt(x, y) },
            onExpand = { openPreview() },
            additionalActions = additionalActions,
            onBack = onBack,
            onSaveImage = { doSaveImage() },
            onShare = { doShare() },
            onSavePdf = { doSavePdf() },
            onPrint = { doPrint() },
            onValue = onValue,
            onToggleMulti = onToggleMulti,
        )
    } else {
        ResourceToolMaterial(
            tool = tool,
            controls = controls,
            params = params,
            extras = extras,
            processing = processing,
            photoEmpty = photoEmpty,
            actionsEnabled = actionsEnabled,
            onPickPhoto = pickPhotoAction,
            interactive = interactive,
            activeColor = activeColor,
            onActiveColor = { activeColor = it },
            onFill = { x, y -> fillAt(x, y) },
            onExpand = { openPreview() },
            additionalActions = additionalActions,
            onBack = onBack,
            onSaveImage = { doSaveImage() },
            onShare = { doShare() },
            onSavePdf = { doSavePdf() },
            onPrint = { doPrint() },
            onValue = onValue,
            onToggleMulti = onToggleMulti,
        )
    }

    if (fullscreen) {
        ResourceFullScreenPreview(
            toolId = toolId,
            params = params,
            extras = extras,
            onClose = { fullscreen = false },
        )
    }
}

@Composable
private fun ResourceToolMiuix(
    tool: ResourceTool,
    controls: List<ResourceControl>,
    params: Map<String, String>,
    extras: RenderExtras,
    processing: Boolean,
    photoEmpty: Boolean,
    actionsEnabled: Boolean,
    onPickPhoto: () -> Unit,
    interactive: Boolean,
    activeColor: Int,
    onActiveColor: (Int) -> Unit,
    onFill: (Float, Float) -> Unit,
    onExpand: () -> Unit,
    additionalActions: List<Pair<String, () -> Unit>>,
    onBack: () -> Unit,
    onSaveImage: () -> Unit,
    onShare: () -> Unit,
    onSavePdf: () -> Unit,
    onPrint: () -> Unit,
    onValue: (String, String) -> Unit,
    onToggleMulti: (ResourceControl.Multi, String) -> Unit,
) {
    val scrollBehavior = rememberPageScrollBehavior()
    val enableBlur = LocalEnableBlur.current
    val backdrop = rememberBlurBackdrop(enableBlur)

    Scaffold(
        topBar = {
            GlassPageTopAppBar(
                title = tool.name,
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    GlassPageIconButton(onClick = onBack) {
                        Icon(Icons.Rounded.GridView, contentDescription = "返回资源库")
                    }
                },
                actions = {
                    GlassPageIconButton(onClick = onPrint, enabled = actionsEnabled) {
                        Icon(Icons.Rounded.Print, contentDescription = "打印")
                    }
                    Spacer(Modifier.width(8.dp))
                    GlassPageIconButton(onClick = onSavePdf, enabled = actionsEnabled) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = "保存 PDF")
                    }
                },
            )
        },
        bottomBar = {
            ResourceActionBar(onSaveImage = onSaveImage, onShare = onShare, enabled = actionsEnabled)
        },
        contentWindowInsets = WindowInsets.systemBars.add(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        Box(modifier = if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .scrollEndVibration()
                    .overScrollVertical()
                    .pageNestedScroll(scrollBehavior)
                    .padding(horizontal = 12.dp),
                contentPadding = innerPadding,
                overscrollEffect = null,
            ) {
                item {
                    MiuixText(
                        text = "${tool.group.label} · ${tool.name}",
                        style = MiuixTheme.textStyles.body2,
                        color = colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                    )
                }
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        if (photoEmpty) {
                            Box(Modifier.padding(12.dp)) {
                                PhotoEmptyCard(onPick = onPickPhoto)
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                PreviewBox(
                                    toolId = tool.id,
                                    params = params,
                                    extras = extras,
                                    processing = processing,
                                    interactive = interactive,
                                    borderColor = colorScheme.outline,
                                    onFill = onFill,
                                    onExpand = onExpand,
                                )
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(12.dp)) }
                if (interactive) {
                    item {
                        ResourceBrushCardMiuix(
                            label = if (tool.id == "color") "画笔颜色 · 点击图案填色" else "画笔颜色 · 点击花瓣填色",
                            colors = ResourceDefaults.COLOR_PALETTE,
                            selected = activeColor,
                            onSelect = onActiveColor,
                        )
                    }
                }
                if (additionalActions.isNotEmpty()) {
                    item { ResourceActionCardMiuix(additionalActions) }
                }
                item {
                    ResourceControlsMiuix(
                        controls = controls,
                        params = params,
                        onValue = onValue,
                        onToggleMulti = onToggleMulti,
                    )
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun ResourceToolMaterial(
    tool: ResourceTool,
    controls: List<ResourceControl>,
    params: Map<String, String>,
    extras: RenderExtras,
    processing: Boolean,
    photoEmpty: Boolean,
    actionsEnabled: Boolean,
    onPickPhoto: () -> Unit,
    interactive: Boolean,
    activeColor: Int,
    onActiveColor: (Int) -> Unit,
    onFill: (Float, Float) -> Unit,
    onExpand: () -> Unit,
    additionalActions: List<Pair<String, () -> Unit>>,
    onBack: () -> Unit,
    onSaveImage: () -> Unit,
    onShare: () -> Unit,
    onSavePdf: () -> Unit,
    onPrint: () -> Unit,
    onValue: (String, String) -> Unit,
    onToggleMulti: (ResourceControl.Multi, String) -> Unit,
) {
    val scrollBehavior = rememberPageScrollBehavior()
    val backdrop = rememberLayerBackdrop()

    ExpressiveScaffold(
        topBar = {
            GlassPageTopAppBar(
                title = tool.name,
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    GlassPageIconButton(onClick = onBack) {
                        Icon(Icons.Rounded.GridView, contentDescription = "返回资源库")
                    }
                },
                actions = {
                    GlassPageIconButton(onClick = onPrint, enabled = actionsEnabled) {
                        Icon(Icons.Rounded.Print, contentDescription = "打印")
                    }
                    Spacer(Modifier.width(8.dp))
                    GlassPageIconButton(onClick = onSavePdf, enabled = actionsEnabled) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = "保存 PDF")
                    }
                },
            )
        },
        bottomBar = {
            ResourceActionBar(onSaveImage = onSaveImage, onShare = onShare, enabled = actionsEnabled)
        },
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .layerBackdrop(backdrop)
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            SegmentedColumn(modifier = Modifier.fillMaxWidth()) {
                item {
                    if (photoEmpty) {
                        Box(Modifier.padding(vertical = 12.dp)) {
                            PhotoEmptyCard(onPick = onPickPhoto)
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            PreviewBox(
                                toolId = tool.id,
                                params = params,
                                extras = extras,
                                processing = processing,
                                interactive = interactive,
                                borderColor = MaterialTheme.colorScheme.outlineVariant,
                                onFill = onFill,
                                onExpand = onExpand,
                            )
                        }
                    }
                }
            }

            if (interactive) {
                ResourceBrushCardMaterial(
                    label = if (tool.id == "color") "画笔颜色 · 点击图案填色" else "画笔颜色 · 点击花瓣填色",
                    colors = ResourceDefaults.COLOR_PALETTE,
                    selected = activeColor,
                    onSelect = onActiveColor,
                )
            }
            if (additionalActions.isNotEmpty()) {
                ResourceActionCardMaterial(additionalActions)
            }

            ResourceControlsMaterial(
                controls = controls,
                params = params,
                onValue = onValue,
                onToggleMulti = onToggleMulti,
            )

            Spacer(Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PreviewBox(
    toolId: String,
    params: Map<String, String>,
    extras: RenderExtras,
    processing: Boolean,
    interactive: Boolean,
    borderColor: Color,
    onFill: (Float, Float) -> Unit,
    onExpand: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 300.dp),
        contentAlignment = Alignment.Center,
    ) {
        ResourcePreviewCanvas(
            toolId = toolId,
            params = params,
            extras = extras,
            modifier = Modifier.fillMaxSize(),
            borderColor = borderColor,
            onClick = if (interactive) null else onExpand,
            onTapPage = if (interactive) onFill else null,
        )
        if (processing) {
            // 与其它页面统一：Miuix 用无限循环进度，Material 用 M3 加载指示器，跟随主题色
            when (LocalUiMode.current) {
                UiMode.Miuix -> InfiniteProgressIndicator(color = colorScheme.onBackground)
                UiMode.Material -> LoadingIndicator(color = MaterialTheme.colorScheme.onSurface)
            }
        }
        if (interactive) {
            FullScreenChip(
                modifier = Modifier.align(Alignment.TopEnd),
                onClick = onExpand,
            )
        }
    }
}

@Composable
private fun FullScreenChip(modifier: Modifier = Modifier, onClick: () -> Unit) {
    val palette = resourcePalette()
    Text(
        text = "全屏",
        fontSize = 10.sp,
        color = palette.onVariant,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(palette.variant)
            .clickable { onClick() }
            .padding(horizontal = 9.dp, vertical = 5.dp),
    )
}

/** 照片转线稿的空状态：未选照片时只保留选择入口，不渲染空白页面。 */
@Composable
private fun PhotoEmptyCard(onPick: () -> Unit) {
    val palette = resourcePalette()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.variant)
            .clickable { onPick() }
            .padding(horizontal = 16.dp, vertical = 30.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "还没有选择照片",
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.onSurface,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "从相册选择照片后本地生成线稿，不会上传",
            fontSize = 12.sp,
            color = palette.onVariant,
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = "从相册选择照片",
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.onSurface,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(palette.primaryContainer)
                .padding(horizontal = 18.dp, vertical = 9.dp),
        )
    }
}
