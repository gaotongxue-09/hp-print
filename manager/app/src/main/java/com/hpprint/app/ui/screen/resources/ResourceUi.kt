package com.hpprint.app.ui.screen.resources

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.hpprint.app.R
import com.hpprint.app.data.resource.RenderExtras
import com.hpprint.app.data.resource.ResourceControl
import com.hpprint.app.data.resource.ResourceDefaults
import com.hpprint.app.data.resource.ResourceParams
import com.hpprint.app.data.resource.ResourceRenderers
import com.hpprint.app.ui.LocalUiMode
import com.hpprint.app.ui.UiMode
import com.hpprint.app.ui.component.glass.OverlayDropdownPreference
import com.hpprint.app.ui.component.material.SegmentedColumn
import com.hpprint.app.ui.component.material.SegmentedDropdownItem
import com.hpprint.app.ui.component.material.SegmentedListItem
import com.hpprint.app.ui.component.material.SegmentedSwitchItem
import com.hpprint.app.ui.screen.papertemplate.ColorSwatchRow
import com.hpprint.app.ui.screen.papertemplate.NumberInputDialog
import com.hpprint.app.ui.util.rememberEdgeHaptic
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Slider as MiuixSlider
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextField as MiuixTextField
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme

data class ResourcePalette(
    val background: Color,
    val surface: Color,
    val variant: Color,
    val onSurface: Color,
    val onVariant: Color,
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val outline: Color,
    val radius: Dp,
)

@Composable
fun resourcePalette(): ResourcePalette = when (LocalUiMode.current) {
    UiMode.Miuix -> ResourcePalette(
        background = colorScheme.background,
        surface = colorScheme.surface,
        variant = colorScheme.secondaryContainer,
        onSurface = colorScheme.onSurface,
        onVariant = colorScheme.onSurfaceVariantSummary,
        primary = colorScheme.primary,
        onPrimary = colorScheme.onPrimary,
        primaryContainer = colorScheme.primaryContainer,
        onPrimaryContainer = colorScheme.onPrimaryContainer,
        outline = colorScheme.outline,
        radius = 16.dp,
    )

    UiMode.Material -> ResourcePalette(
        background = MaterialTheme.colorScheme.background,
        surface = MaterialTheme.colorScheme.surface,
        variant = MaterialTheme.colorScheme.surfaceVariant,
        onSurface = MaterialTheme.colorScheme.onSurface,
        onVariant = MaterialTheme.colorScheme.onSurfaceVariant,
        primary = MaterialTheme.colorScheme.primary,
        onPrimary = MaterialTheme.colorScheme.onPrimary,
        primaryContainer = MaterialTheme.colorScheme.primaryContainer,
        onPrimaryContainer = MaterialTheme.colorScheme.onPrimaryContainer,
        outline = MaterialTheme.colorScheme.outlineVariant,
        radius = 24.dp,
    )
}

// ================= 预览 =================

/** 在给定区域内按 A4 比例等比绘制一页资源，并保留 8dp 内边距。 */
@Composable
fun ResourcePreviewCanvas(
    toolId: String,
    params: Map<String, String>,
    extras: RenderExtras,
    modifier: Modifier = Modifier,
    borderColor: Color = Color(0x22000000),
    onClick: (() -> Unit)? = null,
    onTapPage: ((Float, Float) -> Unit)? = null,
) {
    val container = if (onClick != null) modifier.clickable(onClick = onClick) else modifier
    BoxWithConstraints(modifier = container, contentAlignment = Alignment.Center) {
        val inset = 8.dp
        val availableW = (maxWidth - inset * 2).value.coerceAtLeast(1f)
        val availableH = (maxHeight - inset * 2).value.coerceAtLeast(1f)
        // 版式（竖版/横版）决定画布比例，切换后预览与导出保持一致。
        val (pageW, pageH) = ResourceRenderers.pageSize(ResourceParams(params))
        val scale = min(availableW / pageW, availableH / pageH)
        val w = (pageW * scale).dp
        val h = (pageH * scale).dp

        val base = Modifier
            .size(w, h)
            .clipToBounds()
            .background(Color.White)
            .border(1.dp, borderColor)
        val sized = if (onTapPage != null) {
            base.pointerInput(toolId, params) {
                detectTapGestures { offset ->
                    onTapPage(
                        offset.x / size.width * pageW,
                        offset.y / size.height * pageH,
                    )
                }
            }
        } else {
            base
        }
        ResourcePageCanvas(toolId, params, extras, sized)
    }
}

