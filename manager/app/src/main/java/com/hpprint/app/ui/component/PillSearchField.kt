package com.hpprint.app.ui.component

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search as MaterialSearch
import androidx.compose.material3.Icon as MaterialIcon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text as MaterialText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hpprint.app.ui.LocalUiMode
import com.hpprint.app.ui.UiMode
import com.hpprint.app.ui.util.LocalPageBackdrop
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sqrt
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Clear
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.hpprint.app.ui.component.glass.GlassMotionController
import com.hpprint.app.ui.component.glass.LocalGlassMotionGroup

/**
 * 胶囊搜索框（Miuix 模式照 HyperGlass 重做：按压缩放 Q 弹 + 按压光斑 +
 * 取消按钮横向展开/收起 + 清除按钮淡入淡出；返回键只收起不清空）。
 * Material 模式使用 M3 搜索框。
 */
@Composable
fun PillSearchField(
    label: String,
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (LocalUiMode.current == UiMode.Material) {
        MaterialPillSearchField(label, query, onQueryChange, modifier)
        return
    }
    MiuixPillSearchField(label, query, onQueryChange, modifier)
}

/**
 * Miuix 搜索框手势状态，照抄 HyperGlass 拖拽容器（cp1）的弹簧量与参数：
 * 按压缩放、位移、拉伸、光斑强度/半径、模糊。
 * 所有运动量用普通状态保存，拖拽事件同步写入，动画由单个可取消 Job 驱动，避免并发写状态导致抽搐。
 */
