package com.hpprint.app.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults.flingBehavior
import androidx.compose.foundation.pager.PagerDefaults.pageNestedScrollConnection
import androidx.compose.foundation.pager.rememberPagerState
import com.hpprint.app.ui.component.material.ExpressiveDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.hpprint.app.Natives
import com.hpprint.app.R
import com.hpprint.app.data.monitor.StatusMonitor
import com.hpprint.app.ui.component.ManualDuplexConfirmNavigator
import com.hpprint.app.ui.component.bottombar.BottomBar
import com.hpprint.app.ui.component.bottombar.MainPagerState
import com.hpprint.app.ui.component.bottombar.NavigationBadgeState
import com.hpprint.app.ui.component.bottombar.SideRail
import com.hpprint.app.ui.component.bottombar.rememberMainPagerState
import com.hpprint.app.ui.component.bottombar.useNavigationRail
import com.hpprint.app.ui.component.glass.GlassDialogActionButton
import com.hpprint.app.ui.component.glass.LocalGlassDialogBackdrop
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import com.hpprint.app.ui.component.launch.LaunchSplash
import com.hpprint.app.ui.navigation3.LocalNavigator
import com.hpprint.app.ui.navigation3.Navigator
import com.hpprint.app.ui.navigation3.Route
import com.hpprint.app.ui.navigation3.rememberNavigator
import com.hpprint.app.ui.screen.about.AboutScreen
import com.hpprint.app.ui.screen.colorpalette.ColorPaletteScreen
import com.hpprint.app.ui.screen.dashboard.DashboardPager
import com.hpprint.app.ui.screen.manualduplex.ManualDuplexConfirmScreen
import com.hpprint.app.ui.screen.print.PrintPager
import com.hpprint.app.ui.screen.print.PrintHistoryScreen
import com.hpprint.app.ui.screen.printdefaults.PrintDefaultsScreen
import com.hpprint.app.ui.screen.scan.ScanHistoryScreen
import com.hpprint.app.ui.screen.preview.PrintPreviewScreen
import com.hpprint.app.ui.screen.printsetup.PrintSetupScreen
import com.hpprint.app.ui.screen.printer.AddPrinterScreen
import com.hpprint.app.ui.screen.printer.PrinterDetailScreen
import com.hpprint.app.ui.screen.scan.ScanPager
import com.hpprint.app.ui.screen.scan.ScanCameraScreen
import com.hpprint.app.ui.screen.scan.ScanDocScreen
import com.hpprint.app.ui.screen.scan.ScanOcrScreen
import com.hpprint.app.ui.screen.scan.ScanPreviewScreen
import com.hpprint.app.ui.screen.scan.ScanResultScreen
import com.hpprint.app.ui.screen.settings.SettingPager
import com.hpprint.app.ui.screen.setup.ProvisionManager
import com.hpprint.app.ui.screen.setup.SetupScreen
import com.hpprint.app.ui.screen.scansettings.ScanSettingsScreen
import com.hpprint.app.ui.screen.idphoto.IdPhotoScreen
import com.hpprint.app.ui.screen.certscan.CertHistoryScreen
import com.hpprint.app.ui.screen.certscan.CertScanScreen
import com.hpprint.app.ui.screen.papertemplate.PaperTemplateEditor
import com.hpprint.app.ui.screen.papertemplate.PaperTemplateGalleryScreen
import com.hpprint.app.ui.screen.resources.PrintResourceToolScreen
import com.hpprint.app.ui.screen.resources.PrintResourcesScreen
import com.hpprint.app.ui.theme.HpPrintTheme
import com.hpprint.app.ui.theme.LocalColorMode
import com.hpprint.app.ui.theme.LocalEnableBlur
import com.hpprint.app.ui.theme.LocalEnableFloatingBottomBar
import com.hpprint.app.ui.theme.LocalEnableFloatingBottomBarBlur
import com.hpprint.app.ui.theme.LocalEnableNavigationBadge
import com.hpprint.app.ui.theme.LocalLiquidGlassEnabled
import com.hpprint.app.ui.theme.LocalModuleDescriptionMaxLines
import com.hpprint.app.ui.util.rememberBlurBackdrop
import com.hpprint.app.ui.util.rememberContentReady
import com.hpprint.app.ui.viewmodel.MainActivityViewModel
import com.hpprint.app.ui.viewmodel.MainPagerConfig
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.core.rememberNavSystemCornerRadius

