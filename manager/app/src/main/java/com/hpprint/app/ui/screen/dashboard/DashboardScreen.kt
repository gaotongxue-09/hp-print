package com.hpprint.app.ui.screen.dashboard

import android.widget.Toast

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hpprint.app.BuildConfig
import com.hpprint.app.R
import com.hpprint.app.data.update.AppUpdateDownloader
import com.hpprint.app.data.model.hp.Printer
import com.hpprint.app.data.model.hp.PrinterStatus
import com.hpprint.app.data.model.hp.PrintJobStatus
import com.hpprint.app.data.model.hp.SupplyColor
import com.hpprint.app.data.model.hp.SupplyInfo
import com.hpprint.app.data.repository.SettingsRepositoryImpl
import com.hpprint.app.ui.LocalMainPagerState
import com.hpprint.app.ui.LocalUiMode
import com.hpprint.app.ui.UiMode
import com.hpprint.app.ui.component.WarningLevel
import com.hpprint.app.ui.component.dialog.rememberConfirmDialog
import com.hpprint.app.ui.component.launch.StaggerReveal
import com.hpprint.app.ui.component.glass.rememberPageScrollBehavior
import com.hpprint.app.ui.component.launch.staggerReveal
import com.hpprint.app.ui.component.material.ExpressiveScaffold
import com.hpprint.app.ui.component.material.SegmentedColumn
import com.hpprint.app.ui.component.material.SegmentedDropdownItem
import com.hpprint.app.ui.component.material.SegmentedItemContainer
import com.hpprint.app.ui.component.material.SegmentedListItem
import com.hpprint.app.ui.component.material.TonalCard
import com.hpprint.app.ui.component.material.expressiveTopAppBarColors
import com.hpprint.app.ui.component.miuix.WarningCard
import com.hpprint.app.ui.component.statustag.StatusTag
import com.hpprint.app.ui.hp.describeFile
import com.hpprint.app.ui.hp.HP_PRINT_DOC_MIME_TYPES
import com.hpprint.app.ui.hp.formatTimestamp
import com.hpprint.app.ui.hp.jobStatusColors
import com.hpprint.app.ui.component.InkRings
import com.hpprint.app.ui.component.icon
import com.hpprint.app.ui.hp.jobStatusLabel
import com.hpprint.app.ui.hp.printerStatusColors
import com.hpprint.app.ui.theme.isInDarkTheme
import com.hpprint.app.ui.hp.printerStatusLabel
import com.hpprint.app.ui.hp.supplyColorHex
import com.hpprint.app.ui.hp.supplyColorLabel
import com.hpprint.app.ui.navigation3.Navigator
import com.hpprint.app.ui.navigation3.PrintFile
import com.hpprint.app.ui.navigation3.Route
import com.hpprint.app.ui.screen.print.WebPrintDialog
import com.hpprint.app.ui.viewmodel.HomeDashboardViewModel
import com.hpprint.app.ui.util.checkNewVersion
import com.hpprint.app.ui.util.module.LatestVersionInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import com.hpprint.app.ui.util.PressableIconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.preference.ArrowPreference
import com.hpprint.app.ui.component.glass.GlassPageIconButton
import com.hpprint.app.ui.component.glass.GlassDialogActionButton
import com.hpprint.app.ui.component.glass.GlassDialogHost
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import com.hpprint.app.ui.component.glass.GlassPageTopAppBar
import com.hpprint.app.ui.component.glass.OverlayDropdownPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import top.yukonga.miuix.kmp.utils.overScrollVertical
import com.hpprint.app.ui.util.scrollEndVibration
import com.hpprint.app.ui.theme.LocalEnableBlur
import com.hpprint.app.ui.util.BlurredBar
import com.hpprint.app.ui.util.rememberBlurBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import com.hpprint.app.ui.component.glass.pageNestedScroll

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardPager(
    navigator: Navigator,
    bottomInnerPadding: Dp,
    isCurrentPage: Boolean = true,
) {
    val viewModel = viewModel<HomeDashboardViewModel>()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val mainState = LocalMainPagerState.current

    val docPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val files = uris.mapNotNull { uri ->
            val (kind, title) = describeFile(context, uri)
            kind?.let { PrintFile(it.name, uri.toString(), title) }
        }
        if (files.size < uris.size) {
            Toast.makeText(context, R.string.hp_print_unsupported_file, Toast.LENGTH_SHORT).show()
        }
        if (files.isNotEmpty()) {
            navigator.push(Route.PrintSetup(files = files))
        }
    }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            val files = uris.map { uri ->
                val (_, title) = describeFile(context, uri)
                PrintFile("IMAGE", uri.toString(), title, fromPhotoEntry = true)
            }
            navigator.push(Route.PrintSetup(files = files))
        }
    }

    var showWebPrint by remember { mutableStateOf(false) }

    when (LocalUiMode.current) {
        UiMode.Miuix -> DashboardMiuix(
            state = state,
            bottomInnerPadding = bottomInnerPadding,
            onPrintDocuments = { docPicker.launch(HP_PRINT_DOC_MIME_TYPES) },
            onPrintPhotos = { photoPicker.launch(arrayOf("image/*")) },
            onWebPrint = { showWebPrint = true },
            onScan = { mainState.animateToPage(2) },
            onManagePrinters = { navigator.push(Route.AddPrinter) },
            onSelectPrinter = viewModel::setDefault,
            onRenamePrinter = viewModel::renamePrinter,
            onRefreshPrinters = viewModel::refreshPrinters,
            isRefreshing = isRefreshing,
        )

        UiMode.Material -> DashboardMaterial(
            state = state,
            bottomInnerPadding = bottomInnerPadding,
            onPrintDocuments = { docPicker.launch(HP_PRINT_DOC_MIME_TYPES) },
            onPrintPhotos = { photoPicker.launch(arrayOf("image/*")) },
            onWebPrint = { showWebPrint = true },
            onScan = { mainState.animateToPage(2) },
            onManagePrinters = { navigator.push(Route.AddPrinter) },
            onSelectPrinter = viewModel::setDefault,
            onRenamePrinter = viewModel::renamePrinter,
            onRefreshPrinters = viewModel::refreshPrinters,
            isRefreshing = isRefreshing,
        )
    }

    WebPrintDialog(show = showWebPrint, onDismissRequest = { showWebPrint = false })
}

