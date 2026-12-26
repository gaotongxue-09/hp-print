package com.hpprint.app.ui.component.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hpprint.app.ui.LocalUiMode
import com.hpprint.app.ui.UiMode
import com.hpprint.app.ui.component.material.expressiveTopAppBarColors
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.hpprint.app.ui.component.glass.rememberPageScrollBehavior

/**
 * 统一的 Miuix 玻璃顶栏（对应 HyperIsland 的大标题顶栏）。
 *
 * - 未滚动时完全通透；内容滚到标题下方后出现真实模糊 + 柔光玻璃带。
 * - [backdrop] 必须是页面内容录制的那层 backdrop（内容加 `Modifier.layerBackdrop`）。
 * - 不传 [scrollBehavior] 时大标题保持展开，不参与收起动画。
 * - [compact] 为 true 时使用「居中单行标题 + 左侧返回 + 右侧圆形按钮」的紧凑样式。
 */
@Composable
fun GlassPageTopAppBar(
    title: String,
    largeTitle: String = title,
    subtitle: String = "",
    backdrop: Backdrop? = null,
    scrollBehavior: ScrollBehavior? = null,
    compact: Boolean = false,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    bottomContent: (@Composable () -> Unit)? = null,
) {
    if (LocalUiMode.current == UiMode.Material) {
        MaterialPageTopAppBar(
            title = title,
            largeTitle = largeTitle,
            subtitle = subtitle,
            compact = compact,
            materialScrollBehavior = (scrollBehavior as? PageScrollBehavior)?.material,
            navigationIcon = navigationIcon,
            actions = actions,
            bottomContent = { bottomContent?.invoke() },
        )
    } else {
        // Miuix 玻璃模式：玻璃带固定不动，只有标题文字与按钮跟随拖拽；
        // 每个按钮各自注册独立运动节点（互不连成一体），仍通过距离场互相影响。
        val provided = LocalGlassMotionGroup.current
        val controller = provided ?: rememberGlassMotionGroup()
        val largeScrolled = remember(scrollBehavior) {
            derivedStateOf { (scrollBehavior?.state?.collapsedFraction ?: 0f) >= 0.9f }
        }
        // 大标题展开且无底部内容时前景可做拉伸变形；滚动后或带搜索框/标签时保持原样。
        val surfaceContentFx = !compact && !largeScrolled.value && bottomContent == null
        CompositionLocalProvider(LocalGlassMotionGroup provides controller) {
            GlassMotionSurface(
                id = "topbar_title",
                modifier = Modifier.fillMaxWidth(),
                pressScale = 0.98f,
                contentFx = false,
                transformContent = false,
            ) {
                if (compact) {
                    CompactGlassTopAppBarImpl(
                        title = title,
                        scrollBehavior = scrollBehavior,
                        navigationIcon = navigationIcon,
                        actions = actions,
                    )
                } else {
                    GlassPageTopAppBarImpl(
                        title = title,
                        largeTitle = largeTitle,
                        subtitle = subtitle,
                        backdrop = backdrop,
                        scrollBehavior = scrollBehavior,
                        navigationIcon = navigationIcon,
                        actions = actions,
                        bottomContent = bottomContent,
                        contentFx = surfaceContentFx,
                    )
                }
            }
        }
    }
}

/**
 * 页面级滚动行为：同时持有 Miuix 与 M3 两套实现。
 *
 * Miuix 模式下用一个，Material 模式下用另一个，页面只声明一次即可，
 * 由 [GlassPageTopAppBar] 与 [pageNestedScroll] 按当前 UI 风格取用。
 */
class PageScrollBehavior(
    val miuix: ScrollBehavior,
    val material: TopAppBarScrollBehavior,
) : ScrollBehavior by miuix

@Composable
fun rememberPageScrollBehavior(): PageScrollBehavior {
    val miuix = MiuixScrollBehavior()
    val material = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    return remember(miuix, material) { PageScrollBehavior(miuix, material) }
}