private class PillSearchMotion(
    private val scope: CoroutineScope,
    private val controller: GlassMotionController?,
    private val leaderId: String = "search",
) {
    var scale by mutableFloatStateOf(1f)
    var offsetX by mutableFloatStateOf(0f)
    var offsetY by mutableFloatStateOf(0f)
    var stretchX by mutableFloatStateOf(1f)
    var stretchY by mutableFloatStateOf(1f)
    var spotAlpha by mutableFloatStateOf(0f)
    var spotScale by mutableFloatStateOf(1f)
    var blur by mutableFloatStateOf(0f)
    var spotX by mutableFloatStateOf(0f)
    var spotY by mutableFloatStateOf(0f)

    private class Channel(
        val get: () -> Float,
        val set: (Float) -> Unit,
        val valueEps: Float,
        val velocityEps: Float,
    )

    private class Task(
        val channel: Channel,
        val target: Float,
        val stiffness: Float = 0f,
        val dampingRatio: Float = 0f,
        val tweenMillis: Long = 0L,
    ) {
        var velocity = 0f
        var startNanos = 0L
        var from = 0f
        var done = false
        val isTween: Boolean get() = tweenMillis > 0L
    }

    private val scaleCh = Channel({ scale }, { scale = it }, 0.001f, 0.01f)
    private val offsetXCh = Channel({ offsetX }, { offsetX = it }, 0.05f, 0.5f)
    private val offsetYCh = Channel({ offsetY }, { offsetY = it }, 0.05f, 0.5f)
    private val stretchXCh = Channel({ stretchX }, { stretchX = it }, 0.001f, 0.01f)
    private val stretchYCh = Channel({ stretchY }, { stretchY = it }, 0.001f, 0.01f)
    private val spotAlphaCh = Channel({ spotAlpha }, { spotAlpha = it }, 0.001f, 0.01f)
    private val spotScaleCh = Channel({ spotScale }, { spotScale = it }, 0.001f, 0.01f)
    private val spotXCh = Channel({ spotX }, { spotX = it }, 0.05f, 0.5f)
    private val spotYCh = Channel({ spotY }, { spotY = it }, 0.05f, 0.5f)
    private val blurCh = Channel({ blur }, { blur = it }, 0.02f, 0.2f)

    private var animationJob: Job? = null

    private fun cancelAnimation() {
        animationJob?.cancel()
        animationJob = null
    }

    private fun syncNeighbors() {
        if (controller?.isLeader(leaderId) == true) {
            controller.updateLeaderValues(scale, offsetX, offsetY)
        }
    }

    private fun launchAnimation(tasks: List<Task>) {
        cancelAnimation()
        if (tasks.isEmpty()) return
        tasks.forEach { task ->
            task.velocity = 0f
            task.startNanos = 0L
            task.from = task.channel.get()
        }
        animationJob = scope.launch {
            var lastNanos = 0L
            var firstFrame = true
            while (isActive) {
                val frameNanos = withFrameNanos { it }
                if (firstFrame) {
                    tasks.forEach { if (it.isTween) it.startNanos = frameNanos }
                    firstFrame = false
                }
                val dt = if (lastNanos == 0L) {
                    0.015f
                } else {
                    ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0.005f, 0.04f)
                }
                lastNanos = frameNanos
                var running = false
                for (task in tasks) {
                    if (task.done) continue
                    val finished = if (task.isTween) stepTween(task, frameNanos) else stepSpring(task, dt)
                    if (finished) task.done = true else running = true
                }
                syncNeighbors()
                if (!running) break
            }
            syncNeighbors()
        }
    }

    private fun stepSpring(task: Task, dt: Float): Boolean {
        val channel = task.channel
        var value = channel.get()
        var velocity = task.velocity
        val stiffness = task.stiffness
        val damping = 2f * task.dampingRatio * sqrt(stiffness)
        val steps = ceil(dt / 0.002f).toInt().coerceAtLeast(1)
        val h = dt / steps
        repeat(steps) {
            val accel = -stiffness * (value - task.target) - damping * velocity
            velocity += accel * h
            value += velocity * h
        }
        task.velocity = velocity
        if (abs(value - task.target) <= channel.valueEps && abs(velocity) <= channel.velocityEps) {
            channel.set(task.target)
            return true
        }
        channel.set(value)
        return false
    }

    private fun stepTween(task: Task, frameNanos: Long): Boolean {
        val elapsedMs = (frameNanos - task.startNanos) / 1_000_000f
        val t = (elapsedMs / task.tweenMillis).coerceIn(0f, 1f)
        task.channel.set(task.from + (task.target - task.from) * t)
        return t >= 1f
    }

    /** 按下：缩放 1→0.94、光斑 0→0.28、半径先归 1 再 1→1.3（ap1 case 4/5/6）。 */
    fun pressDown(point: Offset) {
        spotX = point.x
        spotY = point.y
        spotScale = 1f
        launchAnimation(
            listOf(
                Task(scaleCh, 0.94f, stiffness = 1500f, dampingRatio = 0.7f),
                Task(spotAlphaCh, 0.28f, stiffness = 1500f, dampingRatio = 0.8f),
                Task(spotScaleCh, 1.3f, tweenMillis = 1800L),
            )
        )
        controller?.beginPress(leaderId)
        syncNeighbors()
    }

    /** 光斑中心跟随触点，拖拽期间同步写入。 */
    fun followSpot(point: Offset) {
        spotX = point.x
        spotY = point.y
    }

    /** 拖拽开始时确保邻居距离场已建立（超时复位后继续拖动也能联动）。 */
    fun beginDrag() {
        controller?.beginPress(leaderId)
    }

    /** 拖拽跟手（bp1）：橡皮筋阻尼 0.15、主导轴拉伸 1+0.32m²、另一轴压缩 1-0.16m²、模糊上限 42px。 */
    fun dragTo(totalDx: Float, totalDy: Float, width: Float, height: Float) {
        val w = width.coerceAtLeast(1f)
        val h = height.coerceAtLeast(1f)
        val dampedX = sign(totalDx) * w * (1f - 1f / (1f + 0.15f * abs(totalDx) / w))
        val dampedY = sign(totalDy) * h * (1f - 1f / (1f + 0.15f * abs(totalDy) / h))
        val rx = (dampedX / w).coerceIn(-1f, 1f)
        val ry = (dampedY / h).coerceIn(-1f, 1f)
        val ax = abs(rx)
        val ay = abs(ry)
        val m = hypot(ax, ay).coerceIn(0f, 1f)
        val m2 = m * m
        // 方向权重连续混合，避免越过 45° 时拉伸轴硬切换导致形状突变
        val sumSq = ax * ax + ay * ay
        val wx = if (sumSq > 1e-6f) ax * ax / sumSq else 0.5f
        val wy = 1f - wx
        val dist = hypot(dampedX, dampedY)
        offsetX = dampedX
        offsetY = dampedY
        stretchX = 1f + m2 * (0.32f * wx - 0.16f * (1f - wx))
        stretchY = 1f + m2 * (0.32f * wy - 0.16f * (1f - wy))
        blur = (dist / max(w, h)).coerceIn(0f, 1f) * 42f
        syncNeighbors()
    }

    /** 拖拽松手回弹（cp1.b / zo1）：位移 0、拉伸 1、缩放 1、光斑归零归位、模糊 0。 */
    fun bounceBack(speed: Float = 0.8f) {
        launchAnimation(
            listOf(
                Task(offsetXCh, 0f, stiffness = 400f, dampingRatio = 0.55f),
                Task(offsetYCh, 0f, stiffness = 400f, dampingRatio = 0.55f),
                Task(stretchXCh, 1f, stiffness = 400f, dampingRatio = 0.5f),
                Task(stretchYCh, 1f, stiffness = 400f, dampingRatio = 0.5f),
                Task(scaleCh, 1f, stiffness = 400f, dampingRatio = 0.5f),
                Task(spotAlphaCh, 0f, stiffness = 400f, dampingRatio = 0.9f),
                Task(spotScaleCh, 1f, stiffness = 400f, dampingRatio = 0.85f),
                Task(spotXCh, 0f, stiffness = 400f, dampingRatio = 0.55f),
                Task(spotYCh, 0f, stiffness = 400f, dampingRatio = 0.55f),
                Task(blurCh, 0f, stiffness = 400f, dampingRatio = 0.55f),
            )
        )
        controller?.release(speed)
    }

    /** 快速点击（ap1 case 8）：缩放归 0.94 后 1 带过冲，光斑与模糊归零。 */
    fun quickTap() {
        scale = 0.94f
        launchAnimation(
            listOf(
                Task(scaleCh, 1f, stiffness = 400f, dampingRatio = 0.45f),
                Task(spotAlphaCh, 0f, stiffness = 400f, dampingRatio = 0.9f),
                Task(spotScaleCh, 1f, stiffness = 400f, dampingRatio = 0.85f),
                Task(spotXCh, 0f, stiffness = 400f, dampingRatio = 0.55f),
                Task(spotYCh, 0f, stiffness = 400f, dampingRatio = 0.55f),
                Task(blurCh, 0f, stiffness = 400f, dampingRatio = 0.55f),
            )
        )
        controller?.release(1.0f)
    }

    /** 长按松手（ap1 case 7）：按回弹参数回到初始，邻居速度系数 0.6。 */
    fun longPressRelease() = bounceBack(0.6f)

    /** 超时/取消（ap1 case 3）：全部直接复位到默认值，并清除邻居联动。 */
    fun reset() {
        cancelAnimation()
        scale = 1f
        offsetX = 0f
        offsetY = 0f
        stretchX = 1f
        stretchY = 1f
        spotAlpha = 0f
        spotScale = 1f
        blur = 0f
        spotX = 0f
        spotY = 0f
        syncNeighbors()
        controller?.reset()
    }
}

