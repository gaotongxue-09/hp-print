package com.hpprint.app.ui.screen.scansettings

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
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hpprint.app.R
import com.hpprint.app.data.ipp.ScanSettings
import com.hpprint.app.data.ipp.ScanSettingsStore
import com.hpprint.app.data.model.hp.ScanCaps
import com.hpprint.app.data.repository.PrinterRepositoryImpl
import com.hpprint.app.data.scan.core.ScanOutputFormat
import com.hpprint.app.ui.LocalUiMode
import com.hpprint.app.ui.UiMode
import com.hpprint.app.ui.component.glass.GlassPageIconButton
import com.hpprint.app.ui.component.glass.GlassPageTopAppBar
import com.hpprint.app.ui.component.material.ExpressiveScaffold
import com.hpprint.app.ui.component.material.SegmentedColumn
import com.hpprint.app.ui.component.material.SegmentedDropdownItem
import com.hpprint.app.ui.navigation3.LocalNavigator
import com.hpprint.app.ui.theme.LocalEnableBlur
import com.hpprint.app.ui.util.rememberBlurBackdrop
import com.hpprint.app.ui.util.scrollEndVibration
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.symbol.toImageVector
import com.hpprint.app.ui.component.glass.OverlayDropdownPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import com.hpprint.app.ui.component.glass.pageNestedScroll
import com.hpprint.app.ui.component.glass.rememberPageScrollBehavior

private val SCAN_RESOLUTIONS = listOf(150, 200, 300, 600)
private val SCAN_COLOR_VALUES = listOf("RGB24", "Grayscale8", "BlackAndWhite1")
private val SCAN_FORMATS = listOf(ScanOutputFormat.JPEG, ScanOutputFormat.PDF)

/** 扫描仪实际可用的选项；caps 未知时等于原有全量列表。 */
private data class ScanUiOptions(
    val resolutions: List<Int> = SCAN_RESOLUTIONS,
    val colorModes: List<String> = SCAN_COLOR_VALUES,
    val formats: List<String> = SCAN_FORMATS,
    val showDuplex: Boolean = true,
) {
    val showResolution: Boolean get() = resolutions.size > 1
    val showColor: Boolean get() = colorModes.size > 1
    val showFormat: Boolean get() = formats.size > 1
}

private fun scanOptionsFor(caps: ScanCaps?): ScanUiOptions {
    if (caps == null || !caps.known) return ScanUiOptions()
    val resolutions = SCAN_RESOLUTIONS.filter { it in caps.resolutions }.ifEmpty { SCAN_RESOLUTIONS }
    val colorModes = if (caps.color) SCAN_COLOR_VALUES else listOf("Grayscale8", "BlackAndWhite1")
    val formats = SCAN_FORMATS
        .filter { f -> caps.formats.any { it.equals(f, ignoreCase = true) } }
        .ifEmpty { SCAN_FORMATS }
    // 只有送稿器（ADF）且支持双面时才提供双面选项。
    return ScanUiOptions(resolutions, colorModes, formats, showDuplex = caps.adf && caps.adfDuplex)
}

private fun normalizeScan(s: ScanSettings, o: ScanUiOptions): ScanSettings = s.copy(
    dpi = s.dpi.takeIf { it in o.resolutions } ?: o.resolutions.first(),
    colorMode = s.colorMode.takeIf { it in o.colorModes } ?: o.colorModes.first(),
    duplex = if (o.showDuplex) s.duplex else false,
    format = s.format.takeIf { it in o.formats } ?: o.formats.first(),
)

@Composable
private fun scanColorLabel(mode: String): String = when (mode) {
    "Grayscale8" -> stringResource(R.string.hp_scan_color_gray)
    "BlackAndWhite1" -> stringResource(R.string.hp_scan_color_bw)
    else -> stringResource(R.string.hp_scan_color_rgb)
}

@Composable
private fun scanFormatLabel(format: String): String =
    if (format == ScanOutputFormat.PDF) "PDF" else "JPEG"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanSettingsScreen() {
    val navigator = LocalNavigator.current
    var settings by remember {
        val loaded = ScanSettingsStore.load()
        val normalized = if (loaded.format in SCAN_FORMATS) {
            loaded
        } else {
            loaded.copy(format = ScanOutputFormat.JPEG).also { ScanSettingsStore.save(it) }
        }
        mutableStateOf(normalized)
    }

    fun commit(s: ScanSettings) {
        settings = s
        ScanSettingsStore.save(s)
    }

    val printers by PrinterRepositoryImpl.getInstance().printers.collectAsState()
    val defaultPrinter = printers.firstOrNull { it.isDefault } ?: printers.firstOrNull()
    val options = scanOptionsFor(defaultPrinter?.caps?.scan)

    // 能力到账后校正已保存设置，避免提交打印机不支持的格式/分辨率/色彩。
    LaunchedEffect(options) {
        val normalized = normalizeScan(settings, options)
        if (normalized != settings) commit(normalized)
    }

    when (LocalUiMode.current) {
        UiMode.Miuix -> ScanSettingsMiuix(settings, options, ::commit) { navigator.pop() }
        UiMode.Material -> ScanSettingsMaterial(settings, options, ::commit) { navigator.pop() }
    }
}

