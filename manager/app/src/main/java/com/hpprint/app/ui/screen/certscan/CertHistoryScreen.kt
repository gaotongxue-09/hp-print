package com.hpprint.app.ui.screen.certscan

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hpprint.app.R
import com.hpprint.app.data.scan.core.CertEntry
import com.hpprint.app.data.scan.core.CertStore
import com.hpprint.app.ui.LocalUiMode
import com.hpprint.app.ui.UiMode
import com.hpprint.app.ui.component.dialog.RenameDialog
import com.hpprint.app.ui.component.glass.GlassPageIconButton
import com.hpprint.app.ui.component.glass.GlassPageTopAppBar
import com.hpprint.app.ui.component.material.ExpressiveScaffold
import com.hpprint.app.ui.component.material.SegmentedColumn
import com.hpprint.app.ui.component.material.SegmentedListItem
import com.hpprint.app.ui.component.material.TopBarBackButton
import com.hpprint.app.ui.component.material.expressiveTopAppBarColors
import com.hpprint.app.ui.navigation3.LocalNavigator
import com.hpprint.app.ui.theme.LocalEnableBlur
import com.hpprint.app.ui.util.PressableIconButton
import com.hpprint.app.ui.util.rememberBlurBackdrop
import com.hpprint.app.ui.util.scrollEndVibration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.hpprint.app.ui.component.glass.pageNestedScroll
import com.hpprint.app.ui.component.glass.rememberPageScrollBehavior

/** 证件历史页回传给证件扫描页的结果键：值为 [CertEntry.id]。 */
internal const val CERT_HISTORY_RESULT_KEY = "cert_history_result"

/**
 * 已加密保存的证件历史：封面预览 + 名称 + 类型/时间，支持重命名与删除。
 * 点击条目把 id 回传给证件扫描页并返回。
 */
@Composable
fun CertHistoryScreen() {
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { CertStore.get(context) }

    var entries by remember { mutableStateOf<List<CertEntry>>(emptyList()) }
    val thumbs = remember { mutableStateMapOf<String, Bitmap?>() }
    var renaming by remember { mutableStateOf<CertEntry?>(null) }

    fun refresh() {
        scope.launch {
            val list = withContext(Dispatchers.IO) { store.entries() }
            entries = list
            list.forEach { entry ->
                if (!thumbs.containsKey(entry.id)) {
                    thumbs[entry.id] = withContext(Dispatchers.IO) { store.thumb(entry, 300) }
                }
            }
        }
    }

    LaunchedEffect(Unit) { refresh() }

    val onOpen: (CertEntry) -> Unit = { entry ->
        navigator.setResult(CERT_HISTORY_RESULT_KEY, entry.id)
    }
    val onDelete: (CertEntry) -> Unit = { entry ->
        scope.launch {
            withContext(Dispatchers.IO) { store.delete(entry) }
            thumbs.remove(entry.id)
            refresh()
        }
    }
    val onBack = { navigator.pop() }

    when (LocalUiMode.current) {
        UiMode.Miuix -> CertHistoryMiuix(
            entries = entries,
            thumbs = thumbs,
            onOpen = onOpen,
            onRename = { renaming = it },
            onDelete = onDelete,
            onBack = onBack,
        )

        UiMode.Material -> CertHistoryMaterial(
            entries = entries,
            thumbs = thumbs,
            onOpen = onOpen,
            onRename = { renaming = it },
            onDelete = onDelete,
            onBack = onBack,
        )
    }

    renaming?.let { target ->
        RenameDialog(
            show = true,
            initial = target.name.ifBlank { context.getString(target.kind.labelRes) },
            onConfirm = { name ->
                renaming = null
                scope.launch {
                    withContext(Dispatchers.IO) { store.rename(target, name) }
                    refresh()
                }
            },
            onDismiss = { renaming = null },
        )
    }
}

