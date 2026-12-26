package com.hpprint.app.ui.screen.resources

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hpprint.app.R
import com.hpprint.app.data.resource.ResourceCatalog
import com.hpprint.app.data.resource.ResourceGroup
import com.hpprint.app.data.resource.ResourceTool
import com.hpprint.app.ui.LocalUiMode
import com.hpprint.app.ui.UiMode
import com.hpprint.app.ui.component.PillSearchField
import com.hpprint.app.ui.component.PillSegmentedTabRow
import com.hpprint.app.ui.component.glass.GlassPageIconButton
import com.hpprint.app.ui.component.glass.GlassPageTopAppBar
import com.hpprint.app.ui.component.glass.glassMotionNode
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
import com.hpprint.app.ui.component.glass.pageNestedScroll
import com.hpprint.app.ui.component.glass.rememberPageScrollBehavior

/** 分类标签：0 表示「全部」。 */
private const val FILTER_ALL = 0

/** 分类切换的整页横向翻页动画：往右翻时新页从右滑入、旧页向左滑出，反之亦然。 */
private fun pageSlideSpec(from: Int, to: Int): ContentTransform {
    val dir = if (to >= from) 1 else -1
    return (
        slideInHorizontally(tween(280)) { full -> full * dir } + fadeIn(tween(280))
    ).togetherWith(
        slideOutHorizontally(tween(280)) { full -> -full * dir } + fadeOut(tween(280))
    )
}

/** 二级页：打印资源总览（21 个工具），布局与「打印模板」库保持一致。 */
@Composable
fun PrintResourcesScreen(
    onOpenTool: (String) -> Unit,
    onBack: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var groupFilter by rememberSaveable { mutableIntStateOf(FILTER_ALL) }
    val filtered = remember(query) { filterResourceTools(query) }
    val suggestions = remember(query, filtered) {
        if (query.isBlank()) emptyList() else filtered.take(6)
    }
    val tabs = listOf(stringResource(R.string.hp_scan_history_all)) +
        ResourceGroup.entries.map { if (it == ResourceGroup.TUSE) "涂色" else it.label }
    when (LocalUiMode.current) {
        UiMode.Miuix -> ResourcesMiuix(
            tools = filtered,
            tabs = tabs,
            groupFilter = groupFilter,
            onGroupFilterChange = { groupFilter = it },
            query = query,
            suggestions = suggestions,
            onQueryChange = { query = it },
            onOpen = onOpenTool,
            onBack = onBack,
        )

        UiMode.Material -> ResourcesMaterial(
            tools = filtered,
            tabs = tabs,
            groupFilter = groupFilter,
            onGroupFilterChange = { groupFilter = it },
            query = query,
            suggestions = suggestions,
            onQueryChange = { query = it },
            onOpen = onOpenTool,
            onBack = onBack,
        )
    }
}

/** 按选中分类过滤；「全部」不过滤。 */
private fun filterByGroup(tools: List<ResourceTool>, filter: Int): List<ResourceTool> {
    if (filter == FILTER_ALL) return tools
    val group = ResourceGroup.entries.getOrNull(filter - 1) ?: return tools
    return tools.filter { it.group == group }
}

/** 模糊搜索：忽略大小写与空格，多关键词需全部命中；名称前缀命中优先。 */
private fun filterResourceTools(query: String): List<ResourceTool> {
    val tokens = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return ResourceCatalog.tools
    return ResourceCatalog.tools
        .mapNotNull { tool ->
            val name = tool.name.lowercase()
            val text = "$name ${tool.summary.lowercase()} ${tool.group.label.lowercase()}"
            if (!tokens.all { text.contains(it) }) {
                null
            } else {
                val score = when {
                    tokens.all { name.startsWith(it) } -> 0
                    name.contains(tokens.first()) -> 1
                    else -> 2
                }
                tool to score
            }
        }
        .sortedBy { it.second }
        .map { it.first }
}