/**
 * 把页面滚动容器挂到页面滚动行为上。
 *
 * Miuix 模式挂 Miuix 连接（玻璃大标题随滚动收起）；
 * Material 模式挂 M3 连接（M3 大标题顶栏随滚动收起）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Modifier.pageNestedScroll(scrollBehavior: PageScrollBehavior): Modifier =
    if (LocalUiMode.current == UiMode.Material) {
        nestedScroll(scrollBehavior.material.nestedScrollConnection)
    } else {
        nestedScroll(scrollBehavior.miuix.nestedScrollConnection)
    }

/** Miuix 滚动行为：Material 模式下顶栏不参与布局，不挂连接。 */
@Composable
fun Modifier.pageNestedScroll(scrollBehavior: ScrollBehavior?): Modifier =
    if (scrollBehavior == null || LocalUiMode.current == UiMode.Material) {
        this
    } else {
        nestedScroll(scrollBehavior.nestedScrollConnection)
    }

/** M3 顶栏滚动行为（页面自带 M3 顶栏）保持原有连接，由 M3 顶栏自己消费。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Modifier.pageNestedScroll(scrollBehavior: TopAppBarScrollBehavior?): Modifier =
    if (scrollBehavior == null) this else nestedScroll(scrollBehavior.nestedScrollConnection)

/** Material 模式：M3 原生顶栏，不再借用 Miuix 玻璃顶栏。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MaterialPageTopAppBar(
    title: String,
    largeTitle: String,
    subtitle: String,
    compact: Boolean,
    materialScrollBehavior: TopAppBarScrollBehavior?,
    navigationIcon: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit,
    bottomContent: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer),
    ) {
        when {
            // 非紧凑页：M3 大标题顶栏，随内容滚动收起为单行标题。
            materialScrollBehavior != null && !compact -> LargeFlexibleTopAppBar(
                title = {
                    Text(
                        text = largeTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                subtitle = if (subtitle.isBlank()) {
                    null
                } else {
                    {
                        Text(
                            text = subtitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                navigationIcon = navigationIcon,
                actions = actions,
                colors = expressiveTopAppBarColors(),
                windowInsets = WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                ),
                scrollBehavior = materialScrollBehavior,
            )
            // 紧凑页：单行顶栏，滚动时切换背景色。
            materialScrollBehavior != null -> TopAppBar(
                title = {
                    Text(
                        text = title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                navigationIcon = navigationIcon,
                actions = actions,
                colors = expressiveTopAppBarColors(),
                scrollBehavior = materialScrollBehavior,
            )
            compact -> CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                navigationIcon = navigationIcon,
                actions = actions,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
            else -> TopAppBar(
                title = {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = largeTitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (subtitle.isNotBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                navigationIcon = navigationIcon,
                actions = actions,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        }
        bottomContent()
        // 顶栏与页面首块内容之间留出统一呼吸间距，避免 Material 页内容贴住顶栏。
        Spacer(Modifier.height(16.dp))
    }
}

/** 顶栏按钮运动上下文：为每个顶栏按钮提供独立的运动节点，而非整排共享一个节点。 */
private class TopBarButtonMotion(val cancelParent: Boolean)

private val LocalTopBarButtonMotion = staticCompositionLocalOf<TopBarButtonMotion?> { null }

@Composable
private fun CompactGlassTopAppBarImpl(
    title: String,
    scrollBehavior: ScrollBehavior?,
    navigationIcon: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit,
) {
    val scrolled = remember(scrollBehavior) {
        derivedStateOf { (scrollBehavior?.state?.contentOffset ?: 0f) < 0f }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .height(56.dp)
            .background(
                if (scrolled.value) {
                    MiuixTheme.colorScheme.surface.copy(alpha = 0.55f)
                } else {
                    Color.Transparent
                }
            ),
    ) {
        // 紧凑顶栏的前景元素各自应用运动层，背景保持固定。
        Row(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompositionLocalProvider(
                LocalTopBarButtonMotion provides TopBarButtonMotion(cancelParent = false),
            ) {
                navigationIcon()
            }
        }
        Text(
            text = title,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 76.dp)
                .glassMotionLeaderLayer("topbar_title"),
            color = MiuixTheme.colorScheme.onBackground,
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Row(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompositionLocalProvider(
                LocalTopBarButtonMotion provides TopBarButtonMotion(cancelParent = false),
            ) {
                actions()
            }
        }
    }
}

