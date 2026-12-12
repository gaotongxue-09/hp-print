package com.hpprint.app.ui.screen.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.unit.Dp
import com.hpprint.app.ui.LocalUiMode
import com.hpprint.app.ui.UiMode
import com.hpprint.app.ui.navigation3.Navigator
import com.hpprint.app.ui.navigation3.Route
import com.hpprint.app.ui.viewmodel.SettingsViewModel
import com.hpprint.app.ui.util.rememberUpdateChecker

@Composable
fun SettingPager(
    navigator: Navigator,
    bottomInnerPadding: Dp,
    isCurrentPage: Boolean = true,
) {
    val viewModel = viewModel<SettingsViewModel>()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val checkUpdate = rememberUpdateChecker()

    val actions = SettingsScreenActions(
        onOpenPrinters = { navigator.push(Route.AddPrinter) },
        onOpenPrintDefaults = { navigator.push(Route.PrintDefaults) },
        onOpenScanSettings = { navigator.push(Route.ScanSettings) },
        onOpenTheme = { navigator.push(Route.ColorPalette) },
        onSetUiModeIndex = { index ->
            viewModel.setUiMode(if (index == 0) UiMode.Miuix.value else UiMode.Material.value)
        },
        onOpenAbout = { navigator.push(Route.About) },
        onCheckUpdate = { checkUpdate(true) },
        onSetCheckUpdate = viewModel::setCheckUpdate,
    )

    when (LocalUiMode.current) {
        UiMode.Miuix -> SettingPagerMiuix(uiState, actions, bottomInnerPadding)
        UiMode.Material -> SettingPagerMaterial(uiState, actions, bottomInnerPadding)
    }
}