import top.yukonga.miuix.kmp.nav.transition.NavSwipeDirection
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PagerGestureNestedScrollConnection
import top.yukonga.miuix.kmp.utils.PagerInterceptionMode
import top.yukonga.miuix.kmp.utils.PagerNavigationSpringSpec
import top.yukonga.miuix.kmp.utils.pagerGestureOverride

class MainActivity : ComponentActivity() {

    @SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
    override fun onCreate(savedInstanceState: Bundle?) {
        // 系统启动页（浅色 + 圆形 Logo）会一直保留到应用画出第一帧再退场，
        // 应用第一帧就是首页，所以中间不会闪白或闪黑，也没有自绘的过渡动画。
        installSplashScreen()
        super.onCreate(savedInstanceState)
        StatusMonitor.start()

        setContent {
            val initiallyProvisioned = remember { ProvisionManager.isProvisioned() }
            var provisioned by remember { mutableStateOf(initiallyProvisioned) }
            // 只有冷启动才让首页卡片依次弹出，旋转屏幕或从后台回到前台都不重播。
            val playSplash = remember { savedInstanceState == null }

            LaunchSplash(enabled = playSplash) {
                // 引导页 → 首页直接切换，不做任何过渡动画。
                if (provisioned) {
                    ProvisionedContent(
                        activity = this@MainActivity,
                        viewModel = viewModel<MainActivityViewModel>(),
                    )
                } else {
                    SetupScreen(onComplete = { provisioned = true })
                }
            }
        }
    }
}

@SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
@Composable
private fun ProvisionedContent(activity: ComponentActivity, viewModel: MainActivityViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val selectedMainPage by viewModel.selectedMainPage.collectAsStateWithLifecycle()
    val appSettings = uiState.appSettings
    val uiMode = uiState.uiMode
    val darkMode = appSettings.colorMode.isDark || (appSettings.colorMode.isSystem && isSystemInDarkTheme())

    val context = LocalContext.current
    val localNetworkDenied = remember { mutableStateOf(false) }
    val localNetworkLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> localNetworkDenied.value = !granted }

    // Android 17（API 37）起，访问局域网打印机（IPP/eSCL/mDNS）必须持有「本地网络」权限，
    // 否则添加打印机后会被系统拦截而一直显示离线。
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 37 &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_LOCAL_NETWORK,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            localNetworkLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        }
    }
    if (localNetworkDenied.value) {
        ExpressiveDialog(
            onDismissRequest = { localNetworkDenied.value = false },
            title = { Text(stringResource(R.string.hp_local_network_title)) },
            text = { Text(stringResource(R.string.hp_local_network_message)) },
            confirmButton = {
                if (uiMode == UiMode.Miuix) {
                    GlassDialogActionButton(
                        text = stringResource(R.string.hp_local_network_settings),
                        onClick = {
                            localNetworkDenied.value = false
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.parse("package:${context.packageName}"),
                                    ),
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        role = GlassDialogButtonRole.Primary,
                    )
                } else {
                    TextButton(
                        onClick = {
                            localNetworkDenied.value = false
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.parse("package:${context.packageName}"),
                                    ),
                                )
                            }
                        },
                    ) { Text(stringResource(R.string.hp_local_network_settings)) }
                }
            },
            dismissButton = {
                if (uiMode == UiMode.Miuix) {
                    GlassDialogActionButton(
                        text = stringResource(R.string.hp_local_network_later),
                        onClick = { localNetworkDenied.value = false },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    TextButton(onClick = { localNetworkDenied.value = false }) {
                        Text(stringResource(R.string.hp_local_network_later))
                    }
                }
            },
        )
    }

    DisposableEffect(darkMode) {
        activity.enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ) { darkMode },
            navigationBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ) { darkMode },
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            activity.window.isNavigationBarContrastEnforced = false
        }
        onDispose { }
    }

    val navigator = rememberNavigator(Route.Main)
    val systemDensity = LocalDensity.current
    val density = remember(systemDensity, uiState.pageScale) {
        Density(systemDensity.density * uiState.pageScale, systemDensity.fontScale)
    }

    CompositionLocalProvider(
        LocalNavigator provides navigator,
        LocalDensity provides density,
        LocalColorMode provides appSettings.colorMode.value,
        LocalEnableBlur provides uiState.enableBlur,
        LocalLiquidGlassEnabled provides uiState.enableLiquidGlass,
        LocalEnableFloatingBottomBar provides uiState.enableFloatingBottomBar,
        LocalEnableFloatingBottomBarBlur provides uiState.enableFloatingBottomBarBlur,
        LocalEnableNavigationBadge provides uiState.enableNavigationBadge,
        LocalModuleDescriptionMaxLines provides uiState.moduleDescriptionMaxLines,
        LocalUiMode provides uiMode,
    ) {
        HpPrintTheme(appSettings = appSettings, uiMode = uiMode) {
            val swipeDismiss = if (uiState.enableSwipeDismiss) {
                if (LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) {
                    NavSwipeDirection.RightToLeft
                } else {
                    NavSwipeDirection.LeftToRight
                }
            } else {
                NavSwipeDirection.None
            }
            val mainScreenEntry = @Composable {
                MainScreen(
                    initialPage = selectedMainPage,
                    pagerInterceptionMode = uiState.pagerInterceptionMode,
                    onPageChanged = viewModel::setSelectedMainPage,
                )
            }

            val navDisplay = @Composable {
                NavDisplay(
                    backStack = navigator.backStack,
                    effects = NavDisplayEffects(cornerClipRadius = rememberNavSystemCornerRadius()),
                    onBack = { navigator.pop() },
                ) {
                    entry<Route.Main>(swipeDismiss = swipeDismiss) {
                        mainScreenEntry()
                    }
                    entry<Route.About>(swipeDismiss = swipeDismiss) { AboutScreen() }
                    entry<Route.ColorPalette>(swipeDismiss = swipeDismiss) { ColorPaletteScreen() }
                    entry<Route.AddPrinter>(swipeDismiss = swipeDismiss) { AddPrinterScreen() }
                    entry<Route.PrinterDetail>(swipeDismiss = swipeDismiss) { key -> PrinterDetailScreen(key.printerId) }
                    entry<Route.PrintSetup>(swipeDismiss = swipeDismiss) { key ->
                        PrintSetupScreen(key.files, key.webUrl)
                    }
                    entry<Route.PrintHistory>(swipeDismiss = swipeDismiss) { PrintHistoryScreen() }
                    entry<Route.ScanHistory>(swipeDismiss = swipeDismiss) { ScanHistoryScreen() }
                    entry<Route.ScanSettings>(swipeDismiss = swipeDismiss) { ScanSettingsScreen() }
                    entry<Route.PrintDefaults>(swipeDismiss = swipeDismiss) { PrintDefaultsScreen() }
                    entry<Route.IdPhoto>(swipeDismiss = swipeDismiss) { IdPhotoScreen() }
                    entry<Route.CertScan>(swipeDismiss = swipeDismiss) { CertScanScreen() }
                    entry<Route.CertHistory>(swipeDismiss = swipeDismiss) { CertHistoryScreen() }
                    entry<Route.ScanCamera>(swipeDismiss = swipeDismiss) { key -> ScanCameraScreen(key.docId) }
                    entry<Route.ScanDoc>(swipeDismiss = swipeDismiss) { key -> ScanDocScreen(key.docId) }
                    entry<Route.ScanOcr>(swipeDismiss = swipeDismiss) { key -> ScanOcrScreen(key.docId) }
                    entry<Route.PaperTemplateGallery>(swipeDismiss = swipeDismiss) {
                        PaperTemplateGalleryScreen(
                            onSelect = { navigator.push(Route.PaperTemplate(it.key)) },
                            onBack = { navigator.pop() },
                        )
                    }
                    entry<Route.PaperTemplate>(swipeDismiss = swipeDismiss) { key ->
                        PaperTemplateEditor(
                            navigator = navigator,
                            typeKey = key.typeKey,
                        )
                    }
                    entry<Route.PrintResources>(swipeDismiss = swipeDismiss) {
                        PrintResourcesScreen(
                            onOpenTool = { navigator.push(Route.PrintResourceTool(it)) },
                            onBack = { navigator.pop() },
                        )
                    }
                    entry<Route.PrintResourceTool>(swipeDismiss = swipeDismiss) { key ->
                        PrintResourceToolScreen(
                            toolId = key.toolId,
                            onBack = { navigator.pop() },
                            onPrint = { navigator.push(Route.PrintSetup(files = listOf(it))) },
                        )
                    }
                    entry<Route.PrintPreview>(swipeDismiss = swipeDismiss) { key ->
                        PrintPreviewScreen(
                            key.files,
                            key.webUrl,
                            key.pageRange,
                            key.pageStart,
                            key.pageEnd,
                            key.paperSize,
                            key.scaleToPaper,
                        )
                    }
                    entry<Route.ScanPreview>(swipeDismiss = swipeDismiss) { key -> ScanPreviewScreen(key.imageUri, key.autoRectify) }
                    entry<Route.ScanResult>(swipeDismiss = swipeDismiss) { key -> ScanResultScreen(key.pages) }
                    entry<Route.ManualDuplexConfirm>(swipeDismiss = swipeDismiss) { key ->
                        ManualDuplexConfirmScreen(key.title)
                    }
                    entry<Route.Home>(swipeDismiss = swipeDismiss) { mainScreenEntry() }
                    entry<Route.Print>(swipeDismiss = swipeDismiss) { mainScreenEntry() }
                    entry<Route.Scan>(swipeDismiss = swipeDismiss) { mainScreenEntry() }
                    entry<Route.Settings>(swipeDismiss = swipeDismiss) { mainScreenEntry() }
                }
            }

            Box(Modifier.fillMaxSize()) {
                when (uiMode) {
                    UiMode.Material -> androidx.compose.material3.Scaffold(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        Box(Modifier.fillMaxSize()) {
                            navDisplay()
                        }
                    }

                    UiMode.Miuix -> {
                        // 二级页面不在 MainScreen 的弹窗采样源范围内，这里为它们补一份整屏采样源，
                        // 避免二级页面上的弹窗丢失柔光玻璃效果；主界面仍使用 MainScreen 自己的采样源。
                        val isPushedRoute = navigator.backStack.size > 1
                        val pageDialogBackdrop = rememberLayerBackdrop(
                            backgroundColor = MiuixTheme.colorScheme.surface,
                        )
                        CompositionLocalProvider(
                            LocalGlassDialogBackdrop provides pageDialogBackdrop.takeIf { isPushedRoute },
                        ) {
                            Scaffold {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .then(
                                            if (isPushedRoute) {
                                                Modifier.layerBackdrop(pageDialogBackdrop)
                                            } else {
                                                Modifier
                                            },
                                        ),
                                ) {
                                    navDisplay()
                                }
                            }
                        }
                    }
                }

                ManualDuplexConfirmNavigator()
            }
        }
    }
}


