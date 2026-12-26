package com.hpprint.app.ui.viewmodel

import androidx.compose.runtime.Immutable
import com.hpprint.app.ui.UiMode
import com.hpprint.app.ui.theme.AppSettings

@Immutable
data class MainActivityUiState(
    val appSettings: AppSettings,
    val pageScale: Float,
    val enableBlur: Boolean,
    val enableLiquidGlass: Boolean = true,
    val enableFloatingBottomBar: Boolean,
    val enableFloatingBottomBarBlur: Boolean,
    val enableNavigationBadge: Boolean,
    val enableSwipeDismiss: Boolean,
    val pagerInterceptionMode: Int,
    val moduleDescriptionMaxLines: Int = 4,
    val checkUpdate: Boolean,
    val uiMode: UiMode,
)