@Composable
private fun ScanSettingsMiuix(
    settings: ScanSettings,
    options: ScanUiOptions,
    commit: (ScanSettings) -> Unit,
    onBack: () -> Unit,
) {
    val colorItems = options.colorModes.map { scanColorLabel(it) }
    val duplexItems = listOf(
        stringResource(R.string.hp_scan_duplex_off),
        stringResource(R.string.hp_scan_duplex_on),
    )
    val formatItems = options.formats.map { scanFormatLabel(it) }
    val resItems = options.resolutions.map { "$it dpi" }

    val enableBlur = LocalEnableBlur.current
    val backdrop = rememberBlurBackdrop(enableBlur)
    val scrollBehavior = rememberPageScrollBehavior()

    Scaffold(
        topBar = {
            GlassPageTopAppBar(
                title = stringResource(R.string.hp_scan_settings),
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
                if (options.showResolution) {
                    OverlayDropdownPreference(
                        title = stringResource(R.string.hp_scan_resolution),
                        summary = "${settings.dpi} dpi",
                        items = resItems,
                        startAction = { Icon(Icons.Rounded.DocumentScanner, stringResource(R.string.hp_scan_resolution), modifier = Modifier.padding(end = 6.dp)) },
                        selectedIndex = options.resolutions.indexOf(settings.dpi).coerceAtLeast(0),
                        onSelectedIndexChange = { commit(settings.copy(dpi = options.resolutions[it])) },
                    )
                }
                if (options.showColor) {
                    OverlayDropdownPreference(
                        title = stringResource(R.string.hp_scan_color_mode),
                        summary = colorItems.getOrElse(options.colorModes.indexOf(settings.colorMode), { colorItems[0] }),
                        items = colorItems,
                        selectedIndex = options.colorModes.indexOf(settings.colorMode).coerceAtLeast(0),
                        onSelectedIndexChange = { commit(settings.copy(colorMode = options.colorModes[it])) },
                    )
                }
                if (options.showDuplex) {
                    OverlayDropdownPreference(
                        title = stringResource(R.string.hp_scan_duplex),
                        summary = if (settings.duplex) stringResource(R.string.hp_scan_duplex_on) else stringResource(R.string.hp_scan_duplex_off),
                        items = duplexItems,
                        selectedIndex = if (settings.duplex) 1 else 0,
                        onSelectedIndexChange = { commit(settings.copy(duplex = it == 1)) },
                    )
                }
                if (options.showFormat) {
                    OverlayDropdownPreference(
                        title = stringResource(R.string.hp_scan_format),
                        summary = formatItems.getOrElse(options.formats.indexOf(settings.format), { formatItems[0] }),
                        items = formatItems,
                        selectedIndex = options.formats.indexOf(settings.format).coerceAtLeast(0),
                        onSelectedIndexChange = { commit(settings.copy(format = options.formats[it])) },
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScanSettingsMaterial(
    settings: ScanSettings,
    options: ScanUiOptions,
    commit: (ScanSettings) -> Unit,
    onBack: () -> Unit,
) {
    val colorItems = options.colorModes.map { scanColorLabel(it) }
    val duplexItems = listOf(
        stringResource(R.string.hp_scan_duplex_off),
        stringResource(R.string.hp_scan_duplex_on),
    )
    val formatItems = options.formats.map { scanFormatLabel(it) }
    val resItems = options.resolutions.map { "$it dpi" }

    val scrollBehavior = rememberPageScrollBehavior()
    val backdrop = rememberLayerBackdrop()
    ExpressiveScaffold(
        topBar = {
            GlassPageTopAppBar(
                title = stringResource(R.string.hp_scan_settings),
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
                if (options.showResolution) {
                    item {
                        SegmentedDropdownItem(
                            icon = Icons.Rounded.DocumentScanner,
                            title = stringResource(R.string.hp_scan_resolution),
                            summary = "${settings.dpi} dpi",
                            items = resItems,
                            selectedIndex = options.resolutions.indexOf(settings.dpi).coerceAtLeast(0),
                            onItemSelected = { commit(settings.copy(dpi = options.resolutions[it])) },
                        )
                    }
                }
                if (options.showColor) {
                    item {
                        SegmentedDropdownItem(
                            icon = Icons.Rounded.DocumentScanner,
                            title = stringResource(R.string.hp_scan_color_mode),
                            summary = colorItems.getOrElse(options.colorModes.indexOf(settings.colorMode), { colorItems[0] }),
                            items = colorItems,
                            selectedIndex = options.colorModes.indexOf(settings.colorMode).coerceAtLeast(0),
                            onItemSelected = { commit(settings.copy(colorMode = options.colorModes[it])) },
                        )
                    }
                }
                if (options.showDuplex) {
                    item {
                        SegmentedDropdownItem(
                            icon = Icons.Rounded.DocumentScanner,
                            title = stringResource(R.string.hp_scan_duplex),
                            summary = if (settings.duplex) stringResource(R.string.hp_scan_duplex_on) else stringResource(R.string.hp_scan_duplex_off),
                            items = duplexItems,
                            selectedIndex = if (settings.duplex) 1 else 0,
                            onItemSelected = { commit(settings.copy(duplex = it == 1)) },
                        )
                    }
                }
                if (options.showFormat) {
                    item {
                        SegmentedDropdownItem(
                            icon = Icons.Rounded.DocumentScanner,
                            title = stringResource(R.string.hp_scan_format),
                            summary = formatItems.getOrElse(options.formats.indexOf(settings.format), { formatItems[0] }),
                            items = formatItems,
                            selectedIndex = options.formats.indexOf(settings.format).coerceAtLeast(0),
                            onItemSelected = { commit(settings.copy(format = options.formats[it])) },
                        )
                    }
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