@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")

package com.hpprint.app.ui.component.glass

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hpprint.app.ui.component.rememberTintBackdrop
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.DropdownArrowEndAction
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassDropdownPopupContent
import top.yukonga.miuix.kmp.glass.GlassPopupDefaults
import top.yukonga.miuix.kmp.glass.GlassPopupItem
import top.yukonga.miuix.kmp.glass.GlassPopupSizing
import top.yukonga.miuix.kmp.glass.glassPopupAnchorValue
import top.yukonga.miuix.kmp.glass.rememberGlassPopupAnchor
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.MiuixPopupUtils

/** 弹层选项列是否允许竖向拖拽：选项超出弹层可视高度可滚动时屏蔽竖向拖拽，把竖向手势留给列表滚动。 */
private val LocalGlassPopupVerticalDragAllowed = staticCompositionLocalOf { true }

/**
 * 玻璃弹出层位于独立窗口的组合中，外层的 [LocalGlassMotionGroup] 不会穿透，
 * 需在弹层内容内部重新提供运动组控制器。
 * 同时测量选项列的自然高度，判断该列是否可以竖向滚动。
 */
@Composable
internal fun GlassMotionPopupGroup(content: @Composable () -> Unit) {
    val controller = rememberGlassMotionGroup()
    val density = LocalDensity.current
    val maxContentPx = with(density) {
        (GlassPopupDefaults.MaxHeight - GlassPopupDefaults.ContentPaddingVertical * 2).toPx()
    }
    var verticalDragAllowed by remember { mutableStateOf(true) }
    CompositionLocalProvider(
        LocalGlassMotionGroup provides controller,
        LocalGlassPopupVerticalDragAllowed provides verticalDragAllowed,
    ) {
        Column(
            modifier = Modifier.onGloballyPositioned { coordinates ->
                // 内容在弹层的 verticalScroll 内以无限高度测量，可拿到自然高度；超过可视高度即可滚动
                verticalDragAllowed = coordinates.size.height <= maxContentPx + 1f
            },
        ) {
            content()
        }
    }
}

/**
 * 带运动组效果的玻璃弹层选项：文字/图标随拖动做拉伸、压缩、模糊与径向光斑；
 * 选项列可滚动时屏蔽竖向拖拽（保留横向拖拽），否则支持上下左右任意方向拖拽。
 * 外层的玻璃胶囊面板不参与变形。
 */
@Composable
internal fun MotionGlassPopupItem(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    key: String,
    modifier: Modifier = Modifier,
) {
    val verticalDragAllowed = LocalGlassPopupVerticalDragAllowed.current
    GlassPopupItem(
        text = text,
        onClick = onClick,
        selected = selected,
        modifier = modifier.glassMotionNode(
            key = key,
            horizontalOnly = !verticalDragAllowed,
            pressEffect = true,
            pressScale = 0.97f,
        ),
    )
}

/**
 * 柔光玻璃下拉列表，交互与动效复刻 Miuix 的 GlassDropdownPreference（锚点缩放、进入/退出动画、
 * 返回键/点击外部收起、值文本隐藏），并在弹层内的每个选项上挂载运动组节点，
 * 使选项文字/图标与搜索栏一致地拉伸、压缩、模糊与出现光斑。
 */
@Composable
fun OverlayDropdownPreference(
    title: String,
    items: List<String>,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true,
    startAction: (@Composable () -> Unit)? = null,
) {
    val backdrop = rememberTintBackdrop()
    val anchor = rememberGlassPopupAnchor()
    val haptic = LocalHapticFeedback.current
    var expanded by remember { mutableStateOf(false) }
    val windowVisible = remember { mutableStateOf(false) }
    var triggerBounds by remember { mutableStateOf(Rect.Zero) }
    val canExpand = enabled && items.isNotEmpty()

    val setExpanded: (Boolean) -> Unit = { value ->
        if (expanded != value) {
            expanded = value
            if (value) windowVisible.value = true
        }
    }
    LaunchedEffect(canExpand) {
        if (!canExpand) setExpanded(false)
    }
    val valueColor = if (canExpand) {
        MiuixTheme.colorScheme.onSurfaceVariantActions
    } else {
        MiuixTheme.colorScheme.disabledOnSecondaryVariant
    }

    BasicComponent(
        modifier = modifier,
        title = title,
        titleColor = BasicComponentDefaults.titleColor(),
        summary = summary,
        summaryColor = BasicComponentDefaults.summaryColor(),
        startAction = startAction,
        endActions = {
            Row(
                modifier = Modifier
                    .onGloballyPositioned { triggerBounds = it.boundsInWindow() }
                    .glassPopupAnchorValue(anchor, expanded),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val value = items.getOrNull(selectedIndex)
                if (value != null && value.isNotEmpty()) {
                    Text(
                        text = value,
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .weight(1f),
                        color = valueColor,
                        fontSize = MiuixTheme.textStyles.body2.fontSize,
                        textAlign = TextAlign.End,
                    )
                }
                DropdownArrowEndAction(actionColor = valueColor)
            }
        },
        bottomAction = null,
        insideMargin = BasicComponentDefaults.InsideMargin,
        onClick = {
            if (canExpand) {
                setExpanded(!expanded)
                if (expanded) {
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                }
            }
        },
        role = Role.DropdownList,
        enabled = canExpand,
        holdDownState = windowVisible.value,
        interactionSource = null,
    )

    if (windowVisible.value && triggerBounds != Rect.Zero) {
        MiuixPopupUtils.PopupLayout(
            visible = windowVisible,
            enterTransition = EnterTransition.None,
            exitTransition = ExitTransition.None,
            enableWindowDim = false,
            enableBackHandler = false,
            dimEnterTransition = null,
            dimExitTransition = null,
            renderInRootScaffold = true,
        ) {
            Box(Modifier.fillMaxSize()) {
                GlassDropdownPopupContent(
                    show = expanded && canExpand,
                    onDismissRequest = { setExpanded(false) },
                    anchorBounds = triggerBounds,
                    backdrop = backdrop,
                    anchor = anchor,
                    sizing = GlassPopupSizing(),
                    visuals = GlassPopupDefaults.visuals(),
                    onDismissFinished = { windowVisible.value = false },
                ) {
                    GlassMotionPopupGroup {
                        items.forEachIndexed { index, item ->
                            MotionGlassPopupItem(
                                text = item,
                                selected = index == selectedIndex,
                                key = "dropdown_item_$index",
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                    setExpanded(false)
                                    onSelectedIndexChange(index)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