private data class DashboardActions(
    val onPrintDocuments: () -> Unit,
    val onPrintPhotos: () -> Unit,
    val onWebPrint: () -> Unit,
    val onScan: () -> Unit,
    val onManagePrinters: () -> Unit,
)

// 打印机是否正在执行工作任务：有排队/打印中的作业，或打印机自身处于忙碌状态。
private fun isPrinterWorking(state: com.hpprint.app.ui.viewmodel.HomeDashboardUiState): Boolean =
    state.defaultPrinter?.status == PrinterStatus.BUSY ||
        state.recentJobs.any { it.status == PrintJobStatus.QUEUED || it.status == PrintJobStatus.PRINTING }

// 提示卡配色沿用 WarningLevel.Notice 的通用配色（与原样式一致）。
@Composable
private fun KeepForegroundNoticeMiuix() {
    WarningCard(
        message = stringResource(R.string.hp_keep_foreground),
        modifier = Modifier.fillMaxWidth(),
        level = WarningLevel.Notice,
    )
}

@Composable
private fun KeepForegroundNoticeMaterial() {
    TonalCard(
        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
    ) {
        Text(
            text = stringResource(R.string.hp_keep_foreground),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        )
    }
}

@Composable
private fun UpdateNotice() {
    val context = LocalContext.current
    val settings = remember { SettingsRepositoryImpl() }
    var latest by remember { mutableStateOf<LatestVersionInfo?>(null) }
    val info = latest

    val download = {
        info?.takeIf { it.downloadUrl.isNotBlank() }?.let { latestInfo ->
            AppUpdateDownloader.start(context, latestInfo.downloadUrl, latestInfo.versionName)
        }
        Unit
    }
    val dialog = rememberConfirmDialog(onConfirm = download)

    LaunchedEffect(Unit) {
        if (!settings.checkUpdate) return@LaunchedEffect
        val found = withContext(Dispatchers.IO) { checkNewVersion() }
        if (found.versionCode > BuildConfig.VERSION_CODE) latest = found
    }

    if (info != null && info.versionCode > BuildConfig.VERSION_CODE) {
        WarningCard(
            message = stringResource(R.string.new_version_available, info.versionCode),
            modifier = Modifier.fillMaxWidth(),
            level = WarningLevel.Notice,
            onClick = {
                if (info.changelog.isBlank()) {
                    download()
                } else {
                    dialog.showConfirm(
                        title = context.getString(R.string.module_changelog),
                        content = info.changelog,
                        markdown = true,
                        confirm = context.getString(R.string.module_update),
                    )
                }
            },
        )
    }
}

