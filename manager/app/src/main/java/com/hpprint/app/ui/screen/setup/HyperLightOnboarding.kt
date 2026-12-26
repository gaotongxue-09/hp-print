package com.hpprint.app.ui.screen.setup

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Article
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Monitor
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hpprint.app.R
import com.hpprint.app.data.repository.SettingsRepositoryImpl
import com.hpprint.app.ui.LocalUiMode
import com.hpprint.app.ui.UiMode
import com.hpprint.app.ui.component.glass.GlassDialogActionButton
import com.hpprint.app.ui.component.glass.GlassDialogHost
import com.hpprint.app.ui.component.glass.LiquidGlassLogo
import com.hpprint.app.ui.component.hyperLiquidGlass
import com.hpprint.app.ui.component.pageControlSurface
import com.hpprint.app.ui.component.rememberTintBackdrop
import com.hpprint.app.ui.component.miuix.effect.BgEffectBackground
import com.hpprint.app.ui.theme.AppSettings
import com.hpprint.app.ui.theme.ColorMode
import com.hpprint.app.ui.theme.HpPrintTheme
import com.hpprint.app.ui.theme.LocalLiquidGlassEnabled
import com.hpprint.app.ui.util.LocalPageBackdrop
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.theme.MiuixTheme

private const val ONBOARDING_PAGE_COUNT = 6

private enum class OnboardingPage { Overview, SystemCheck, BasicSettings, Features, Statement, Done }

private data class SetupFeature(
    val titleRes: Int,
    val descRes: Int,
    val icon: ImageVector,
)

private val setupFeatures = listOf(
    SetupFeature(R.string.hp_setup_print_title, R.string.hp_setup_print_desc, Icons.Rounded.Print),
    SetupFeature(R.string.hp_setup_scan_title, R.string.hp_setup_scan_desc, Icons.Rounded.QrCodeScanner),
    SetupFeature(R.string.hp_setup_id_title, R.string.hp_setup_id_desc, Icons.Rounded.Badge),
    SetupFeature(R.string.hp_setup_template_title, R.string.hp_setup_template_desc, Icons.Rounded.Description),
    SetupFeature(R.string.hp_setup_tools_title, R.string.hp_setup_tools_desc, Icons.Rounded.AutoFixHigh),
    SetupFeature(R.string.hp_setup_monitor_title, R.string.hp_setup_monitor_desc, Icons.Rounded.Monitor),
)

