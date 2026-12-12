package com.hpprint.app.ui.screen.setup

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button as MaterialButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hpprint.app.R
import com.hpprint.app.data.repository.SettingsRepositoryImpl
import com.hpprint.app.ui.LocalUiMode
import com.hpprint.app.ui.UiMode
import com.hpprint.app.ui.component.miuix.effect.BgEffectBackground
import com.hpprint.app.ui.theme.AppSettings
import com.hpprint.app.ui.theme.ColorMode
import com.hpprint.app.ui.theme.HpPrintTheme
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button as MiuixButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val BrandGreen = Color(0xFF10B981)

/** 引导页总步数：欢迎 / 6 个功能页 / 基本设置 / 完成。 */
private const val ONBOARDING_STEPS = 9

private data class FeatureStep(
    val titleRes: Int,
    val descRes: Int,
    @DrawableRes val imageRes: Int,
)

private val featureSteps = listOf(
    FeatureStep(
        titleRes = R.string.hp_setup_print_title,
        descRes = R.string.hp_setup_print_desc,
        imageRes = R.drawable.setup_print,
    ),
    FeatureStep(
        titleRes = R.string.hp_setup_scan_title,
        descRes = R.string.hp_setup_scan_desc,
        imageRes = R.drawable.setup_scan,
    ),
    FeatureStep(
        titleRes = R.string.hp_setup_id_title,
        descRes = R.string.hp_setup_id_desc,
        imageRes = R.drawable.setup_id,
    ),
    FeatureStep(
        titleRes = R.string.hp_setup_template_title,
        descRes = R.string.hp_setup_template_desc,
        imageRes = R.drawable.setup_template,
    ),
    FeatureStep(
        titleRes = R.string.hp_setup_tools_title,
        descRes = R.string.hp_setup_tools_desc,
        imageRes = R.drawable.setup_tools,
    ),
    FeatureStep(
        titleRes = R.string.hp_setup_monitor_title,
        descRes = R.string.hp_setup_monitor_desc,
        imageRes = R.drawable.setup_monitor,
    ),
)