@Composable
private fun ResourcesMiuix(
    tools: List<ResourceTool>,
    tabs: List<String>,
    groupFilter: Int,
    onGroupFilterChange: (Int) -> Unit,
    query: String,
    suggestions: List<ResourceTool>,
    onQueryChange: (String) -> Unit,
    onOpen: (String) -> Unit,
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
                    title = "打印资源",
                    backdrop = backdrop,
                    scrollBehavior = scrollBehavior,
                    navigationIcon = {
                        GlassPageIconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                        }
                    },
                    bottomContent = {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            PillSearchField(
                                label = "搜索字帖、口算、迷宫…",
                                query = query,
                                onQueryChange = onQueryChange,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            PillSegmentedTabRow(
                                tabs = tabs,
                                selectedIndex = groupFilter,
                                onSelect = onGroupFilterChange,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .glassMotionNode(id = "tabs", pressEffect = false, effect = false),
                            )
                        }
                    },
                )
            }
        },
        popupHost = { },
        contentWindowInsets = WindowInsets.systemBars.add(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        Box(modifier = if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier) {
            AnimatedContent(
                targetState = groupFilter,
                transitionSpec = { pageSlideSpec(initialState, targetState) },
                label = "resourcesMiuixPage",
            ) { filter ->
                val pageVisible = remember(tools, filter) { filterByGroup(tools, filter) }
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
                            SuggestionRowMiuix(suggestions, onOpen)
                        }
                    }
                    if (pageVisible.isEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            EmptyHintMiuix()
                        }
                    }
                    items(pageVisible, key = { it.id }) { tool ->
                        val interaction = remember { MutableInteractionSource() }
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
                                    ) { onOpen(tool.id) },
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(140.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    ResourceThumb(
                                        toolId = tool.id,
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .border(
                                                1.dp,
                                                MiuixTheme.colorScheme.outline,
                                                RoundedCornerShape(4.dp),
                                            ),
                                    )
                                }
                                Text(
                                    text = tool.name,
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

@Composable
private fun EmptyHintMiuix() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 40.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "没有匹配的工具",
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ResourcesMaterial(
    tools: List<ResourceTool>,
    tabs: List<String>,
    groupFilter: Int,
    onGroupFilterChange: (Int) -> Unit,
    query: String,
    suggestions: List<ResourceTool>,
    onQueryChange: (String) -> Unit,
    onOpen: (String) -> Unit,
    onBack: () -> Unit,
) {
    val scrollBehavior = rememberPageScrollBehavior()
    val backdrop = rememberLayerBackdrop()
    ExpressiveScaffold(
        topBar = {
            GlassPageTopAppBar(
                title = "打印资源",
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    GlassPageIconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                    }
                },
                bottomContent = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PillSearchField(
                            label = "搜索字帖、口算、迷宫…",
                            query = query,
                            onQueryChange = onQueryChange,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        PillSegmentedTabRow(
                            tabs = tabs,
                            selectedIndex = groupFilter,
                            onSelect = onGroupFilterChange,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                },
            )
        },
        contentWindowInsets = WindowInsets.systemBars.add(WindowInsets.displayCutout).only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
    ) { paddingValues ->
        AnimatedContent(
            targetState = groupFilter,
            transitionSpec = { pageSlideSpec(initialState, targetState) },
            label = "resourcesMaterialPage",
        ) { filter ->
            val pageVisible = remember(tools, filter) { filterByGroup(tools, filter) }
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
                        SuggestionRowMaterial(suggestions, onOpen)
                    }
                }
                if (pageVisible.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 40.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "没有匹配的工具",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                items(pageVisible, key = { it.id }) { tool ->
                    val interaction = remember { MutableInteractionSource() }
                    androidx.compose.material3.Card(
                        modifier = Modifier
                            .fillMaxWidth(),
                        interactionSource = interaction,
                        onClick = { onOpen(tool.id) },
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                ResourceThumb(
                                    toolId = tool.id,
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .border(
                                            1.dp,
                                            MaterialTheme.colorScheme.outlineVariant,
                                            RoundedCornerShape(4.dp),
                                        ),
                                )
                            }
                            Text(
                                text = tool.name,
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

/** 搜索建议（Miuix）：输入时实时展示最匹配的资源，点击直达。 */
@Composable
private fun SuggestionRowMiuix(
    suggestions: List<ResourceTool>,
    onOpen: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        suggestions.forEach { tool ->
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f))
                    .clickable { onOpen(tool.id) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(
                    text = tool.name,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.primary,
                )
            }
        }
    }
}

/** 搜索建议（Material）：与 Miuix 一致，实时展示最匹配的资源。 */
@Composable
private fun SuggestionRowMaterial(
    suggestions: List<ResourceTool>,
    onOpen: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        suggestions.forEach { tool ->
            SuggestionChip(
                onClick = { onOpen(tool.id) },
                label = { Text(tool.name) },
            )
        }
    }
}
