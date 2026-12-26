package com.hpprint.app.ui.component.glass

import android.os.Build
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import com.hpprint.app.ui.theme.isInDarkTheme
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sqrt

/**
 * 通用玻璃运动组的视觉快照：位移与缩放由控制器在单帧循环中写回。
 * [renderX]/[renderY]/[renderScale] 是「自身拖拽 + 被其他节点带动」的合成结果，
 * 供需要反向抵消的容器（例如顶栏 bottomContent）读取。
 */
class GlassMotionVisual {
    var offsetX by mutableFloatStateOf(0f)
    var offsetY by mutableFloatStateOf(0f)
    var scale by mutableFloatStateOf(1f)
    var stretchX by mutableFloatStateOf(1f)
    var stretchY by mutableFloatStateOf(1f)
    var blur by mutableFloatStateOf(0f)

    internal var dragX = 0f
    internal var dragY = 0f
    internal var dragScale = 1f
    internal var dragStretchX = 1f
    internal var dragStretchY = 1f
    internal var dragBlur = 0f
    internal var dragSpotAlpha = 0f
    internal var dragSpotScale = 1f
    internal var dragSpotX = 0f
    internal var dragSpotY = 0f
    internal var dragSpotToken: Any? = null
    var renderX by mutableFloatStateOf(0f)
    var renderY by mutableFloatStateOf(0f)
    var renderScale by mutableFloatStateOf(1f)
    var renderStretchX by mutableFloatStateOf(1f)
    var renderStretchY by mutableFloatStateOf(1f)
    var renderBlur by mutableFloatStateOf(0f)
    var renderSpotAlpha by mutableFloatStateOf(0f)
    var renderSpotScale by mutableFloatStateOf(1f)
    var renderSpotX by mutableFloatStateOf(0f)
    var renderSpotY by mutableFloatStateOf(0f)
}

/**
 * 通用玻璃运动组控制器：任意注册节点都可以被拖动成为主动节点，
 * 并按距离场带动组内其他节点回弹；节点之间互相影响、组与组隔离。
 */