val LocalMainPagerState = staticCompositionLocalOf<MainPagerState> { error("LocalMainPagerState not provided") }
@SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
@Composable
fun MainScreen(
    initialPage: Int = 0,
    pagerInterceptionMode: Int = PagerInterceptionMode.CrossAxis.ordinal,
    onPageChanged: (Int) -> Unit = {},
) {
    val navController = LocalNavigator.current
    val enableBlur = LocalEnableBlur.current
    val enableFloatingBottomBar = LocalEnableFloatingBottomBar.current
    val enableFloatingBottomBarBlur = LocalEnableFloatingBottomBarBlur.current
    val useNavigationRail = useNavigationRail(enableFloatingBottomBar)
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { MainPagerConfig.PAGE_COUNT })
    // initialPage 只在首次组合时生效；外部（例如添加打印机后回首页）改 selectedMainPage 时
    // 需要主动把已有 Pager 同步过去。用户滑动时 onPageChanged 会写回同一页，不会互相打架。
    LaunchedEffect(initialPage) {
        if (initialPage in 0 until MainPagerConfig.PAGE_COUNT && pagerState.currentPage != initialPage) {
            pagerState.scrollToPage(initialPage)
        }
    }
    val mainPagerState = rememberMainPagerState(
        pagerState = pagerState,
        animatePageChanges = !useNavigationRail,
    )
    val isFullFeatured = Natives.isFullFeatured()
    val pagerMode = PagerInterceptionMode.entries.getOrElse(pagerInterceptionMode) {
        PagerInterceptionMode.Native
    }
    val pagerFlingBehavior = flingBehavior(
        state = mainPagerState.pagerState,
        snapAnimationSpec = PagerNavigationSpringSpec,
    )
    val interceptPagerGestures = pagerMode == PagerInterceptionMode.CrossAxis
    var userScrollEnabled by remember(isFullFeatured) { mutableStateOf(isFullFeatured) }

    val navigationBadge = NavigationBadgeState()
    val uiMode = LocalUiMode.current
    val surfaceColor = when (uiMode) {
        UiMode.Material -> MaterialTheme.colorScheme.surface
        UiMode.Miuix -> MiuixTheme.colorScheme.surface
    }
    val blurBackdrop = rememberBlurBackdrop(enableBlur)

    val backdrop = rememberLayerBackdrop(backgroundColor = surfaceColor)

    val settledPage = mainPagerState.pagerState.settledPage
    LaunchedEffect(settledPage) {
        onPageChanged(settledPage)
    }

    val currentPage = mainPagerState.pagerState.currentPage
    LaunchedEffect(currentPage) {
        mainPagerState.syncPage()
    }

    MainScreenBackHandler(mainPagerState, navController)

    CompositionLocalProvider(
        LocalMainPagerState provides mainPagerState,
        LocalGlassDialogBackdrop provides backdrop.takeIf { uiMode == UiMode.Miuix },
    ) {
        val contentReady = rememberContentReady()
        val pagerContent = @Composable { bottomInnerPadding: Dp ->
            Box(
                modifier = Modifier
                    .then(if (blurBackdrop != null) Modifier.layerBackdrop(blurBackdrop) else Modifier)
                    .then(if (uiMode == UiMode.Miuix) Modifier.layerBackdrop(backdrop) else Modifier),
            ) {
                HorizontalPager(
                    modifier = Modifier
                        .pagerGestureOverride(
                            pagerState = mainPagerState.pagerState,
                            flingBehavior = pagerFlingBehavior,
                            mode = pagerMode,
                            enabled = userScrollEnabled,
                        ),
                    state = mainPagerState.pagerState,
                    beyondViewportPageCount = if (contentReady) 3 else 0,
                    overscrollEffect = null,
                    userScrollEnabled = userScrollEnabled && !interceptPagerGestures,
                    pageNestedScrollConnection = if (interceptPagerGestures) {
                        PagerGestureNestedScrollConnection
                    } else {
                        pageNestedScrollConnection(
                            state = mainPagerState.pagerState,
                            orientation = androidx.compose.foundation.gestures.Orientation.Horizontal,
                        )
                    },
                    flingBehavior = pagerFlingBehavior,
                ) { page ->
                    val isCurrentPage = page == settledPage
                    when (page) {
                        0 -> if (contentReady || isCurrentPage) DashboardPager(navController, bottomInnerPadding, isCurrentPage)
                        1 -> if (contentReady || isCurrentPage) PrintPager(navController, bottomInnerPadding, isCurrentPage)
                        2 -> if (contentReady || isCurrentPage) ScanPager(navController, bottomInnerPadding, isCurrentPage)
                        3 -> if (contentReady || isCurrentPage) SettingPager(navController, bottomInnerPadding, isCurrentPage)
                    }
                }
            }
        }

        if (useNavigationRail) {
            val startInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
                .only(WindowInsetsSides.Start)
            val navBarBottomPadding = WindowInsets.systemBars.asPaddingValues().calculateBottomPadding()

            when (uiMode) {
                UiMode.Material -> androidx.compose.material3.Scaffold(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(modifier = Modifier.weight(1f)) {
                            SideRail(navigationBadge)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .consumeWindowInsets(startInsets)
                            ) {
                                pagerContent(navBarBottomPadding)
                            }
                        }
                    }
                }

                UiMode.Miuix -> Scaffold { _ ->
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(modifier = Modifier.weight(1f)) {
                            SideRail(navigationBadge)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .consumeWindowInsets(startInsets)
                            ) {
                                pagerContent(navBarBottomPadding)
                            }
                        }
                    }
                }
            }
        } else {
            val bottomBar = @Composable {
                BottomBar(
                    blurBackdrop = blurBackdrop,
                    backdrop = backdrop,
                    navigationBadge = navigationBadge,
                )
            }

            when (uiMode) {
                UiMode.Material -> androidx.compose.material3.Scaffold(
                    bottomBar = bottomBar,
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                ) { innerPadding ->
                    pagerContent(innerPadding.calculateBottomPadding())
                }

                UiMode.Miuix -> Scaffold(bottomBar = bottomBar) { innerPadding ->
                    pagerContent(innerPadding.calculateBottomPadding())
                }
            }
        }
    }
}

@Composable
private fun MainScreenBackHandler(
    mainState: MainPagerState,
    navController: Navigator,
) {
    val isPagerBackHandlerEnabled by remember {
        derivedStateOf {
            navController.current() is Route.Main && navController.backStackSize() == 1 && mainState.selectedPage != 0
        }
    }

    val navEventState = rememberNavigationEventState(NavigationEventInfo.None)

    NavigationBackHandler(
        state = navEventState,
        isBackEnabled = isPagerBackHandlerEnabled,
        onBackCompleted = {
            mainState.animateToPage(0)
        }
    )
}