@Composable
private fun CertHistoryMiuix(
    entries: List<CertEntry>,
    thumbs: Map<String, Bitmap?>,
    onOpen: (CertEntry) -> Unit,
    onRename: (CertEntry) -> Unit,
    onDelete: (CertEntry) -> Unit,
    onBack: () -> Unit,
) {
    val enableBlur = LocalEnableBlur.current
    val backdrop = rememberBlurBackdrop(enableBlur)
    val scrollBehavior = rememberPageScrollBehavior()
    val groups = remember(entries) { groupCerts(entries) }

    Scaffold(
        topBar = {
            GlassPageTopAppBar(
                title = stringResource(R.string.hp_cert_history),
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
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
    ) { innerPadding ->
        Box(modifier = if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier) {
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
            ) {
                if (groups.isEmpty()) {
                    item(key = "empty") {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            BasicComponent(
                                title = stringResource(R.string.hp_cert_history),
                                summary = stringResource(R.string.hp_cert_history_empty),
                            )
                        }
                    }
                } else {
                    groups.forEach { (day, list) ->
                        item(key = "header_$day") {
                            Text(
                                text = day,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(start = 4.dp, top = 16.dp, bottom = 2.dp),
                            )
                        }
                        item(key = "card_$day") {
                            Card(modifier = Modifier.fillMaxWidth()) {
                                list.forEach { entry ->
                                    BasicComponent(
                                        title = entryTitle(entry),
                                        summary = entrySubtitle(entry),
                                        onClick = { onOpen(entry) },
                                        startAction = { CertThumbMiuix(thumbs[entry.id]) },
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
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CertHistoryMaterial(
    entries: List<CertEntry>,
    thumbs: Map<String, Bitmap?>,
    onOpen: (CertEntry) -> Unit,
    onRename: (CertEntry) -> Unit,
    onDelete: (CertEntry) -> Unit,
    onBack: () -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    val groups = remember(entries) { groupCerts(entries) }

    ExpressiveScaffold(
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.hp_cert_history)) },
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
                .verticalScroll(rememberScrollState())
                .scrollEndVibration()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Spacer(Modifier.height(8.dp))
            if (groups.isEmpty()) {
                SegmentedColumn(modifier = Modifier.fillMaxWidth()) {
                    item {
                        SegmentedListItem(
                            headlineContent = { Text(stringResource(R.string.hp_cert_history)) },
                            supportingContent = {
                                Text(stringResource(R.string.hp_cert_history_empty))
                            },
                        )
                    }
                }
            } else {
                groups.forEach { (day, list) ->
                    SegmentedColumn(modifier = Modifier.fillMaxWidth(), title = day) {
                        list.forEach { entry ->
                            item(key = entry.id) {
                                SegmentedListItem(
                                    onClick = { onOpen(entry) },
                                    headlineContent = { Text(entryTitle(entry)) },
                                    supportingContent = { Text(entrySubtitle(entry)) },
                                    leadingContent = { CertThumbMaterial(thumbs[entry.id]) },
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

@Composable
private fun CertThumbMiuix(thumb: Bitmap?) {
    if (thumb != null) {
        Image(
            bitmap = thumb.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .padding(end = 12.dp)
                .size(48.dp)
                .clip(RoundedCornerShape(10.dp)),
        )
    } else {
        Icon(
            Icons.Rounded.Badge,
            contentDescription = null,
            modifier = Modifier.padding(end = 12.dp),
            tint = MiuixTheme.colorScheme.onBackground,
        )
    }
}

@Composable
private fun CertThumbMaterial(thumb: Bitmap?) {
    if (thumb != null) {
        Image(
            bitmap = thumb.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)),
        )
    } else {
        Icon(Icons.Rounded.Badge, contentDescription = null)
    }
}

@Composable
private fun entryTitle(entry: CertEntry): String =
    entry.name.ifBlank { stringResource(entry.kind.labelRes) }

@Composable
private fun entrySubtitle(entry: CertEntry): String {
    val time = remember(entry.created) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(entry.created))
    }
    return stringResource(entry.kind.labelRes) + " · " + time
}

private fun groupCerts(entries: List<CertEntry>): List<Pair<String, List<CertEntry>>> {
    val dayFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    return entries.groupBy { dayFormat.format(Date(it.created)) }.map { (day, list) -> day to list }
}