class GlassMotionController(
    private val scope: CoroutineScope,
    private val density: Density,
) {
    private class Node {
        var x by mutableFloatStateOf(0f)
        var y by mutableFloatStateOf(0f)
        var placed = false
        var influence = 0f
        var dirX = 0f
        var dirY = 0f
        var delayMs = 0f
        var vx = 0f
        var vy = 0f
        var vScale = 0f
        var vStretchX = 0f
        var vStretchY = 0f
        var vBlur = 0f
        var wavePending = false
        var impulseX = 0f
        var impulseY = 0f
        var impulseScale = 0f
        val visual = GlassMotionVisual()
    }

    private val nodes = mutableMapOf<String, Node>()
    private val nodeRefs = mutableMapOf<String, Int>()
    private var idCounter = 0
    private var leaderId: String? = null
    private var leaderScale = 1f
    private var leaderOffsetX = 0f
    private var leaderOffsetY = 0f
    private var leaderStretchX = 1f
    private var leaderStretchY = 1f
    private var leaderBlur = 0f
    private var pressed = false
    private var releasePending = false
    private var waveBaseNanos = 0L
    private var loopActive = false

    internal fun newId(prefix: String): String = "$prefix#${idCounter++}"

    internal fun node(id: String): GlassMotionVisual =
        nodes.getOrPut(id) { Node() }.visual

    /** 多个视觉节点可共用同一运动节点（如顶栏左右按钮），按引用计数避免单个节点离场误删共享节点。 */
    internal fun retain(id: String) {
        nodeRefs[id] = (nodeRefs[id] ?: 0) + 1
    }

    /** 释放引用；最后一个使用方离开组合时才真正移除节点。 */
    internal fun release(id: String) {
        val remaining = (nodeRefs[id] ?: 1) - 1
        if (remaining > 0) {
            nodeRefs[id] = remaining
        } else {
            nodeRefs.remove(id)
            remove(id)
        }
    }

    /** 节点离开组合时移除，避免残留节点继续参与距离场。 */
    internal fun remove(id: String) {
        nodes.remove(id)
        if (leaderId == id) {
            leaderId = null
            pressed = false
            releasePending = false
        }
    }

    internal fun centerX(id: String): Float = nodes[id]?.x ?: 0f

    internal fun centerY(id: String): Float = nodes[id]?.y ?: 0f

    internal fun updatePosition(id: String, center: Offset) {
        val node = nodes.getOrPut(id) { Node() }
        node.x = center.x
        node.y = center.y
        node.placed = true
    }

    internal fun updateDrag(
        id: String,
        x: Float,
        y: Float,
        scale: Float,
        stretchX: Float = 1f,
        stretchY: Float = 1f,
        blur: Float = 0f,
        spotAlpha: Float = 0f,
        spotScale: Float = 1f,
        spotX: Float = 0f,
        spotY: Float = 0f,
        spotToken: Any? = null,
    ) {
        val visual = node(id)
        visual.dragX = x
        visual.dragY = y
        visual.dragScale = scale
        visual.dragStretchX = stretchX
        visual.dragStretchY = stretchY
        visual.dragBlur = blur
        visual.dragSpotAlpha = spotAlpha
        visual.dragSpotScale = spotScale
        visual.dragSpotX = spotX
        visual.dragSpotY = spotY
        visual.dragSpotToken = spotToken
        refreshRender(visual)
    }

    private fun refreshRender(visual: GlassMotionVisual) {
        visual.renderX = visual.offsetX + visual.dragX
        visual.renderY = visual.offsetY + visual.dragY
        visual.renderScale = visual.scale * visual.dragScale
        visual.renderStretchX = visual.stretchX * visual.dragStretchX
        visual.renderStretchY = visual.stretchY * visual.dragStretchY
        visual.renderBlur = visual.blur + visual.dragBlur
        visual.renderSpotAlpha = visual.dragSpotAlpha
        visual.renderSpotScale = visual.dragSpotScale
        visual.renderSpotX = visual.dragSpotX
        visual.renderSpotY = visual.dragSpotY
    }

    private fun refreshRender(node: Node) = refreshRender(node.visual)

    internal fun isLeader(id: String): Boolean = leaderId == id

    internal fun updateLeaderValues(
        scale: Float,
        offsetX: Float,
        offsetY: Float,
        stretchX: Float = 1f,
        stretchY: Float = 1f,
        blur: Float = 0f,
    ) {
        leaderScale = scale
        leaderOffsetX = offsetX
        leaderOffsetY = offsetY
        leaderStretchX = stretchX
        leaderStretchY = stretchY
        leaderBlur = blur
    }

    /** 按下：以主动节点为中心计算距离场（420dp 截止、104dp 衰减）。 */
    internal fun beginPress(id: String) {
        leaderId = id
        pressed = true
        releasePending = false
        waveBaseNanos = 0L
        val leader = nodes[id]
        val leaderX = leader?.x ?: 0f
        val leaderY = leader?.y ?: 0f
        val radius = 420f * density.density
        val base = 104f * density.density
        nodes.forEach { (nodeId, neighbor) ->
            neighbor.wavePending = false
            if (nodeId == id || !neighbor.placed) {
                neighbor.influence = 0f
                neighbor.dirX = 0f
                neighbor.dirY = 0f
                neighbor.delayMs = 0f
                return@forEach
            }
            val dx = neighbor.x - leaderX
            val dy = neighbor.y - leaderY
            val distance = hypot(dx, dy)
            if (distance > radius || distance <= 0.001f) {
                neighbor.influence = 0f
                neighbor.dirX = 0f
                neighbor.dirY = 0f
                neighbor.delayMs = 0f
            } else {
                val d = max(distance, 1f)
                neighbor.influence = base / (base + d)
                neighbor.dirX = dx / d
                neighbor.dirY = dy / d
                neighbor.delayMs = (d / density.density / 2.2f).coerceIn(6f, 160f)
            }
        }
        if (nodes.isNotEmpty()) ensureLoop()
    }

    /** 松手：按速度系数注入延迟脉冲，形成由近到远的波纹回弹。 */
    internal fun release(speed: Float) {
        if (!pressed) return
        pressed = false
        val fT = speed.coerceIn(0f, 1f)
        val push = 300f * density.density * fT
        val scalePush = -1.0f * fT
        nodes.forEach { (nodeId, neighbor) ->
            if (nodeId != leaderId && neighbor.placed && neighbor.influence > 0f) {
                neighbor.wavePending = true
                neighbor.impulseX = neighbor.dirX * neighbor.influence * push
                neighbor.impulseY = neighbor.dirY * neighbor.influence * push
                neighbor.impulseScale = neighbor.influence * scalePush
            } else {
                neighbor.wavePending = false
            }
        }
        releasePending = true
        if (nodes.isNotEmpty()) ensureLoop()
    }

    /** 取消当前按压：不注入波纹，直接平滑复位。 */
    internal fun cancelPress() {
        pressed = false
        releasePending = false
        waveBaseNanos = 0L
        nodes.values.forEach { neighbor ->
            neighbor.wavePending = false
            neighbor.influence = 0f
        }
        if (nodes.isNotEmpty()) ensureLoop()
    }

    /** 硬复位：清除位移、速度与待执行波纹。 */
    internal fun reset() {
        pressed = false
        releasePending = false
        waveBaseNanos = 0L
        nodes.values.forEach { neighbor ->
            neighbor.vx = 0f
            neighbor.vy = 0f
            neighbor.vScale = 0f
            neighbor.vStretchX = 0f
            neighbor.vStretchY = 0f
            neighbor.vBlur = 0f
            neighbor.wavePending = false
            neighbor.visual.offsetX = 0f
            neighbor.visual.offsetY = 0f
            neighbor.visual.scale = 1f
            neighbor.visual.stretchX = 1f
            neighbor.visual.stretchY = 1f
            neighbor.visual.blur = 0f
            refreshRender(neighbor)
        }
    }

    private fun ensureLoop() {
        if (loopActive) return
        loopActive = true
        scope.launch {
            var lastNanos = 0L
            var firstFrame = true
            try {
                while (isActive) {
                    val frameNanos = withFrameNanos { it }
                    val dt = if (firstFrame) {
                        firstFrame = false
                        0.015f
                    } else {
                        ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0.005f, 0.04f)
                    }
                    lastNanos = frameNanos
                    if (releasePending) {
                        waveBaseNanos = frameNanos
                        releasePending = false
                    }
                    var anyActive = pressed
                    val pressAmount = ((1f - leaderScale) / 0.06f).coerceIn(0f, 1f)
                    val dragAmount = (hypot(leaderOffsetX, leaderOffsetY) / (130f * density.density))
                        .coerceIn(0f, 1f)
                    // 拖动开始后径向按压扩散快速淡出，避免上方元素被反向推开，
                    // 保证所有方向都跟随主动节点同向运动。
                    val spreadFactor = (1f - dragAmount * 5f).coerceIn(0f, 1f)
                    val followFactor = 0.5f + 0.1f * dragAmount
                    val springK = 441f
                    val springC = 31.08f
                    nodes.values.forEach { neighbor ->
                        if (!neighbor.placed) return@forEach
                        if (neighbor.wavePending &&
                            frameNanos >= waveBaseNanos + (neighbor.delayMs * 1_000_000L).toLong()
                        ) {
                            neighbor.vx += neighbor.impulseX
                            neighbor.vy += neighbor.impulseY
                            neighbor.vScale += neighbor.impulseScale
                            neighbor.wavePending = false
                        }
                        val targetX: Float
                        val targetY: Float
                        val targetScale: Float
                        val targetStretchX: Float
                        val targetStretchY: Float
                        val targetBlur: Float
                        if (pressed && neighbor.influence > 0f) {
                            val spread = neighbor.influence * 9f * density.density * pressAmount * spreadFactor
                            targetX = leaderOffsetX * (neighbor.influence * followFactor) + neighbor.dirX * spread
                            targetY = leaderOffsetY * (neighbor.influence * followFactor) + neighbor.dirY * spread
                            targetScale = 1f - neighbor.influence *
                                (0.05f * pressAmount * spreadFactor + 0.09f * dragAmount)
                            targetStretchX = 1f + (leaderStretchX - 1f) * neighbor.influence * 0.6f
                            targetStretchY = 1f + (leaderStretchY - 1f) * neighbor.influence * 0.6f
                            targetBlur = leaderBlur * neighbor.influence * 0.65f
                        } else {
                            targetX = 0f
                            targetY = 0f
                            targetScale = 1f
                            targetStretchX = 1f
                            targetStretchY = 1f
                            targetBlur = 0f
                        }
                        var x = neighbor.visual.offsetX
                        var y = neighbor.visual.offsetY
                        var scale = neighbor.visual.scale
                        var stretchX = neighbor.visual.stretchX
                        var stretchY = neighbor.visual.stretchY
                        var blur = neighbor.visual.blur
                        var vx = neighbor.vx
                        var vy = neighbor.vy
                        var vScale = neighbor.vScale
                        var vStretchX = neighbor.vStretchX
                        var vStretchY = neighbor.vStretchY
                        var vBlur = neighbor.vBlur
                        val steps = ceil(dt / 0.002f).toInt().coerceAtLeast(1)
                        val h = dt / steps
                        repeat(steps) {
                            vx += (-springK * (x - targetX) - springC * vx) * h
                            x += vx * h
                            vy += (-springK * (y - targetY) - springC * vy) * h
                            y += vy * h
                            vScale += (-springK * (scale - targetScale) - springC * vScale) * h
                            scale += vScale * h
                            vStretchX += (-springK * (stretchX - targetStretchX) - springC * vStretchX) * h
                            stretchX += vStretchX * h
                            vStretchY += (-springK * (stretchY - targetStretchY) - springC * vStretchY) * h
                            stretchY += vStretchY * h
                            vBlur += (-springK * (blur - targetBlur) - springC * vBlur) * h
                            blur += vBlur * h
                        }
                        if (abs(x - targetX) < 0.25f && abs(vx) < 2f &&
                            abs(y - targetY) < 0.25f && abs(vy) < 2f &&
                            abs(scale - targetScale) < 3.0e-4f && abs(vScale) < 0.08f &&
                            abs(stretchX - targetStretchX) < 3.0e-4f && abs(vStretchX) < 0.08f &&
                            abs(stretchY - targetStretchY) < 3.0e-4f && abs(vStretchY) < 0.08f &&
                            abs(blur - targetBlur) < 0.05f && abs(vBlur) < 2f
                        ) {
                            neighbor.visual.offsetX = targetX
                            neighbor.visual.offsetY = targetY
                            neighbor.visual.scale = targetScale
                            neighbor.visual.stretchX = targetStretchX
                            neighbor.visual.stretchY = targetStretchY
                            neighbor.visual.blur = targetBlur
                            neighbor.vx = 0f
                            neighbor.vy = 0f
                            neighbor.vScale = 0f
                            neighbor.vStretchX = 0f
                            neighbor.vStretchY = 0f
                            neighbor.vBlur = 0f
                        } else {
                            neighbor.visual.offsetX = x
                            neighbor.visual.offsetY = y
                            neighbor.visual.scale = scale
                            neighbor.visual.stretchX = stretchX
                            neighbor.visual.stretchY = stretchY
                            neighbor.visual.blur = blur
                            neighbor.vx = vx
                            neighbor.vy = vy
                            neighbor.vScale = vScale
                            neighbor.vStretchX = vStretchX
                            neighbor.vStretchY = vStretchY
                            neighbor.vBlur = vBlur
                            anyActive = true
                        }
                        refreshRender(neighbor)
                        if (neighbor.wavePending) anyActive = true
                    }
                    if (!anyActive) break
                }
            } finally {
                loopActive = false
            }
        }
    }
}