@Composable
private fun DashboardMiuix(
    state: com.hpprint.app.ui.viewmodel.HomeDashboardUiState,
    bottomInnerPadding: Dp,
    onPrintDocuments: () -> Unit,
    onPrintPhotos: () -> Unit,
    onWebPrint: () -> Unit,
    onScan: () -> Unit,
    onManagePrinters: () -> Unit,
    onSelectPrinter: (String) -> Unit,
    onRenamePrinter: (String, String) -> Unit,
    onRefreshPrinters: () -> Unit,
    isRefreshing: Boolean,
) {
    val scrollBehavior = rememberPageScrollBehavior()
    val enableBlur = LocalEnableBlur.current
    val backdrop = rememberBlurBackdrop(enableBlur)
    Scaffold(
        topBar = {
            GlassPageTopAppBar(
                title = stringResource(R.string.app_name),
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                actions = {
                    GlassPageIconButton(onClick = onRefreshPrinters, enabled = !isRefreshing) {
                        Icon(
                            Icons.Rounded.Refresh,
                            stringResource(R.string.hp_refresh),
                            tint = MiuixTheme.colorScheme.onBackground.copy(alpha = if (isRefreshing) 0.4f else 1f),
                        )
                    }
                },
            )
        },
        popupHost = { },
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
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(top = 12.dp),
                ) {
                    if (isPrinterWorking(state)) {
                        UpdateNotice()
                        KeepForegroundNoticeMiuix()
                    }
                    StaggerReveal(0) {
                        PrinterStatusCardMiuix(state, onManagePrinters, onRenamePrinter)
                    }
                    StaggerReveal(1) {
                        InkLevelsMiuix(state.defaultPrinter)
                    }
                    if (state.allPrinters.size > 1) {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            OverlayDropdownPreference(
                                title = stringResource(R.string.hp_default_printer),
                                summary = state.defaultPrinter?.name ?: "",
                                items = state.allPrinters.map { it.name },
                                startAction = {
                                    Icon(Icons.Filled.Print, stringResource(R.string.hp_default_printer), modifier = Modifier.padding(end = 6.dp))
                                },
                                selectedIndex = state.allPrinters.indexOfFirst { it.id == state.defaultPrinter?.id }.coerceAtLeast(0),
                                onSelectedIndexChange = { idx -> state.allPrinters.getOrNull(idx)?.let { onSelectPrinter(it.id) } },
                            )
                        }
                    }
                    StaggerReveal(2) {
                        QuickActionsMiuix(
                            actions = DashboardActions(onPrintDocuments, onPrintPhotos, onWebPrint, onScan, onManagePrinters),
                        )
                    }
                    Spacer(Modifier.height(bottomInnerPadding))
                }
            }
            }
        }
    }
}

