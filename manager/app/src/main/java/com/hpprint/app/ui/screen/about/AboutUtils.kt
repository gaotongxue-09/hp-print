package com.hpprint.app.ui.screen.about

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** 一条引用项目信息（名称 + 一句介绍 + 链接）。 */
@Immutable
data class ReferenceInfo(
    val name: String,
    val description: String,
    val url: String,
)

/** 折叠态每层卡片的缩放（层数超出取末位）。 */
private val DeckCollapsedScales = listOf(1f, 0.95f, 0.85f)

/** 折叠态每层卡片相对上一层的纵向错位（层数超出取末位）。 */
private val DeckCollapsedOffsets = listOf(30.dp, 20.dp)

/** 展开态卡片间距。 */
private val DeckCardGap = 12.dp

/** 遮罩/阴影使用的卡片圆角。 */
private val DeckCardShape = RoundedCornerShape(20.dp)

/** 展开时覆盖页面的纯黑遮罩不透明度。 */
private const val DeckScrimAlpha = 0.38f

/** 松手吸附阈值：进度 ≥ 0.78 展开，≤ 0.22 收起。 */
private const val DeckExpandThreshold = 0.78f
private const val DeckCollapseThreshold = 0.22f

/** 逐卡进度错峰：p_i = clamp((progress - i * 0.11) / 0.78, 0, 1)。 */
private const val DeckCardProgressStep = 0.11f
private const val DeckCardProgressSpan = 0.78f

/** 展开/收起弹簧与遮罩补间，与参考实现一致。 */
private val DeckSpring = spring<Float>(dampingRatio = 0.62f, stiffness = 400f)
private val DeckScrimTween = tween<Float>(
    durationMillis = 220,
    easing = CubicBezierEasing(0.12f, 0.38f, 0.2f, 1f),
)

private fun deckCollapsedScale(index: Int): Float =
    DeckCollapsedScales[index.coerceIn(0, DeckCollapsedScales.lastIndex)]

private fun deckCollapsedOffset(index: Int) =
    DeckCollapsedOffsets[index.coerceIn(0, DeckCollapsedOffsets.lastIndex)]

private fun deckCardProgress(progress: Float, index: Int): Float =
    ((progress - index * DeckCardProgressStep) / DeckCardProgressSpan).coerceIn(0f, 1f)

/**
 * 引用牌堆的共享状态。
 *
 * 折叠态在列表里只占一个与牌堆等高的空位（[ReferenceDeckAnchor]），真正的卡片由
 * [ReferenceDeckOverlay] 以绝对定位画在页面顶层：先铺 38% 黑遮罩，再画牌堆本身，
 * 这样展开时遮罩能覆盖整页而牌堆始终浮在遮罩之上。
 */
@Stable
internal class ReferenceDeckState internal constructor(private val scope: CoroutineScope) {
    var expanded by mutableStateOf(false)
        private set

    /** 0 = 完全折叠，1 = 完全展开，由弹簧或拖拽驱动。 */
    var progress by mutableFloatStateOf(0f)
        private set

    /** 遮罩显隐，独立用 220ms 补间驱动。 */
    var scrim by mutableFloatStateOf(0f)
        private set

    var rootOrigin by mutableStateOf(Offset.Zero)
    var rootSize by mutableStateOf(IntSize.Zero)
    var anchorLeft by mutableFloatStateOf(0f)
    var anchorTop by mutableFloatStateOf(0f)
    var anchorWidth by mutableIntStateOf(0)
    var collapsedHeight by mutableFloatStateOf(0f)
    var expandedHeight by mutableFloatStateOf(0f)
    var cardHeight by mutableFloatStateOf(0f)

    private var progressJob: Job? = null
    private var scrimJob: Job? = null

    val isReady: Boolean
        get() = anchorWidth > 0 && rootSize.height > 0

    fun expand() = animateExpanded(true)

    fun collapse() = animateExpanded(false)

    fun animateExpanded(target: Boolean) {
        expanded = target
        progressJob?.cancel()
        progressJob = scope.launch {
            animate(
                initialValue = progress,
                targetValue = if (target) 1f else 0f,
                animationSpec = DeckSpring,
            ) { value, _ -> progress = value }
        }
        scrimJob?.cancel()
        scrimJob = scope.launch {
            animate(
                initialValue = scrim,
                targetValue = if (target) 1f else 0f,
                animationSpec = DeckScrimTween,
            ) { value, _ -> scrim = value }
        }
    }

    /** 拖拽跟手：直接写入进度，不打弹簧。 */
    fun dragTo(value: Float) {
        progressJob?.cancel()
        progress = value.coerceIn(0f, 1f)
    }

    /** 松手吸附：够 0.78 就展开，够 0.22 就收起，中间回到原状态。 */
    fun settle() {
        when {
            progress >= DeckExpandThreshold -> animateExpanded(true)
            progress <= DeckCollapseThreshold -> animateExpanded(false)
            else -> animateExpanded(expanded)
        }
    }
}