/** 通用玻璃运动组：每个页面/弹窗提供一个实例，组内节点互相联动、组间隔离。 */
internal val LocalGlassMotionGroup = staticCompositionLocalOf<GlassMotionController?> { null }

@Composable
internal fun rememberGlassMotionGroup(): GlassMotionController {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    return remember(scope, density) { GlassMotionController(scope, density) }
}

/**
 * 节点自身拖拽状态：按下 Q 弹、拖动橡皮筋跟手、松手弹簧回弹。
 * 与搜索框一致的弹簧参数，但更克制，避免按钮/文字被拖出屏幕。
 */
internal class GlassMotionDragState(
    private val scope: CoroutineScope,
    private val controller: GlassMotionController,
    private val id: String,
    private val pressScale: Float,
) {
    var offsetX by mutableFloatStateOf(0f)
    var offsetY by mutableFloatStateOf(0f)
    var scale by mutableFloatStateOf(1f)
    var stretchX by mutableFloatStateOf(1f)
    var stretchY by mutableFloatStateOf(1f)
    var blur by mutableFloatStateOf(0f)
    var spotAlpha by mutableFloatStateOf(0f)
    var spotScale by mutableFloatStateOf(1f)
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
        val stiffness: Float,
        val dampingRatio: Float,
        val tweenMillis: Long = 0L,
    ) {
        var velocity = 0f
        var from = 0f
        var started = false
        var startNanos = 0L
    }

    private val offsetXCh = Channel({ offsetX }, { offsetX = it }, 0.05f, 0.5f)
    private val offsetYCh = Channel({ offsetY }, { offsetY = it }, 0.05f, 0.5f)
    private val scaleCh = Channel({ scale }, { scale = it }, 0.001f, 0.01f)
    private val stretchXCh = Channel({ stretchX }, { stretchX = it }, 0.001f, 0.01f)
    private val stretchYCh = Channel({ stretchY }, { stretchY = it }, 0.001f, 0.01f)
    private val blurCh = Channel({ blur }, { blur = it }, 0.05f, 0.5f)
    private val spotAlphaCh = Channel({ spotAlpha }, { spotAlpha = it }, 0.002f, 0.02f)
    private val spotScaleCh = Channel({ spotScale }, { spotScale = it }, 0.001f, 0.01f)
    private val spotXCh = Channel({ spotX }, { spotX = it }, 0.1f, 1f)
    private val spotYCh = Channel({ spotY }, { spotY = it }, 0.1f, 1f)

    private var animationJob: Job? = null

    private fun cancelAnimation() {
        animationJob?.cancel()
        animationJob = null
    }

    private fun sync() {
        controller.updateDrag(
            id = id,
            x = offsetX,
            y = offsetY,
            scale = scale,
            stretchX = stretchX,
            stretchY = stretchY,
            blur = blur,
            spotAlpha = spotAlpha,
            spotScale = spotScale,
            spotX = spotX,
            spotY = spotY,
            spotToken = this,
        )
        if (controller.isLeader(id)) {
            controller.updateLeaderValues(
                scale = scale,
                offsetX = offsetX,
                offsetY = offsetY,
                stretchX = stretchX,
                stretchY = stretchY,
                blur = blur,
            )
        }
    }

    private fun launchAnimation(tasks: List<Task>) {
        cancelAnimation()
        if (tasks.isEmpty()) return
        tasks.forEach {
            it.velocity = 0f
            it.started = false
            it.startNanos = 0L
        }
        animationJob = scope.launch {
            var lastNanos = 0L
            var firstFrame = true
            while (isActive) {
                val frameNanos = withFrameNanos { it }
                val dt = if (firstFrame) {
                    firstFrame = false
                    0.015f
                } else {
                    ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0.005f, 0.04f)
                }
                lastNanos = frameNanos
                var running = false
                for (task in tasks) {
                    val done = if (task.tweenMillis > 0L) {
                        stepTween(task, frameNanos)
                    } else {
                        stepSpring(task, dt)
                    }
                    if (!done) running = true
                }
                sync()
                if (!running) break
            }
            sync()
        }
    }

    private fun stepTween(task: Task, frameNanos: Long): Boolean {
        val channel = task.channel
        if (!task.started) {
            task.started = true
            task.startNanos = frameNanos
            task.from = channel.get()
        }
        val t = ((frameNanos - task.startNanos) / 1_000_000f / task.tweenMillis)
            .coerceIn(0f, 1f)
        val eased = 1f - (1f - t) * (1f - t)
        channel.set(task.from + (task.target - task.from) * eased)
        return t >= 1f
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

    /** 按下：记录主动节点、光斑位置，并做轻微 Q 弹。 */
    fun press(point: Offset = Offset.Zero) {
        spotX = point.x
        spotY = point.y
        controller.beginPress(id)
        launchAnimation(
            listOf(
                Task(scaleCh, pressScale, stiffness = 1200f, dampingRatio = 0.75f),
                Task(spotAlphaCh, 0.28f, stiffness = 900f, dampingRatio = 0.85f),
                Task(spotScaleCh, 1.3f, stiffness = 400f, dampingRatio = 0.85f, tweenMillis = 1800L),
                Task(stretchXCh, 1f, stiffness = 400f, dampingRatio = 0.7f),
                Task(stretchYCh, 1f, stiffness = 400f, dampingRatio = 0.7f),
                Task(blurCh, 0f, stiffness = 400f, dampingRatio = 0.7f),
            )
        )
        sync()
    }

    /** 更新光斑位置，使其跟随手指。 */
    fun moveSpot(point: Offset) {
        spotX = point.x
        spotY = point.y
    }

    /** 进入拖拽：重新计算一次距离场，确保超时/取消后仍能联动。 */
    fun dragStart(point: Offset = Offset.Zero) {
        if (!controller.isLeader(id)) {
            spotX = point.x
            spotY = point.y
        }
        controller.beginPress(id)
        launchAnimation(
            listOf(
                Task(scaleCh, pressScale, stiffness = 1200f, dampingRatio = 0.75f),
                Task(spotAlphaCh, 0.28f, stiffness = 900f, dampingRatio = 0.85f),
                Task(spotScaleCh, 1.3f, stiffness = 400f, dampingRatio = 0.85f, tweenMillis = 1800L),
            )
        )
        sync()
    }

    /** 拖拽跟手：与搜索框一致的橡皮筋阻尼、拉伸变形与模糊。 */
    fun dragTo(totalDx: Float, totalDy: Float, width: Float, height: Float) {
        val w = width.coerceAtLeast(1f)
        val h = height.coerceAtLeast(1f)
        val rubberBand = 0.15f
        val rawX = sign(totalDx) * w * (1f - 1f / (1f + rubberBand * abs(totalDx) / w))
        val rawY = sign(totalDy) * h * (1f - 1f / (1f + rubberBand * abs(totalDy) / h))
        val rx = (rawX / w).coerceIn(-1f, 1f)
        val ry = (rawY / h).coerceIn(-1f, 1f)
        val ax = abs(rx)
        val ay = abs(ry)
        val m = sqrt(ax * ax + ay * ay).coerceIn(0f, 1f)
        val m2 = m * m
        // 方向权重连续混合，避免越过 45° 时拉伸轴硬切换导致形状突变/抽搐
        val sumSq = ax * ax + ay * ay
        val wx = if (sumSq > 1e-6f) ax * ax / sumSq else 0.5f
        val wy = 1f - wx
        offsetX = rawX
        offsetY = rawY
        stretchX = 1f + m2 * (0.32f * wx - 0.16f * (1f - wx))
        stretchY = 1f + m2 * (0.32f * wy - 0.16f * (1f - wy))
        blur = (hypot(rawX, rawY) / max(w, h)).coerceIn(0f, 1f) * 42f
        sync()
    }

    /** 松手：位移、缩放、变形、模糊与光斑全部弹簧复位，并触发邻居波纹。 */
    fun release(speed: Float = 0.8f) {
        launchAnimation(
            listOf(
                Task(offsetXCh, 0f, stiffness = 400f, dampingRatio = 0.55f),
                Task(offsetYCh, 0f, stiffness = 400f, dampingRatio = 0.55f),
                Task(scaleCh, 1f, stiffness = 400f, dampingRatio = 0.5f),
                Task(stretchXCh, 1f, stiffness = 400f, dampingRatio = 0.55f),
                Task(stretchYCh, 1f, stiffness = 400f, dampingRatio = 0.55f),
                Task(blurCh, 0f, stiffness = 400f, dampingRatio = 0.6f),
                Task(spotAlphaCh, 0f, stiffness = 500f, dampingRatio = 0.9f),
                Task(spotScaleCh, 1f, stiffness = 400f, dampingRatio = 0.85f),
                Task(spotXCh, spotX, stiffness = 400f, dampingRatio = 0.85f),
                Task(spotYCh, spotY, stiffness = 400f, dampingRatio = 0.85f),
            )
        )
        controller.release(speed)
    }

    /** 轻点：仅缩放回弹与邻居波纹，无位移。 */
    fun quickTap() {
        launchAnimation(
            listOf(
                Task(scaleCh, 1f, stiffness = 400f, dampingRatio = 0.45f),
                Task(stretchXCh, 1f, stiffness = 400f, dampingRatio = 0.6f),
                Task(stretchYCh, 1f, stiffness = 400f, dampingRatio = 0.6f),
                Task(blurCh, 0f, stiffness = 400f, dampingRatio = 0.6f),
                Task(spotAlphaCh, 0f, stiffness = 500f, dampingRatio = 0.9f),
                Task(spotScaleCh, 1f, stiffness = 400f, dampingRatio = 0.85f),
            )
        )
        controller.release(1.0f)
    }

    /** 取消（被子节点消费/方向不符）：不产生波纹，平滑复位并结束按压。 */
    fun cancel() {
        cancelAnimation()
        controller.cancelPress()
        resetValues()
        sync()
    }

    /** 未产生按压效果时直接结束手势，不打扰运动组。 */
    fun cancelWithoutPress() {
        cancelAnimation()
        resetValues()
        sync()
    }

    private fun resetValues() {
        offsetX = 0f
        offsetY = 0f
        scale = 1f
        stretchX = 1f
        stretchY = 1f
        blur = 0f
        spotAlpha = 0f
        spotScale = 1f
    }
}