@Composable
private fun PrinterStatusCardMiuix(
    state: com.hpprint.app.ui.viewmodel.HomeDashboardUiState,
    onManagePrinters: () -> Unit,
    onRenamePrinter: (String, String) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    var renameText by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<Printer?>(null) }
    val printer = state.defaultPrinter
    if (printer == null) {
        Card(
            onClick = onManagePrinters,
            showIndication = true,
            pressFeedbackType = PressFeedbackType.Tilt,
        ) {
            BasicComponent(
                title = stringResource(R.string.hp_no_printer),
                summary = stringResource(R.string.hp_add_printer),
                startAction = {
                    Icon(
                        Icons.Rounded.Warning,
                        stringResource(R.string.hp_no_printer),
                        modifier = Modifier.padding(end = 16.dp),
                        tint = MiuixTheme.colorScheme.onBackground,
                    )
                },
            )
        }
        return
    }

    val working = printer.status == PrinterStatus.ONLINE ||
        printer.status == PrinterStatus.IDLE ||
        printer.status == PrinterStatus.BUSY
    val dark = isInDarkTheme()
    val iconColor = when {
        working && dark -> Color(0xFF7FE39A)
        working -> Color(0xFF36D167)
        dark -> Color(0xFFFF8A84)
        else -> Color(0xFFF72727)
    }
    val containerColor = when {
        working && dark -> Color(0xFF1B2E22)
        working -> Color(0xFFDFFAE4)
        dark -> Color(0xFF3A2020)
        else -> Color(0xFFF8E2E2)
    }
    val textColor = MiuixTheme.colorScheme.onSurface
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.defaultColors(color = containerColor),
            onClick = onManagePrinters,
            onLongPress = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                renameText = printer.name
                renameTarget = printer
            },
            showIndication = true,
            pressFeedbackType = PressFeedbackType.Tilt,
        ) {
            Box(modifier = Modifier.fillMaxWidth().height(128.dp)) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .offset(x = 52.dp, y = 28.dp),
                    contentAlignment = Alignment.BottomEnd,
                ) {
                    Icon(
                        modifier = Modifier.size(144.dp),
                        imageVector = if (working) Icons.Rounded.CheckCircleOutline else Icons.Rounded.Cancel,
                        tint = iconColor,
                        contentDescription = null,
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 22.dp, top = 20.dp, end = 118.dp, bottom = 18.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        top.yukonga.miuix.kmp.basic.Text(
                            text = printer.name,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = textColor,
                        )
                        top.yukonga.miuix.kmp.basic.Text(
                            text = printer.model,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = textColor.copy(alpha = 0.72f),
                        )
                    }
                    top.yukonga.miuix.kmp.basic.Text(
                        text = printerStatusLabel(printer.status),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = textColor.copy(alpha = 0.78f),
                    )
                }
            }
        }
        if (state.recentJobs.isNotEmpty()) {
            val (dbg, dfg) = jobStatusColors(state.recentJobs.first().status, isInDarkTheme())
            Card(modifier = Modifier.fillMaxWidth()) {
                BasicComponent(
                    title = state.recentJobs.first().title,
                    summary = "${stringResource(R.string.hp_print_to)} · ${jobStatusLabel(state.recentJobs.first().status)}",
                    startAction = {
                        Icon(
                            state.recentJobs.first().kind.icon(),
                            state.recentJobs.first().title,
                            modifier = Modifier.padding(end = 12.dp),
                            tint = MiuixTheme.colorScheme.onBackground,
                        )
                    },
                    endActions = {
                        StatusTag(label = jobStatusLabel(state.recentJobs.first().status), backgroundColor = dbg, contentColor = dfg)
                    },
                )
            }
        }

        RenamePrinterDialogMiuix(
            show = renameTarget != null,
            name = renameText,
            onDismiss = { renameTarget = null },
            onConfirm = { newName ->
                renameTarget?.let { onRenamePrinter(it.id, newName) }
                renameTarget = null
            },
        )
    }
}

@Composable
private fun RenamePrinterDialogMiuix(
    show: Boolean,
    name: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    // 弹窗内容位于独立组合作用域，使用弹窗内局部状态保证输入实时刷新
    var localName by remember(show) { mutableStateOf(name) }
    GlassDialogHost(
        show = show,
        title = stringResource(R.string.hp_rename_printer),
        onDismissRequest = onDismiss,
    ) {
        top.yukonga.miuix.kmp.basic.TextField(
            value = localName,
            onValueChange = { localName = it },
            maxLines = 1,
            modifier = Modifier.padding(bottom = 16.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            GlassDialogActionButton(
                text = stringResource(R.string.hp_cancel),
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
            )
            GlassDialogActionButton(
                text = stringResource(R.string.hp_save),
                onClick = { onConfirm(localName.trim()) },
                modifier = Modifier.weight(1f),
                role = GlassDialogButtonRole.Primary,
            )
        }
    }
}

@Composable
private fun InkLevelsMiuix(printer: Printer?) {
    if (printer == null) return
    val supplies = printer.supplies
    if (supplies.isEmpty()) return
    Card(modifier = Modifier.fillMaxWidth()) {
        BasicComponent(title = stringResource(R.string.hp_ink_level))
        InkRings(
            supplies = supplies,
            secondaryColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            isDark = MiuixTheme.colorScheme.surface.luminance() < 0.5f,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 20.dp),
        )
    }
}