@Composable
fun HyperLightOnboarding(onComplete: () -> Unit) {
    var uiMode by remember { mutableStateOf(UiMode.Miuix) }
    var colorMode by remember { mutableStateOf(ColorMode.SYSTEM) }
    val repo = remember { SettingsRepositoryImpl() }
    var liquidGlass by remember { mutableStateOf(repo.enableLiquidGlass) }
    val initialStep = remember { ProvisionManager.getStep().coerceIn(0, ONBOARDING_PAGE_COUNT - 1) }
    var page by remember { mutableIntStateOf(initialStep) }
    var showLaunch by remember {
        mutableStateOf(initialStep == 0 && ProvisionManager.shouldPlayLaunchAnimation())
    }
    var statementConfirmed by remember {
        mutableStateOf(UpdateNoticeGate.hasSeenCurrentVersion())
    }
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val haptic = { type: Int ->
        view.performHapticFeedback(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) type else HapticFeedbackConstants.VIRTUAL_KEY
        )
    }

    LaunchedEffect(showLaunch) {
        if (showLaunch) {
            haptic(HapticFeedbackConstants.CLOCK_TICK)
            delay(1250)
            ProvisionManager.markLaunchAnimated()
            showLaunch = false
            haptic(HapticFeedbackConstants.VIRTUAL_KEY)
        }
    }

    val appSettings = AppSettings(
        colorMode = colorMode,
        keyColor = 0,
        paletteStyle = PaletteStyle.TonalSpot,
        colorSpec = ColorSpec.SpecVersion.SPEC_2025,
    )

    CompositionLocalProvider(
        LocalUiMode provides uiMode,
        LocalLiquidGlassEnabled provides liquidGlass,
    ) {
        HpPrintTheme(appSettings = appSettings, uiMode = UiMode.Miuix) {
            AnimatedContent(
                targetState = showLaunch,
                transitionSpec = {
                    (fadeIn(tween(360)) + scaleIn(initialScale = 1.06f, animationSpec = tween(420)))
                        .togetherWith(fadeOut(tween(300)) + scaleOut(targetScale = 0.96f, animationSpec = tween(300)))
                },
                label = "onboardingLaunchToGuide",
            ) { launching ->
                if (launching) {
                    HyperLaunchSplash()
                } else {
                    val backdrop = rememberLayerBackdrop()
                    CompositionLocalProvider(LocalPageBackdrop provides backdrop) {
                        BgEffectBackground(
                            dynamicBackground = true,
                            modifier = Modifier.fillMaxSize(),
                            bgModifier = Modifier.layerBackdrop(backdrop),
                            isFullSize = true,
                            effectBackground = true,
                            alpha = { 1f },
                        ) {
                            OnboardingScaffold(
                                page = page,
                                uiMode = uiMode,
                                colorMode = colorMode,
                                liquidGlass = liquidGlass,
                                statementConfirmed = statementConfirmed,
                                onPageChange = { target ->
                                    val clamped = target.coerceIn(0, ONBOARDING_PAGE_COUNT - 1)
                                    if (clamped != page) {
                                        page = clamped
                                        ProvisionManager.setStep(clamped)
                                        haptic(HapticFeedbackConstants.VIRTUAL_KEY)
                                    }
                                },
                                onUiModeChange = {
                                    uiMode = it
                                    repo.uiMode = it.value
                                },
                                onColorModeChange = {
                                    colorMode = it
                                    repo.themeMode = it.value
                                },
                                onLiquidGlassChange = {
                                    liquidGlass = it
                                    repo.enableLiquidGlass = it
                                },
                                onStatementConfirmed = {
                                    statementConfirmed = true
                                    UpdateNoticeGate.markSeen()
                                },
                                onFinish = {
                                    repo.uiMode = uiMode.value
                                    repo.themeMode = colorMode.value
                                    repo.enableLiquidGlass = liquidGlass
                                    UpdateNoticeGate.markSeen()
                                    ProvisionManager.setProvisioned(true)
                                    ProvisionManager.setStep(0)
                                    onComplete()
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HyperLaunchSplash() {
    val logoAlpha = remember { Animatable(0f) }
    val logoScale = remember { Animatable(0.72f) }
    val titleAlpha = remember { Animatable(0f) }
    val titleOffset = remember { Animatable(24f) }
    LaunchedEffect(Unit) {
        launch { logoAlpha.animateTo(1f, tween(420)) }
        launch { logoScale.animateTo(1f, spring(dampingRatio = 0.68f, stiffness = 420f)) }
        delay(180)
        launch { titleAlpha.animateTo(1f, tween(460)) }
        titleOffset.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = 520f))
    }
    val cs = MiuixTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(cs.surface, cs.surfaceContainerHigh.copy(alpha = 0.92f), cs.surface)
                )
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            LiquidGlassLogo(
                modifier = Modifier.graphicsLayer {
                    alpha = logoAlpha.value
                    scaleX = logoScale.value
                    scaleY = logoScale.value
                },
                size = 132.dp,
            )
            Text(
                text = stringResource(R.string.hp_setup_welcome_title),
                color = cs.onBackground,
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .padding(top = 18.dp)
                    .graphicsLayer {
                        alpha = titleAlpha.value
                        translationY = titleOffset.value
                    },
            )
            Text(
                text = stringResource(R.string.hp_onboarding_launch_tagline),
                color = cs.onBackground.copy(alpha = 0.62f),
                fontSize = 14.sp,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .graphicsLayer { alpha = titleAlpha.value * 0.9f },
            )
        }
    }
}

@Composable
private fun OnboardingScaffold(
    page: Int,
    uiMode: UiMode,
    colorMode: ColorMode,
    liquidGlass: Boolean,
    statementConfirmed: Boolean,
    onPageChange: (Int) -> Unit,
    onUiModeChange: (UiMode) -> Unit,
    onColorModeChange: (ColorMode) -> Unit,
    onLiquidGlassChange: (Boolean) -> Unit,
    onStatementConfirmed: () -> Unit,
    onFinish: () -> Unit,
) {
    val cs = MiuixTheme.colorScheme
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val pageEnum = OnboardingPage.entries[page]
    var showTerms by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = statusTop, bottom = navBottom),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 顶部步骤计数与进度
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.hp_onboarding_step, page + 1, ONBOARDING_PAGE_COUNT),
                    color = cs.onBackground.copy(alpha = 0.55f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(ONBOARDING_PAGE_COUNT) { index ->
                        val active = index <= page
                        Box(
                            modifier = Modifier
                                .size(width = if (index == page) 22.dp else 7.dp, height = 7.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) cs.primary else cs.onBackground.copy(alpha = 0.16f)
                                )
                        )
                    }
                }
            }

            AnimatedContent(
                targetState = pageEnum,
                modifier = Modifier.weight(1f),
                transitionSpec = {
                    val forward = targetState.ordinal > initialState.ordinal
                    val dir = if (forward) 1 else -1
                    (slideInHorizontally(tween(520, easing = FastOutSlowInEasing)) { it * dir / 2 } +
                            fadeIn(tween(420)) +
                            scaleIn(initialScale = 0.96f, animationSpec = tween(480)))
                        .togetherWith(
                            slideOutHorizontally(tween(420, easing = FastOutSlowInEasing)) { -it * dir / 3 } +
                                    fadeOut(tween(300)) +
                                    scaleOut(targetScale = 0.97f, animationSpec = tween(360))
                        ) using SizeTransform(clip = false)
                },
                label = "onboardingPageSwitch",
            ) { target ->
                when (target) {
                    OnboardingPage.Overview -> OverviewPage(onNext = { onPageChange(1) })
                    OnboardingPage.SystemCheck -> SystemCheckPage(onNext = { onPageChange(2) })
                    OnboardingPage.BasicSettings -> BasicSettingsPage(
                        uiMode = uiMode,
                        colorMode = colorMode,
                        liquidGlass = liquidGlass,
                        onUiModeChange = onUiModeChange,
                        onColorModeChange = onColorModeChange,
                        onLiquidGlassChange = onLiquidGlassChange,
                        onNext = { onPageChange(3) },
                    )
                    OnboardingPage.Features -> FeaturesPage(onNext = { onPageChange(4) })
                    OnboardingPage.Statement -> StatementPage(
                        confirmed = statementConfirmed,
                        onRead = { showTerms = true },
                        onNext = { onPageChange(5) },
                    )
                    OnboardingPage.Done -> DonePage(onFinish = onFinish)
                }
            }
        }

        if (showTerms) {
            HyperDisclaimerDialog(
                onDismiss = { showTerms = false },
                onConfirm = {
                    onStatementConfirmed()
                    showTerms = false
                },
            )
        }
    }
}