/** 只负责把一页资源画满自身尺寸。 */
@Composable
private fun ResourcePageCanvas(
    toolId: String,
    params: Map<String, String>,
    extras: RenderExtras,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val p = remember(params) { ResourceParams(params) }
    val (pageW, pageH) = remember(p) { ResourceRenderers.pageSize(p) }
    Canvas(modifier = modifier) {
        drawRect(Color.White, size = Size(size.width, size.height))
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            native.save()
            native.scale(size.width / pageW, size.height / pageH)
            ResourceRenderers.draw(context, native, toolId, p, extras)
            native.restore()
        }
    }
}

/** 全屏预览：复刻打印模板的深色全屏查看，支持双指缩放与拖动。 */
@Composable
fun ResourceFullScreenPreview(
    toolId: String,
    params: Map<String, String>,
    extras: RenderExtras,
    onClose: () -> Unit,
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF1A1A1A)),
        ) {
            ZoomableResourcePage(toolId = toolId, params = params, extras = extras)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.print_template_page_of, 1, 1),
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onClose) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.print_template_close),
                        tint = Color.White,
                    )
                }
            }

            Text(
                stringResource(R.string.print_template_zoom_hint),
                color = Color(0xFFAAAAAA),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 24.dp),
            )
        }
    }
}

@Composable
private fun ZoomableResourcePage(
    toolId: String,
    params: Map<String, String>,
    extras: RenderExtras,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val newScale = (scale * zoom).coerceIn(1f, 6f)
                    scale = newScale
                    offset = if (newScale > 1f) offset + pan else Offset.Zero
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val (pageW, pageH) = ResourceRenderers.pageSize(ResourceParams(params))
            val baseScale = min(
                maxWidth.value / pageW,
                maxHeight.value / pageH,
            )
            val w = (pageW * baseScale).dp
            val h = (pageH * baseScale).dp

            ResourcePageCanvas(
                toolId = toolId,
                params = params,
                extras = extras,
                modifier = Modifier
                    .size(w, h)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    }
                    .background(Color.White),
            )
        }
    }
}

/**
 * 打印资源缩略预览：用默认参数渲染一页资源，作为卡片实例图。
 * 放在固定高度的容器里使用（例如 140dp / 116dp），会按 A4 比例自适应缩放。
 */
private val resourceThumbCache = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
}

@Composable
fun ResourceThumb(
    toolId: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val params = remember(toolId) { ResourceDefaults.defaults(toolId) }
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val (pageW, pageH) = ResourceRenderers.pageSize(ResourceParams(params))
        val scale = min(
            maxWidth.value / pageW,
            maxHeight.value / pageH,
        )
        val w = (pageW * scale).dp
        val h = (pageH * scale).dp
        val wPx = with(density) { w.roundToPx() }.coerceAtLeast(1)
        val hPx = with(density) { h.roundToPx() }.coerceAtLeast(1)
        val key = "${toolId}_${params.hashCode()}_${wPx}x${hPx}"
        var thumb by remember(key) {
            mutableStateOf(
                resourceThumbCache.get(key)?.takeIf { !it.isRecycled }?.asImageBitmap(),
            )
        }
        LaunchedEffect(key) {
            if (thumb == null) {
                // 后台渲染，避免首次进入资源页时同步绘制多张缩略图造成卡顿。
                thumb = withContext(Dispatchers.Default) {
                    renderResourceThumb(context.applicationContext, toolId, params, wPx, hPx, key)
                }
            }
        }
        val bitmap = thumb
        if (bitmap == null) {
            Box(
                modifier = Modifier
                    .size(w, h)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.White),
            )
        } else {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier
                    .size(w, h)
                    .clip(RoundedCornerShape(4.dp)),
            )
        }
    }
}

/** 渲染一页资源缩略图（在后台线程调用）。 */
private fun renderResourceThumb(
    context: Context,
    toolId: String,
    params: Map<String, String>,
    wPx: Int,
    hPx: Int,
    key: String,
): ImageBitmap {
    val bitmap = Bitmap.createBitmap(wPx, hPx, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bitmap)
    canvas.drawColor(android.graphics.Color.WHITE)
    canvas.save()
    val rp = ResourceParams(params)
    val (pageW, pageH) = ResourceRenderers.pageSize(rp)
    canvas.scale(wPx / pageW, hPx / pageH)
    ResourceRenderers.draw(context, canvas, toolId, rp)
    canvas.restore()
    resourceThumbCache.put(key, bitmap)
    return bitmap.asImageBitmap()
}