/** 墨水量圆环（首页与打印机详情共用，实现见 ui/component/InkRings.kt）。 */

@Composable
private fun QuickActionsMiuix(actions: DashboardActions) {
    Card(modifier = Modifier.fillMaxWidth()) {
        ArrowPreference(
            title = stringResource(R.string.hp_print_documents),
            summary = stringResource(R.string.hp_documents_hint),
            startAction = { Icon(Icons.Filled.Description, stringResource(R.string.hp_print_documents), modifier = Modifier.padding(end = 12.dp)) },
            onClick = actions.onPrintDocuments,
        )
        ArrowPreference(
            title = stringResource(R.string.hp_print_photos),
            summary = stringResource(R.string.hp_photos_hint),
            startAction = { Icon(Icons.Filled.Image, stringResource(R.string.hp_print_photos), modifier = Modifier.padding(end = 12.dp)) },
            onClick = actions.onPrintPhotos,
        )
        ArrowPreference(
            title = stringResource(R.string.hp_web_print),
            summary = stringResource(R.string.hp_web_print_hint),
            startAction = { Icon(Icons.Filled.Language, stringResource(R.string.hp_web_print), modifier = Modifier.padding(end = 12.dp)) },
            onClick = actions.onWebPrint,
        )
        ArrowPreference(
            title = stringResource(R.string.hp_start_scan),
            summary = stringResource(R.string.hp_scan_hint),
            startAction = { Icon(Icons.Rounded.DocumentScanner, stringResource(R.string.hp_start_scan), modifier = Modifier.padding(end = 12.dp)) },
            onClick = actions.onScan,
        )
    }
}