@Composable
private fun rememberDragState(
    controller: GlassMotionController,
    nodeId: String,
    pressScale: Float,
): GlassMotionDragState {
    val scope = rememberCoroutineScope()
    return remember(controller, nodeId, scope) {
        GlassMotionDragState(scope, controller, nodeId, pressScale)
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawGlassSpotlight(
    visual: GlassMotionVisual,
    isDark: Boolean,
    token: Any?,
    circleClip: Boolean = false,
) {
    val alpha = visual.renderSpotAlpha
    if (alpha <= 0.001f || visual.dragSpotToken !== token) return
    val f3 = (alpha / 0.28f).coerceIn(0f, 1f)
    val radius = visual.renderSpotScale * min(size.width, size.height) * 1.35f
    if (radius <= 0f) return
    val center = Offset(visual.renderSpotX, visual.renderSpotY)
    val drawSpot: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit = {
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
    if (circleClip) {
        // 圆形按钮：光斑裁成内切圆，避免方形节点边界在浅色背景上显出方框。
        val path = Path().apply { addOval(Rect(0f, 0f, size.width, size.height)) }
        clipPath(path, block = drawSpot)
    } else {
        clipRect(0f, 0f, size.width, size.height, block = drawSpot)
    }
}

private fun Modifier.glassMotionBlurLayer(
    visual: GlassMotionVisual,
    blurEnabled: Boolean = true,
): Modifier = graphicsLayer {
    scaleX = visual.renderStretchX
    scaleY = visual.renderStretchY
    val blurPx = if (blurEnabled) visual.renderBlur else 0f
    renderEffect = if (Build.VERSION.SDK_INT >= 31 && blurPx > 0.15f) {
        BlurEffect(blurPx, blurPx, TileMode.Decal)
    } else {
        null
    }
    clip = false
}

/**
 * 只给前景内容（文字/按钮）应用运动组的变形与模糊，不影响玻璃底与阴影。
 * 用于顶栏标题等需要与玻璃带拆层渲染的场景。
 */
@Composable
internal fun Modifier.glassMotionFx(sourceId: String): Modifier {
    val controller = LocalGlassMotionGroup.current ?: return this
    val visual = remember(controller, sourceId) { controller.node(sourceId) }
    return this.glassMotionBlurLayer(visual)
}

/**
 * 前景运动层：对调用处的内容应用整组位移/缩放，以及可选的拉伸变形与模糊。
 * 用于顶栏等「背景玻璃带固定、前景文字/按钮跟随拖拽」的分层结构。
 */
@Composable
internal fun Modifier.glassMotionLeaderLayer(
    id: String,
    fx: Boolean = true,
    blur: Boolean = true,
): Modifier {
    val controller = LocalGlassMotionGroup.current ?: return this
    val visual = remember(controller, id) { controller.node(id) }
    var modifier = this.graphicsLayer {
        translationX = visual.renderX
        translationY = visual.renderY
        scaleX = visual.renderScale
        scaleY = visual.renderScale
        clip = false
    }
    if (fx) {
        modifier = modifier.glassMotionBlurLayer(visual, blur)
    }
    return modifier
}

/**
 * 把当前元素注册为运动组节点：既跟随其他节点运动，也可以被拖动并带动其他节点。
 * 变换层只做位移/统一缩放，变形/模糊放在内层前景，光斑在最上层绘制，避免裁切阴影。
 *
 * @param id 节点唯一标识；为空时自动生成（适合列表/弹窗内的重复元素）。
 * @param key 自动生成 id 时用于 remember 的稳定 key。
 * @param draggable 是否允许直接拖动本节点。
 * @param horizontalOnly 仅响应横向拖动，纵向手势留给列表滚动。
 * @param pressEffect 按下时是否立即 Q 弹；大容器可关闭，拖动时再启动。
 * @param pressScale 按压/拖动时缩放比例。
 * @param effect 是否应用拖拽变形/模糊/光斑；包住玻璃底的大容器应关闭以保护玻璃带。
 * @param blur 是否启用模糊；含玻璃底的按钮关闭模糊，避免离屏模糊导致玻璃底回退成灰框/闪烁。
 * @param spotCircle 光斑是否按内切圆裁切（圆形按钮用），避免方形节点边界露出方框。
 */
@Composable
internal fun Modifier.glassMotionNode(
    id: String? = null,
    key: String = "motion_node",
    draggable: Boolean = true,
    horizontalOnly: Boolean = false,
    pressEffect: Boolean = true,
    pressScale: Float = 0.94f,
    effect: Boolean = true,
    blur: Boolean = true,
    spotCircle: Boolean = false,
): Modifier {
    val controller = LocalGlassMotionGroup.current ?: return this
    val nodeId = id ?: remember(controller, key) { controller.newId(key) }
    val visual = remember(controller, nodeId) { controller.node(nodeId) }
    val drag = rememberDragState(controller, nodeId, pressScale)
    val isDark = isInDarkTheme()
    androidx.compose.runtime.DisposableEffect(controller, nodeId) {
        controller.retain(nodeId)
        onDispose { controller.release(nodeId) }
    }
    var modifier = this
        .onGloballyPositioned { coordinates ->
            // 仅在静止时采样位置，避免自身/跟随变换造成坐标漂移
            if (visual.renderX == 0f && visual.renderY == 0f && visual.renderScale == 1f) {
                controller.updatePosition(nodeId, coordinates.boundsInRoot().center)
            }
        }
        .graphicsLayer {
            translationX = visual.renderX
            translationY = visual.renderY
            scaleX = visual.renderScale
            scaleY = visual.renderScale
            clip = false
        }
    if (effect) {
        modifier = modifier
            .drawWithContent {
                drawContent()
                drawGlassSpotlight(visual, isDark, drag, circleClip = spotCircle)
            }
            .glassMotionBlurLayer(visual, blur)
    }
    if (draggable) {
        modifier = modifier.glassMotionGesture(controller, nodeId, drag, horizontalOnly, pressEffect)
    }
    return modifier
}

/**
 * 运动组通用手势：按下 Q 弹、拖动跟手并消费事件、松手回弹；纵向手势可按需放弃。
 * 拖拽开始后切到 Initial 阶段消费，避免子级可点击元素在松手时误触发点击。
 */
private fun Modifier.glassMotionGesture(
    controller: GlassMotionController,
    nodeId: String,
    drag: GlassMotionDragState,
    horizontalOnly: Boolean,
    pressEffect: Boolean,
): Modifier = pointerInput(controller, nodeId, horizontalOnly, pressEffect) {
    awaitEachGesture {
        val down = awaitFirstDown(
            requireUnconsumed = false,
            pass = PointerEventPass.Initial,
        )
        var total = Offset.Zero
        var dragging = false
        var aborted = false
        var pressed = false
        if (pressEffect) {
            drag.press(down.position)
            pressed = true
        }
        while (true) {
            val pass = if (dragging) PointerEventPass.Initial else PointerEventPass.Main
            val event = awaitPointerEvent(pass)
            val change = event.changes.firstOrNull { it.id == down.id }
            if (change == null) {
                aborted = true
                break
            }
            if (change.pressed && !change.previousPressed) continue
            if (!change.pressed) break
            if (!dragging && change.isConsumed) {
                aborted = true
                break
            }
            total += change.position - change.previousPosition
            if (!dragging && total.getDistance() > viewConfiguration.touchSlop) {
                if (horizontalOnly && abs(total.y) > abs(total.x)) {
                    aborted = true
                    break
                }
                dragging = true
                drag.dragStart(change.position)
                pressed = true
            }
            if (dragging) {
                drag.moveSpot(change.position)
                drag.dragTo(
                    totalDx = total.x,
                    totalDy = total.y,
                    width = size.width.toFloat(),
                    height = size.height.toFloat(),
                )
                change.consume()
            }
        }
        when {
            aborted -> if (pressed) drag.cancel() else drag.cancelWithoutPress()
            dragging -> drag.release()
            pressed -> drag.quickTap()
            else -> drag.cancelWithoutPress()
        }
    }
}

/**
 * 透明手势代理：不施加任何变换，只把拖拽事件转交给 [targetId] 节点，
 * 用于被列表等上层容器遮挡、无法直接接收触摸的视觉节点（如关于页顶部的 logo 区）。
 */
@Composable
internal fun Modifier.glassMotionDragProxy(
    targetId: String,
    horizontalOnly: Boolean = false,
    pressEffect: Boolean = false,
    pressScale: Float = 0.94f,
): Modifier {
    val controller = LocalGlassMotionGroup.current ?: return this
    val drag = rememberDragState(controller, targetId, pressScale)
    return glassMotionGesture(controller, targetId, drag, horizontalOnly, pressEffect)
}

/**
 * 顶栏等大容器节点：外层测量/手势不受自身变换影响，内层应用位移缩放。
 * [transformContent] 为 false 时内层不整体变换，由内容自行用前景层应用运动，
 * 便于把静止的玻璃带与可运动的前景文字/按钮拆开。
 */
@Composable
internal fun GlassMotionSurface(
    id: String,
    modifier: Modifier = Modifier,
    pressScale: Float = 0.98f,
    contentFx: Boolean = false,
    spotlight: Boolean = true,
    transformContent: Boolean = true,
    content: @Composable () -> Unit,
) {
    val controller = LocalGlassMotionGroup.current
    if (controller == null) {
        Box(modifier = modifier) { content() }
        return
    }
    val visual = remember(controller, id) { controller.node(id) }
    val drag = rememberDragState(controller, id, pressScale)
    val isDark = isInDarkTheme()
    Box(
        modifier = modifier
            .onGloballyPositioned { coordinates ->
                controller.updatePosition(id, coordinates.boundsInRoot().center)
            }
            .glassMotionGesture(controller, id, drag, horizontalOnly = false, pressEffect = false)
            .then(
                if (spotlight) {
                    Modifier.drawWithContent {
                        drawContent()
                        drawGlassSpotlight(visual, isDark, drag)
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        Box(
            modifier = if (transformContent) {
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        translationX = visual.renderX
                        translationY = visual.renderY
                        scaleX = visual.renderScale
                        scaleY = visual.renderScale
                        clip = false
                    }
                    .then(if (contentFx) Modifier.glassMotionBlurLayer(visual) else Modifier)
            } else {
                Modifier.fillMaxWidth()
            },
        ) {
            content()
        }
    }
}

/**
 * 反向抵消父容器的运动变换：用于顶栏 bottomContent（搜索框/分段标签）。
 * 父节点整体移动时，内部元素保持原位，由各自节点独立跟随，避免双重位移。
 */
@Composable
internal fun Modifier.glassMotionInverse(sourceId: String): Modifier {
    val controller = LocalGlassMotionGroup.current ?: return this
    val source = remember(controller, sourceId) { controller.node(sourceId) }
    var myCenter by remember { mutableStateOf(Offset.Zero) }
    return this
        .onGloballyPositioned { coordinates ->
            // 仅在父节点静止时记录静止坐标，避免变换后采样产生反馈
            if (source.renderScale == 1f && source.renderX == 0f && source.renderY == 0f) {
                myCenter = coordinates.boundsInRoot().center
            }
        }
        .graphicsLayer {
            val s = source.renderScale.takeIf { it > 0.01f } ?: 1f
            val srcX = controller.centerX(sourceId)
            val srcY = controller.centerY(sourceId)
            translationX = -((s - 1f) * (myCenter.x - srcX) + source.renderX) / s
            translationY = -((s - 1f) * (myCenter.y - srcY) + source.renderY) / s
            scaleX = 1f / s
            scaleY = 1f / s
            clip = false
        }
}