@Composable
private fun PageHeader(title: String, subtitle: String) {
    val cs = MiuixTheme.colorScheme
    Column(modifier = Modifier.padding(horizontal = 24.dp)) {
        Text(text = title, color = cs.onBackground, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text(
            text = subtitle,
            color = cs.onBackground.copy(alpha = 0.62f),
            fontSize = 14.sp,
            lineHeight = 21.sp,
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}

@Composable
private fun HyperGlassCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val backdrop = LocalPageBackdrop.current ?: rememberTintBackdrop()
    val cs = MiuixTheme.colorScheme
    val shape = remember { top.yukonga.miuix.kmp.material.GlassShape(26.dp, smoothing = 0.6f) }
    val liquid = LocalLiquidGlassEnabled.current
    val surface = Modifier.pageControlSurface(
        backdrop = backdrop,
        shape = shape,
        material = top.yukonga.miuix.kmp.material.GlassMaterials.puredThinGlass(cs.background.luminance() < 0.5f),
        stroke = top.yukonga.miuix.kmp.material.GlassEdgeStrokes.forTheme(cs.background.luminance() < 0.5f),
        fallback = Modifier.clip(shape).background(cs.surfaceContainerHigh),
    )
    Box(modifier = modifier.then(surface).padding(18.dp)) { content() }
}

@Composable
private fun HyperPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val cs = MiuixTheme.colorScheme
    val shape = remember { RoundedCornerShape(999.dp) }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, label = "hyperPrimaryScale")
    val view = LocalView.current
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(
                if (enabled) Brush.verticalGradient(
                    listOf(cs.primary, cs.primary.copy(alpha = 0.88f))
                ) else Brush.verticalGradient(
                    listOf(cs.onBackground.copy(alpha = 0.12f), cs.onBackground.copy(alpha = 0.08f))
                )
            )
            .then(if (enabled) Modifier.hyperLiquidGlass(shape = shape, cornerRadius = 30.dp) else Modifier)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
            ) {
                view.performHapticFeedback(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.CLOCK_TICK
                    else HapticFeedbackConstants.VIRTUAL_KEY
                )
                onClick()
            }
            .padding(vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (enabled) cs.onPrimary else cs.onBackground.copy(alpha = 0.38f),
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun BottomActions(
    page: Int,
    nextLabel: String,
    nextEnabled: Boolean = true,
    onBack: (() -> Unit)? = null,
    onNext: () -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp)) {
        if (onBack != null) {
            Text(
                text = stringResource(R.string.hp_onboarding_back),
                color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.55f),
                fontSize = 13.sp,
                modifier = Modifier
                    .padding(bottom = 8.dp)
                    .clickable(onClick = onBack),
            )
        }
        HyperPrimaryButton(
            text = nextLabel,
            onClick = onNext,
            enabled = nextEnabled,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun OverviewPage(onNext: () -> Unit) {
    val cs = MiuixTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 8.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            LiquidGlassLogo(size = 96.dp)
            Text(
                text = stringResource(R.string.hp_setup_welcome_title),
                color = cs.onBackground,
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 10.dp),
            )
            Text(
                text = stringResource(R.string.hp_setup_welcome_subtitle),
                color = cs.onBackground.copy(alpha = 0.62f),
                fontSize = 14.sp,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        Column(
            modifier = Modifier.padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            setupFeatures.take(3).forEachIndexed { index, feature ->
                HyperGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(cs.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(feature.icon, contentDescription = null, tint = cs.primary, modifier = Modifier.size(24.dp))
                        }
                        Column(modifier = Modifier.padding(start = 14.dp)) {
                            Text(
                                text = stringResource(feature.titleRes),
                                color = cs.onBackground,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = stringResource(feature.descRes),
                                color = cs.onBackground.copy(alpha = 0.62f),
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp,
                                maxLines = 2,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        BottomActions(
            page = 0,
            nextLabel = stringResource(R.string.hp_setup_get_started),
            onNext = onNext,
        )
    }
}

@Composable
private fun SystemCheckPage(onNext: () -> Unit) {
    val cs = MiuixTheme.colorScheme
    val context = LocalContext.current
    val online = remember {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val capabilities = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }
    val glassSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val liquidOn = LocalLiquidGlassEnabled.current
    Column(modifier = Modifier.fillMaxSize()) {
        PageHeader(
            title = stringResource(R.string.hp_onboarding_system_title),
            subtitle = stringResource(R.string.hp_onboarding_system_desc),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CheckRow(
                title = stringResource(R.string.hp_onboarding_check_os),
                summary = stringResource(R.string.hp_onboarding_check_os_ok),
                icon = Icons.Rounded.CheckCircle,
                ok = true,
            )
            CheckRow(
                title = stringResource(R.string.hp_onboarding_check_glass),
                summary = stringResource(
                    if (glassSupported && liquidOn) R.string.hp_onboarding_check_glass_ok
                    else R.string.hp_onboarding_check_glass_fallback
                ),
                icon = Icons.Rounded.WaterDrop,
                ok = glassSupported && liquidOn,
            )
            CheckRow(
                title = stringResource(R.string.hp_onboarding_check_network),
                summary = stringResource(
                    if (online) R.string.hp_onboarding_check_network_ok
                    else R.string.hp_onboarding_check_network_off
                ),
                icon = Icons.Rounded.Wifi,
                ok = online,
            )
        }
        BottomActions(
            page = 1,
            nextLabel = stringResource(R.string.hp_onboarding_next),
            onNext = onNext,
        )
    }
}

@Composable
private fun CheckRow(title: String, summary: String, icon: ImageVector, ok: Boolean) {
    val cs = MiuixTheme.colorScheme
    HyperGlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(
                        if (ok) cs.primary.copy(alpha = 0.14f) else cs.error.copy(alpha = 0.14f)
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (ok) cs.primary else cs.error,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(modifier = Modifier.padding(start = 14.dp).weight(1f)) {
                Text(title, color = cs.onBackground, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    summary,
                    color = cs.onBackground.copy(alpha = 0.6f),
                    fontSize = 12.5.sp,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
            Icon(
                if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = if (ok) cs.primary else cs.onBackground.copy(alpha = 0.25f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun BasicSettingsPage(
    uiMode: UiMode,
    colorMode: ColorMode,
    liquidGlass: Boolean,
    onUiModeChange: (UiMode) -> Unit,
    onColorModeChange: (ColorMode) -> Unit,
    onLiquidGlassChange: (Boolean) -> Unit,
    onNext: () -> Unit,
) {
    val cs = MiuixTheme.colorScheme
    Column(modifier = Modifier.fillMaxSize()) {
        PageHeader(
            title = stringResource(R.string.hp_onboarding_basic_title),
            subtitle = stringResource(R.string.hp_onboarding_basic_desc),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HyperGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        stringResource(R.string.hp_setup_ui_style),
                        color = cs.onBackground,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        UiMode.entries.forEach { mode ->
                            HyperOptionChip(
                                text = when (mode) {
                                    UiMode.Miuix -> "Miuix"
                                    UiMode.Material -> "Material"
                                },
                                selected = uiMode == mode,
                                onClick = { onUiModeChange(mode) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
            HyperGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        stringResource(R.string.hp_setup_theme),
                        color = cs.onBackground,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(ColorMode.SYSTEM, ColorMode.LIGHT, ColorMode.DARK).forEach { mode ->
                            HyperOptionChip(
                                text = when (mode) {
                                    ColorMode.SYSTEM -> "跟随系统"
                                    ColorMode.LIGHT -> "浅色"
                                    else -> "深色"
                                },
                                selected = colorMode == mode,
                                onClick = { onColorModeChange(mode) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
            HyperGlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(cs.primary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.WaterDrop, contentDescription = null, tint = cs.primary, modifier = Modifier.size(22.dp))
                    }
                    Column(modifier = Modifier.padding(start = 14.dp).weight(1f)) {
                        Text(
                            stringResource(R.string.settings_liquid_glass),
                            color = cs.onBackground,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            stringResource(R.string.settings_liquid_glass_summary),
                            color = cs.onBackground.copy(alpha = 0.58f),
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            modifier = Modifier.padding(top = 3.dp),
                        )
                    }
                    HyperToggle(checked = liquidGlass, onCheckedChange = onLiquidGlassChange)
                }
            }
        }
        BottomActions(
            page = 2,
            nextLabel = stringResource(R.string.hp_onboarding_next),
            onBack = { },
            onNext = onNext,
        )
    }
}

@Composable
private fun HyperOptionChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MiuixTheme.colorScheme
    val shape = RoundedCornerShape(999.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (selected) cs.primary else cs.onBackground.copy(alpha = 0.07f))
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (selected) cs.onPrimary else cs.onBackground.copy(alpha = 0.82f),
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

@Composable
private fun HyperToggle(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val cs = MiuixTheme.colorScheme
    val offset by animateFloatAsState(if (checked) 1f else 0f, spring(0.72f, 500f), label = "hyperToggle")
    Box(
        modifier = Modifier
            .size(width = 52.dp, height = 32.dp)
            .clip(CircleShape)
            .background(if (checked) cs.primary else cs.onBackground.copy(alpha = 0.18f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onCheckedChange(!checked) }
            .padding(3.dp),
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .graphicsLayer { translationX = offset * 20.dp.toPx() }
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

@Composable
private fun FeaturesPage(onNext: () -> Unit) {
    val cs = MiuixTheme.colorScheme
    Column(modifier = Modifier.fillMaxSize()) {
        PageHeader(
            title = stringResource(R.string.hp_onboarding_feature_title),
            subtitle = stringResource(R.string.hp_onboarding_feature_desc),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            setupFeatures.chunked(2).forEach { rowItems ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    rowItems.forEach { feature ->
                        HyperGlassCard(modifier = Modifier.weight(1f)) {
                            Column {
                                Icon(
                                    feature.icon,
                                    contentDescription = null,
                                    tint = cs.primary,
                                    modifier = Modifier.size(26.dp),
                                )
                                Text(
                                    stringResource(feature.titleRes),
                                    color = cs.onBackground,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(top = 10.dp),
                                )
                                Text(
                                    stringResource(feature.descRes),
                                    color = cs.onBackground.copy(alpha = 0.6f),
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp,
                                    maxLines = 3,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                        }
                    }
                    if (rowItems.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        BottomActions(
            page = 3,
            nextLabel = stringResource(R.string.hp_onboarding_next),
            onNext = onNext,
        )
    }
}

@Composable
private fun StatementPage(
    confirmed: Boolean,
    onRead: () -> Unit,
    onNext: () -> Unit,
) {
    val cs = MiuixTheme.colorScheme
    Column(modifier = Modifier.fillMaxSize()) {
        PageHeader(
            title = stringResource(R.string.hp_onboarding_statement_title),
            subtitle = stringResource(R.string.hp_onboarding_statement_desc),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HyperGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Article,
                            contentDescription = null,
                            tint = cs.primary,
                            modifier = Modifier.size(24.dp),
                        )
                        Text(
                            stringResource(R.string.hp_update_notice_title),
                            color = cs.onBackground,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 10.dp),
                        )
                    }
                    Text(
                        stringResource(R.string.hp_update_notice_body),
                        color = cs.onBackground.copy(alpha = 0.68f),
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                        maxLines = 5,
                    )
                    HyperOptionChip(
                        text = stringResource(R.string.hp_onboarding_read_statement),
                        selected = false,
                        onClick = onRead,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            HyperGlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { if (!confirmed) onRead() },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (confirmed) cs.primary else cs.onBackground.copy(alpha = 0.08f)
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (confirmed) {
                            Icon(
                                Icons.Rounded.Check,
                                contentDescription = null,
                                tint = cs.onPrimary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    Text(
                        stringResource(R.string.hp_onboarding_agree),
                        color = cs.onBackground,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }
            }
        }
        BottomActions(
            page = 4,
            nextLabel = stringResource(R.string.hp_onboarding_next),
            nextEnabled = confirmed,
            onNext = onNext,
        )
    }
}

@Composable
private fun DonePage(onFinish: () -> Unit) {
    val cs = MiuixTheme.colorScheme
    val scale = remember { Animatable(0.5f) }
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { alpha.animateTo(1f, tween(360)) }
        launch { scale.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 460f)) }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(48.dp))
        Box(
            modifier = Modifier
                .size(108.dp)
                .graphicsLayer {
                    this.alpha = alpha.value
                    scaleX = scale.value
                    scaleY = scale.value
                }
                .clip(CircleShape)
                .background(cs.primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = cs.primary,
                modifier = Modifier.size(56.dp),
            )
        }
        Text(
            stringResource(R.string.hp_onboarding_done_title),
            color = cs.onBackground,
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 24.dp),
        )
        Text(
            stringResource(R.string.hp_onboarding_done_desc),
            color = cs.onBackground.copy(alpha = 0.62f),
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 10.dp),
        )
        Spacer(Modifier.weight(1f))
        HyperPrimaryButton(
            text = stringResource(R.string.hp_onboarding_enter),
            onClick = onFinish,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(14.dp))
    }
}

@Composable
private fun HyperDisclaimerDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val backdrop = rememberTintBackdrop()
    val cs = MiuixTheme.colorScheme
    var secondsLeft by remember { mutableIntStateOf(5) }
    var checked by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (secondsLeft > 0) {
            delay(1000)
            secondsLeft--
        }
    }
    val ready = checked && secondsLeft == 0
    GlassDialogHost(
        show = true,
        onDismissRequest = onDismiss,
        backdrop = backdrop,
        title = stringResource(R.string.hp_update_notice_title),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .height(260.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    stringResource(R.string.hp_update_notice_body),
                    color = cs.onSurface.copy(alpha = 0.86f),
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                )
                Text(
                    stringResource(R.string.hp_update_notice_star),
                    color = cs.primary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
                Text(
                    stringResource(R.string.hp_update_notice_reminder),
                    color = cs.onSurface.copy(alpha = 0.72f),
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { checked = !checked }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (checked) cs.primary else cs.onSurface.copy(alpha = 0.1f)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (checked) {
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = cs.onPrimary, modifier = Modifier.size(15.dp))
                    }
                }
                Text(
                    stringResource(R.string.hp_onboarding_agree),
                    color = cs.onSurface,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(start = 10.dp),
                )
            }
            Spacer(Modifier.height(10.dp))
            GlassDialogActionButton(
                text = if (secondsLeft > 0) {
                    stringResource(R.string.hp_onboarding_confirm_wait, secondsLeft)
                } else {
                    stringResource(R.string.hp_onboarding_confirm)
                },
                onClick = onConfirm,
                modifier = Modifier.fillMaxWidth(),
                role = GlassDialogButtonRole.Primary,
                enabled = ready,
            )
        }
    }
}
