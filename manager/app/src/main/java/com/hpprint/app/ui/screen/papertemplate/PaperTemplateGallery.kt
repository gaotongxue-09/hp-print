package com.hpprint.app.ui.screen.papertemplate

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hpprint.app.R
import com.hpprint.app.data.papertemplate.model.PaperCategory
import com.hpprint.app.data.papertemplate.model.PaperType
import com.hpprint.app.data.papertemplate.render.PaperRenderer
import com.hpprint.app.ui.LocalUiMode
import com.hpprint.app.ui.component.PillSearchField
import com.hpprint.app.ui.UiMode
import com.hpprint.app.ui.component.glass.GlassPageIconButton
import com.hpprint.app.ui.component.glass.GlassPageTopAppBar
import com.hpprint.app.ui.component.material.ExpressiveScaffold
import com.hpprint.app.ui.theme.LocalEnableBlur
import com.hpprint.app.ui.util.LocalPageBackdrop
import com.hpprint.app.ui.util.rememberBlurBackdrop
import com.hpprint.app.ui.util.scrollEndVibration
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import kotlin.math.min
import com.hpprint.app.ui.component.glass.pageNestedScroll
import com.hpprint.app.ui.component.glass.rememberPageScrollBehavior

/**
 * 纸张模板库（二级页）：搜索 + 按分类分组的双列缩略图。
 * 预览图使用与 PDF 相同的绘制引擎实时渲染，保证所见即所得。
 */
@Composable
fun PaperTemplateGalleryScreen(
    onSelect: (PaperType) -> Unit,
    onBack: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = remember(query) { filterPaperTypes(query) }
    val suggestions = remember(query, filtered) {
        if (query.isBlank()) emptyList() else filtered.take(6)
    }

    when (LocalUiMode.current) {
        UiMode.Miuix -> GalleryMiuix(
            filtered,
            query,
            suggestions,
            { query = it },
            onSelect,
            onBack,
        )

        UiMode.Material -> GalleryMaterial(
            filtered,
            query,
            suggestions,
            { query = it },
            onSelect,
            onBack,
        )
    }
}

/**
 * 模板卡片底色：Expansion 过渡的容器色与卡片保持一致，避免展开时闪色。
 */
@Composable
internal fun paperTemplateCardColor(): Color = when (LocalUiMode.current) {
    UiMode.Miuix -> MiuixTheme.colorScheme.surfaceContainer
    UiMode.Material -> MaterialTheme.colorScheme.surfaceContainerHighest
}

/** 模糊搜索：忽略大小写与空格，多关键词需全部命中；名称前缀命中优先。 */
private fun filterPaperTypes(query: String): List<PaperType> {
    val tokens = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return PaperType.entries
    return PaperType.entries
        .mapNotNull { type ->
            val label = type.label.lowercase()
            val category = type.category.label.lowercase()
            val key = type.key.lowercase()
            val matched = tokens.all {
                label.contains(it) || category.contains(it) || key.contains(it)
            }
            if (!matched) {
                null
            } else {
                val score = when {
                    tokens.all { label.startsWith(it) } -> 0
                    label.contains(tokens.first()) -> 1
                    else -> 2
                }
                type to score
            }
        }
        .sortedBy { it.second }
        .map { it.first }
}