// ================= 参数控件：Miuix =================

@Composable
fun ResourceControlsMiuix(
    controls: List<ResourceControl>,
    params: Map<String, String>,
    onValue: (String, String) -> Unit,
    onToggleMulti: (ResourceControl.Multi, String) -> Unit,
) {
    val segments = controls.filterIsInstance<ResourceControl.Segment>()
    val swatches = controls.filterIsInstance<ResourceControl.Swatch>()
    val numbers = controls.filterIsInstance<ResourceControl.Number>()
    val toggles = controls.filterIsInstance<ResourceControl.Toggle>()
    val texts = controls.filterIsInstance<ResourceControl.Text>()
    val multis = controls.filterIsInstance<ResourceControl.Multi>()

    if (segments.isNotEmpty()) {
        Card(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            segments.forEach { control ->
                val value = params[control.key] ?: control.defaultValue
                OverlayDropdownPreference(
                    title = control.label,
                    items = control.options,
                    selectedIndex = control.options.indexOf(value).coerceAtLeast(0),
                    onSelectedIndexChange = { index ->
                        if (index in control.options.indices) {
                            onValue(control.key, control.options[index])
                        }
                    },
                )
            }
        }
    }

    if (swatches.isNotEmpty()) {
        Card(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            swatches.forEach { control ->
                SectionTitleMiuix(control.label)
                ColorSwatchRow(
                    colors = swatchPairs(control.options),
                    selected = colorIntOf(params[control.key] ?: control.defaultValue),
                    onSelect = { onValue(control.key, hexOf(it)) },
                    selectedBorder = colorScheme.primary,
                    unselectedBorder = colorScheme.outline,
                )
            }
        }
    }

    if (numbers.isNotEmpty()) {
        Card(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            numbers.forEach { control ->
                ResourceNumberSliderMiuix(
                    label = control.label,
                    value = (params[control.key] ?: control.defaultValue).toIntOrNull() ?: 0,
                    min = control.min,
                    max = control.max,
                    onChange = { onValue(control.key, it.toString()) },
                )
            }
        }
    }

    if (toggles.isNotEmpty()) {
        Card(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            toggles.forEach { control ->
                SwitchPreference(
                    title = control.label,
                    checked = (params[control.key] ?: control.defaultValue) == "true",
                    onCheckedChange = { onValue(control.key, it.toString()) },
                )
            }
        }
    }

    if (texts.isNotEmpty()) {
        Card(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            texts.forEach { control ->
                SectionTitleMiuix(control.label)
                MiuixTextField(
                    value = params[control.key] ?: control.defaultValue,
                    onValueChange = { onValue(control.key, it) },
                    maxLines = if (control.multiline) 5 else 1,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }

    multis.forEach { control ->
        Card(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            SectionTitleMiuix(control.label)
            MultiChipFlow(
                options = control.options,
                selected = selectedSet(params, control),
                onToggle = { option -> onToggleMulti(control, option) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
    }
}

// ================= 参数控件：Material =================

@Composable
fun ResourceControlsMaterial(
    controls: List<ResourceControl>,
    params: Map<String, String>,
    onValue: (String, String) -> Unit,
    onToggleMulti: (ResourceControl.Multi, String) -> Unit,
) {
    val segments = controls.filterIsInstance<ResourceControl.Segment>()
    val swatches = controls.filterIsInstance<ResourceControl.Swatch>()
    val numbers = controls.filterIsInstance<ResourceControl.Number>()
    val toggles = controls.filterIsInstance<ResourceControl.Toggle>()
    val texts = controls.filterIsInstance<ResourceControl.Text>()
    val multis = controls.filterIsInstance<ResourceControl.Multi>()

    if (segments.isNotEmpty()) {
        SegmentedColumn(modifier = Modifier.fillMaxWidth()) {
            segments.forEach { control ->
                val value = params[control.key] ?: control.defaultValue
                item {
                    SegmentedDropdownItem(
                        title = control.label,
                        items = control.options,
                        selectedIndex = control.options.indexOf(value).coerceAtLeast(0),
                        onItemSelected = { index ->
                            if (index in control.options.indices) {
                                onValue(control.key, control.options[index])
                            }
                        },
                    )
                }
            }
        }
    }

    if (swatches.isNotEmpty()) {
        SegmentedColumn(modifier = Modifier.fillMaxWidth()) {
            swatches.forEach { control ->
                item {
                    SectionTitleMaterial(control.label)
                    ColorSwatchRow(
                        colors = swatchPairs(control.options),
                        selected = colorIntOf(params[control.key] ?: control.defaultValue),
                        onSelect = { onValue(control.key, hexOf(it)) },
                        selectedBorder = MaterialTheme.colorScheme.primary,
                        unselectedBorder = MaterialTheme.colorScheme.outlineVariant,
                    )
                }
            }
        }
    }

    if (numbers.isNotEmpty()) {
        SegmentedColumn(modifier = Modifier.fillMaxWidth()) {
            item {
                Column {
                    numbers.forEach { control ->
                        ResourceNumberSliderMaterial(
                            label = control.label,
                            value = (params[control.key] ?: control.defaultValue).toIntOrNull() ?: 0,
                            min = control.min,
                            max = control.max,
                            onChange = { onValue(control.key, it.toString()) },
                        )
                    }
                }
            }
        }
    }

    if (toggles.isNotEmpty()) {
        SegmentedColumn(modifier = Modifier.fillMaxWidth()) {
            toggles.forEach { control ->
                item {
                    SegmentedSwitchItem(
                        title = control.label,
                        checked = (params[control.key] ?: control.defaultValue) == "true",
                        onCheckedChange = { onValue(control.key, it.toString()) },
                    )
                }
            }
        }
    }

    if (texts.isNotEmpty()) {
        SegmentedColumn(modifier = Modifier.fillMaxWidth()) {
            texts.forEach { control ->
                item {
                    OutlinedTextField(
                        value = params[control.key] ?: control.defaultValue,
                        onValueChange = { onValue(control.key, it) },
                        singleLine = !control.multiline,
                        maxLines = if (control.multiline) 5 else 1,
                        label = { Text(control.label) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }

    multis.forEach { control ->
        SegmentedColumn(modifier = Modifier.fillMaxWidth()) {
            item {
                Column {
                    SectionTitleMaterial(control.label)
                    MultiChipFlow(
                        options = control.options,
                        selected = selectedSet(params, control),
                        onToggle = { option -> onToggleMulti(control, option) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

/** 涂色类工具的画笔颜色卡片。 */
@Composable
fun ResourceBrushCardMiuix(
    label: String,
    colors: List<Long>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        SectionTitleMiuix(label)
        ColorSwatchRow(
            colors = swatchPairs(colors),
            selected = selected,
            onSelect = onSelect,
            selectedBorder = colorScheme.primary,
            unselectedBorder = colorScheme.outline,
        )
    }
}

@Composable
fun ResourceBrushCardMaterial(
    label: String,
    colors: List<Long>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    SegmentedColumn(modifier = Modifier.fillMaxWidth()) {
        item {
            SectionTitleMaterial(label)
            ColorSwatchRow(
                colors = swatchPairs(colors),
                selected = selected,
                onSelect = onSelect,
                selectedBorder = MaterialTheme.colorScheme.primary,
                unselectedBorder = MaterialTheme.colorScheme.outlineVariant,
            )
        }
    }
}

/** 重新生成 / 重置填色 / 选择照片等附加操作。 */
@Composable
fun ResourceActionCardMiuix(actions: List<Pair<String, () -> Unit>>) {
    if (actions.isEmpty()) return
    Card(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        actions.forEach { (label, action) ->
            ArrowPreference(title = label, onClick = action)
        }
    }
}

@Composable
fun ResourceActionCardMaterial(actions: List<Pair<String, () -> Unit>>) {
    if (actions.isEmpty()) return
    SegmentedColumn(modifier = Modifier.fillMaxWidth()) {
        actions.forEach { (label, action) ->
            item {
                SegmentedListItem(
                    onClick = action,
                    headlineContent = { Text(label) },
                )
            }
        }
    }
}

// ================= 内部控件 =================

@Composable
private fun SectionTitleMiuix(text: String) {
    MiuixText(
        text = text,
        style = MiuixTheme.textStyles.body2,
        color = colorScheme.onSurfaceVariantSummary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
    )
}

@Composable
private fun SectionTitleMaterial(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
    )
}

@Composable
private fun ResourceNumberSliderMiuix(
    label: String,
    value: Int,
    min: Int,
    max: Int,
    onChange: (Int) -> Unit,
) {
    var showInput by remember { mutableStateOf(false) }
    val haptic = rememberEdgeHaptic()
    Column(
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MiuixText(
                text = label,
                style = MiuixTheme.textStyles.body1,
                color = colorScheme.onSurface,
            )
            MiuixText(
                text = value.toString(),
                style = MiuixTheme.textStyles.footnote1,
                color = colorScheme.onSurfaceVariantSummary,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable {
                        haptic()
                        showInput = true
                    }
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        MiuixSlider(
            value = value.toFloat(),
            onValueChange = { onChange(it.roundToInt().coerceIn(min, max)) },
            valueRange = min.toFloat()..max.toFloat(),
        )
    }
    if (showInput) {
        NumberInputDialog(
            title = label,
            initial = value.toFloat(),
            range = min.toFloat()..max.toFloat(),
            onDismiss = { showInput = false },
            onConfirm = {
                showInput = false
                onChange(it.roundToInt().coerceIn(min, max))
            },
        )
    }
}

@Composable
private fun ResourceNumberSliderMaterial(
    label: String,
    value: Int,
    min: Int,
    max: Int,
    onChange: (Int) -> Unit,
) {
    var showInput by remember { mutableStateOf(false) }
    val haptic = rememberEdgeHaptic()
    Column(
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = value.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable {
                        haptic()
                        showInput = true
                    }
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.roundToInt().coerceIn(min, max)) },
            valueRange = min.toFloat()..max.toFloat(),
        )
    }
    if (showInput) {
        NumberInputDialog(
            title = label,
            initial = value.toFloat(),
            range = min.toFloat()..max.toFloat(),
            onDismiss = { showInput = false },
            onConfirm = {
                showInput = false
                onChange(it.roundToInt().coerceIn(min, max))
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MultiChipFlow(
    options: List<String>,
    selected: Set<String>,
    onToggle: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = resourcePalette()
    val haptic = LocalHapticFeedback.current
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            val active = option in selected
            Text(
                text = option,
                fontSize = 13.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                color = if (active) palette.onPrimary else palette.onSurface,
                maxLines = 1,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (active) palette.primary else palette.variant)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                        onToggle(option)
                    }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }
    }
}

// ================= 底部操作栏 =================

@Composable
fun ResourceActionBar(
    onSaveImage: () -> Unit,
    onShare: () -> Unit,
    enabled: Boolean = true,
) {
    val palette = resourcePalette()
    Row(
        Modifier
            .fillMaxWidth()
            .background(palette.background)
            .padding(
                start = 12.dp,
                end = 12.dp,
                top = 8.dp,
                bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 8.dp,
            ),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        ActionButton("图片", Icons.Rounded.Download, palette.variant, palette.onSurface, Modifier.weight(1f), enabled, onSaveImage)
        ActionButton("分享", Icons.Rounded.Share, palette.variant, palette.onSurface, Modifier.weight(1f), enabled, onShare)
    }
}

@Composable
private fun ActionButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    background: Color,
    foreground: Color,
    modifier: Modifier,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = modifier
            .height(46.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(background)
            .alpha(if (enabled) 1f else 0.4f)
            .clickable(enabled = enabled) { onClick() },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = label, tint = foreground, modifier = Modifier.size(17.dp))
        Text(
            label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = foreground,
            modifier = Modifier.padding(start = 5.dp),
        )
    }
}

// ================= 数据辅助 =================

private fun swatchPairs(colors: List<Long>): List<Pair<String, Int>> = colors.map { color ->
    val hex = "%06X".format(color and 0xFFFFFFL)
    hex to ((color or 0xFF000000L).toInt())
}

private fun hexOf(color: Int): String = "%06X".format(color and 0xFFFFFF)

private fun colorIntOf(raw: String): Int =
    ((raw.toLongOrNull(16) ?: 0L) or 0xFF000000L).toInt()

private fun selectedSet(
    params: Map<String, String>,
    control: ResourceControl.Multi,
): Set<String> = (params[control.key] ?: control.defaultValue)
    .split(',')
    .map { it.trim() }
    .filter { it.isNotEmpty() }
    .toSet()