@Composable
internal fun rememberReferenceDeckState(): ReferenceDeckState {
    val scope = rememberCoroutineScope()
    return remember(scope) { ReferenceDeckState(scope) }
}

/** 标记牌堆的坐标基准：占位与浮层都换算成相对它的坐标。 */
internal fun Modifier.referenceDeckRoot(state: ReferenceDeckState): Modifier =
    onGloballyPositioned { coordinates ->
        val origin = coordinates.positionInWindow()
        if (origin != state.rootOrigin) state.rootOrigin = origin
        val size = coordinates.size
        if (size != state.rootSize) state.rootSize = size
    }

/** 列表里的占位：高度等于折叠牌堆高度，同时把自身位置同步给浮层。 */
@Composable
internal fun ReferenceDeckAnchor(
    state: ReferenceDeckState,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(with(density) { state.collapsedHeight.toDp() })
            .onGloballyPositioned { coordinates ->
                val origin = coordinates.positionInWindow()
                state.anchorLeft = origin.x - state.rootOrigin.x
                state.anchorTop = origin.y - state.rootOrigin.y
                val width = coordinates.size.width
                if (width != state.anchorWidth) state.anchorWidth = width
            },
    )
}

/**
 * 牌堆浮层：38% 黑遮罩 + 折叠/展开的卡片堆。
 *
 * - 折叠态：卡片在占位处叠压，点击任意卡片展开。
 * - 展开态：遮罩盖住整页，卡片按 12dp 间距铺开并整体居中，点击卡片开链接、点遮罩收起。
 * - 竖向拖拽跟手，松手按阈值吸附。
 */
@Composable
internal fun ReferenceDeckOverlay(
    state: ReferenceDeckState,
    references: List<ReferenceInfo>,
    contentTopPx: Float,
    contentBottomPx: Float,
    onOpenLink: (String) -> Unit,
    card: @Composable (ReferenceInfo, () -> Unit) -> Unit,
) {
    if (!state.isReady || references.isEmpty()) return

    val density = LocalDensity.current
    val view = LocalView.current
    val rangePx = state.collapsedHeight.coerceAtLeast(1f)
    val edgePx = with(density) { 8.dp.toPx() }

    // 展开后整组卡片在可视区域内垂直居中
    val top = contentTopPx + edgePx
    val bottom = contentBottomPx - edgePx
    val expandedTop = ((top + bottom) / 2f - state.expandedHeight / 2f)
        .coerceIn(top, (bottom - state.expandedHeight).coerceAtLeast(top))

    // 折叠时容器贴在列表占位上；展开时容器铺满整屏，保证浮起的卡片仍可点击
    val expanded = state.expanded
    val deckOriginY = if (expanded) 0f else state.anchorTop
    val deckOriginHeight = if (expanded) state.rootSize.height.toFloat() else state.collapsedHeight

    val dragHaptic: () -> Unit = {
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    Box(modifier = Modifier.fillMaxSize().clipToBounds()) {
        // 38% 黑遮罩：点它收起，向下拖也收起（收起动画期间只负责显示，不再拦截触摸）
        if (expanded || state.scrim > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = state.scrim }
                    .background(Color.Black.copy(alpha = DeckScrimAlpha))
                    .then(
                        if (expanded) {
                            Modifier
                                .pointerInput(true) {
                                    detectTapGestures { state.collapse() }
                                }
                                .pointerInput(rangePx) {
                                    var totalDy = 0f
                                    var hapticFired = false
                                    detectVerticalDragGestures(
                                        onDragStart = {
                                            totalDy = 0f
                                            hapticFired = false
                                        },
                                        onDragEnd = { state.settle() },
                                        onDragCancel = { state.settle() },
                                        onVerticalDrag = { change, dy ->
                                            change.consume()
                                            totalDy += dy
                                            state.dragTo(state.progress - dy / rangePx)
                                            if (!hapticFired && abs(totalDy) > state.cardHeight * 0.12f) {
                                                hapticFired = true
                                                dragHaptic()
                                            }
                                        },
                                    )
                                }
                        } else {
                            Modifier
                        }
                    ),
            )
        }

        // 牌堆本体
        Box(
            modifier = Modifier
                .offset { IntOffset(state.anchorLeft.roundToInt(), deckOriginY.roundToInt()) }
                .width(with(density) { state.anchorWidth.toDp() })
                .height(with(density) { deckOriginHeight.toDp() })
                .pointerInput(expanded) {
                    if (!expanded) return@pointerInput
                    // 点卡片之间的空隙也收起；卡片自身的点击会被子节点消费
                    detectTapGestures { state.collapse() }
                }
                .pointerInput(expanded, rangePx) {
                    var startProgress = 0f
                    var totalDy = 0f
                    var hapticFired = false
                    detectVerticalDragGestures(
                        onDragStart = {
                            startProgress = state.progress
                            totalDy = 0f
                            hapticFired = false
                        },
                        onDragEnd = { state.settle() },
                        onDragCancel = { state.settle() },
                        onVerticalDrag = { change, dy ->
                            change.consume()
                            totalDy += dy
                            state.dragTo(startProgress - totalDy / rangePx)
                            if (!hapticFired && abs(totalDy) > state.cardHeight * 0.12f) {
                                hapticFired = true
                                dragHaptic()
                            }
                        },
                    )
                },
        ) {
            ReferenceDeckStack(
                count = references.size,
                progress = { state.progress },
                collapsedOriginY = state.anchorTop - deckOriginY,
                expandedTop = expandedTop - deckOriginY,
                onMeasured = { collapsed, expandedHeight, cardHeight ->
                    if (collapsed != state.collapsedHeight) state.collapsedHeight = collapsed
                    if (expandedHeight != state.expandedHeight) state.expandedHeight = expandedHeight
                    if (cardHeight != state.cardHeight) state.cardHeight = cardHeight
                },
            ) { index ->
                val reference = references[index]
                card(reference) {
                    if (state.expanded) onOpenLink(reference.url) else state.expand()
                }
            }
        }
    }
}

