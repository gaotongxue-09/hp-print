package com.hpprint.app.ui.screen.printdefaults

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.captionBar
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hpprint.app.R
import com.hpprint.app.data.ipp.CapabilityRepository
import com.hpprint.app.data.ipp.PrintDefaults
import com.hpprint.app.data.ipp.PrintDefaultsStore
import com.hpprint.app.data.model.hp.PrinterCaps
import com.hpprint.app.data.repository.PrinterRepositoryImpl
import com.hpprint.app.hpApp
import com.hpprint.app.ui.LocalUiMode
import com.hpprint.app.ui.UiMode
import com.hpprint.app.ui.component.glass.GlassPageIconButton
import com.hpprint.app.ui.component.glass.GlassPageTopAppBar
import com.hpprint.app.ui.component.material.ExpressiveScaffold
import com.hpprint.app.ui.component.material.SegmentedColumn
import com.hpprint.app.ui.component.material.SegmentedDropdownItem
import com.hpprint.app.ui.component.material.SegmentedSwitchItem
import com.hpprint.app.ui.navigation3.LocalNavigator
import com.hpprint.app.ui.theme.LocalEnableBlur
import com.hpprint.app.ui.util.rememberBlurBackdrop
import com.hpprint.app.ui.util.scrollEndVibration
import com.hpprint.app.ui.viewmodel.COLOR_MODES
import com.hpprint.app.ui.viewmodel.DUPLEX_MODES
import com.hpprint.app.ui.viewmodel.ORIENTATION_OPTIONS
import com.hpprint.app.ui.viewmodel.QUALITY_OPTIONS
import com.hpprint.app.ui.util.MediaTypes
import com.hpprint.app.ui.util.PaperSizes
import com.hpprint.app.ui.util.mediaTypeLabel
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.symbol.toImageVector
import com.hpprint.app.ui.component.glass.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import com.hpprint.app.ui.component.glass.pageNestedScroll
import com.hpprint.app.ui.component.glass.rememberPageScrollBehavior

private val COPY_OPTIONS = (1..10).toList()

@Composable
private fun colorLabel(key: String): String =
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
fun PrintDefaultsScreen() {
    val navigator = LocalNavigator.current
    var defaults by remember { mutableStateOf(PrintDefaultsStore.load()) }

    val commit: (PrintDefaults) -> Unit = { updated ->
        defaults = updated
        PrintDefaultsStore.save(updated)
    }

    val printers by PrinterRepositoryImpl.getInstance().printers.collectAsStateWithLifecycle()
    val printer = printers.firstOrNull { it.isDefault } ?: printers.firstOrNull()
    var nativeCaps by remember { mutableStateOf<PrinterCaps?>(null) }
    LaunchedEffect(printer?.id, printer?.port) {
        nativeCaps = null
        val ip = printer?.ip.orEmpty()
        if (ip.isNotBlank()) {
            nativeCaps = CapabilityRepository.nativeCaps(hpApp, ip, printer?.port ?: 631)
        }
    }
    val caps = remember(printer?.caps, nativeCaps) {
        CapabilityRepository.merge(printer?.caps, nativeCaps)
    }
    val paperSizes = PaperSizes.supportedKeys(caps)
    val mediaTypes = MediaTypes.filterSupported(caps?.mediaTypes.orEmpty())
    val defaultMediaType = caps?.defaultMediaType.orEmpty()
    val trays = caps?.trays.orEmpty()
    val borderlessSupported = caps?.borderlessSupported == true
    val resolvedPaper = PaperSizes.resolveDefaultKey(caps, defaults.paperSize)
    val resolvedMediaType = if (mediaTypes.isEmpty()) {
        defaults.mediaType
    } else {
        MediaTypes.resolve(resolvedPaper, defaults.mediaType, mediaTypes, defaultMediaType)
    }
    val resolvedTray = when {
        trays.isEmpty() -> ""
        defaults.tray in trays -> defaults.tray
        caps?.defaultTray in trays -> caps?.defaultTray.orEmpty()
        else -> trays.first()
    }
    // 默认纸张跟随打印机当前纸盒，纸张类型随照片纸自动联动。
    LaunchedEffect(caps, paperSizes, resolvedMediaType, resolvedTray, borderlessSupported) {
        val borderless = defaults.borderless && borderlessSupported
        if (defaults.paperSize != resolvedPaper || defaults.mediaType != resolvedMediaType ||
            defaults.tray != resolvedTray || defaults.borderless != borderless
        ) {
            commit(
                defaults.copy(
                    paperSize = resolvedPaper,
                    mediaType = resolvedMediaType,
                    tray = resolvedTray,
                    borderless = borderless,
                ),
            )
        }
    }

    when (LocalUiMode.current) {
        UiMode.Miuix -> PrintDefaultsMiuix(
            defaults, paperSizes, mediaTypes, defaultMediaType, trays, borderlessSupported,
            commit, { navigator.pop() },
        )
        UiMode.Material -> PrintDefaultsMaterial(
            defaults, paperSizes, mediaTypes, defaultMediaType, trays, borderlessSupported,
            commit, { navigator.pop() },
        )
    }
}

