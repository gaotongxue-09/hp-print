package com.hpprint.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.dynamiccolor.DynamicScheme
import com.materialkolor.hct.Hct
import com.materialkolor.scheme.SchemeContent
import com.materialkolor.scheme.SchemeExpressive
import com.materialkolor.scheme.SchemeFidelity
import com.materialkolor.scheme.SchemeFruitSalad
import com.materialkolor.scheme.SchemeMonochrome
import com.materialkolor.scheme.SchemeNeutral
import com.materialkolor.scheme.SchemeRainbow
import com.materialkolor.scheme.SchemeTonalSpot
import com.materialkolor.scheme.SchemeVibrant

/**
 * material-kolor 5.0.1 的 `rememberDynamicColorScheme` 仍在调用已删除的
 * `com.materialkolor.scheme.DynamicScheme`，与 miuix 0.9.5 带入的
 * material-color-utilities 6.0.0 不兼容。这里直接用 6.0.0 的 scheme API 生成配色。
 */
@Composable
fun rememberDynamicColorScheme(
    seedColor: Color,
    isDark: Boolean,
    isAmoled: Boolean = false,
    style: PaletteStyle,
    specVersion: ColorSpec.SpecVersion,
): ColorScheme {
    return remember(seedColor, isDark, isAmoled, style, specVersion) {
        val scheme = buildDynamicScheme(seedColor, isDark, style, specVersion)
        scheme.toColorScheme().amoledBackground(isAmoled)
    }
}

private fun buildDynamicScheme(
    seedColor: Color,
    isDark: Boolean,
    style: PaletteStyle,
    specVersion: ColorSpec.SpecVersion,
): DynamicScheme {
    val hct = Hct.fromInt(seedColor.toArgb())
    val platform = DynamicScheme.Platform.PHONE
    return when (style) {
        PaletteStyle.TonalSpot -> SchemeTonalSpot(hct, isDark, 0.0, specVersion, platform)
        PaletteStyle.Neutral -> SchemeNeutral(hct, isDark, 0.0, specVersion, platform)
        PaletteStyle.Vibrant -> SchemeVibrant(hct, isDark, 0.0, specVersion, platform)
        PaletteStyle.Expressive -> SchemeExpressive(hct, isDark, 0.0, specVersion, platform)
        PaletteStyle.Rainbow -> SchemeRainbow(hct, isDark, 0.0, specVersion, platform)
        PaletteStyle.FruitSalad -> SchemeFruitSalad(hct, isDark, 0.0, specVersion, platform)
        PaletteStyle.Monochrome -> SchemeMonochrome(hct, isDark, 0.0, specVersion, platform)
        PaletteStyle.Fidelity -> SchemeFidelity(hct, isDark, 0.0, specVersion, platform)
        PaletteStyle.Content -> SchemeContent(hct, isDark, 0.0, specVersion, platform)
    }
}

private fun DynamicScheme.toColorScheme(): ColorScheme = ColorScheme(
    primary = Color(primary),
    onPrimary = Color(onPrimary),
    primaryContainer = Color(primaryContainer),
    onPrimaryContainer = Color(onPrimaryContainer),
    inversePrimary = Color(inversePrimary),
    secondary = Color(secondary),
    onSecondary = Color(onSecondary),
    secondaryContainer = Color(secondaryContainer),
    onSecondaryContainer = Color(onSecondaryContainer),
    tertiary = Color(tertiary),
    onTertiary = Color(onTertiary),
    tertiaryContainer = Color(tertiaryContainer),
    onTertiaryContainer = Color(onTertiaryContainer),
    background = Color(background),
    onBackground = Color(onBackground),
    surface = Color(surface),
    onSurface = Color(onSurface),
    surfaceVariant = Color(surfaceVariant),
    onSurfaceVariant = Color(onSurfaceVariant),
    surfaceTint = Color(surfaceTint),
    inverseSurface = Color(inverseSurface),
    inverseOnSurface = Color(inverseOnSurface),
    error = Color(error),
    onError = Color(onError),
    errorContainer = Color(errorContainer),
    onErrorContainer = Color(onErrorContainer),
    outline = Color(outline),
    outlineVariant = Color(outlineVariant),
    scrim = Color(scrim),
    surfaceBright = Color(surfaceBright),
    surfaceDim = Color(surfaceDim),
    surfaceContainer = Color(surfaceContainer),
    surfaceContainerHigh = Color(surfaceContainerHigh),
    surfaceContainerHighest = Color(surfaceContainerHighest),
    surfaceContainerLow = Color(surfaceContainerLow),
    surfaceContainerLowest = Color(surfaceContainerLowest),
    primaryFixed = Color(primaryFixed),
    primaryFixedDim = Color(primaryFixedDim),
    onPrimaryFixed = Color(onPrimaryFixed),
    onPrimaryFixedVariant = Color(onPrimaryFixedVariant),
    secondaryFixed = Color(secondaryFixed),
    secondaryFixedDim = Color(secondaryFixedDim),
    onSecondaryFixed = Color(onSecondaryFixed),
    onSecondaryFixedVariant = Color(onSecondaryFixedVariant),
    tertiaryFixed = Color(tertiaryFixed),
    tertiaryFixedDim = Color(tertiaryFixedDim),
    onTertiaryFixed = Color(onTertiaryFixed),
    onTertiaryFixedVariant = Color(onTertiaryFixedVariant),
)