@Composable
fun SetupScreen(onComplete: () -> Unit) {
    var uiMode by remember { mutableStateOf(UiMode.Miuix) }
    var colorMode by remember { mutableStateOf(ColorMode.SYSTEM) }

    val appSettings = AppSettings(
        colorMode = colorMode,
        keyColor = 0,
        paletteStyle = PaletteStyle.TonalSpot,
        colorSpec = ColorSpec.SpecVersion.SPEC_2025,
    )
    // 提升到主题分支之外，切换界面风格时不会丢失当前步骤。
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { ONBOARDING_STEPS })

    CompositionLocalProvider(LocalUiMode provides uiMode) {
        HpPrintTheme(appSettings = appSettings, uiMode = uiMode) {
            val finish = {
                val repo = SettingsRepositoryImpl()
                repo.uiMode = uiMode.value
                repo.themeMode = colorMode.value
                ProvisionManager.setProvisioned(true)
                // 不在这里记「已同意条款」：新用户完成引导后同样要过一次条款确认弹窗，
                // 由 UpdateNoticeGate 在首页首次组合时统一判断。
                onComplete()
            }
            val goTo: (Int) -> Unit = { page ->
                scope.launch {
                    pagerState.animateScrollToPage(page.coerceIn(0, ONBOARDING_STEPS - 1))
                }
            }

            val body = @Composable {
                OnboardingBody(
                    pagerState = pagerState,
                    uiMode = uiMode,
                    colorMode = colorMode,
                    onUiModeChange = { uiMode = it },
                    onColorModeChange = { colorMode = it },
                    onGoTo = goTo,
                    onFinish = finish,
                )
            }

            Box(Modifier.fillMaxSize()) {
                if (uiMode == UiMode.Miuix) {
                    // 与「关于页」一致：整套引导共用一个动态背景光效。
                    val backdrop = rememberLayerBackdrop()
                    BgEffectBackground(
                        dynamicBackground = true,
                        modifier = Modifier.fillMaxSize(),
                        bgModifier = Modifier.layerBackdrop(backdrop),
                        isFullSize = true,
                        effectBackground = true,
                        alpha = { 1f },
                    ) {
                        body()
                    }
                } else {
                    Box(Modifier.fillMaxSize().background(setupSurface())) {
                        body()
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingBody(
    pagerState: PagerState,
    uiMode: UiMode,
    colorMode: ColorMode,
    onUiModeChange: (UiMode) -> Unit,
    onColorModeChange: (ColorMode) -> Unit,
    onGoTo: (Int) -> Unit,
    onFinish: () -> Unit,
) {
    val onBackground = setupOnBackground()
    val primary = setupPrimary()
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navigationBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val currentPage = pagerState.currentPage

    Box(Modifier.fillMaxSize()) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            userScrollEnabled = false,
        ) { page ->
            val active = page == currentPage
            val enter by animateFloatAsState(
                targetValue = if (active) 1f else 0f,
                animationSpec = tween(durationMillis = 420),
                label = "onboardingEnter",
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        top = statusBarTop + 56.dp,
                        bottom = 116.dp + navigationBottom,
                    )
                    .graphicsLayer {
                        alpha = enter
                        translationY = (1f - enter) * 26.dp.toPx()
                    },
            ) {
                when (page) {
                    0 -> WelcomePageContent()
                    in 1..featureSteps.size -> FeaturePageContent(featureSteps[page - 1])
                    featureSteps.size + 1 -> ConfigPageContent(
                        uiMode = uiMode,
                        colorMode = colorMode,
                        onUiModeChange = onUiModeChange,
                        onColorModeChange = onColorModeChange,
                    )
                    else -> FinishPageContent()
                }
            }
        }

        // 顶部：步骤指示 + 跳过
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = statusBarTop)
                .height(56.dp)
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StepDots(
                activeIndex = currentPage,
                activeColor = primary,
                inactiveColor = onBackground.copy(alpha = 0.18f),
                modifier = Modifier.weight(1f),
            )
            if (currentPage < ONBOARDING_STEPS - 1) {
                Text(
                    text = stringResource(R.string.hp_setup_skip),
                    color = onBackground.copy(alpha = 0.6f),
                    fontSize = 14.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onFinish)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }

        // 底部：上一步 / 下一步 / 完成
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 28.dp)
                .padding(bottom = navigationBottom + 20.dp),
        ) {
            when (currentPage) {
                0 -> PrimaryButton(
                    text = stringResource(R.string.hp_setup_get_started),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onGoTo(1) },
                )

                ONBOARDING_STEPS - 1 -> PrimaryButton(
                    text = stringResource(R.string.hp_setup_done),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onFinish,
                )

                else -> Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SecondaryButton(
                        text = stringResource(R.string.hp_setup_back),
                        modifier = Modifier.weight(1f),
                        onClick = { onGoTo(currentPage - 1) },
                    )
                    PrimaryButton(
                        text = stringResource(R.string.hp_setup_next),
                        modifier = Modifier.weight(1f),
                        onClick = { onGoTo(currentPage + 1) },
                    )
                }
            }
        }
    }
}

@Composable
private fun StepDots(
    activeIndex: Int,
    activeColor: Color,
    inactiveColor: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        repeat(ONBOARDING_STEPS) { index ->
            Box(
                modifier = Modifier
                    .height(6.dp)
                    .width(if (index == activeIndex) 18.dp else 6.dp)
                    .clip(CircleShape)
                    .background(if (index == activeIndex) activeColor else inactiveColor),
            )
        }
    }
}

