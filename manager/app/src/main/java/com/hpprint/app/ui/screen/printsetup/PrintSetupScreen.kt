package com.hpprint.app.ui.screen.printsetup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.captionBar
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hpprint.app.R
import com.hpprint.app.data.model.hp.PrintJobKind
import com.hpprint.app.ui.LocalUiMode
import com.hpprint.app.ui.UiMode
import com.hpprint.app.ui.theme.LocalEnableBlur
import com.hpprint.app.ui.util.mediaTypeLabel
import com.hpprint.app.ui.util.rememberBlurBackdrop
import com.hpprint.app.ui.util.scrollEndVibration
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import com.hpprint.app.ui.component.glass.GlassPageIconButton
import com.hpprint.app.ui.component.glass.GlassPageTopAppBar
import com.hpprint.app.ui.component.material.ExpressiveScaffold
import com.hpprint.app.ui.component.material.SegmentedColumn
import com.hpprint.app.ui.component.material.SegmentedDropdownItem
import com.hpprint.app.ui.component.material.SegmentedListItem
import com.hpprint.app.ui.component.material.SegmentedSwitchItem
import com.hpprint.app.ui.util.MediaTypes
import com.hpprint.app.ui.component.material.SegmentedTextField
import com.hpprint.app.ui.component.material.ExpressiveConfirmDialog
import com.hpprint.app.ui.component.miuix.SuperEditArrow
import com.hpprint.app.ui.navigation3.LocalNavigator
import com.hpprint.app.ui.navigation3.PrintFile
import com.hpprint.app.ui.navigation3.Route
import com.hpprint.app.ui.viewmodel.COLOR_MODES
import com.hpprint.app.ui.viewmodel.DUPLEX_MODES
import com.hpprint.app.ui.viewmodel.ORIENTATION_OPTIONS
import com.hpprint.app.ui.viewmodel.PAGE_RANGE_MODES
import com.hpprint.app.ui.viewmodel.QUALITY_OPTIONS
import com.hpprint.app.ui.viewmodel.PrintSetupViewModel
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.preference.ArrowPreference
import com.hpprint.app.ui.component.glass.GlassDialogActionButton
import com.hpprint.app.ui.component.glass.GlassDialogHost
import com.hpprint.app.ui.component.glass.glassMotionNode
import com.hpprint.app.ui.component.material.ExpressiveDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import com.hpprint.app.ui.component.glass.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.hpprint.app.ui.component.glass.pageNestedScroll
import com.hpprint.app.ui.component.glass.rememberPageScrollBehavior