@Composable
private fun PrintDefaultsMiuix(
    defaults: PrintDefaults,
    paperSizes: List<String>,
    mediaTypes: List<String>,
    defaultMediaType: String,
    trays: List<String>,
    borderlessSupported: Boolean,
    commit: (PrintDefaults) -> Unit,
    onBack: () -> Unit,
) {
    val colorItems = COLOR_MODES.map { colorLabel(it) }
    val duplexItems = DUPLEX_MODES.map { duplexLabel(it) }
    val qualityItems = QUALITY_OPTIONS.map { qualityLabel(it) }
    val orientationItems = ORIENTATION_OPTIONS.map { orientationLabel(it) }
    val copyItems = COPY_OPTIONS.map { it.toString() }

    val enableBlur = LocalEnableBlur.current
    val backdrop = rememberBlurBackdrop(enableBlur)
    val scrollBehavior = rememberPageScrollBehavior()

    Scaffold(
        topBar = {
            GlassPageTopAppBar(
                title = stringResource(R.string.hp_print_defaults),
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
        Box(modifier = if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .scrollEndVibration()
                .overScrollVertical()
                .pageNestedScroll(scrollBehavior)
                .verticalScroll(rememberScrollState())
                .padding(innerPadding)
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Card(modifier = Modifier.padding(top = 12.dp).fillMaxWidth()) {
                OverlayDropdownPreference(
                    title = stringResource(R.string.hp_paper_size),
                    summary = defaults.paperSize,
                    items = paperSizes,
                    selectedIndex = paperSizes.indexOf(defaults.paperSize).coerceAtLeast(0),
                    onSelectedIndexChange = {
                        val paper = paperSizes[it]
                        commit(
                            defaults.copy(
                                paperSize = paper,
                                mediaType = MediaTypes.resolve(paper, defaults.mediaType, mediaTypes, defaultMediaType),
                            ),
                        )
                    },
                    startAction = {
                        Icon(Icons.Rounded.Description, null, modifier = Modifier.padding(end = 12.dp), tint = MiuixTheme.colorScheme.onBackground)
                    },
                )
                if (mediaTypes.isNotEmpty()) {
                    val mediaItems = listOf("") + mediaTypes
                    OverlayDropdownPreference(
                        title = stringResource(R.string.hp_paper_type),
                        summary = mediaTypeLabel(defaults.mediaType),
                        items = mediaItems.map { mediaTypeLabel(it) },
                        selectedIndex = mediaItems.indexOf(defaults.mediaType).coerceAtLeast(0),
                        onSelectedIndexChange = { commit(defaults.copy(mediaType = mediaItems[it])) },
                        startAction = {
                            Icon(Icons.Rounded.Tune, null, modifier = Modifier.padding(end = 12.dp), tint = MiuixTheme.colorScheme.onBackground)
                        },
                    )
                }
                if (trays.size > 1) {
                    val trayItems = listOf("") + trays
                    OverlayDropdownPreference(
                        title = stringResource(R.string.hp_tray),
                        summary = if (defaults.tray.isBlank()) stringResource(R.string.hp_tray_auto) else defaults.tray,
                        items = trayItems.map { if (it.isBlank()) stringResource(R.string.hp_tray_auto) else it },
                        selectedIndex = trayItems.indexOf(defaults.tray).coerceAtLeast(0),
                        onSelectedIndexChange = { commit(defaults.copy(tray = trayItems[it])) },
                        startAction = {
                            Icon(Icons.Rounded.Tune, null, modifier = Modifier.padding(end = 12.dp), tint = MiuixTheme.colorScheme.onBackground)
                        },
                    )
                }
                if (borderlessSupported) {
                    SwitchPreference(
                        title = stringResource(R.string.hp_borderless),
                        summary = stringResource(R.string.hp_borderless_summary),
                        checked = defaults.borderless,
                        onCheckedChange = { commit(defaults.copy(borderless = it)) },
                    )
                }
                OverlayDropdownPreference(
                    title = stringResource(R.string.hp_color_mode),
                    summary = colorItems[COLOR_MODES.indexOf(defaults.colorMode).coerceAtLeast(0)],
                    items = colorItems,
                    selectedIndex = COLOR_MODES.indexOf(defaults.colorMode).coerceAtLeast(0),
                    onSelectedIndexChange = { commit(defaults.copy(colorMode = COLOR_MODES[it])) },
                    startAction = {
                        Icon(Icons.Rounded.ColorLens, null, modifier = Modifier.padding(end = 12.dp), tint = MiuixTheme.colorScheme.onBackground)
                    },
                )
                OverlayDropdownPreference(
                    title = stringResource(R.string.hp_duplex),
                    summary = duplexItems[DUPLEX_MODES.indexOf(defaults.duplex).coerceAtLeast(0)],
                    items = duplexItems,
                    selectedIndex = DUPLEX_MODES.indexOf(defaults.duplex).coerceAtLeast(0),
                    onSelectedIndexChange = { commit(defaults.copy(duplex = DUPLEX_MODES[it])) },
                    startAction = {
                        Icon(Icons.Rounded.Print, null, modifier = Modifier.padding(end = 12.dp), tint = MiuixTheme.colorScheme.onBackground)
                    },
                )
                OverlayDropdownPreference(
                    title = stringResource(R.string.hp_quality),
                    summary = qualityItems[QUALITY_OPTIONS.indexOf(defaults.quality).coerceAtLeast(0)],
                    items = qualityItems,
                    selectedIndex = QUALITY_OPTIONS.indexOf(defaults.quality).coerceAtLeast(0),
                    onSelectedIndexChange = { commit(defaults.copy(quality = QUALITY_OPTIONS[it])) },
                    startAction = {
                        Icon(Icons.Rounded.HighQuality, null, modifier = Modifier.padding(end = 12.dp), tint = MiuixTheme.colorScheme.onBackground)
                    },
                )
                OverlayDropdownPreference(
                    title = stringResource(R.string.hp_orientation),
                    summary = orientationItems[ORIENTATION_OPTIONS.indexOf(defaults.orientation).coerceAtLeast(0)],
                    items = orientationItems,
                    selectedIndex = ORIENTATION_OPTIONS.indexOf(defaults.orientation).coerceAtLeast(0),
                    onSelectedIndexChange = { commit(defaults.copy(orientation = ORIENTATION_OPTIONS[it])) },
                    startAction = {
                        Icon(Icons.Rounded.ScreenRotation, null, modifier = Modifier.padding(end = 12.dp), tint = MiuixTheme.colorScheme.onBackground)
                    },
                )
                OverlayDropdownPreference(
                    title = stringResource(R.string.hp_copies),
                    summary = defaults.copies.toString(),
                    items = copyItems,
                    selectedIndex = COPY_OPTIONS.indexOf(defaults.copies).coerceAtLeast(0),
                    onSelectedIndexChange = { commit(defaults.copy(copies = COPY_OPTIONS[it])) },
                    startAction = {
                        Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.padding(end = 12.dp), tint = MiuixTheme.colorScheme.onBackground)
                    },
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
    }
}

@Composable
private fun PrintDefaultsMaterial(
    defaults: PrintDefaults,
    paperSizes: List<String>,
    mediaTypes: List<String>,
    defaultMediaType: String,
    trays: List<String>,
    borderlessSupported: Boolean,
    commit: (PrintDefaults) -> Unit,
    onBack: () -> Unit,
) {
    val scrollBehavior = rememberPageScrollBehavior()
    val backdrop = rememberLayerBackdrop()
    val colorItems = COLOR_MODES.map { colorLabel(it) }
    val duplexItems = DUPLEX_MODES.map { duplexLabel(it) }
    val qualityItems = QUALITY_OPTIONS.map { qualityLabel(it) }
    val orientationItems = ORIENTATION_OPTIONS.map { orientationLabel(it) }
    val copyItems = COPY_OPTIONS.map { it.toString() }

    ExpressiveScaffold(
        topBar = {
            GlassPageTopAppBar(
                title = stringResource(R.string.hp_print_defaults),
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                compact = true,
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
                item {
                    SegmentedDropdownItem(
                        icon = Icons.Rounded.Description,
                        title = stringResource(R.string.hp_paper_size),
                        summary = defaults.paperSize,
                        items = paperSizes,
                        selectedIndex = paperSizes.indexOf(defaults.paperSize).coerceAtLeast(0),
                        onItemSelected = {
                            val paper = paperSizes[it]
                            commit(
                                defaults.copy(
                                    paperSize = paper,
                                    mediaType = MediaTypes.resolve(paper, defaults.mediaType, mediaTypes, defaultMediaType),
                                ),
                            )
                        },
                    )
                }
                if (mediaTypes.isNotEmpty()) {
                    val mediaItems = listOf("") + mediaTypes
                    item {
                        SegmentedDropdownItem(
                            icon = Icons.Rounded.Tune,
                            title = stringResource(R.string.hp_paper_type),
                            summary = mediaTypeLabel(defaults.mediaType),
                            items = mediaItems.map { mediaTypeLabel(it) },
                            selectedIndex = mediaItems.indexOf(defaults.mediaType).coerceAtLeast(0),
                            onItemSelected = { commit(defaults.copy(mediaType = mediaItems[it])) },
                        )
                    }
                }
                if (trays.size > 1) {
                    val trayItems = listOf("") + trays
                    item {
                        SegmentedDropdownItem(
                            icon = Icons.Rounded.Tune,
                            title = stringResource(R.string.hp_tray),
                            summary = if (defaults.tray.isBlank()) stringResource(R.string.hp_tray_auto) else defaults.tray,
                            items = trayItems.map { if (it.isBlank()) stringResource(R.string.hp_tray_auto) else it },
                            selectedIndex = trayItems.indexOf(defaults.tray).coerceAtLeast(0),
                            onItemSelected = { commit(defaults.copy(tray = trayItems[it])) },
                        )
                    }
                }
                if (borderlessSupported) {
                    item {
                        SegmentedSwitchItem(
                            title = stringResource(R.string.hp_borderless),
                            summary = stringResource(R.string.hp_borderless_summary),
                            checked = defaults.borderless,
                            onCheckedChange = { commit(defaults.copy(borderless = it)) },
                        )
                    }
                }
                item {
                    SegmentedDropdownItem(
                        icon = Icons.Rounded.ColorLens,
                        title = stringResource(R.string.hp_color_mode),
                        summary = colorItems[COLOR_MODES.indexOf(defaults.colorMode).coerceAtLeast(0)],
                        items = colorItems,
                        selectedIndex = COLOR_MODES.indexOf(defaults.colorMode).coerceAtLeast(0),
                        onItemSelected = { commit(defaults.copy(colorMode = COLOR_MODES[it])) },
                    )
                }
                item {
                    SegmentedDropdownItem(
                        icon = Icons.Rounded.Print,
                        title = stringResource(R.string.hp_duplex),
                        summary = duplexItems[DUPLEX_MODES.indexOf(defaults.duplex).coerceAtLeast(0)],
                        items = duplexItems,
                        selectedIndex = DUPLEX_MODES.indexOf(defaults.duplex).coerceAtLeast(0),
                        onItemSelected = { commit(defaults.copy(duplex = DUPLEX_MODES[it])) },
                    )
                }
                item {
                    SegmentedDropdownItem(
                        icon = Icons.Rounded.HighQuality,
                        title = stringResource(R.string.hp_quality),
                        summary = qualityItems[QUALITY_OPTIONS.indexOf(defaults.quality).coerceAtLeast(0)],
                        items = qualityItems,
                        selectedIndex = QUALITY_OPTIONS.indexOf(defaults.quality).coerceAtLeast(0),
                        onItemSelected = { commit(defaults.copy(quality = QUALITY_OPTIONS[it])) },
                    )
                }
                item {
                    SegmentedDropdownItem(
                        icon = Icons.Rounded.ScreenRotation,
                        title = stringResource(R.string.hp_orientation),
                        summary = orientationItems[ORIENTATION_OPTIONS.indexOf(defaults.orientation).coerceAtLeast(0)],
                        items = orientationItems,
                        selectedIndex = ORIENTATION_OPTIONS.indexOf(defaults.orientation).coerceAtLeast(0),
                        onItemSelected = { commit(defaults.copy(orientation = ORIENTATION_OPTIONS[it])) },
                    )
                }
                item {
                    SegmentedDropdownItem(
                        icon = Icons.Rounded.ContentCopy,
                        title = stringResource(R.string.hp_copies),
                        summary = defaults.copies.toString(),
                        items = copyItems,
                        selectedIndex = COPY_OPTIONS.indexOf(defaults.copies).coerceAtLeast(0),
                        onItemSelected = { commit(defaults.copy(copies = COPY_OPTIONS[it])) },
                    )
                }
            }

            Spacer(
                Modifier.height(
                    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() +
                        WindowInsets.captionBar.asPaddingValues().calculateBottomPadding(),
                ),
            )
        }
    }
}