@Composable
private fun WelcomePageContent() {
    val onBackground = setupOnBackground()
    var entered by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        entered = true
    }

    val contentAlpha by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(durationMillis = 700),
    )

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.alpha(contentAlpha),
        ) {
            Text(
                text = stringResource(R.string.hp_setup_welcome_title),
                color = onBackground,
                fontSize = 34.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.hp_setup_welcome_subtitle),
                color = onBackground.copy(alpha = 0.6f),
                fontSize = 16.sp,
                lineHeight = 23.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun FeaturePageContent(step: FeatureStep) {
    val onBackground = setupOnBackground()
    val painter = painterResource(step.imageRes)
    // 宽高比按图片真实尺寸算，换图后不会把内容裁掉或留边
    val intrinsic = painter.intrinsicSize
    val ratio = if (intrinsic.width > 0f && intrinsic.height > 0f) {
        intrinsic.width / intrinsic.height
    } else {
        720f / 1420f
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth(0.66f)
                .aspectRatio(ratio)
                .clip(RoundedCornerShape(22.dp))
                .background(onBackground.copy(alpha = 0.06f))
                .border(1.dp, onBackground.copy(alpha = 0.08f), RoundedCornerShape(22.dp)),
        ) {
            Image(
                painter = painter,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
            )
        }
        Spacer(Modifier.height(30.dp))
        Text(
            text = stringResource(step.titleRes),
            color = onBackground,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(step.descRes),
            color = onBackground.copy(alpha = 0.62f),
            fontSize = 15.sp,
            lineHeight = 22.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun FinishPageContent() {
    val onBackground = setupOnBackground()
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = stringResource(R.string.hp_setup_finish_title),
                color = onBackground,
                fontSize = 34.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.hp_setup_finish_desc),
                color = onBackground.copy(alpha = 0.6f),
                fontSize = 16.sp,
                lineHeight = 23.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun setupSurface(): Color =
    if (LocalUiMode.current == UiMode.Material) MaterialTheme.colorScheme.surface
    else MiuixTheme.colorScheme.surface

@Composable
private fun setupOnBackground(): Color =
    if (LocalUiMode.current == UiMode.Material) MaterialTheme.colorScheme.onBackground
    else MiuixTheme.colorScheme.onBackground

@Composable
private fun setupPrimary(): Color =
    if (LocalUiMode.current == UiMode.Material) MaterialTheme.colorScheme.primary
    else MiuixTheme.colorScheme.primary

@Composable
private fun PrimaryButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    if (LocalUiMode.current == UiMode.Material) {
        MaterialButton(
            onClick = onClick,
            modifier = modifier.height(52.dp),
            shape = RoundedCornerShape(16.dp),
        ) {
            Text(
                text = text,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    } else {
        MiuixButton(
            onClick = onClick,
            modifier = modifier.height(52.dp),
            colors = ButtonDefaults.buttonColorsPrimary(),
        ) {
            MiuixText(
                text = text,
                fontSize = 17.sp,
            )
        }
    }
}

@Composable
private fun SecondaryButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    if (LocalUiMode.current == UiMode.Material) {
        OutlinedButton(
            onClick = onClick,
            modifier = modifier.height(52.dp),
            shape = RoundedCornerShape(16.dp),
        ) {
            Text(text = text, fontSize = 16.sp)
        }
    } else {
        MiuixButton(
            onClick = onClick,
            modifier = modifier.height(52.dp),
        ) {
            MiuixText(text = text, fontSize = 16.sp)
        }
    }
}

@Composable
private fun ConfigPageContent(
    uiMode: UiMode,
    colorMode: ColorMode,
    onUiModeChange: (UiMode) -> Unit,
    onColorModeChange: (ColorMode) -> Unit,
) {
    val onBackground = setupOnBackground()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.hp_setup_ui_style),
            color = onBackground,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(onBackground.copy(alpha = 0.08f))
                .padding(4.dp),
        ) {
            SegmentedOption(
                label = "Miuix",
                selected = uiMode == UiMode.Miuix,
                onBackground = onBackground,
                onClick = { onUiModeChange(UiMode.Miuix) },
                modifier = Modifier.weight(1f),
            )
            SegmentedOption(
                label = "Material",
                selected = uiMode == UiMode.Material,
                onBackground = onBackground,
                onClick = { onUiModeChange(UiMode.Material) },
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(32.dp))

        Text(
            text = stringResource(R.string.hp_setup_theme),
            color = onBackground,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(onBackground.copy(alpha = 0.08f))
                .padding(4.dp),
        ) {
            SegmentedOption(
                label = stringResource(R.string.settings_theme_mode_system),
                selected = colorMode == ColorMode.SYSTEM,
                onBackground = onBackground,
                onClick = { onColorModeChange(ColorMode.SYSTEM) },
                modifier = Modifier.weight(1f),
            )
            SegmentedOption(
                label = stringResource(R.string.settings_theme_mode_light),
                selected = colorMode == ColorMode.LIGHT,
                onBackground = onBackground,
                onClick = { onColorModeChange(ColorMode.LIGHT) },
                modifier = Modifier.weight(1f),
            )
            SegmentedOption(
                label = stringResource(R.string.settings_theme_mode_dark),
                selected = colorMode == ColorMode.DARK,
                onBackground = onBackground,
                onClick = { onColorModeChange(ColorMode.DARK) },
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SegmentedOption(
    label: String,
    selected: Boolean,
    onBackground: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val primary = setupPrimary()
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(11.dp))
            .background(if (selected) primary else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else onBackground,
            fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}