@Composable
fun PrintSetupScreen(
    files: List<PrintFile>,
    webUrl: String,
) {
    val viewModel = viewModel<PrintSetupViewModel>()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val navigator = LocalNavigator.current

    // 每次进入打印设置页套用一次默认打印设置；页内仍可临时修改。
    LaunchedEffect(Unit) { viewModel.applyDefaults() }

    // 无边距只对「打印照片」入口可见：先把入口类型告诉 ViewModel，再据此决定开关显示。
    val photoEntry = files.isNotEmpty() && files.all { it.fromPhotoEntry }
    // 证件照排版等入口固定有边距：既不出开关，也不允许无边距。
    val borderlessAllowed = files.all { it.allowBorderless }
    LaunchedEffect(photoEntry, borderlessAllowed) {
        viewModel.setPhotoEntry(photoEntry, borderlessAllowed)
    }

    val titles = files.map { fileTitle(it) }
    val kinds = files.map { runCatching { PrintJobKind.valueOf(it.kind) }.getOrDefault(PrintJobKind.PDF) }
    val sourceUris = files.map { it.sourceUri }

    val onPrint = {
        viewModel.dispatch(
            titles = titles,
            kinds = kinds,
            sourceUris = sourceUris,
            webUrl = webUrl,
            fromPhotoEntry = photoEntry,
        ) {
            navigator.pop()
        }
    }
    // 预览跟随当前页码范围：改完范围再点预览，看到的就是要打的那几页。
    val onPreview = {
        navigator.push(
            Route.PrintPreview(
                files = files,
                webUrl = webUrl,
                pageRange = state.pageRange,
                pageStart = state.pageStart,
                pageEnd = state.pageEnd,
                paperSize = state.paperSize,
                scaleToPaper = state.scaleToPaper,
            ),
        )
    }

    var showPinDialog by remember { mutableStateOf(false) }
    val onRequestPin = { showPinDialog = true }

    when (LocalUiMode.current) {
        UiMode.Miuix -> PrintSetupMiuix(state, files, viewModel, onPrint, onPreview, onRequestPin, { navigator.pop() })
        UiMode.Material -> PrintSetupMaterial(state, files, viewModel, onPrint, onPreview, onRequestPin, { navigator.pop() })
    }

    PrintPinDialog(
        show = showPinDialog,
        initial = state.pin,
        minLength = state.minPinLength,
        maxLength = state.maxPinLength,
        onConfirm = { pin ->
            viewModel.setPin(pin)
            showPinDialog = false
        },
        onDismiss = { showPinDialog = false },
    )

    // 纸张与纸盒里的纸不一致：打印机很可能直接取消作业（空吐一张白纸），先让用户确认。
    if (state.paperMismatch.isNotBlank()) {
        val message = stringResource(
            R.string.hp_paper_mismatch_message,
            state.paperMismatch,
            state.paperSize,
        )
        when (LocalUiMode.current) {
            UiMode.Miuix -> GlassDialogHost(
                show = true,
                title = stringResource(R.string.hp_paper_mismatch_title),
                onDismissRequest = { viewModel.cancelPaperMismatch() },
            ) {
                Column {
                    MiuixText(
                        text = message,
                        fontSize = 14.sp,
                        modifier = Modifier.glassMotionNode(key = "dialog_message", pressEffect = true),
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        GlassDialogActionButton(
                            modifier = Modifier.weight(1f),
                            text = stringResource(R.string.hp_paper_mismatch_cancel),
                            onClick = { viewModel.cancelPaperMismatch() },
                        )
                        GlassDialogActionButton(
                            modifier = Modifier.weight(1f),
                            text = stringResource(R.string.hp_paper_mismatch_continue),
                            onClick = { viewModel.confirmPaperMismatch() },
                            role = GlassDialogButtonRole.Primary,
                        )
                    }
                }
            }
            UiMode.Material -> ExpressiveConfirmDialog(
                title = stringResource(R.string.hp_paper_mismatch_title),
                confirmText = stringResource(R.string.hp_paper_mismatch_continue),
                onConfirm = { viewModel.confirmPaperMismatch() },
                onDismiss = { viewModel.cancelPaperMismatch() },
                message = message,
                dismissText = stringResource(R.string.hp_paper_mismatch_cancel),
            )
        }
    }
}

private fun fileTitle(file: PrintFile): String =
    file.title.ifBlank { file.sourceUri.substringAfterLast('/').ifBlank { "Document" } }

@Composable
private fun colorModeLabel(key: String): String =
    stringResource(if (key == "color") R.string.hp_color else R.string.hp_grayscale)

@Composable
private fun duplexLabel(key: String): String = when (key) {
    "long" -> stringResource(R.string.hp_duplex_long)
    "short" -> stringResource(R.string.hp_duplex_short)
    "manual" -> stringResource(R.string.hp_duplex_manual)
    else -> stringResource(R.string.hp_duplex_off)
}

@Composable
private fun qualityLabel(value: Int): String = when (value) {
    3 -> stringResource(R.string.hp_quality_draft)
    5 -> stringResource(R.string.hp_quality_high)
    else -> stringResource(R.string.hp_quality_normal)
}

@Composable
private fun orientationLabel(value: Int): String =
    stringResource(if (value == 3) R.string.hp_orientation_portrait else R.string.hp_orientation_landscape)

