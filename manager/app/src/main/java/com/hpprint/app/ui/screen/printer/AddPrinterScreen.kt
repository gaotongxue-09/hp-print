package com.hpprint.app.ui.screen.printer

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hpprint.app.R
import com.hpprint.app.ui.LocalUiMode
import com.hpprint.app.ui.UiMode
import com.hpprint.app.ui.component.glass.GlassPageIconButton
import com.hpprint.app.ui.component.glass.GlassPageTopAppBar
import com.hpprint.app.ui.component.material.ExpressiveScaffold
import com.hpprint.app.ui.component.material.SegmentedColumn
import com.hpprint.app.ui.component.material.SegmentedListItem
import com.hpprint.app.ui.component.miuix.EditText
import com.hpprint.app.ui.component.statustag.StatusTag
import com.hpprint.app.ui.hp.printerStatusColors
import com.hpprint.app.ui.theme.isInDarkTheme
import com.hpprint.app.ui.hp.printerStatusLabel
import com.hpprint.app.ui.theme.LocalEnableBlur
import com.hpprint.app.ui.util.rememberBlurBackdrop
import com.hpprint.app.ui.util.scrollEndVibration
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import com.hpprint.app.ui.navigation3.LocalNavigator
import com.hpprint.app.ui.navigation3.Route
import com.hpprint.app.ui.util.tiltPress
import com.hpprint.app.ui.viewmodel.MainActivityViewModel
import com.hpprint.app.ui.viewmodel.PrinterViewModel
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.hpprint.app.ui.component.glass.pageNestedScroll
import com.hpprint.app.ui.component.glass.rememberPageScrollBehavior