/** 单张卡片在测量后才知道的几何信息，供 graphicsLayer 每帧读取。 */
private class DeckCardGeometry {
    var height = 0f
    var collapsedTop = 0f
    var collapsedScale = 1f
    var expandedTop = 0f
    var shadowElevation = 0f
}

/**
 * 牌堆布局。
 *
 * 按参考实现摆放：折叠位置 = 首张高度 + 累计错位 - 自身高度 × 缩放；
 * 展开位置 = 首张展开位置 + 累计高度 + 12dp 间距。逐卡进度驱动缩放与位移插值，
 * 折叠阴影 = 层号 × 4dp × (1 - p_i)。
 */
@Composable
private fun ReferenceDeckStack(
    count: Int,
    progress: () -> Float,
    collapsedOriginY: Float,
    expandedTop: Float,
    onMeasured: (collapsedHeight: Float, expandedHeight: Float, cardHeight: Float) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (index: Int) -> Unit,
) {
    val density = LocalDensity.current
    val gapPx = with(density) { DeckCardGap.toPx() }
    val shadowStepPx = with(density) { 4.dp.toPx() }
    val geometries = remember(count) { List(count) { DeckCardGeometry() } }
    // 倒序组合：第 0 张最后画，落在最上层
    val drawOrder = remember(count) { (count - 1 downTo 0).toList() }

    Layout(
        content = {
            drawOrder.forEach { index ->
                val geometry = geometries[index]
                Box(
                    modifier = Modifier.graphicsLayer {
                        val cardProgress = deckCardProgress(progress(), index)
                        val scale = lerp(geometry.collapsedScale, 1f, cardProgress)
                        scaleX = scale
                        scaleY = scale
                        translationY = lerp(
                            geometry.height * (geometry.collapsedScale - 1f) / 2f,
                            geometry.expandedTop - geometry.collapsedTop,
                            cardProgress,
                        )
                        shape = DeckCardShape
                        shadowElevation = geometry.shadowElevation * (1f - cardProgress)
                    },
                ) {
                    content(index)
                }
            }
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val placeables = measurables.map { measurable ->
            measurable.measure(
                Constraints(
                    minWidth = width,
                    maxWidth = width,
                    minHeight = 0,
                    maxHeight = Constraints.Infinity,
                )
            )
        }
        if (placeables.isEmpty()) {
            return@Layout layout(width, 0) {}
        }

        val heights = FloatArray(count)
        placeables.forEachIndexed { position, placeable ->
            heights[drawOrder[position]] = placeable.height.toFloat()
        }

        val firstHeight = heights[0]
        var cursor = expandedTop
        var cumulativeOffset = 0f
        var maxCardHeight = 0f
        for (index in 0 until count) {
            val height = heights[index]
            val scale = deckCollapsedScale(index)
            if (index > 0) cumulativeOffset += deckCollapsedOffset(index - 1).toPx()
            val geometry = geometries[index]
            geometry.height = height
            geometry.collapsedScale = scale
            geometry.collapsedTop = collapsedOriginY + firstHeight + cumulativeOffset - height * scale
            geometry.expandedTop = cursor
            geometry.shadowElevation = index * shadowStepPx
            if (height > maxCardHeight) maxCardHeight = height
            cursor += height + gapPx
        }

        val collapsedHeight = firstHeight + cumulativeOffset
        val expandedHeight = (cursor - gapPx - expandedTop).coerceAtLeast(0f)
        onMeasured(collapsedHeight, expandedHeight, maxCardHeight)

        layout(width, collapsedHeight.roundToInt()) {
            placeables.forEachIndexed { position, placeable ->
                placeable.place(0, geometries[drawOrder[position]].collapsedTop.roundToInt())
            }
        }
    }
}