@Composable
private fun MiuixPillSearchField(
    label: String,
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MiuixTheme.colorScheme
    val textStyle = MiuixTheme.textStyles.body1.copy(fontSize = 17.sp)
    val focusManager = LocalFocusManager.current
    val backdrop = LocalPageBackdrop.current ?: rememberTintBackdrop()
    val scope = rememberCoroutineScope()
    val controller = LocalGlassMotionGroup.current
    val motion = remember(scope, controller) { PillSearchMotion(scope, controller) }
    val follower = remember(controller) { controller?.node("search") }
    val isDark = isSystemInDarkTheme()

    var active by remember { mutableStateOf(false) }
    var isFocused by remember { mutableStateOf(false) }
    val activeState = rememberUpdatedState(active)

    // 返回键只收起搜索框，不清空已输入内容
    BackHandler(enabled = active) { active = false }

    // 取消：清空 query + 收起，100ms 后清除焦点
    LaunchedEffect(active, isFocused) {
        if (!active && isFocused) {
            delay(100)
            focusManager.clearFocus(force = true)
        }
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 外层固定尺寸盒子负责手势与坐标，视觉变换放在内层，避免指针局部坐标反馈造成抖动
        Box(
            modifier = Modifier
                .weight(1f)
                .height(45.dp)
                .onGloballyPositioned { coordinates ->
                    controller?.updatePosition("search", coordinates.boundsInRoot().center)
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        // 在 Initial 阶段取按下事件：此时文本框尚未处理本次按下，可准确判断按下前是否已激活
                        val down = awaitFirstDown(
                            requireUnconsumed = false,
                            pass = PointerEventPass.Initial,
                        )
                        // 输入状态下仍保留按压缩放反馈，只是不接管拖拽变形，把移动手势让给文本选择/光标拖动
                        val inputActive = activeState.value
                        val downTime = down.uptimeMillis
                        var lastTime = downTime
                        val timeoutAt = downTime + viewConfiguration.longPressTimeoutMillis
                        motion.pressDown(down.position)
                        var dragged = false
                        var yielded = false
                        var canceled = false
                        var timedOut = false
                        var total = Offset.Zero
                        var upTime = downTime
                        while (true) {
                            // 拖拽开始后切到 Initial 阶段消费，避免子级文本框把本次手势误判为点击而聚焦
                            val pass = if (dragged) PointerEventPass.Initial else PointerEventPass.Main
                            val event = if (timedOut) {
                                awaitPointerEvent(pass)
                            } else {
                                val remaining = timeoutAt - lastTime
                                if (remaining <= 0L) {
                                    timedOut = true
                                    if (!dragged) motion.reset()
                                    continue
                                }
                                // 长按超时只判定一次；已拖动时超时不复位，继续跟手
                                val ev = withTimeoutOrNull(remaining) {
                                    awaitPointerEvent(pass)
                                }
                                if (ev == null) {
                                    timedOut = true
                                    if (!dragged) motion.reset()
                                    continue
                                }
                                ev
                            }
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null) {
                                canceled = true
                                break
                            }
                            // 跳过按下事件本身（子级可能在 Main 消费它，不应据此取消手势）
                            if (change.pressed && !change.previousPressed) continue
                            lastTime = change.uptimeMillis
                            // 光斑中心始终跟随当前触点
                            motion.followSpot(change.position)
                            if (!change.pressed) {
                                upTime = change.uptimeMillis
                                break
                            }
                            total += change.position - change.previousPosition
                            if (!dragged && total.getDistance() > viewConfiguration.touchSlop) {
                                if (inputActive) {
                                    yielded = true
                                    break
                                }
                                dragged = true
                                motion.beginDrag()
                            }
                            if (dragged) {
                                motion.dragTo(
                                    totalDx = total.x,
                                    totalDy = total.y,
                                    width = size.width.toFloat(),
                                    height = size.height.toFloat(),
                                )
                                change.consume()
                            }
                        }
                        when {
                            canceled -> motion.reset()
                            yielded -> motion.bounceBack()
                            dragged -> motion.bounceBack()
                            upTime - downTime < viewConfiguration.longPressTimeoutMillis -> motion.quickTap()
                            else -> motion.longPressRelease()
                        }
                    }
                },
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        val fx = follower?.offsetX ?: 0f
                        val fy = follower?.offsetY ?: 0f
                        val fs = follower?.scale ?: 1f
                        translationX = motion.offsetX + fx
                        translationY = motion.offsetY + fy
                        scaleX = motion.stretchX * motion.scale * fs
                        scaleY = motion.stretchY * motion.scale * fs
                        clip = false
                    },
            ) {
                // 玻璃底与阴影独立于模糊层，避免 RenderEffect 离屏缓冲裁掉布局外的浮起阴影
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .glassPill(backdrop, cornerRadius = 22.dp),
                )
                Row(
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer {
                            val blurPx = motion.blur
                            renderEffect = if (Build.VERSION.SDK_INT >= 31 && blurPx > 0.15f) {
                                BlurEffect(blurPx, blurPx, TileMode.Decal)
                            } else {
                                null
                            }
                        }
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val hintColor = colors.onSurfaceVariantSummary
                    Icon(MiuixIcons.Symbol.Search.toImageVector(), contentDescription = null, tint = hintColor)
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) Text(label, color = hintColor, style = textStyle)
                        BasicTextField(
                            value = query,
                            onValueChange = onQueryChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { state ->
                                    isFocused = state.isFocused
                                    if (state.isFocused) {
                                        active = true
                                    } else if (active) {
                                        active = false
                                    }
                                },
                            singleLine = true,
                            textStyle = textStyle.copy(color = colors.onSurface),
                            cursorBrush = SolidColor(colors.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                        )
                    }
                    AnimatedVisibility(
                        visible = query.isNotEmpty(),
                        enter = fadeIn(animationSpec = spring(dampingRatio = 1.0f, stiffness = 400f)),
                        exit = fadeOut(animationSpec = spring(dampingRatio = 1.0f, stiffness = 400f)),
                    ) {
                        Icon(
                            imageVector = MiuixIcons.Symbol.Clear.toImageVector(),
                            contentDescription = null,
                            tint = hintColor,
                            modifier = Modifier
                                .size(20.dp)
                                .clickable(
                                    interactionSource = null,
                                    indication = null,
                                    onClick = { onQueryChange("") },
                                ),
                        )
                    }
                }
                Canvas(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(RoundedCornerShape(22.dp)),
                ) {
                    val alpha = motion.spotAlpha
                    if (alpha > 0.001f) {
                        val f3 = (alpha / 0.28f).coerceIn(0f, 1f)
                        val radius = motion.spotScale * min(size.width, size.height) * 1.35f
                        val center = Offset(motion.spotX, motion.spotY)
                        drawCircle(
                            brush = Brush.radialGradient(
                                0f to Color.White.copy(alpha = f3),
                                0.4f to Color.White.copy(alpha = 0.4f * f3),
                                1f to Color.Transparent,
                                center = center,
                                radius = radius,
                            ),
                            radius = radius,
                            center = center,
                        )
                        // 浅色模式叠加内圈提亮（参考 f 参数 0.22）
                        if (!isDark) {
                            val inner = radius * 0.55f
                            drawCircle(
                                brush = Brush.radialGradient(
                                    0f to Color.White.copy(alpha = 0.22f * f3),
                                    1f to Color.Transparent,
                                    center = center,
                                    radius = inner,
                                ),
                                radius = inner,
                                center = center,
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = active,
            enter = expandHorizontally(
                expandFrom = Alignment.End,
                animationSpec = spring(dampingRatio = 1.0f, stiffness = 400f, visibilityThreshold = IntSize(1, 1)),
                clip = true,
            ) + slideInHorizontally(
                animationSpec = spring(dampingRatio = 1.0f, stiffness = 400f, visibilityThreshold = IntOffset(1, 1)),
            ) { it },
            exit = shrinkHorizontally(
                shrinkTowards = Alignment.End,
                animationSpec = spring(dampingRatio = 1.0f, stiffness = 400f, visibilityThreshold = IntSize(1, 1)),
                clip = true,
            ) + slideOutHorizontally(
                animationSpec = spring(dampingRatio = 1.0f, stiffness = 400f, visibilityThreshold = IntOffset(1, 1)),
            ) { it },
        ) {
            Text(
                text = stringResource(android.R.string.cancel),
                style = textStyle,
                color = colors.primary,
                modifier = Modifier
                    .padding(start = 12.dp)
                    .clickable(
                        interactionSource = null,
                        indication = null,
                        onClick = {
                            onQueryChange("")
                            active = false
                        },
                    ),
            )
        }
    }
}

@Composable
private fun MaterialPillSearchField(
    label: String,
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = { MaterialText(label) },
        leadingIcon = { MaterialIcon(Icons.Rounded.MaterialSearch, contentDescription = null) },
        singleLine = true,
        shape = RoundedCornerShape(22.dp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
    )
}