@Composable
fun AddPrinterScreen() {
    val viewModel = viewModel<PrinterViewModel>()
    // 必须拿 Activity 作用域的 MainActivityViewModel，才能切回「主页」Tab；
    // 默认的 LocalViewModelStoreOwner 是当前导航条目，改不到全局选中的 Tab。
    val mainViewModel = viewModel<MainActivityViewModel>(
        viewModelStoreOwner = LocalContext.current as ComponentActivity,
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val navigator = LocalNavigator.current

    var name by rememberSaveable { mutableStateOf("") }
    var model by rememberSaveable { mutableStateOf("") }
    var ip by rememberSaveable { mutableStateOf("") }
    var port by rememberSaveable { mutableStateOf("631") }

    val onAdd = {
        if (ip.isNotBlank()) {
            viewModel.addManual(
                name.ifBlank { ip },
                model.ifBlank { "HP Printer" },
                ip,
                port.toIntOrNull() ?: 631,
            )
        }
    }
    val onBack = { navigator.pop() }
    val openDetail: (String) -> Unit = { id -> navigator.push(Route.PrinterDetail(id)) }
    // 点击打印机卡片：设为默认 → 立即刷新一次状态 → 切到首页并回到首页。
    val onSelect: (String) -> Unit = { id ->
        viewModel.setDefault(id)
        viewModel.probeAll()
        mainViewModel.setSelectedMainPage(0)
        navigator.popUntil { it is Route.Main }
    }

    when (LocalUiMode.current) {
        UiMode.Miuix -> AddPrinterMiuix(state, name, { name = it }, model, { model = it }, ip, { ip = it }, port, { port = it }, viewModel::discover, onAdd, onBack, openDetail, onSelect)
        UiMode.Material -> AddPrinterMaterial(state, name, { name = it }, model, { model = it }, ip, { ip = it }, port, { port = it }, viewModel::discover, onAdd, onBack, openDetail, onSelect)
    }
}

@Composable
private fun AddPrinterMiuix(
    state: com.hpprint.app.ui.viewmodel.PrinterUiState,
    name: String, onName: (String) -> Unit,
    model: String, onModel: (String) -> Unit,
    ip: String, onIp: (String) -> Unit,
    port: String, onPort: (String) -> Unit,
    onDiscover: () -> Unit,
    onAdd: () -> Unit,
    onBack: () -> Unit,
    onOpenDetail: (String) -> Unit,
    onSelect: (String) -> Unit,
) {
    val enableBlur = LocalEnableBlur.current
    val backdrop = rememberBlurBackdrop(enableBlur)
    val scrollBehavior = rememberPageScrollBehavior()

    Scaffold(
        topBar = {
            GlassPageTopAppBar(
                title = stringResource(R.string.hp_add_printer),
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    GlassPageIconButton(onClick = onBack) {
                        Icon(MiuixIcons.Symbol.Back.toImageVector(), null, tint = MiuixTheme.colorScheme.onBackground)
                    }
                },
                actions = {
                    GlassPageIconButton(onClick = onDiscover, enabled = !state.isDiscovering) {
                        Icon(
                            Icons.Rounded.Radar,
                            stringResource(R.string.hp_discover),
                            tint = MiuixTheme.colorScheme.onBackground,
                        )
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
                ArrowPreference(
                    title = stringResource(R.string.hp_discover),
                    summary = if (state.isDiscovering) stringResource(R.string.hp_searching) else stringResource(R.string.hp_discover),
                    startAction = { Icon(Icons.Rounded.Radar, stringResource(R.string.hp_discover), modifier = Modifier.padding(end = 12.dp), tint = MiuixTheme.colorScheme.onBackground) },
                    enabled = !state.isDiscovering,
                    onClick = onDiscover,
                )
                if (state.discovered.isEmpty() && !state.isDiscovering) {
                    BasicComponent(
                        title = stringResource(R.string.hp_no_discovered),
                        summary = stringResource(R.string.hp_manual_add),
                        startAction = { Icon(Icons.Filled.Print, null, modifier = Modifier.padding(end = 12.dp), tint = MiuixTheme.colorScheme.onBackground) },
                    )
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                EditText(title = stringResource(R.string.hp_printer_name), value = name, onValueChange = onName, textHint = stringResource(R.string.hp_printer_name))
                EditText(title = stringResource(R.string.hp_printer_model), value = model, onValueChange = onModel, textHint = stringResource(R.string.hp_printer_model))
                EditText(title = stringResource(R.string.hp_ip_address), value = ip, onValueChange = onIp, textHint = stringResource(R.string.hp_ip_address), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                EditText(title = stringResource(R.string.hp_port), value = port, onValueChange = onPort, textHint = stringResource(R.string.hp_port), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                ArrowPreference(
                    title = stringResource(R.string.hp_add),
                    summary = stringResource(R.string.hp_manual_add),
                    startAction = { Icon(Icons.Filled.Print, stringResource(R.string.hp_add), modifier = Modifier.padding(end = 12.dp), tint = MiuixTheme.colorScheme.onBackground) },
                    enabled = ip.isNotBlank(),
                    onClick = onAdd,
                )
            }

            if (state.printers.isNotEmpty()) {
                state.printers.forEach { printer ->
                    val (bg, fg) = printerStatusColors(printer.status, isInDarkTheme())
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onSelect(printer.id) },
                        onLongPress = { onOpenDetail(printer.id) },
                        showIndication = true,
                        pressFeedbackType = PressFeedbackType.Tilt,
                    ) {
                        BasicComponent(
                            title = printer.name,
                            summary = "${printer.model} · ${printer.ip}",
                            startAction = { Icon(Icons.Filled.Print, printer.name, modifier = Modifier.padding(end = 12.dp), tint = MiuixTheme.colorScheme.onBackground) },
                            endActions = {
                                StatusTag(label = printerStatusLabel(printer.status), backgroundColor = bg, contentColor = fg)
                            },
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
}

@Composable
private fun AddPrinterMaterial(
    state: com.hpprint.app.ui.viewmodel.PrinterUiState,
    name: String, onName: (String) -> Unit,
    model: String, onModel: (String) -> Unit,
    ip: String, onIp: (String) -> Unit,
    port: String, onPort: (String) -> Unit,
    onDiscover: () -> Unit,
    onAdd: () -> Unit,
    onBack: () -> Unit,
    onOpenDetail: (String) -> Unit,
    onSelect: (String) -> Unit,
) {
    val scrollBehavior = rememberPageScrollBehavior()
    val backdrop = rememberLayerBackdrop()
    ExpressiveScaffold(
        topBar = {
            GlassPageTopAppBar(
                title = stringResource(R.string.hp_add_printer),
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
                .scrollEndVibration()
                .overScrollVertical()
                .pageNestedScroll(scrollBehavior)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            SegmentedColumn(modifier = Modifier.fillMaxWidth()) {
                item {
                    SegmentedListItem(
                        onClick = onDiscover,
                        headlineContent = { Text(stringResource(R.string.hp_discover)) },
                        supportingContent = {
                            Text(if (state.isDiscovering) stringResource(R.string.hp_searching) else stringResource(R.string.hp_no_discovered))
                        },
                        leadingContent = { Icon(Icons.Rounded.Radar, stringResource(R.string.hp_discover)) },
                    )
                }
            }

            OutlinedTextField(value = name, onValueChange = onName, modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.hp_printer_name)) }, singleLine = true)
            OutlinedTextField(value = model, onValueChange = onModel, modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.hp_printer_model)) }, singleLine = true)
            OutlinedTextField(value = ip, onValueChange = onIp, modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.hp_ip_address)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
            OutlinedTextField(value = port, onValueChange = onPort, modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.hp_port)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            Button(onClick = onAdd, enabled = ip.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Print, null)
                Text(stringResource(R.string.hp_add), modifier = Modifier.padding(start = 8.dp))
            }

            if (state.printers.isNotEmpty()) {
                SegmentedColumn(modifier = Modifier.fillMaxWidth(), title = stringResource(R.string.hp_printers)) {
                    state.printers.forEach { printer ->
                        item {
                            val (bg, fg) = printerStatusColors(printer.status, isInDarkTheme())
                            val interaction = remember { MutableInteractionSource() }
                            SegmentedListItem(
                                modifier = Modifier.tiltPress(interaction),
                                onClick = { onSelect(printer.id) },
                                onLongClick = { onOpenDetail(printer.id) },
                                interactionSource = interaction,
                                headlineContent = { Text(printer.name) },
                                supportingContent = { Text("${printer.model} · ${printer.ip}") },
                                leadingContent = { Icon(Icons.Filled.Print, printer.name) },
                                trailingContent = { StatusTag(label = printerStatusLabel(printer.status), backgroundColor = bg, contentColor = fg) },
                            )
                        }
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