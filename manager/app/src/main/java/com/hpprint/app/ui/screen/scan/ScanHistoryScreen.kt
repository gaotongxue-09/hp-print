package com.hpprint.app.ui.screen.scan

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState as rememberMaterialPullToRefreshState
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hpprint.app.R
import com.hpprint.app.data.model.hp.Scan
import com.hpprint.app.data.scan.core.BitmapUtil
import com.hpprint.app.data.scan.core.Doc
import com.hpprint.app.data.scan.core.DocStore
import com.hpprint.app.data.scan.core.ScanOutputFormat
import com.hpprint.app.ui.LocalUiMode
import com.hpprint.app.ui.UiMode
import com.hpprint.app.ui.component.dialog.RenameDialog
import com.hpprint.app.ui.component.glass.GlassPageIconButton
import com.hpprint.app.ui.component.glass.GlassPageTopAppBar
import com.hpprint.app.ui.component.PillSearchField
import com.hpprint.app.ui.component.PillSegmentedTabRow
import com.hpprint.app.ui.component.glass.glassMotionNode
import com.hpprint.app.ui.component.material.ExpressiveScaffold
import com.hpprint.app.ui.component.material.SegmentedColumn
import com.hpprint.app.ui.component.material.SegmentedDropdownItem
import com.hpprint.app.ui.component.material.SegmentedListItem
import com.hpprint.app.ui.component.material.TopBarBackButton
import com.hpprint.app.ui.component.material.expressiveTopAppBarColors
import com.hpprint.app.ui.hp.formatTimestamp
import com.hpprint.app.ui.navigation3.LocalNavigator
import com.hpprint.app.ui.navigation3.Route
import com.hpprint.app.ui.theme.LocalEnableBlur
import com.hpprint.app.ui.util.BlurredBar
import com.hpprint.app.ui.util.LocalPageBackdrop
import com.hpprint.app.ui.util.PressableIconButton
import com.hpprint.app.ui.util.rememberBlurBackdrop
import com.hpprint.app.ui.util.scrollEndVibration
import com.hpprint.app.ui.viewmodel.ScanViewModel
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.rememberPullToRefreshState as rememberMiuixPullToRefreshState
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import com.hpprint.app.ui.component.glass.OverlayDropdownPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.hpprint.app.ui.component.glass.pageNestedScroll
import com.hpprint.app.ui.component.glass.rememberPageScrollBehavior

private const val FILTER_ALL = 0
private const val FILTER_DOC = 1
private const val FILTER_IMAGE = 2
private const val FILTER_IDCARD = 3

private data class HistoryEntry(
    val key: String,
    val title: String,
    val subtitle: String,
    val time: Long,
    val kind: Int,
    val doc: Doc? = null,
    val scan: Scan? = null,
)

private data class EntryGroup(val title: String, val entries: List<HistoryEntry>)

/**
 * 扫描历史二级页：独立路由，页面结构与打印历史一致
 * （大标题顶栏、顶栏下方筛选行、按日期分组卡片、无底栏）。
 */