@Composable
private fun PrintSetupMiuix(
    state: com.hpprint.app.ui.viewmodel.PrintSetupUiState,
    files: List<PrintFile>,
    viewModel: PrintSetupViewModel,
    onPrint: () -> Unit,
    onPreview: () -> Unit,
    onRequestPin: () -> Unit,
    onBack: () -> Unit,
) {
    val colorItems = state.colorModes.map { colorModeLabel(it) }
    val duplexItems = state.effectiveDuplexModes.map { duplexLabel(it) }
    val qualityItems = state.qualities.map { qualityLabel(it) }
    val orientationItems = state.orientations.map { orientationLabel(it) }
    val rangeItems = listOf(
        stringResource(R.string.hp_page_range_all),
        stringResource(R.string.hp_page_range_custom),
        stringResource(R.string.hp_page_range_odd),
        stringResource(R.string.hp_page_range_even),
    )
    val showColor = state.colorModes.size > 1
    val showPaper = state.paperSizes.size > 1
    val showDuplex = state.effectiveDuplexModes.size > 1
    val showQuality = state.qualities.size > 1
    // 「缩放至当前纸张大小」只在打印文档入口选图片时出现；照片入口用无边距语义，其它类型不适用。
    val showScaleToPaper = !state.photoEntry &&
        files.any { it.kind == PrintJobKind.IMAGE.name }
    val showOrientation = state.orientations.size > 1
    val showCopies = state.maxCopies > 1
    val enableBlur = LocalEnableBlur.current
    val backdrop = rememberBlurBackdrop(enableBlur)
    val scrollBehavior = rememberPageScrollBehavior()
    Scaffold(
        topBar = {
            GlassPageTopAppBar(
                title = stringResource(R.string.hp_print_setup),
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
        contentWindowInsets = WindowInsets.systemBars.add(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)
                .fillMaxSize()
                .padding(innerPadding)
                .scrollEndVibration()
                .overScrollVertical()
                .pageNestedScroll(scrollBehavior)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Card(modifier = Modifier.padding(top = 12.dp).fillMaxWidth()) {
                files.forEach { file ->
                    val name = fileTitle(file)
                    top.yukonga.miuix.kmp.basic.BasicComponent(
                        title = name,
                        summary = stringResource(R.string.hp_source_file),
                        startAction = {
                            Icon(
                                Icons.Rounded.Description,
                                name,
                                modifier = Modifier.padding(end = 12.dp),
                                tint = MiuixTheme.colorScheme.onBackground,
                            )
                        },
                    )
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                val printers = state.printers.map { it.name }
                if (printers.isNotEmpty()) {
                    OverlayDropdownPreference(
                        title = stringResource(R.string.hp_select_printer),
                        summary = state.selectedPrinter?.name ?: "",
                        items = printers,
                        startAction = {
                            Icon(Icons.Filled.Print, stringResource(R.string.hp_select_printer), modifier = Modifier.padding(end = 6.dp))
                        },
                        selectedIndex = state.printers.indexOfFirst { it.id == state.selectedPrinter?.id }.coerceAtLeast(0),
                        onSelectedIndexChange = { idx -> state.printers.getOrNull(idx)?.let { viewModel.selectPrinter(it.id) } },
                    )
                }
                if (showCopies) {
                    SuperEditArrow(
                        title = stringResource(R.string.hp_copies),
                        defaultValue = state.copies,
                        startAction = { Icon(Icons.Rounded.Description, stringResource(R.string.hp_copies), modifier = Modifier.padding(end = 6.dp)) },
                        onValueChange = { viewModel.setCopies(it) },
                    )
                }
                if (showColor) {
                    OverlayDropdownPreference(
                        title = stringResource(R.string.hp_color_mode),
                        summary = colorItems.getOrElse(state.colorModes.indexOf(state.colorMode), { colorItems[0] }),
                        items = colorItems,
                        selectedIndex = state.colorModes.indexOf(state.colorMode).coerceAtLeast(0),
                        onSelectedIndexChange = { viewModel.setColorMode(state.colorModes[it]) },
                    )
                }
                if (showPaper) {
                    OverlayDropdownPreference(
                        title = stringResource(R.string.hp_paper_size),
                        summary = state.paperSize,
                        items = state.paperSizes,
                        selectedIndex = state.paperSizes.indexOf(state.paperSize).coerceAtLeast(0),
                        onSelectedIndexChange = { viewModel.setPaperSize(state.paperSizes[it]) },
                    )
                }
                if (state.mediaTypes.isNotEmpty()) {
                    val items = listOf("") + state.mediaTypes
                    OverlayDropdownPreference(
                        title = stringResource(R.string.hp_paper_type),
                        summary = mediaTypeLabel(state.mediaType),
                        items = items.map { mediaTypeLabel(it) },
                        selectedIndex = items.indexOf(state.mediaType).coerceAtLeast(0),
                        onSelectedIndexChange = { viewModel.setMediaType(items[it]) },
                    )
                    // 打印照片入口不再展示纸张类型提示小字（照片纸提示对用户是噪音）。
                    if (!state.photoEntry) {
                        MediaTypes.presetFor(state.mediaType).noteRes?.let { note ->
                            MiuixText(
                                text = stringResource(note),
                                fontSize = 12.sp,
                                modifier = Modifier
                                    .padding(start = 16.dp, end = 16.dp, bottom = 10.dp)
                                    .glassMotionNode(key = "dialog_note", pressEffect = true),
                            )
                        }
                    }
                }
                if (state.trays.size > 1) {
                    val trayItems = listOf("") + state.trays
                    OverlayDropdownPreference(
                        title = stringResource(R.string.hp_tray),
                        summary = if (state.tray.isBlank()) stringResource(R.string.hp_tray_auto) else state.tray,
                        items = trayItems.map { if (it.isBlank()) stringResource(R.string.hp_tray_auto) else it },
                        selectedIndex = trayItems.indexOf(state.tray).coerceAtLeast(0),
                        onSelectedIndexChange = { viewModel.setTray(trayItems[it]) },
                    )
                }
                if (showDuplex) {
                    OverlayDropdownPreference(
                        title = stringResource(R.string.hp_duplex),
                        summary = duplexItems.getOrElse(state.effectiveDuplexModes.indexOf(state.duplex), { duplexItems[0] }),
                        items = duplexItems,
                        selectedIndex = state.effectiveDuplexModes.indexOf(state.duplex).coerceAtLeast(0),
                        onSelectedIndexChange = { viewModel.setDuplex(state.effectiveDuplexModes[it]) },
                    )
                }
                if (showQuality) {
                    OverlayDropdownPreference(
                        title = stringResource(R.string.hp_quality),
                        summary = qualityItems.getOrElse(state.qualities.indexOf(state.quality), { qualityItems[0] }),
                        items = qualityItems,
                        selectedIndex = state.qualities.indexOf(state.quality).coerceAtLeast(0),
                        onSelectedIndexChange = { viewModel.setQuality(state.qualities[it]) },
                    )
                }
                if (showOrientation) {
                    OverlayDropdownPreference(
                        title = stringResource(R.string.hp_orientation),
                        summary = orientationItems.getOrElse(state.orientations.indexOf(state.orientation), { orientationItems[0] }),
                        items = orientationItems,
                        selectedIndex = state.orientations.indexOf(state.orientation).coerceAtLeast(0),
                        onSelectedIndexChange = { viewModel.setOrientation(state.orientations[it]) },
                    )
                }
                OverlayDropdownPreference(
                    title = stringResource(R.string.hp_page_range),
                    summary = rangeItems.getOrElse(PAGE_RANGE_MODES.indexOf(state.pageRange), { rangeItems[0] }),
                    items = rangeItems,
                    selectedIndex = PAGE_RANGE_MODES.indexOf(state.pageRange).coerceAtLeast(0),
                    onSelectedIndexChange = { viewModel.setPageRange(PAGE_RANGE_MODES[it]) },
                )
                if (state.pageRange == "custom") {
                    SuperEditArrow(
                        title = stringResource(R.string.hp_page_start),
                        defaultValue = state.pageStart,
                        startAction = { Icon(Icons.Rounded.Description, stringResource(R.string.hp_page_start), modifier = Modifier.padding(end = 6.dp)) },
                        onValueChange = { viewModel.setPageStart(it) },
                    )
                    SuperEditArrow(
                        title = stringResource(R.string.hp_page_end),
                        defaultValue = state.pageEnd,
                        startAction = { Icon(Icons.Rounded.Description, stringResource(R.string.hp_page_end), modifier = Modifier.padding(end = 6.dp)) },
                        onValueChange = { viewModel.setPageEnd(it) },
                    )
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                if (state.showBorderless) {
                    SwitchPreference(
                        title = stringResource(R.string.hp_borderless),
                        summary = stringResource(R.string.hp_borderless_summary),
                        checked = state.borderless,
                        onCheckedChange = viewModel::setBorderless,
                    )
                }
                // 「缩放至当前纸张大小」只在打印文档入口选图片时出现（照片入口用无边距语义）。
                if (showScaleToPaper) {
                    SwitchPreference(
                        title = stringResource(R.string.hp_scale_to_paper),
                        summary = stringResource(R.string.hp_scale_to_paper_summary),
                        checked = state.scaleToPaper,
                        onCheckedChange = viewModel::setScaleToPaper,
                    )
                }
                if (state.securePrintSupported) {
                    ArrowPreference(
                        title = stringResource(R.string.hp_secure_print),
                        summary = stringResource(
                            when {
                                state.pin.isNotBlank() -> R.string.hp_secure_print_set
                                state.pinRequired -> R.string.hp_secure_print_required
                                else -> R.string.hp_secure_print_unset
                            },
                        ),
                        onClick = onRequestPin,
                    )
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                ArrowPreference(
                    title = stringResource(R.string.hp_preview),
                    summary = stringResource(R.string.hp_preview_hint),
                    startAction = {
                        Icon(Icons.Rounded.Description, stringResource(R.string.hp_preview), modifier = Modifier.padding(end = 12.dp), tint = MiuixTheme.colorScheme.onBackground)
                    },
                    onClick = onPreview,
                )
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                ArrowPreference(
                    title = stringResource(R.string.hp_print_button),
                    summary = state.selectedPrinter?.let { "${stringResource(R.string.hp_print_to)} · ${it.name}" } ?: stringResource(R.string.hp_no_printer),
                    startAction = {
                        Icon(Icons.Filled.Print, stringResource(R.string.hp_print_button), modifier = Modifier.padding(end = 12.dp), tint = MiuixTheme.colorScheme.onBackground)
                    },
                    enabled = state.selectedPrinter != null && !state.isDispatching &&
                        (!state.pinRequired || state.pin.isNotBlank()),
                    onClick = onPrint,
                )
            }

            Spacer(
                Modifier.height(
                    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() +
                        WindowInsets.captionBar.asPaddingValues().calculateBottomPadding(),
                ),
            )
        }
    }

    GlassDialogHost(
        show = state.showManualDuplexGuide,
        title = stringResource(R.string.hp_manual_duplex_guide_title),
        onDismissRequest = { viewModel.cancelManualDuplexGuide() },
    ) {
        Column {
            MiuixText(
                text = stringResource(R.string.hp_manual_duplex_guide_message),
                fontSize = 14.sp,
                modifier = Modifier.glassMotionNode(key = "dialog_message", pressEffect = true),
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                GlassDialogActionButton(
                    modifier = Modifier.weight(1f),
                    text = stringResource(R.string.hp_manual_duplex_cancel),
                    onClick = { viewModel.cancelManualDuplexGuide() },
                )
                GlassDialogActionButton(
                    modifier = Modifier.weight(1f),
                    text = stringResource(R.string.hp_manual_duplex_guide_start),
                    onClick = { viewModel.confirmManualDuplexGuide() },
                    role = GlassDialogButtonRole.Primary,
                )
            }
        }
    }
}

@Composable
private fun PrintSetupMaterial(
    state: com.hpprint.app.ui.viewmodel.PrintSetupUiState,
    files: List<PrintFile>,
    viewModel: PrintSetupViewModel,
    onPrint: () -> Unit,
    onPreview: () -> Unit,
    onRequestPin: () -> Unit,
    onBack: () -> Unit,
) {
    val colorItems = state.colorModes.map { colorModeLabel(it) }
    val duplexItems = state.effectiveDuplexModes.map { duplexLabel(it) }
    val qualityItems = state.qualities.map { qualityLabel(it) }
    val orientationItems = state.orientations.map { orientationLabel(it) }
    val rangeItems = listOf(
        stringResource(R.string.hp_page_range_all),
        stringResource(R.string.hp_page_range_custom),
        stringResource(R.string.hp_page_range_odd),
        stringResource(R.string.hp_page_range_even),
    )
    val showColor = state.colorModes.size > 1
    val showPaper = state.paperSizes.size > 1
    val showDuplex = state.effectiveDuplexModes.size > 1
    val showQuality = state.qualities.size > 1
    // 「缩放至当前纸张大小」只在打印文档入口选图片时出现；照片入口用无边距语义，其它类型不适用。
    val showScaleToPaper = !state.photoEntry &&
        files.any { it.kind == PrintJobKind.IMAGE.name }
    val showOrientation = state.orientations.size > 1
    val showCopies = state.maxCopies > 1
    val copyOptions = (1..minOf(state.maxCopies, 20))
    val scrollBehavior = rememberPageScrollBehavior()
    val backdrop = rememberLayerBackdrop()
    ExpressiveScaffold(
        topBar = {
            GlassPageTopAppBar(
                title = stringResource(R.string.hp_print_setup),
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    GlassPageIconButton(onClick = onBack) {
                        Icon(MiuixIcons.Symbol.Back.toImageVector(), null, tint = MiuixTheme.colorScheme.onBackground)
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
            SegmentedColumn(modifier = Modifier.fillMaxWidth()) {
                files.forEach { file ->
                    val name = fileTitle(file)
                    item {
                        SegmentedListItem(
                            headlineContent = { Text(name) },
                            supportingContent = { Text(stringResource(R.string.hp_source_file)) },
                            leadingContent = { Icon(Icons.Rounded.Description, name) },
                        )
                    }
                }
            }

            SegmentedColumn(modifier = Modifier.fillMaxWidth()) {
                item {
                    val printerItems = state.printers.map { it.name }
                    SegmentedDropdownItem(
                        icon = Icons.Filled.Print,
                        title = stringResource(R.string.hp_select_printer),
                        summary = state.selectedPrinter?.name ?: "",
                        items = printerItems,
                        selectedIndex = state.printers.indexOfFirst { it.id == state.selectedPrinter?.id }.coerceAtLeast(0),
                        onItemSelected = { idx -> state.printers.getOrNull(idx)?.let { viewModel.selectPrinter(it.id) } },
                    )
                }
                if (showCopies) {
                    item {
                        SegmentedDropdownItem(
                            icon = Icons.Rounded.Description,
                            title = stringResource(R.string.hp_copies),
                            summary = state.copies.toString(),
                            items = copyOptions.map { it.toString() },
                            selectedIndex = (state.copies - 1).coerceIn(0, copyOptions.last - 1),
                            onItemSelected = { viewModel.setCopies(it + 1) },
                        )
                    }
                }
                if (showColor) {
                    item {
                        SegmentedDropdownItem(
                            icon = Icons.Rounded.Description,
                            title = stringResource(R.string.hp_color_mode),
                            summary = colorItems.getOrElse(state.colorModes.indexOf(state.colorMode), { colorItems[0] }),
                            items = colorItems,
                            selectedIndex = state.colorModes.indexOf(state.colorMode).coerceAtLeast(0),
                            onItemSelected = { viewModel.setColorMode(state.colorModes[it]) },
                        )
                    }
                }
                if (showPaper) {
                    item {
                        SegmentedDropdownItem(
                            icon = Icons.Rounded.Description,
                            title = stringResource(R.string.hp_paper_size),
                            summary = state.paperSize,
                            items = state.paperSizes,
                            selectedIndex = state.paperSizes.indexOf(state.paperSize).coerceAtLeast(0),
                            onItemSelected = { viewModel.setPaperSize(state.paperSizes[it]) },
                        )
                    }
                }
                if (state.mediaTypes.isNotEmpty()) {
                    item {
                        val items = listOf("") + state.mediaTypes
                        SegmentedDropdownItem(
                            icon = Icons.Rounded.Description,
                            title = stringResource(R.string.hp_paper_type),
                            summary = mediaTypeLabel(state.mediaType),
                            items = items.map { mediaTypeLabel(it) },
                            selectedIndex = items.indexOf(state.mediaType).coerceAtLeast(0),
                            onItemSelected = { viewModel.setMediaType(items[it]) },
                        )
                    }
                    if (!state.photoEntry) {
                        MediaTypes.presetFor(state.mediaType).noteRes?.let { note ->
                            item {
                                Text(
                                    text = stringResource(note),
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(start = 16.dp, end = 16.dp),
                                )
                            }
                        }
                    }
                }
                if (state.trays.size > 1) {
                    item {
                        val trayItems = listOf("") + state.trays
                        SegmentedDropdownItem(
                            icon = Icons.Rounded.Description,
                            title = stringResource(R.string.hp_tray),
                            summary = if (state.tray.isBlank()) stringResource(R.string.hp_tray_auto) else state.tray,
                            items = trayItems.map { if (it.isBlank()) stringResource(R.string.hp_tray_auto) else it },
                            selectedIndex = trayItems.indexOf(state.tray).coerceAtLeast(0),
                            onItemSelected = { viewModel.setTray(trayItems[it]) },
                        )
                    }
                }
                if (showDuplex) {
                    item {
                        SegmentedDropdownItem(
                            icon = Icons.Rounded.Description,
                            title = stringResource(R.string.hp_duplex),
                            summary = duplexItems.getOrElse(state.effectiveDuplexModes.indexOf(state.duplex), { duplexItems[0] }),
                            items = duplexItems,
                            selectedIndex = state.effectiveDuplexModes.indexOf(state.duplex).coerceAtLeast(0),
                            onItemSelected = { viewModel.setDuplex(state.effectiveDuplexModes[it]) },
                        )
                    }
                }
                if (showQuality) {
                    item {
                        SegmentedDropdownItem(
                            icon = Icons.Rounded.Description,
                            title = stringResource(R.string.hp_quality),
                            summary = qualityItems.getOrElse(state.qualities.indexOf(state.quality), { qualityItems[0] }),
                            items = qualityItems,
                            selectedIndex = state.qualities.indexOf(state.quality).coerceAtLeast(0),
                            onItemSelected = { viewModel.setQuality(state.qualities[it]) },
                        )
                    }
                }
                if (showOrientation) {
                    item {
                        SegmentedDropdownItem(
                            icon = Icons.Rounded.Description,
                            title = stringResource(R.string.hp_orientation),
                            summary = orientationItems.getOrElse(state.orientations.indexOf(state.orientation), { orientationItems[0] }),
                            items = orientationItems,
                            selectedIndex = state.orientations.indexOf(state.orientation).coerceAtLeast(0),
                            onItemSelected = { viewModel.setOrientation(state.orientations[it]) },
                        )
                    }
                }
                item {
                    SegmentedDropdownItem(
                        icon = Icons.Rounded.Description,
                        title = stringResource(R.string.hp_page_range),
                        summary = rangeItems.getOrElse(PAGE_RANGE_MODES.indexOf(state.pageRange), { rangeItems[0] }),
                        items = rangeItems,
                        selectedIndex = PAGE_RANGE_MODES.indexOf(state.pageRange).coerceAtLeast(0),
                        onItemSelected = { viewModel.setPageRange(PAGE_RANGE_MODES[it]) },
                    )
                }
                if (state.pageRange == "custom") {
                    item(key = "page_start") {
                        PageRangeNumberField(
                            label = stringResource(R.string.hp_page_start),
                            value = state.pageStart,
                            onValueChange = viewModel::setPageStart,
                            icon = Icons.Rounded.Description,
                        )
                    }
                    item(key = "page_end") {
                        PageRangeNumberField(
                            label = stringResource(R.string.hp_page_end),
                            value = state.pageEnd,
                            onValueChange = viewModel::setPageEnd,
                            icon = Icons.Rounded.Description,
                        )
                    }
                }
            }

            SegmentedColumn(modifier = Modifier.fillMaxWidth()) {
                if (state.showBorderless) {
                    item {
                        SegmentedSwitchItem(
                            title = stringResource(R.string.hp_borderless),
                            summary = stringResource(R.string.hp_borderless_summary),
                            checked = state.borderless,
                            onCheckedChange = viewModel::setBorderless,
                        )
                    }
                }
                if (showScaleToPaper) {
                    item {
                        SegmentedSwitchItem(
                            title = stringResource(R.string.hp_scale_to_paper),
                            summary = stringResource(R.string.hp_scale_to_paper_summary),
                            checked = state.scaleToPaper,
                            onCheckedChange = viewModel::setScaleToPaper,
                        )
                    }
                }
                if (state.securePrintSupported) {
                    item {
                        SegmentedListItem(
                            onClick = onRequestPin,
                            headlineContent = { Text(stringResource(R.string.hp_secure_print)) },
                            supportingContent = {
                                Text(
                                    stringResource(
                                        when {
                                            state.pin.isNotBlank() -> R.string.hp_secure_print_set
                                            state.pinRequired -> R.string.hp_secure_print_required
                                            else -> R.string.hp_secure_print_unset
                                        },
                                    ),
                                )
                            },
                            leadingContent = { Icon(Icons.Rounded.Description, null) },
                            trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
                        )
                    }
                }
            }

            SegmentedColumn(modifier = Modifier.fillMaxWidth()) {
                item {
                    SegmentedListItem(
                        onClick = onPreview,
                        headlineContent = { Text(stringResource(R.string.hp_preview)) },
                        supportingContent = { Text(stringResource(R.string.hp_preview_hint)) },
                        leadingContent = { Icon(Icons.Rounded.Description, stringResource(R.string.hp_preview)) },
                        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
                    )
                }
            }

            Button(
                onClick = onPrint,
                enabled = state.selectedPrinter != null && !state.isDispatching &&
                    (!state.pinRequired || state.pin.isNotBlank()),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Print, null)
                Text(
                    text = stringResource(R.string.hp_print_button),
                    modifier = Modifier.padding(start = 8.dp),
                )
            }

            Spacer(
                Modifier.height(
                    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() +
                        WindowInsets.captionBar.asPaddingValues().calculateBottomPadding(),
                ),
            )
        }
    }

    if (state.showManualDuplexGuide) {
        ExpressiveConfirmDialog(
            title = stringResource(R.string.hp_manual_duplex_guide_title),
            confirmText = stringResource(R.string.hp_manual_duplex_guide_start),
            onConfirm = { viewModel.confirmManualDuplexGuide() },
            onDismiss = { viewModel.cancelManualDuplexGuide() },
            message = stringResource(R.string.hp_manual_duplex_guide_message),
            dismissText = stringResource(R.string.hp_manual_duplex_cancel),
        )
    }
}

@Composable
private fun PrintPinDialog(
    show: Boolean,
    initial: String,
    minLength: Int,
    maxLength: Int,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    if (!show) return
    var text by remember(initial) { mutableStateOf(initial) }
    val max = if (maxLength > 0) maxLength else 12
    val min = minLength.coerceAtLeast(1)
    val valid = text.length >= min
    fun update(v: String) {
        text = v.filter { it.isDigit() }.take(max)
    }
    val title = stringResource(R.string.hp_secure_print_dialog_title)
    val message = stringResource(R.string.hp_secure_print_dialog_message)
    val hint = stringResource(R.string.hp_secure_print_hint)
    when (LocalUiMode.current) {
        UiMode.Miuix -> GlassDialogHost(
            show = true,
            title = title,
            onDismissRequest = onDismiss,
        ) {
            // 在弹窗内容作用域内读取输入状态，保证确定按钮随输入实时启停
            val currentValid = text.length >= min
            Column {
                MiuixText(
                    text = message,
                    fontSize = 14.sp,
                    modifier = Modifier.glassMotionNode(key = "dialog_message", pressEffect = true),
                )
                Spacer(Modifier.height(12.dp))
                TextField(
                    value = text,
                    onValueChange = ::update,
                    label = hint,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(top = 12.dp),
                ) {
                    GlassDialogActionButton(
                        text = stringResource(R.string.hp_secure_print_clear),
                        onClick = { text = "" },
                        modifier = Modifier.weight(1f),
                    )
                    GlassDialogActionButton(
                        text = stringResource(R.string.hp_cancel),
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    )
                    GlassDialogActionButton(
                        text = stringResource(R.string.hp_ok),
                        enabled = currentValid,
                        onClick = { onConfirm(text) },
                        modifier = Modifier.weight(1f),
                        role = GlassDialogButtonRole.Primary,
                    )
                }
            }
        }
        UiMode.Material -> ExpressiveDialog(
            onDismissRequest = onDismiss,
            title = { Text(title) },
            text = {
                Column {
                    Text(message)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = text,
                        onValueChange = ::update,
                        label = { Text(hint) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(onClick = { text = "" }) {
                        Text(stringResource(R.string.hp_secure_print_clear))
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = valid, onClick = { onConfirm(text) }) {
                    Text(stringResource(R.string.hp_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.hp_cancel))
                }
            },
        )
    }
}

@Composable
private fun PageRangeNumberField(
    label: String,
    value: Int,
    onValueChange: (Int) -> Unit,
    icon: ImageVector,
) {
    var text by remember { mutableStateOf(value.toString()) }
    SegmentedTextField(
        label = label,
        value = text,
        onValueChange = { raw ->
            text = raw.filter { it.isDigit() }.take(4)
            text.toIntOrNull()?.let(onValueChange)
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        leadingContent = { Icon(icon, null) },
    )
}