@Composable
private fun DashboardMaterial(
    state: com.hpprint.app.ui.viewmodel.HomeDashboardUiState,
    bottomInnerPadding: Dp,
    onPrintDocuments: () -> Unit,
    onPrintPhotos: () -> Unit,
    onWebPrint: () -> Unit,
    onScan: () -> Unit,
    onManagePrinters: () -> Unit,
    onSelectPrinter: (String) -> Unit,
    onRenamePrinter: (String, String) -> Unit,
    onRefreshPrinters: () -> Unit,
    isRefreshing: Boolean,
) {
    val scrollBehavior = rememberPageScrollBehavior()
    val haptic = LocalHapticFeedback.current
    var renameText by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<Printer?>(null) }
    val backdrop = rememberLayerBackdrop()
    ExpressiveScaffold(
        topBar = {
            GlassPageTopAppBar(
                title = stringResource(R.string.app_name),
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                actions = {
                    GlassPageIconButton(onClick = onRefreshPrinters, enabled = !isRefreshing) {
                        Icon(
                            Icons.Rounded.Refresh,
                            stringResource(R.string.hp_refresh),
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (isRefreshing) 0.4f else 1f),
                        )
                    }
                },
            )
        },
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .layerBackdrop(backdrop)
                .padding(innerPadding)
                .pageNestedScroll(scrollBehavior)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            if (isPrinterWorking(state)) {
                UpdateNotice()
                KeepForegroundNoticeMaterial()
            }
            val printer = state.defaultPrinter
            if (printer == null) {
                TonalCard(modifier = Modifier.staggerReveal(0), onClick = onManagePrinters) {
                    SegmentedListItem(
                        onClick = onManagePrinters,
                        headlineContent = { Text(stringResource(R.string.hp_no_printer)) },
                        supportingContent = { Text(stringResource(R.string.hp_add_printer)) },
                        leadingContent = { Icon(Icons.Rounded.Warning, stringResource(R.string.hp_no_printer)) },
                    )
                }
            } else {
                val (bg, fg) = printerStatusColors(printer.status, isInDarkTheme())
                val working = printer.status == PrinterStatus.ONLINE || printer.status == PrinterStatus.BUSY
                TonalCard(
                    modifier = Modifier.staggerReveal(0),
                    containerColor = bg,
                    contentColor = fg,
                    onClick = onManagePrinters,
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        renameText = printer.name
                        renameTarget = printer
                    },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = printer.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = fg,
                            )
                            Text(
                                text = printer.model,
                                style = MaterialTheme.typography.bodySmall,
                                color = fg.copy(alpha = 0.75f),
                            )
                        }
                        AssistChip(
                            onClick = onManagePrinters,
                            colors = AssistChipDefaults.assistChipColors(
                                labelColor = fg,
                                leadingIconContentColor = fg,
                            ),
                            label = { Text(printerStatusLabel(printer.status)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (working) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                                    contentDescription = null,
                                )
                            },
                        )
                    }
                }
            }

            state.defaultPrinter?.takeIf { it.supplies.isNotEmpty() }?.let { printer ->
                SegmentedColumn(modifier = Modifier.fillMaxWidth(), title = stringResource(R.string.hp_ink_level)) {
                    item {
                        SegmentedItemContainer {
                            InkRings(
                                supplies = printer.supplies,
                                secondaryColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                            )
                        }
                    }
                }
            }

            if (state.allPrinters.size > 1) {
                SegmentedColumn(modifier = Modifier.fillMaxWidth()) {
                    item {
                        SegmentedDropdownItem(
                            icon = Icons.Filled.Print,
                            title = stringResource(R.string.hp_default_printer),
                            summary = state.defaultPrinter?.name ?: "",
                            items = state.allPrinters.map { it.name },
                            selectedIndex = state.allPrinters.indexOfFirst { it.id == state.defaultPrinter?.id }.coerceAtLeast(0),
                            onItemSelected = { idx -> state.allPrinters.getOrNull(idx)?.let { onSelectPrinter(it.id) } },
                        )
                    }
                }
            }

            SegmentedColumn(modifier = Modifier.fillMaxWidth().staggerReveal(1)) {
                item {
                    SegmentedListItem(
                        onClick = onPrintDocuments,
                        headlineContent = { Text(stringResource(R.string.hp_print_documents)) },
                        supportingContent = { Text(stringResource(R.string.hp_documents_hint)) },
                        leadingContent = { Icon(Icons.Filled.Description, stringResource(R.string.hp_print_documents)) },
                        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
                    )
                }
                item {
                    SegmentedListItem(
                        onClick = onPrintPhotos,
                        headlineContent = { Text(stringResource(R.string.hp_print_photos)) },
                        supportingContent = { Text(stringResource(R.string.hp_photos_hint)) },
                        leadingContent = { Icon(Icons.Filled.Image, stringResource(R.string.hp_print_photos)) },
                        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
                    )
                }
                item {
                    SegmentedListItem(
                        onClick = onWebPrint,
                        headlineContent = { Text(stringResource(R.string.hp_web_print)) },
                        supportingContent = { Text(stringResource(R.string.hp_web_print_hint)) },
                        leadingContent = { Icon(Icons.Filled.Language, stringResource(R.string.hp_web_print)) },
                        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
                    )
                }
                item {
                    SegmentedListItem(
                        onClick = onScan,
                        headlineContent = { Text(stringResource(R.string.hp_start_scan)) },
                        supportingContent = { Text(stringResource(R.string.hp_scan_hint)) },
                        leadingContent = { Icon(Icons.Rounded.DocumentScanner, stringResource(R.string.hp_start_scan)) },
                        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
                    )
                }
            }

            Spacer(
                Modifier.height(
                    bottomInnerPadding + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
                ),
            )
        }

        if (renameTarget != null) {
            AlertDialog(
                onDismissRequest = { renameTarget = null },
                title = { Text(stringResource(R.string.hp_rename_printer)) },
                text = {
                    OutlinedTextField(
                        value = renameText,
                        onValueChange = { renameText = it },
                        label = { Text(stringResource(R.string.hp_printer_name)) },
                        singleLine = true,
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        renameTarget?.let { onRenamePrinter(it.id, renameText.trim()) }
                        renameTarget = null
                    }) { Text(stringResource(R.string.hp_save)) }
                },
                dismissButton = {
                    TextButton(onClick = { renameTarget = null }) {
                        Text(stringResource(R.string.hp_cancel))
                    }
                },
            )
        }
    }
}