@Composable
fun ScanHistoryScreen() {
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    val viewModel = viewModel<ScanViewModel>()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val docStore = remember { DocStore.get(context) }

    var version by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { version++ }
    var refreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val onRefresh: () -> Unit = {
        if (!refreshing) {
            refreshing = true
            viewModel.refresh()
            version++
            scope.launch {
                delay(650)
                refreshing = false
            }
        }
    }
    val docs = remember(version) { docStore.docs().toList() }
    var filter by remember { mutableIntStateOf(FILTER_ALL) }
    var query by rememberSaveable { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<HistoryEntry?>(null) }

    val allEntries = remember(docs, state.scans) {
        val list = mutableListOf<HistoryEntry>()
        docs.forEach { doc ->
            list.add(
                HistoryEntry(
                    key = doc.id,
                    title = doc.name,
                    subtitle = context.getString(R.string.hp_scan_doc_pages, doc.pages.size),
                    time = doc.created,
                    kind = when (doc.type) {
                        Doc.TYPE_IDCARD -> FILTER_IDCARD
                        // 打印机扫描输出照片、相册导入的文档归「图片扫描」
                        Doc.TYPE_PHOTO -> FILTER_IMAGE
                        else -> FILTER_DOC
                    },
                    doc = doc,
                )
            )
        }
        state.scans.forEach { scan ->
            list.add(
                HistoryEntry(
                    key = scan.id,
                    title = scan.title,
                    subtitle = formatTimestamp(scan.createdAt),
                    time = scan.createdAt,
                    kind = FILTER_IMAGE,
                    scan = scan,
                )
            )
        }
        list.sortedByDescending { it.time }
    }

    var migrating by remember { mutableStateOf(false) }
    val onOpen: (HistoryEntry) -> Unit = { entry ->
        val doc = entry.doc
        val scan = entry.scan
        when {
            doc != null -> navigator.push(Route.ScanDoc(doc.id))
            // 旧的打印机扫描记录：先迁移成文档，再进与手机扫描完全一致的多页编辑器
            scan != null && !migrating -> {
                migrating = true
                scope.launch {
                    val docId = withContext(Dispatchers.IO) {
                        runCatching { migrateScanToDoc(context, docStore, scan) }.getOrNull()
                    }
                    migrating = false
                    if (docId != null) {
                        // 迁移完成：移除旧的单图记录，避免历史里出现重复条目
                        viewModel.delete(scan)
                        version++
                        navigator.push(Route.ScanDoc(docId))
                    } else {
                        // 迁移失败（源文件已失效）：保留原记录，退回只读预览
                        navigator.push(Route.ScanPreview(scan.imageUri, autoRectify = false))
                    }
                }
            }
        }
    }
    val onDelete: (HistoryEntry) -> Unit = { entry ->
        val doc = entry.doc
        if (doc != null) {
            docStore.deleteDoc(doc)
            version++
        } else {
            entry.scan?.let { viewModel.delete(it) }
        }
    }
    val onFilterChange: (Int) -> Unit = { filter = it }
    val onBack: () -> Unit = { navigator.pop() }

    when (LocalUiMode.current) {
        UiMode.Miuix -> ScanHistoryMiuix(
            allEntries = allEntries,
            query = query,
            onQueryChange = { query = it },
            filter = filter,
            onFilterChange = onFilterChange,
            onOpen = onOpen,
            onDelete = onDelete,
            onRename = { renameTarget = it },
            onBack = onBack,
            refreshing = refreshing,
            onRefresh = onRefresh,
        )

        UiMode.Material -> ScanHistoryMaterial(
            allEntries = allEntries,
            query = query,
            onQueryChange = { query = it },
            filter = filter,
            onFilterChange = onFilterChange,
            onOpen = onOpen,
            onDelete = onDelete,
            onRename = { renameTarget = it },
            onBack = onBack,
            refreshing = refreshing,
            onRefresh = onRefresh,
        )
    }

    val target = renameTarget
    if (target != null) {
        RenameDialog(
            show = true,
            initial = target.title,
            onConfirm = { name ->
                val doc = target.doc
                if (doc != null) {
                    docStore.renameDoc(doc, name)
                    version++
                } else {
                    target.scan?.let { viewModel.rename(it, name) }
                }
                renameTarget = null
            },
            onDismiss = { renameTarget = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScanHistoryMiuix(
    allEntries: List<HistoryEntry>,
    query: String,
    onQueryChange: (String) -> Unit,
    filter: Int,
    onFilterChange: (Int) -> Unit,
    onOpen: (HistoryEntry) -> Unit,
    onDelete: (HistoryEntry) -> Unit,
    onRename: (HistoryEntry) -> Unit,
    onBack: () -> Unit,
    refreshing: Boolean,
    onRefresh: () -> Unit,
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
                    title = stringResource(R.string.hp_scan_history),
                    backdrop = backdrop,
                    scrollBehavior = scrollBehavior,
                    navigationIcon = {
                        GlassPageIconButton(onClick = onBack) {
                            Icon(MiuixIcons.Symbol.Back.toImageVector(), null, tint = MiuixTheme.colorScheme.onBackground)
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
                                label = stringResource(R.string.hp_scan_history_search_hint),
                                query = query,
                                onQueryChange = onQueryChange,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            PillSegmentedTabRow(
                                tabs = filterLabels(),
                                selectedIndex = filter,
                                onSelect = onFilterChange,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .glassMotionNode(id = "tabs", pressEffect = false, effect = false),
                            )
                        }
                    },
                )
            }
        },
        contentWindowInsets = WindowInsets.systemBars.add(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        Box(modifier = if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier) {
            // 筛选切换只做整层淡入，避免重建列表导致的卡顿
            val listAlpha = remember { Animatable(1f) }
            var firstFilterPass by remember { mutableStateOf(true) }
            LaunchedEffect(filter) {
                if (firstFilterPass) {
                    firstFilterPass = false
                } else {
                    listAlpha.snapTo(0.6f)
                    listAlpha.animateTo(1f, tween(200))
                }
            }
            val entries = remember(allEntries, query, filter) {
                filterEntries(searchEntries(allEntries, query), filter)
            }
            val groups = remember(entries) { groupByDay(entries) }
            val pullState = rememberMiuixPullToRefreshState()
            val refreshTexts = listOf(
                stringResource(R.string.refresh_pulling),
                stringResource(R.string.refresh_release),
                stringResource(R.string.refresh_refresh),
                stringResource(R.string.refresh_complete),
            )
            PullToRefresh(
                isRefreshing = refreshing,
                onRefresh = onRefresh,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = listAlpha.value },
                pullToRefreshState = pullState,
                topAppBarScrollBehavior = scrollBehavior,
                contentPadding = PaddingValues(top = innerPadding.calculateTopPadding()),
                refreshTexts = refreshTexts,
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .overScrollVertical()
                        .pageNestedScroll(scrollBehavior)
                        .scrollEndVibration()
                        .padding(horizontal = 12.dp),
                    contentPadding = PaddingValues(
                        top = innerPadding.calculateTopPadding() + 8.dp,
                        bottom = innerPadding.calculateBottomPadding() + 16.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    overscrollEffect = null,
                ) {
                    if (groups.isEmpty()) {
                        item(key = "empty") {
                            Card(modifier = Modifier.fillMaxWidth()) {
                                BasicComponent(
                                    title = stringResource(
                                        if (query.isBlank()) R.string.hp_no_scans else R.string.hp_search_no_result,
                                    ),
                                    summary = stringResource(
                                        if (query.isBlank()) R.string.hp_scan_now else R.string.hp_search_no_result_hint,
                                    ),
                                )
                            }
                        }
                    } else {
                        groups.forEach { group ->
                            item(key = "header_${group.title}") {
                                Text(
                                    text = group.title,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(start = 4.dp, top = 16.dp, bottom = 2.dp),
                                )
                            }
                            item(key = "card_${group.title}") {
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    group.entries.forEach { entry ->
                                        BasicComponent(
                                            title = entry.title,
                                            summary = entry.subtitle,
                                            onClick = { onOpen(entry) },
                                            startAction = {
                                                Icon(
                                                    historyIcon(entry.kind),
                                                    entry.title,
                                                    modifier = Modifier.padding(end = 12.dp),
                                                    tint = MiuixTheme.colorScheme.onBackground,
                                                )
                                            },
                                            endActions = {
                                                PressableIconButton(onClick = { onRename(entry) }) {
                                                    Icon(
                                                        Icons.Rounded.Edit,
                                                        stringResource(R.string.hp_rename),
                                                        modifier = Modifier.size(20.dp),
                                                        tint = MiuixTheme.colorScheme.onBackground,
                                                    )
                                                }
                                                PressableIconButton(onClick = { onDelete(entry) }) {
                                                    Icon(
                                                        Icons.Rounded.Delete,
                                                        stringResource(R.string.hp_delete),
                                                        modifier = Modifier.size(20.dp),
                                                        tint = MiuixTheme.colorScheme.onBackground,
                                                    )
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(32.dp)) }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScanHistoryMaterial(
    allEntries: List<HistoryEntry>,
    query: String,
    onQueryChange: (String) -> Unit,
    filter: Int,
    onFilterChange: (Int) -> Unit,
    onOpen: (HistoryEntry) -> Unit,
    onDelete: (HistoryEntry) -> Unit,
    onRename: (HistoryEntry) -> Unit,
    onBack: () -> Unit,
    refreshing: Boolean,
    onRefresh: () -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    ExpressiveScaffold(
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.hp_scan_history)) },
                navigationIcon = { TopBarBackButton(onClick = onBack) },
                colors = expressiveTopAppBarColors(),
                scrollBehavior = scrollBehavior,
            )
        },
        contentWindowInsets = WindowInsets.safeDrawing.only(
            WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
        ),
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .pageNestedScroll(scrollBehavior),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp),
            ) {
                PillSearchField(
                    label = stringResource(R.string.hp_scan_history_search_hint),
                    query = query,
                    onQueryChange = onQueryChange,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                PillSegmentedTabRow(
                    tabs = filterLabels(),
                    selectedIndex = filter,
                    onSelect = onFilterChange,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            val entries = remember(allEntries, query, filter) {
                filterEntries(searchEntries(allEntries, query), filter)
            }
            val groups = remember(entries) { groupByDay(entries) }
            val pullState = rememberMaterialPullToRefreshState()
            PullToRefreshBox(
                isRefreshing = refreshing,
                onRefresh = onRefresh,
                state = pullState,
                modifier = Modifier.fillMaxSize().padding(top = 12.dp),
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .scrollEndVibration()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    if (groups.isEmpty()) {
                        SegmentedColumn(modifier = Modifier.fillMaxWidth()) {
                            item {
                                SegmentedListItem(
                                    headlineContent = {
                                        Text(
                                            stringResource(
                                                if (query.isBlank()) R.string.hp_no_scans else R.string.hp_search_no_result,
                                            ),
                                        )
                                    },
                                    supportingContent = {
                                        Text(
                                            stringResource(
                                                if (query.isBlank()) R.string.hp_scan_now else R.string.hp_search_no_result_hint,
                                            ),
                                        )
                                    },
                                )
                            }
                        }
                    } else {
                        groups.forEach { group ->
                            SegmentedColumn(modifier = Modifier.fillMaxWidth(), title = group.title) {
                                group.entries.forEach { entry ->
                                    item(key = entry.key) {
                                        SegmentedListItem(
                                            onClick = { onOpen(entry) },
                                            headlineContent = { Text(entry.title) },
                                            supportingContent = { Text(entry.subtitle) },
                                            leadingContent = { Icon(historyIcon(entry.kind), entry.title) },
                                            trailingContent = {
                                                Row {
                                                    PressableIconButton(onClick = { onRename(entry) }) {
                                                        Icon(
                                                            Icons.Rounded.Edit,
                                                            stringResource(R.string.hp_rename),
                                                            tint = MaterialTheme.colorScheme.onSurface,
                                                        )
                                                    }
                                                    PressableIconButton(onClick = { onDelete(entry) }) {
                                                        Icon(
                                                            Icons.Rounded.Delete,
                                                            stringResource(R.string.hp_delete),
                                                            tint = MaterialTheme.colorScheme.onSurface,
                                                        )
                                                    }
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(32.dp))
                }
            }
        }
    }
}

@Composable
private fun filterLabels(): List<String> = listOf(
    stringResource(R.string.hp_scan_history_all),
    stringResource(R.string.hp_scan_multi_title),
    stringResource(R.string.hp_scan_history_images),
    stringResource(R.string.hp_scan_history_idcard),
)

private fun filterEntries(entries: List<HistoryEntry>, filter: Int): List<HistoryEntry> =
    if (filter == FILTER_ALL) entries else entries.filter { it.kind == filter }

/** 关键字匹配：扫描/文档名称，忽略大小写。 */
private fun searchEntries(entries: List<HistoryEntry>, query: String): List<HistoryEntry> {
    val keyword = query.trim()
    if (keyword.isEmpty()) return entries
    return entries.filter { it.title.contains(keyword, ignoreCase = true) }
}

private fun groupByDay(entries: List<HistoryEntry>): List<EntryGroup> {
    val dayFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    return entries
        .groupBy { dayFormat.format(Date(it.time)) }
        .map { (day, list) -> EntryGroup(day, list) }
}

private fun historyIcon(kind: Int): ImageVector = when (kind) {
    FILTER_DOC -> Icons.Rounded.Folder
    FILTER_IMAGE -> Icons.Rounded.Image
    FILTER_IDCARD -> Icons.Rounded.Badge
    else -> Icons.AutoMirrored.Rounded.List
}

/**
 * 把旧的单图扫描记录（打印机扫描「保存」产生的 Scan）迁移成多页文档。
 *
 * 迁移后点击历史条目会进入与手机相机扫描完全一致的编辑器；
 * 文档 id 由记录 id 推导，重复打开不会生成副本。
 */
private fun migrateScanToDoc(context: android.content.Context, store: DocStore, scan: Scan): String? {
    val fixedId = "p" + scan.id
    store.findDoc(fixedId)?.let { return it.id }
    val source = scan.imageUri
    if (source.isBlank()) return null
    val uri = if (source.startsWith("content://")) android.net.Uri.parse(source) else null
    val isPdf = source.endsWith(".pdf", ignoreCase = true) ||
        (uri != null && runCatching { context.contentResolver.getType(uri) }.getOrNull() == "application/pdf")
    val doc = store.createDoc(
        name = scan.title,
        type = if (isPdf) Doc.TYPE_DOC else Doc.TYPE_PHOTO,
        id = fixedId,
        created = scan.createdAt,
    )
    var added = 0
    if (isPdf) {
        val bytes = runCatching {
            if (uri != null) {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            } else {
                java.io.File(source).readBytes()
            }
        }.getOrNull()
        if (bytes != null) {
            ScanOutputFormat.pdfPagesToBitmaps(bytes).forEach { bmp ->
                if (store.addPage(doc, bmp) != null) added++
                bmp.recycle()
            }
        }
    } else {
        val bmp = if (uri != null) {
            runCatching { BitmapUtil.decodeUri(context, uri) }.getOrNull()
        } else {
            BitmapUtil.decodeFile(source)
        }
        if (bmp != null) {
            if (store.addPage(doc, bmp) != null) added++
            bmp.recycle()
        }
    }
    if (added == 0) {
        store.deleteDoc(doc)
        return null
    }
    return doc.id
}