@Composable
private fun GalleryMiuix(
    types: List<PaperType>,
    query: String,
    suggestions: List<PaperType>,
    onQueryChange: (String) -> Unit,
    onSelect: (PaperType) -> Unit,
    onBack: () -> Unit,
) {
    val scrollBehavior = rememberPageScrollBehavior()
    val enableBlur = LocalEnableBlur.current
    val backdrop = rememberBlurBackdrop(enableBlur)
    Scaffold(
        topBar = {
            CompositionLocalProvider(
                LocalPageBackdrop provides backdrop,
            ) {
                GlassPageTopAppBar(
                    title = stringResource(R.string.print_template_section),
                    backdrop = backdrop,
                    scrollBehavior = scrollBehavior,
                    navigationIcon = {
                        GlassPageIconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                        }
                    },
                    bottomContent = {
                        PillSearchField(
                            label = stringResource(R.string.print_template_search_hint),
                            query = query,
                            onQueryChange = onQueryChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                        )
                    },
                )
            }
        },
        popupHost = { },
        contentWindowInsets = WindowInsets.systemBars.add(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        Box(modifier = if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier
                    .fillMaxSize()
                    .scrollEndVibration()
                    .overScrollVertical()
                    .pageNestedScroll(scrollBehavior)
                    .padding(horizontal = 12.dp),
                contentPadding = PaddingValues(
                    top = innerPadding.calculateTopPadding() + 8.dp,
                    bottom = innerPadding.calculateBottomPadding() + 16.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                overscrollEffect = null,
            ) {
            if (suggestions.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    SuggestionRowMiuix(suggestions, onSelect)
                }
            }
            if (types.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    EmptyHintMiuix()
                }
            }
            PaperCategory.entries.forEach { cat ->
                val items = types.filter { it.category == cat }
                if (items.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "cat-${cat.name}") {
                        Text(
                            text = "${cat.label}（${items.size}）",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                        )
                    }
                    items(items, key = { it.key }) { type ->
                        val interaction = remember { MutableInteractionSource() }
                        val pressed by interaction.collectIsPressedAsState()
                        Card(
                            modifier = Modifier
                                .fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(
                                        interactionSource = interaction,
                                        indication = null,
                                    ) { onSelect(type) },
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(140.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    PaperThumb(
                                        type = type,
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .border(1.dp, MiuixTheme.colorScheme.outline, RoundedCornerShape(4.dp)),
                                    )
                                }
                                Text(
                                    text = type.label,
                                    style = MiuixTheme.textStyles.body2,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 10.dp),
                                )
                            }
                        }
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun EmptyHintMiuix() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 40.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.print_template_empty),
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GalleryMaterial(
    types: List<PaperType>,
    query: String,
    suggestions: List<PaperType>,
    onQueryChange: (String) -> Unit,
    onSelect: (PaperType) -> Unit,
    onBack: () -> Unit,
) {
    val scrollBehavior = rememberPageScrollBehavior()
    val backdrop = rememberLayerBackdrop()
    ExpressiveScaffold(
        topBar = {
            GlassPageTopAppBar(
                title = stringResource(R.string.print_template_section),
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    GlassPageIconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                    }
                },
                bottomContent = {
                    PillSearchField(
                        label = stringResource(R.string.print_template_search_hint),
                        query = query,
                        onQueryChange = onQueryChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                    )
                },
            )
        },
        contentWindowInsets = WindowInsets.systemBars.add(WindowInsets.displayCutout).only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
    ) { paddingValues ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(
                top = paddingValues.calculateTopPadding() + 8.dp,
                bottom = paddingValues.calculateBottomPadding() + 16.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (suggestions.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    SuggestionRowMaterial(suggestions, onSelect)
                }
            }
            if (types.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.print_template_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            PaperCategory.entries.forEach { cat ->
                val items = types.filter { it.category == cat }
                if (items.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "cat-${cat.name}") {
                        Text(
                            text = "${cat.label}（${items.size}）",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                        )
                    }
                    items(items, key = { it.key }) { type ->
                        val interaction = remember { MutableInteractionSource() }
                        val pressed by interaction.collectIsPressedAsState()
                        androidx.compose.material3.Card(
                            modifier = Modifier
                                .fillMaxWidth(),
                            interactionSource = interaction,
                            onClick = { onSelect(type) },
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(140.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    PaperThumb(
                                        type = type,
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(4.dp)),
                                    )
                                }
                                Text(
                                    text = type.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 12.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 搜索建议（Miuix）：输入时实时展示最匹配的模板，点击直达。 */
@Composable
private fun SuggestionRowMiuix(
    suggestions: List<PaperType>,
    onSelect: (PaperType) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        suggestions.forEach { type ->
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f))
                    .clickable { onSelect(type) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(
                    text = type.label,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.primary,
                )
            }
        }
    }
}

/** 搜索建议（Material）：与 Miuix 一致，实时展示最匹配的模板。 */
@Composable
private fun SuggestionRowMaterial(
    suggestions: List<PaperType>,
    onSelect: (PaperType) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        suggestions.forEach { type ->
            SuggestionChip(
                onClick = { onSelect(type) },
                label = { Text(type.label) },
            )
        }
    }
}

/**
 * 模板缩略预览：按纸张比例渲染一页模板。
 * 放在固定高度的容器里使用（例如 [height] 140dp），会自适应缩放。
 */
/** 缩略图缓存：按模板类型与像素尺寸缓存，避免展开/返回收尾帧整页重绘。 */
private val paperThumbCache = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
}

@Composable
internal fun PaperThumb(
    type: PaperType,
    modifier: Modifier = Modifier,
) {
    val config = remember(type) { type.defaultConfig().copy(pageCount = 1, showMargin = false) }
    val density = LocalDensity.current
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val scale = min(maxWidth.value / config.contentWidthMm, maxHeight.value / config.contentHeightMm)
        val w = (config.contentWidthMm * scale).dp
        val h = (config.contentHeightMm * scale).dp
        val wPx = with(density) { w.roundToPx() }.coerceAtLeast(1)
        val hPx = with(density) { h.roundToPx() }.coerceAtLeast(1)
        val key = "${type.key}_${wPx}x${hPx}"
        val thumb = remember(key) {
            val cached = paperThumbCache.get(key)
            if (cached != null && !cached.isRecycled) {
                cached.asImageBitmap()
            } else {
                val bitmap = Bitmap.createBitmap(wPx, hPx, Bitmap.Config.ARGB_8888)
                val canvas = AndroidCanvas(bitmap)
                canvas.drawColor(config.paperColor)
                PaperRenderer.draw(canvas, type, config)
                paperThumbCache.put(key, bitmap)
                bitmap.asImageBitmap()
            }
        }
        Image(
            bitmap = thumb,
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier
                .size(w, h)
                .clip(RoundedCornerShape(4.dp)),
        )
    }
}

/** 搜索框下方的辅助留白（供外部布局复用）。 */