@Composable
private fun GlassPageTopAppBarImpl(
    title: String,
    largeTitle: String,
    subtitle: String,
    backdrop: Backdrop?,
    scrollBehavior: ScrollBehavior?,
    navigationIcon: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit,
    bottomContent: (@Composable () -> Unit)?,
    contentFx: Boolean,
) {
    // 只以「大标题是否已基本收起」作为已滚动判定：
    // contentOffset 在内容不足一屏的页面上会残留负值，导致按钮卡在玻璃态无法恢复。
    val scrolled = remember(scrollBehavior) {
        derivedStateOf { (scrollBehavior?.state?.collapsedFraction ?: 0f) >= 0.9f }
    }
    GlassTopAppBar(
        title = title,
        largeTitle = largeTitle,
        subtitle = subtitle,
        isContentScrolled = scrolled.value,
        // 背景玻璃带固定；运动层只挂在前景（标题/按钮/底部内容）上。
        // 前景包含玻璃按钮，关闭前景模糊避免离屏模糊让按钮玻璃底回退成灰框。
        contentModifier = Modifier.glassMotionLeaderLayer(
            id = "topbar_title",
            fx = contentFx,
            blur = false,
        ),
        modifier = if (backdrop == null) {
            Modifier.background(
                if (scrolled.value) MiuixTheme.colorScheme.surface else Color.Transparent
            )
        } else {
            Modifier
        },
        progressiveBlur = backdrop != null,
        backdrop = backdrop,
        bandBrush = SolidColor(Color.Transparent),
        bandOverhang = 0.dp,
        scrollBehavior = scrollBehavior,
        navigationIcon = {
            CompositionLocalProvider(
                LocalTopBarButtonMotion provides TopBarButtonMotion(cancelParent = true),
            ) {
                navigationIcon()
            }
        },
        actions = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CompositionLocalProvider(
                    LocalTopBarButtonMotion provides TopBarButtonMotion(cancelParent = true),
                ) {
                    actions()
                }
            }
        },
        // 搜索框/分段标签等底部内容由各自节点独立运动，这里反向抵消标题单元的变换，避免双重位移。
        bottomContent = if (bottomContent == null) {
            {}
        } else {
            {
                Box(Modifier.glassMotionInverse("topbar_title")) {
                    bottomContent()
                }
            }
        },
    )
}

/** 顶栏图标按钮：Miuix 用玻璃按下反馈；Material 用 M3 IconButton。禁用时降低不透明度。 */
@Composable
fun GlassPageIconButton(
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (LocalUiMode.current == UiMode.Material) {
        IconButton(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier,
            content = content,
        )
        return
    }
    val topBarMotion = LocalTopBarButtonMotion.current
    val motionModifier = if (topBarMotion == null) {
        modifier
    } else {
        val base = if (topBarMotion.cancelParent) {
            // 非紧凑顶栏的前景整体被 contentModifier 变换，按钮先反向抵消再走自己的节点。
            modifier.glassMotionInverse("topbar_title")
        } else {
            modifier
        }
        base.glassMotionNode(
            key = "topbar_btn",
            pressEffect = true,
            pressScale = 0.94f,
            blur = false,
            spotCircle = true,
        )
    }
    GlassIconButton(
        onClick = { if (enabled) onClick() },
        modifier = motionModifier,
        content = content,
    )
}
