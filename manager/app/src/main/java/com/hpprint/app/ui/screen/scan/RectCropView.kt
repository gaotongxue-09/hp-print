package com.hpprint.app.ui.screen.scan

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.max
import kotlin.math.min

/**
 * 矩形裁剪视图：在预览页上直接拖动八个手柄调整裁剪范围，不再拖四个角做透视。
 * 框外压暗、框内三分辅助线；框内拖动整体平移；手柄与边框都限制在图片范围内。
 */
class RectCropView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    private var bitmap: Bitmap? = null
    private var rect: RectF? = null

    private var scale = 1f
    private var dx = 0f
    private var dy = 0f

    /** 0..3 为四个角（左上、右上、右下、左下），4..7 为四条边（上、右、下、左）。 */
    private var dragHandle = -1
    private var moving = false
    private var downX = 0f
    private var downY = 0f
    private var startRect: RectF? = null

    private val density = resources.displayMetrics.density
    private val touchRadius = 26f * density

    /** 图片四周留白：手柄离屏幕边缘远一点，避免和返回手势冲突 */
    private val edgePadding = 20f * density
    private val handleSize = 10f * density
    private val minSize = 48f * density

    private val dimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xB3000000.toInt() }
    private val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = 0xFFFABB06.toInt()
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
        color = 0x40FFFFFF
    }
    private val handleFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }
    private val handleRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f * density
        color = 0xFFFABB06.toInt()
    }

    private val path = Path()

    fun setImage(bmp: Bitmap) {
        bitmap = bmp
        rect = RectF(0f, 0f, bmp.width.toFloat(), bmp.height.toFloat())
        updateTransform()
        invalidate()
    }

    fun getBitmap(): Bitmap? = bitmap

    /** 裁剪范围（图片坐标系） */
    fun getRect(): RectF? = rect?.let { RectF(it) }

    /** 重置成整张图片的范围 */
    fun resetRect() {
        val bmp = bitmap ?: return
        rect = RectF(0f, 0f, bmp.width.toFloat(), bmp.height.toFloat())
        invalidate()
    }

    /** 顺时针旋转 90°，裁剪范围跟着映射 */
    fun rotate90() {
        val bmp = bitmap ?: return
        val m = Matrix().apply { postRotate(90f) }
        val nb = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        val old = rect
        val h0 = bmp.height.toFloat()
        bitmap = nb
        rect = if (old == null) {
            RectF(0f, 0f, nb.width.toFloat(), nb.height.toFloat())
        } else {
            // 旧坐标 (x, y) 旋转后变成 (h0 - y, x)
            RectF(h0 - old.bottom, old.left, h0 - old.top, old.right)
        }
        updateTransform()
        invalidate()
    }

    private fun updateTransform() {
        val bmp = bitmap ?: return
        if (width == 0 || height == 0) return
        val pad = min(edgePadding, min(width, height) / 6f)
        val availW = max(1f, width - pad * 2)
        val availH = max(1f, height - pad * 2)
        scale = min(availW / bmp.width, availH / bmp.height)
        dx = (width - bmp.width * scale) / 2f
        dy = (height - bmp.height * scale) / 2f
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateTransform()
    }

    private fun toView(r: RectF) = RectF(
        r.left * scale + dx,
        r.top * scale + dy,
        r.right * scale + dx,
        r.bottom * scale + dy,
    )

    private fun toImageX(x: Float): Float = ((x - dx) / scale)
    private fun toImageY(y: Float): Float = ((y - dy) / scale)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val bmp = bitmap ?: return
        val dst = RectF(dx, dy, dx + bmp.width * scale, dy + bmp.height * scale)
        canvas.drawBitmap(bmp, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))

        val r = rect ?: return
        val vr = toView(r)

        // 框外压暗
        path.reset()
        path.fillType = Path.FillType.EVEN_ODD
        path.addRect(dst, Path.Direction.CW)
        path.addRect(vr, Path.Direction.CW)
        canvas.drawPath(path, dimPaint)

        // 裁剪边框
        canvas.drawRect(vr, framePaint)

        // 三分辅助线
        val saved = canvas.save()
        canvas.clipRect(vr)
        for (i in 1..2) {
            val t = i / 3f
            val x = vr.left + vr.width() * t
            val y = vr.top + vr.height() * t
            canvas.drawLine(x, vr.top, x, vr.bottom, gridPaint)
            canvas.drawLine(vr.left, y, vr.right, y, gridPaint)
        }
        canvas.restoreToCount(saved)

        // 八个手柄：四角方块 + 四边短条
        val handles = handleCenters(vr)
        for (i in 0..7) {
            val c = handles[i]
            if (i < 4) {
                val half = handleSize / 2f
                val box = RectF(c.first - half, c.second - half, c.first + half, c.second + half)
                canvas.drawRoundRect(box, 3f * density, 3f * density, handleFill)
                canvas.drawRoundRect(box, 3f * density, 3f * density, handleRing)
            } else {
                val bar = if (i == 4 || i == 6) {
                    RectF(c.first - 12f * density, c.second - 3f * density, c.first + 12f * density, c.second + 3f * density)
                } else {
                    RectF(c.first - 3f * density, c.second - 12f * density, c.first + 3f * density, c.second + 12f * density)
                }
                val radius = 3f * density
                canvas.drawRoundRect(bar, radius, radius, handleFill)
                canvas.drawRoundRect(bar, radius, radius, handleRing)
            }
        }
    }

    /** 八个手柄在视图坐标下的中心点，顺序与 [dragHandle] 一致 */
    private fun handleCenters(vr: RectF): Array<Pair<Float, Float>> {
        val cx = vr.centerX()
        val cy = vr.centerY()
        return arrayOf(
            vr.left to vr.top,
            vr.right to vr.top,
            vr.right to vr.bottom,
            vr.left to vr.bottom,
            cx to vr.top,
            vr.right to cy,
            cx to vr.bottom,
            vr.left to cy,
        )
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val bmp = bitmap ?: return false
        val r = rect ?: return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val handles = handleCenters(toView(r))
                var best = -1
                var bestD = touchRadius
                for (i in 0..7) {
                    val d = hypot(event.x - handles[i].first, event.y - handles[i].second)
                    if (d < bestD) {
                        bestD = d
                        best = i
                    }
                }
                if (best >= 0) {
                    dragHandle = best
                } else if (toView(r).contains(event.x, event.y)) {
                    moving = true
                } else {
                    return false
                }
                downX = event.x
                downY = event.y
                startRect = RectF(r)
                parent?.requestDisallowInterceptTouchEvent(true)
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val start = startRect ?: return false
                if (dragHandle >= 0) {
                    val ix = toImageX(event.x)
                    val iy = toImageY(event.y)
                    val next = RectF(start)
                    when (dragHandle) {
                        0 -> { next.left = ix; next.top = iy }
                        1 -> { next.right = ix; next.top = iy }
                        2 -> { next.right = ix; next.bottom = iy }
                        3 -> { next.left = ix; next.bottom = iy }
                        4 -> next.top = iy
                        5 -> next.right = ix
                        6 -> next.bottom = iy
                        7 -> next.left = ix
                    }
                    val clamped = clampRect(next, bmp)
                    if (clamped != null) {
                        rect = clamped
                        invalidate()
                    }
                    return true
                }
                if (moving) {
                    val ddx = (event.x - downX) / scale
                    val ddy = (event.y - downY) / scale
                    val next = RectF(start)
                    next.offset(ddx, ddy)
                    // 整体平移时保持大小，只贴边回弹
                    val w = next.width()
                    val h = next.height()
                    next.left = next.left.coerceIn(0f, bmp.width - w)
                    next.top = next.top.coerceIn(0f, bmp.height - h)
                    next.right = next.left + w
                    next.bottom = next.top + h
                    rect = next
                    invalidate()
                    return true
                }
                return false
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragHandle >= 0 || moving) {
                    dragHandle = -1
                    moving = false
                    startRect = null
                    parent?.requestDisallowInterceptTouchEvent(false)
                    return true
                }
            }
        }
        return super.onTouchEvent(event)
    }

    /** 限制在图片范围内，且宽高不低于最小尺寸；无法满足时返回 null 保持原状 */
    private fun clampRect(input: RectF, bmp: Bitmap): RectF? {
        val next = RectF(input)
        next.left = next.left.coerceIn(0f, bmp.width - minSize)
        next.top = next.top.coerceIn(0f, bmp.height - minSize)
        next.right = next.right.coerceIn(minSize, bmp.width.toFloat())
        next.bottom = next.bottom.coerceIn(minSize, bmp.height.toFloat())
        if (next.width() < minSize || next.height() < minSize) return null
        return next
    }
}

private fun hypot(x: Float, y: Float): Float = kotlin.math.sqrt(x * x + y * y)
