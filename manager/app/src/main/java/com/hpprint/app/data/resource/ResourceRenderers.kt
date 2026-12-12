package com.hpprint.app.data.resource

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

data class RenderExtras(
    val photo: Bitmap? = null,
    val fills: Map<String, Int> = emptyMap(),
)

private data class Region(val id: String, val path: Path)

/**
 * 打印资源统一渲染器：所有绘制都基于 A4 逻辑画布（竖版 794×1123 / 横版 1123×794）。
 * 预览与导出调用同一个函数，保证所见即所得。
 */
object ResourceRenderers {

    const val PORTRAIT_W = 794f
    const val PORTRAIT_H = 1123f
    const val LANDSCAPE_W = 1123f
    const val LANDSCAPE_H = 794f

    /**
     * 当前绘制页面的逻辑尺寸。绘制/命中检测是多线程的（预览在 UI 线程、导出在 IO 线程），
     * 因此用 ThreadLocal 保存，避免并发时互相覆盖。
     */
    private val threadW = ThreadLocal<Float>()
    private val threadH = ThreadLocal<Float>()

    val PAGE_W: Float get() = threadW.get() ?: PORTRAIT_W
    val PAGE_H: Float get() = threadH.get() ?: PORTRAIT_H

    private const val MARGIN = 48f

    /** 版式是否横向。 */
    fun isLandscape(p: ResourceParams): Boolean = p.str("orientation", "竖版") == "横版"

    /** 该工具当前版式对应的逻辑画布尺寸。 */
    fun pageSize(p: ResourceParams): Pair<Float, Float> =
        if (isLandscape(p)) LANDSCAPE_W to LANDSCAPE_H else PORTRAIT_W to PORTRAIT_H

    private inline fun <T> withPage(p: ResourceParams, block: () -> T): T {
        val prevW = threadW.get()
        val prevH = threadH.get()
        val landscape = isLandscape(p)
        threadW.set(if (landscape) LANDSCAPE_W else PORTRAIT_W)
        threadH.set(if (landscape) LANDSCAPE_H else PORTRAIT_H)
        try {
            return block()
        } finally {
            if (prevW == null) threadW.remove() else threadW.set(prevW)
            if (prevH == null) threadH.remove() else threadH.set(prevH)
        }
    }

    fun draw(
        context: Context,
        canvas: Canvas,
        toolId: String,
        p: ResourceParams,
        extras: RenderExtras = RenderExtras(),
    ) = withPage(p) {
        when (toolId) {
            "hanzi", "bihua", "cizu", "duanluo", "pinyin", "alphabet", "word", "paren", "number" ->
                drawZitie(context, canvas, toolId, p)
            "pen" -> drawPen(context, canvas, p)
            "kousuan" -> drawKousuan(context, canvas, p)
            "color" -> drawColoring(context, canvas, p, extras)
            "mandala" -> drawMandala(context, canvas, p, extras)
            "trace" -> drawTrace(context, canvas, p)
            "wordsearch" -> drawWordSearch(context, canvas, p)
            "sudoku" -> drawSudoku(context, canvas, p)
            "maze" -> drawMaze(context, canvas, p)
            "grid" -> drawGridPaper(context, canvas, p)
            "calendar" -> drawCalendar(context, canvas, p)
            "text" -> drawTextFx(context, canvas, p)
            "photo" -> drawPhoto(context, canvas, p, extras)
        }
    }

    /** 涂色类工具的命中检测（逻辑坐标）。 */
    fun hitTest(toolId: String, p: ResourceParams, x: Float, y: Float): String? = withPage(p) {
        val box = artBox()
        val regions = when (toolId) {
            "color" -> coloringRegions(p.str("page", "蝴蝶"), box[0], box[1], box[2])
            "mandala" -> mandalaRegions(p, box[0], box[1], box[2])
            else -> return@withPage null
        }
        val clip = android.graphics.Region(-10, -10, 2000, 2000)
        for (i in regions.indices.reversed()) {
            val r = regions[i]
            val region = android.graphics.Region()
            region.setPath(r.path, clip)
            if (region.contains(x.toInt(), y.toInt())) return@withPage r.id
        }
        null
    }

    /** 涂色/曼陀罗的方形容器：标题下方剩余区域的居中正方形。 */
    private fun artBox(): FloatArray {
        val topFixed = 150f
        val usableH = PAGE_H - topFixed - 40f
        val usableW = PAGE_W - MARGIN * 2
        val size = min(usableW, usableH).coerceAtLeast(120f)
        val left = (PAGE_W - size) / 2f
        val top = topFixed + (usableH - size) / 2f
        return floatArrayOf(left, top, size)
    }

    // ================= 字帖 =================

    private fun drawZitie(context: Context, canvas: Canvas, toolId: String, p: ResourceParams) {
        val cols = p.int("cols", 10).coerceIn(1, 24)
        val rows = p.int("rows", 8).coerceIn(1, 30)
        val trace = p.int("trace", 1).coerceIn(0, 8)
        val lineColor = p.color("lineColor", 0xFF9FB2C8)
        val inkColor = p.color("inkColor", 0xFF444444)
        val traceColor = p.color("traceColor", 0xFFE78A8A)
        val grid = p.str("grid", "田字格")
        val typeface = ResourceFonts.of(context, ResourceFonts.keyOf(p.str("font", "楷体")))
        val availW = PAGE_W - MARGIN * 2
        val availH = PAGE_H - MARGIN * 2
        var top = MARGIN
        if (p.bool("showTitle") && p.str("title").isNotBlank()) {
            canvas.drawText(
                p.str("title"), PAGE_W / 2f, MARGIN + 22f,
                textPaint(0xFF222222, 26f, Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD), Paint.Align.CENTER),
            )
            top += 46f
        }
        val items = contentItems(toolId, p)
        val cells = buildCells(items, trace, p.int("blankRows", 1), cols, 2)
        val lineMode = toolId == "pinyin" || toolId == "alphabet" || toolId == "word" || toolId == "paren"
        if (lineMode) {
            val rowH = min(72f, (availH - (top - MARGIN)) / rows)
            val cellW = availW / cols
            var index = 0
            for (r in 0 until rows) {
                val y = top + r * rowH
                drawLineRow(canvas, MARGIN, MARGIN + availW, y, rowH, grid, lineColor)
                for (c in 0 until cols) {
                    if (index >= cells.size) break
                    val item = cells[index]
                    index++
                    if (item.first.isEmpty()) continue
                    val color = if (item.second) traceColor else inkColor
                    val paint = textPaint(color, 1f, typeface, Paint.Align.CENTER)
                    var size = min(cellW * 0.9f, rowH * 0.62f)
                    paint.textSize = size
                    val maxW = cellW * 0.94f
                    val measured = paint.measureText(item.first)
                    if (measured > maxW) {
                        size = size * maxW / measured
                        paint.textSize = size
                    }
                    val cx = MARGIN + c * cellW + cellW / 2f
                    val baseline = y + rowH * if (grid == "四线格") 0.68f else 0.78f
                    drawTextSafe(canvas, item.first, cx, baseline, paint)
                }
            }
            return
        }
        // 横版时可用宽度变大，格子需要同时受高度约束，避免超出版心。
        val cellByWidth = availW / cols
        val cellByHeight = (availH - (top - MARGIN)) / rows - 10f
        val cell = min(cellByWidth, cellByHeight).coerceAtLeast(8f).toInt().toFloat()
        val rowH = cell + 10f
        var index = 0
        val showPy = p.bool("showPinyin") && toolId == "hanzi"
        for (r in 0 until rows) {
            val y = top + r * rowH
            for (c in 0 until cols) {
                val x = MARGIN + c * cell
                drawGridCell(canvas, x, y, cell, grid, lineColor)
                if (index < cells.size) {
                    val item = cells[index]
                    if (item.first.isNotEmpty()) {
                        if (toolId == "bihua") {
                            drawStroke(canvas, item.first, x, y, cell, if (item.second) traceColor else inkColor)
                        } else {
                            if (showPy) {
                                val py = PINYIN[item.first].orEmpty()
                                canvas.drawText(
                                    py, x + cell / 2f, y + cell * 0.22f,
                                    textPaint(0xFF888888, maxOf(9f, cell * 0.20f), Typeface.SANS_SERIF, Paint.Align.CENTER),
                                )
                            }
                            val paint = textPaint(
                                if (item.second) traceColor else inkColor,
                                cell * 0.78f, typeface, Paint.Align.CENTER,
                            )
                            val measured = paint.measureText(item.first)
                            if (measured > cell * 0.9f) paint.textSize = paint.textSize * cell * 0.9f / measured
                            val fm = paint.fontMetrics
                            val baseline = y + cell / 2f - (fm.ascent + fm.descent) / 2f +
                                (if (showPy) cell * 0.10f else 0f)
                            drawTextSafe(canvas, item.first, x + cell / 2f, baseline, paint)
                        }
                    }
                }
                index++
            }
        }
    }

    private fun contentItems(toolId: String, p: ResourceParams): List<String> = when (toolId) {
        "bihua" -> p.list("strokes").ifEmpty { ResourceDefaults.STROKES.take(8) }
        "alphabet" -> {
            val upper = p.bool("upper", true)
            ('A'..'Z').map { if (upper) it.toString() else it.lowercaseChar().toString() }
        }
        "hanzi", "duanluo", "number", "cizu" -> p.str("content").replace(Regex("\\s+"), "").map { it.toString() }
        "pinyin", "word", "paren" -> p.str("content").trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        else -> p.str("content").replace(Regex("\\s+"), "").map { it.toString() }
    }

    private fun buildCells(
        items: List<String>, trace: Int, blankRows: Int, cols: Int, blankCols: Int,
    ): List<Pair<String, Boolean>> {
        val out = ArrayList<Pair<String, Boolean>>()
        for (item in items) {
            repeat(maxOf(1, trace)) { i -> out += item to (i > 0) }
        }
        repeat(maxOf(0, blankRows) * cols + blankCols) { out += "" to false }
        return out
    }

    private fun drawGridCell(canvas: Canvas, x: Float, y: Float, s: Float, label: String, color: Number) {
        val type = when (label) {
            "田字格" -> "tian"
            "米字格" -> "mi"
            "回宫格" -> "huigong"
            "九宫格" -> "jiugong"
            "回田格" -> "huitian"
            "回米格" -> "huimi"
            "空白" -> "blank"
            else -> "tian"
        }
        if (type == "blank") return
        val stroke = strokePaint(color, 1f)
        canvas.drawRect(x, y, x + s, y + s, stroke)
        stroke.strokeWidth = 0.7f
        val m = s / 2f
        val inset = s * 0.24f
        when (type) {
            "tian" -> {
                dashed(canvas, x, y + m, x + s, y + m, stroke)
                dashed(canvas, x + m, y, x + m, y + s, stroke)
            }
            "mi" -> {
                canvas.drawLine(x, y, x + s, y + s, stroke)
                canvas.drawLine(x + s, y, x, y + s, stroke)
            }
            "huigong" -> canvas.drawRect(x + inset, y + inset, x + s - inset, y + s - inset, stroke)
            "jiugong" -> {
                canvas.drawLine(x, y + s / 3f, x + s, y + s / 3f, stroke)
                canvas.drawLine(x, y + s * 2f / 3f, x + s, y + s * 2f / 3f, stroke)
                canvas.drawLine(x + s / 3f, y, x + s / 3f, y + s, stroke)
                canvas.drawLine(x + s * 2f / 3f, y, x + s * 2f / 3f, y + s, stroke)
            }
            "huitian" -> {
                canvas.drawRect(x + inset, y + inset, x + s - inset, y + s - inset, stroke)
                dashed(canvas, x, y + m, x + s, y + m, stroke)
                dashed(canvas, x + m, y, x + m, y + s, stroke)
            }
            "huimi" -> {
                canvas.drawRect(x + inset, y + inset, x + s - inset, y + s - inset, stroke)
                canvas.drawLine(x, y, x + s, y + s, stroke)
                canvas.drawLine(x + s, y, x, y + s, stroke)
            }
        }
    }

    private fun drawLineRow(
        canvas: Canvas, x0: Float, x1: Float, y: Float, s: Float, label: String, color: Number,
    ) {
        val paint = strokePaint(color, 1f)
        when (label) {
            "四线格" -> {
                canvas.drawLine(x0, y, x1, y, paint)
                canvas.drawLine(x0, y + s * 0.45f, x1, y + s * 0.45f, paint)
                canvas.drawLine(x0, y + s * 0.7f, x1, y + s * 0.7f, paint)
                canvas.drawLine(x0, y + s, x1, y + s, paint)
            }
            "两线格" -> {
                canvas.drawLine(x0, y + s * 0.35f, x1, y + s * 0.35f, paint)
                canvas.drawLine(x0, y + s, x1, y + s, paint)
            }
            "单线格" -> canvas.drawLine(x0, y + s * 0.75f, x1, y + s * 0.75f, paint)
            else -> canvas.drawLine(x0, y + s, x1, y + s, paint)
        }
    }

    private fun drawStroke(canvas: Canvas, name: String, x: Float, y: Float, s: Float, color: Int) {
        val paint = strokePaint(color, s * 0.14f)
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        val cx = x + s / 2f
        val cy = y + s / 2f
        val o = s * 0.32f
        val path = Path()
        fun move(px: Float, py: Float) = path.moveTo(cx + px * o, cy + py * o)
        fun lineTo(px: Float, py: Float) = path.lineTo(cx + px * o, cy + py * o)
        fun quad(cpx: Float, cpy: Float, px: Float, py: Float) =
            path.quadTo(cx + cpx * o, cy + cpy * o, cx + px * o, cy + py * o)
        when (name) {
            "横" -> { move(-1f, 0f); lineTo(1f, 0f) }
            "竖" -> { move(0f, -1f); lineTo(0f, 1f) }
            "撇" -> { move(0.7f, -1f); lineTo(-0.7f, 1f) }
            "捺" -> { move(-0.7f, -0.8f); lineTo(0.7f, 1f) }
            "点" -> { move(0.2f, -0.7f); quad(0.8f, -0.3f, 0.6f, 0.2f) }
            "提" -> { move(-0.7f, 0.6f); lineTo(0.7f, -0.4f) }
            "横折" -> { move(-0.9f, -0.3f); lineTo(0.7f, -0.3f); lineTo(0.7f, 0.9f) }
            "横钩" -> { move(-0.9f, -0.3f); lineTo(0.7f, -0.3f); lineTo(0.2f, 0.2f) }
            "竖钩" -> { move(0f, -1f); lineTo(0f, 1f); lineTo(-0.5f, 0.5f) }
            "竖提" -> { move(0f, -1f); lineTo(0f, 1f); lineTo(0.6f, 0.2f) }
            "斜钩" -> { move(-0.4f, -1f); quad(0.3f, 0f, 0.4f, 1f); lineTo(-0.2f, 0.5f) }
            "卧钩" -> { move(-0.8f, 0.2f); quad(0f, 0.6f, 0.8f, 0.3f); lineTo(0.1f, 0.6f) }
            "弯钩" -> { move(0f, -1f); quad(0.5f, 0f, 0.3f, 1f); lineTo(-0.3f, 0.4f) }
            "竖弯" -> { move(0f, -1f); lineTo(0f, 0.4f); quad(0.5f, 1f, 1f, 1f) }
            "竖弯钩" -> { move(0f, -1f); lineTo(0f, 0.3f); quad(0.6f, 0.9f, 1f, 0.7f); lineTo(0.4f, 0.3f) }
            "横折钩" -> { move(-0.9f, -0.3f); lineTo(0.7f, -0.3f); lineTo(0.7f, 0.8f); lineTo(0.2f, 0.4f) }
            "撇折" -> { move(0.4f, -0.9f); lineTo(-0.6f, 0.2f); lineTo(0.7f, 0.2f) }
            "撇点" -> { move(0.5f, -0.9f); lineTo(-0.4f, 0.2f); quad(0.4f, 0.7f, -0.2f, 0.9f) }
        }
        canvas.drawPath(path, paint)
    }

    private fun drawPen(context: Context, canvas: Canvas, p: ResourceParams) {
        val cols = p.int("cols", 8).coerceIn(2, 20)
        val rows = p.int("rows", 8).coerceIn(2, 20)
        val patterns = p.list("penPatterns").ifEmpty { ResourceDefaults.PEN_PATTERNS.take(8) }
        val color = p.color("traceColor", 0xFFE78A8A)
        val availW = PAGE_W - MARGIN * 2
        val availH = PAGE_H - MARGIN * 2
        var top = MARGIN
        if (p.bool("showTitle") && p.str("title").isNotBlank()) {
            canvas.drawText(
                p.str("title"), PAGE_W / 2f, MARGIN + 22f,
                textPaint(0xFF222222, 26f, Typeface.DEFAULT_BOLD, Paint.Align.CENTER),
            )
            top += 46f
        }
        val rowH = (availH - (top - MARGIN)) / rows
        val cellW = availW / cols
        for (r in 0 until rows) {
            val item = patterns[r % patterns.size]
            val y = top + r * rowH
            for (c in 0 until cols) {
                val s = min(cellW, rowH)
                drawPenPattern(
                    canvas, item,
                    MARGIN + c * cellW + (cellW - s) / 2f,
                    y + (rowH - s) / 2f,
                    s, color,
                )
            }
        }
    }

    private fun drawPenPattern(canvas: Canvas, name: String, x: Float, y: Float, s: Float, color: Int) {
        val paint = strokePaint(color, maxOf(1.5f, s * 0.06f))
        paint.strokeCap = Paint.Cap.ROUND
        val cx = x + s / 2f
        val cy = y + s / 2f
        val o = s * 0.36f
        val path = Path()
        fun move(a: Float, b: Float) = path.moveTo(cx + a * o, cy + b * o)
        fun lineTo(a: Float, b: Float) = path.lineTo(cx + a * o, cy + b * o)
        fun quad(ca: Float, cb: Float, a: Float, b: Float) =
            path.quadTo(cx + ca * o, cy + cb * o, cx + a * o, cy + b * o)
        when (name) {
            "横线" -> { move(-1f, 0f); lineTo(1f, 0f) }
            "竖线" -> { move(0f, -1f); lineTo(0f, 1f) }
            "斜线" -> { move(-1f, 1f); lineTo(1f, -1f) }
            "折线" -> { move(-1f, 0.5f); lineTo(-0.3f, -0.5f); lineTo(0.3f, 0.5f); lineTo(1f, -0.5f) }
            "波浪线" -> { move(-1f, 0f); quad(-0.5f, -0.8f, 0f, 0f); quad(0.5f, 0.8f, 1f, 0f) }
            "弧线" -> { move(-0.9f, 0.6f); quad(0f, -1f, 0.9f, 0.6f) }
            "圆圈" -> path.addCircle(cx, cy, o * 0.85f, Path.Direction.CW)
            "螺旋" -> {
                path.moveTo(cx, cy)
                for (i in 0..6) {
                    val radius = o * 0.12f * i
                    if (radius > 0f) path.addCircle(cx, cy, radius, Path.Direction.CW)
                }
            }
            "8字" -> {
                path.addCircle(cx - o * 0.5f, cy - o * 0.3f, o * 0.3f, Path.Direction.CW)
                path.addCircle(cx + o * 0.5f, cy + o * 0.3f, o * 0.3f, Path.Direction.CW)
            }
            "方框" -> path.addRect(cx - o * 0.7f, cy - o * 0.7f, cx + o * 0.7f, cy + o * 0.7f, Path.Direction.CW)
            "三角形" -> { move(-0.8f, 0.8f); lineTo(0.8f, 0.8f); lineTo(0f, -0.8f); path.close() }
            "十字" -> {
                move(-1f, 0f); lineTo(1f, 0f)
                move(0f, -1f); lineTo(0f, 1f)
            }
        }
        canvas.drawPath(path, paint)
    }

    // ================= 口算 =================

    private data class Question(val a: Int, val b: Int, val op: Char, val answer: Int)

    private fun drawKousuan(context: Context, canvas: Canvas, p: ResourceParams) {
        val grade = p.int("grade", 2).coerceIn(1, 6)
        val ops = p.list("ops").ifEmpty { listOf("加法", "减法") }
        val count = p.int("count", 20).coerceIn(4, 40)
        val seed = p.int("seed", 1)
        val questions = generateQuestions(grade, ops, count, p.bool("negative"), seed)
        val title = p.str("title").ifBlank { "口算练习" }
        val sans = Typeface.SANS_SERIF
        canvas.drawText(title, PAGE_W / 2f, 100f, textPaint(0xFF222222, 32f, Typeface.create(sans, Typeface.BOLD), Paint.Align.CENTER))
        if (p.bool("meta", true)) {
            val paint = textPaint(0xFF444444, 18f, sans, Paint.Align.LEFT)
            canvas.drawText("姓名：____________", MARGIN, 150f, paint)
            canvas.drawText("日期：________", PAGE_W / 2f - 60f, 150f, paint)
            canvas.drawText("得分：______", PAGE_W - MARGIN - 160f, 150f, paint)
        }
        // 横版一页更宽，题目分 3 列；竖版保持 2 列。
        val qCols = if (PAGE_W > PAGE_H) 3 else 2
        val perCol = (count + qCols - 1) / qCols
        val top = 205f
        val rowH = min(54f, (PAGE_H - top - 220f) / perCol).coerceAtLeast(22f)
        val colW = (PAGE_W - MARGIN * 2) / qCols
        val qPaint = textPaint(0xFF222222, 22f, sans, Paint.Align.LEFT)
        val ansPaint = textPaint(0xFF9AA0A8, 20f, sans, Paint.Align.LEFT)
        questions.forEachIndexed { i, q ->
            val col = i / perCol
            val row = i % perCol
            val x = MARGIN + col * colW
            val y = top + row * rowH
            val text = if (p.bool("showAnswer")) {
                "${q.a} ${q.op} ${q.b} = ${q.answer}"
            } else {
                "${q.a} ${q.op} ${q.b} = ____"
            }
            canvas.drawText(text, x, y, if (p.bool("showAnswer")) ansPaint else qPaint)
        }
        if (p.bool("answerZone", true)) {
            val y0 = PAGE_H - 170f
            canvas.drawLine(MARGIN, y0 - 18f, PAGE_W - MARGIN, y0 - 18f, strokePaint(0xFFB8C2CC, 1f))
            canvas.drawText("参考答案", MARGIN, y0 + 4f, textPaint(0xFF666666, 15f, sans, Paint.Align.LEFT))
            val line = questions.mapIndexed { i, q -> "${i + 1}.${q.answer}" }.chunked(8).joinToString("   ")
            val paint = textPaint(0xFF666666, 13f, sans, Paint.Align.LEFT)
            var y = y0 + 28f
            line.chunked(110).forEach { part ->
                canvas.drawText(part, MARGIN, y, paint)
                y += 19f
            }
        }
    }

    private fun generateQuestions(
        grade: Int, ops: List<String>, count: Int, negative: Boolean, seed: Int,
    ): List<Question> {
        val random = Random(seed)
        val pool = ops.mapNotNull {
            when (it) {
                "加法" -> '+'
                "减法" -> '-'
                "乘法" -> '*'
                "除法" -> '/'
                else -> null
            }
        }.ifEmpty { listOf('+', '-') }
        val limit = when (grade) {
            1 -> 20
            2 -> 100
            3 -> 1000
            4 -> 10000
            else -> 100000
        }
        return List(count) {
            val op = pool[random.nextInt(pool.size)]
            when (op) {
                '+' -> {
                    val a = random.nextInt(limit)
                    val b = random.nextInt(limit)
                    Question(a, b, '+', a + b)
                }
                '-' -> {
                    var a = random.nextInt(limit)
                    var b = random.nextInt(limit)
                    if (!negative && a < b) { val t = a; a = b; b = t }
                    Question(a, b, '-', a - b)
                }
                '*' -> {
                    val cap = when (grade) {
                        1, 2 -> 10
                        3 -> 20
                        4 -> 50
                        else -> 99
                    }
                    val a = random.nextInt(2, cap)
                    val b = random.nextInt(2, cap)
                    Question(a, b, '*', a * b)
                }
                else -> {
                    val cap = when (grade) {
                        1, 2 -> 9
                        3 -> 20
                        4 -> 50
                        else -> 99
                    }
                    val b = random.nextInt(2, cap)
                    val ans = random.nextInt(2, cap)
                    Question(b * ans, b, '/', ans)
                }
            }
        }
    }

    // ================= 涂色 / 曼陀罗 =================

    private fun drawColoring(context: Context, canvas: Canvas, p: ResourceParams, extras: RenderExtras) {
        val page = p.str("page", "蝴蝶")
        canvas.drawText(
            "在线涂色 · $page", PAGE_W / 2f, 96f,
            textPaint(0xFF222222, 28f, Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD), Paint.Align.CENTER),
        )
        canvas.drawText(
            "选择颜色后点击图案区域填色", PAGE_W / 2f, 132f,
            textPaint(0xFF888888, 15f, Typeface.SANS_SERIF, Paint.Align.CENTER),
        )
        val regions = coloringRegions(page, artBox()[0], artBox()[1], artBox()[2])
        drawRegions(canvas, regions, extras.fills)
    }

    private fun drawMandala(context: Context, canvas: Canvas, p: ResourceParams, extras: RenderExtras) {
        canvas.drawText(
            "曼陀罗涂色", PAGE_W / 2f, 96f,
            textPaint(0xFF222222, 28f, Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD), Paint.Align.CENTER),
        )
        canvas.drawText(
            "${p.int("fold", 8)} 瓣 · ${p.int("rings", 3)} 层", PAGE_W / 2f, 132f,
            textPaint(0xFF888888, 15f, Typeface.SANS_SERIF, Paint.Align.CENTER),
        )
        val regions = mandalaRegions(p, artBox()[0], artBox()[1], artBox()[2])
        drawRegions(canvas, regions, extras.fills)
    }

    private fun drawRegions(canvas: Canvas, regions: List<Region>, fills: Map<String, Int>) {
        val stroke = strokePaint(0xFF3A3F46, 2.4f)
        stroke.strokeJoin = Paint.Join.ROUND
        for (r in regions) {
            val fill = fills[r.id]
            if (fill != null) {
                canvas.drawPath(r.path, fillPaint(fill))
            } else {
                canvas.drawPath(r.path, fillPaint(Color.WHITE))
            }
            canvas.drawPath(r.path, stroke)
        }
    }

    private fun coloringRegions(page: String, left: Float, top: Float, size: Float): List<Region> {
        val out = ArrayList<Region>()
        fun pt(x: Float, y: Float) = x * size + left to y * size + top
        fun polygon(id: String, vararg xs: Float) {
            val path = Path()
            var i = 0
            while (i < xs.size) {
                val (px, py) = pt(xs[i], xs[i + 1])
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                i += 2
            }
            path.close()
            out += Region(id, path)
        }
        fun oval(id: String, cx: Float, cy: Float, rx: Float, ry: Float) {
            val (x, y) = pt(cx, cy)
            out += Region(
                id,
                Path().apply { addOval(RectF(x - rx * size, y - ry * size, x + rx * size, y + ry * size), Path.Direction.CW) },
            )
        }
        fun rect(id: String, x0: Float, y0: Float, x1: Float, y1: Float) {
            val (a, b) = pt(x0, y0)
            val (c, d) = pt(x1, y1)
            out += Region(id, Path().apply { addRect(a, b, c, d, Path.Direction.CW) })
        }
        fun roundRect(id: String, x0: Float, y0: Float, x1: Float, y1: Float, r: Float) {
            val (a, b) = pt(x0, y0)
            val (c, d) = pt(x1, y1)
            out += Region(id, Path().apply { addRoundRect(RectF(a, b, c, d), r * size, r * size, Path.Direction.CW) })
        }
        when (page) {
            "蝴蝶" -> {
                polygon("lw1", 0.46f, 0.47f, 0.12f, 0.16f, 0.08f, 0.50f, 0.46f, 0.53f)
                polygon("lw2", 0.46f, 0.53f, 0.10f, 0.55f, 0.16f, 0.82f, 0.46f, 0.63f)
                polygon("rw1", 0.54f, 0.47f, 0.88f, 0.16f, 0.92f, 0.50f, 0.54f, 0.53f)
                polygon("rw2", 0.54f, 0.53f, 0.90f, 0.55f, 0.84f, 0.82f, 0.54f, 0.63f)
                oval("body", 0.50f, 0.52f, 0.035f, 0.24f)
                oval("spot1", 0.26f, 0.35f, 0.05f, 0.05f)
                oval("spot2", 0.74f, 0.35f, 0.05f, 0.05f)
                oval("spot3", 0.28f, 0.68f, 0.04f, 0.04f)
                oval("spot4", 0.72f, 0.68f, 0.04f, 0.04f)
            }
            "小鱼" -> {
                oval("body", 0.46f, 0.50f, 0.28f, 0.20f)
                polygon("tail", 0.74f, 0.50f, 0.92f, 0.36f, 0.92f, 0.64f)
                polygon("fin", 0.42f, 0.42f, 0.56f, 0.26f, 0.60f, 0.44f)
                oval("eye", 0.30f, 0.44f, 0.025f, 0.025f)
                oval("bubble1", 0.14f, 0.28f, 0.03f, 0.03f)
                oval("bubble2", 0.08f, 0.40f, 0.02f, 0.02f)
            }
            "花朵" -> {
                for (i in 0 until 6) {
                    val a = Math.PI * 2 * i / 6
                    oval("petal$i", 0.50f + 0.20f * cos(a).toFloat(), 0.40f + 0.20f * sin(a).toFloat(), 0.15f, 0.15f)
                }
                oval("center", 0.50f, 0.40f, 0.11f, 0.11f)
                rect("stem", 0.485f, 0.50f, 0.515f, 0.86f)
                polygon("leaf1", 0.49f, 0.62f, 0.28f, 0.56f, 0.30f, 0.72f)
                polygon("leaf2", 0.51f, 0.70f, 0.72f, 0.64f, 0.70f, 0.80f)
            }
            "房子" -> {
                rect("body", 0.20f, 0.42f, 0.80f, 0.88f)
                polygon("roof", 0.14f, 0.44f, 0.50f, 0.14f, 0.86f, 0.44f)
                rect("door", 0.43f, 0.62f, 0.57f, 0.88f)
                rect("win1", 0.27f, 0.52f, 0.37f, 0.62f)
                rect("win2", 0.63f, 0.52f, 0.73f, 0.62f)
            }
            "汽车" -> {
                roundRect("body", 0.12f, 0.55f, 0.88f, 0.78f, 0.08f)
                polygon("roof", 0.26f, 0.56f, 0.38f, 0.36f, 0.64f, 0.36f, 0.76f, 0.56f)
                oval("wheel1", 0.28f, 0.78f, 0.09f, 0.09f)
                oval("wheel2", 0.72f, 0.78f, 0.09f, 0.09f)
                rect("win1", 0.40f, 0.42f, 0.49f, 0.54f)
                rect("win2", 0.52f, 0.42f, 0.62f, 0.54f)
            }
            "火箭" -> {
                polygon(
                    "body", 0.50f, 0.12f, 0.62f, 0.36f, 0.62f, 0.72f,
                    0.38f, 0.72f, 0.38f, 0.36f,
                )
                polygon("finL", 0.38f, 0.56f, 0.24f, 0.80f, 0.38f, 0.76f)
                polygon("finR", 0.62f, 0.56f, 0.76f, 0.80f, 0.62f, 0.76f)
                oval("window", 0.50f, 0.38f, 0.07f, 0.07f)
                polygon("flame", 0.42f, 0.74f, 0.50f, 0.92f, 0.58f, 0.74f)
            }
        }
        return out
    }

    private fun mandalaRegions(p: ResourceParams, left: Float, top: Float, size: Float): List<Region> {
        val fold = p.int("fold", 8).coerceIn(3, 24)
        val rings = p.int("rings", 3).coerceIn(1, 6)
        val rotation = (p.int("seed", 1) % 32) * (Math.PI / 16)
        val cx = left + size / 2f
        val cy = top + size / 2f
        val base = size * 0.09f
        val out = ArrayList<Region>()
        out += Region("m-center", Path().apply { addCircle(cx, cy, base * 0.8f, Path.Direction.CW) })
        for (ring in 0 until rings) {
            val r0 = base * (1f + ring * 1.15f)
            val r1 = r0 + base * 0.95f
            for (i in 0 until fold) {
                val a0 = Math.PI * 2 * i / fold + rotation
                val a1 = Math.PI * 2 * (i + 1) / fold + rotation
                val path = Path()
                path.moveTo(cx + r0 * cos(a0).toFloat(), cy + r0 * sin(a0).toFloat())
                path.lineTo(cx + r1 * cos(a0).toFloat(), cy + r1 * sin(a0).toFloat())
                path.arcTo(
                    RectF(cx - r1, cy - r1, cx + r1, cy + r1),
                    Math.toDegrees(a0).toFloat(), Math.toDegrees(a1 - a0).toFloat(), false,
                )
                path.lineTo(cx + r0 * cos(a1).toFloat(), cy + r0 * sin(a1).toFloat())
                path.arcTo(
                    RectF(cx - r0, cy - r0, cx + r0, cy + r0),
                    Math.toDegrees(a1).toFloat(), -Math.toDegrees(a1 - a0).toFloat(), false,
                )
                path.close()
                out += Region("m-$ring-$i", path)
            }
        }
        return out
    }

    // ================= 描红 =================

    private fun drawTrace(context: Context, canvas: Canvas, p: ResourceParams) {
        val content = p.str("content", "ABC abc 123")
        val typeface = ResourceFonts.of(context, ResourceFonts.keyOf(p.str("font", "Shadows")))
        val rows = 12
        val top = 110f
        val rowH = (PAGE_H - top - 80f) / rows
        for (r in 0 until rows) {
            val y = top + r * rowH
            drawLineRow(canvas, MARGIN, PAGE_W - MARGIN, y, rowH, "四线格", 0xFF9FB2C8)
            val text = content
            val paint = textPaint(if (r == 0) 0xFF444444 else 0xFFC9CED6, 1f, typeface, Paint.Align.CENTER)
            var size = min(rowH * 0.62f, 40f)
            paint.textSize = size
            val maxW = PAGE_W - MARGIN * 2 - 20f
            val measured = paint.measureText(text)
            if (measured > maxW) {
                size = size * maxW / measured
                paint.textSize = size
            }
            drawTextSafe(canvas, text, PAGE_W / 2f, y + rowH * 0.7f, paint)
        }
    }

    // ================= 单词搜索 =================

    private fun drawWordSearch(context: Context, canvas: Canvas, p: ResourceParams) {
        val n = p.int("size", 10).coerceIn(4, 20)
        val words = p.str("words").uppercase().split(Regex("\\s+"))
            .map { it.filter { c -> c in 'A'..'Z' } }.filter { it.length in 2..n }.distinct()
        val random = Random(p.int("seed", 1))
        val grid = Array(n) { CharArray(n) { ' ' } }
        val dirs = listOf(
            0 to 1, 1 to 0, 1 to 1, 1 to -1, 0 to -1, -1 to 0, -1 to -1, -1 to 1,
        )
        for (word in words) {
            var placed = false
            repeat(80) {
                if (placed) return@repeat
                val dir = dirs[random.nextInt(dirs.size)]
                val r0 = random.nextInt(n)
                val c0 = random.nextInt(n)
                val endR = r0 + dir.first * (word.length - 1)
                val endC = c0 + dir.second * (word.length - 1)
                if (endR !in 0 until n || endC !in 0 until n) return@repeat
                var ok = true
                for (i in word.indices) {
                    val ch = grid[r0 + dir.first * i][c0 + dir.second * i]
                    if (ch != ' ' && ch != word[i]) { ok = false; break }
                }
                if (!ok) return@repeat
                for (i in word.indices) grid[r0 + dir.first * i][c0 + dir.second * i] = word[i]
                placed = true
            }
        }
        val letters = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
        for (r in 0 until n) for (c in 0 until n) {
            if (grid[r][c] == ' ') grid[r][c] = letters[random.nextInt(26)]
        }
        // 网格按可用区域自适应，横版时以高度为准缩小，保证单词列表也放得下。
        val gridSize = min(620f, min(PAGE_W - MARGIN * 2, PAGE_H - 270f)).coerceAtLeast(200f)
        val cell = gridSize / n
        val left = (PAGE_W - gridSize) / 2f
        val top = 150f
        canvas.drawText(
            "单词搜索", PAGE_W / 2f, 90f,
            textPaint(0xFF222222, 30f, Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD), Paint.Align.CENTER),
        )
        val linePaint = strokePaint(0xFF8A99A9, 1f)
        for (i in 0..n) {
            canvas.drawLine(left, top + i * cell, left + gridSize, top + i * cell, linePaint)
            canvas.drawLine(left + i * cell, top, left + i * cell, top + gridSize, linePaint)
        }
        val letterPaint = textPaint(0xFF222222, cell * 0.52f, Typeface.MONOSPACE, Paint.Align.CENTER)
        for (r in 0 until n) for (c in 0 until n) {
            canvas.drawText(
                grid[r][c].toString(),
                left + c * cell + cell / 2f,
                top + r * cell + cell * 0.68f,
                letterPaint,
            )
        }
        val wordPaint = textPaint(0xFF333333, 18f, Typeface.SANS_SERIF, Paint.Align.LEFT)
        var y = top + gridSize + 50f
        words.chunked(3).forEach { group ->
            canvas.drawText(group.joinToString("    "), MARGIN, y, wordPaint)
            y += 28f
        }
    }

    // ================= 数独 =================

    private data class SudokuBoard(val puzzle: Array<IntArray>, val solution: Array<IntArray>)

    private val sudokuCache = android.util.LruCache<String, SudokuBoard>(8)

    private fun drawSudoku(context: Context, canvas: Canvas, p: ResourceParams) {
        val difficulty = p.str("difficulty", "简单")
        val blanks = when (difficulty) {
            "中等" -> 48
            "困难" -> 54
            else -> 40
        }
        val seed = p.int("seed", 1)
        val key = "$difficulty-$seed"
        val generated = sudokuCache.get(key) ?: run {
            val random = Random(seed)
            val solution = Array(9) { IntArray(9) }
            fillSudoku(solution, random)
            val puzzle = Array(9) { solution[it].copyOf() }
            var removed = 0
            val cells = (0 until 81).shuffled(random)
            for (idx in cells) {
                if (removed >= blanks) break
                val r = idx / 9
                val c = idx % 9
                val old = puzzle[r][c]
                if (old == 0) continue
                puzzle[r][c] = 0
                removed++
            }
            SudokuBoard(puzzle, solution).also { sudokuCache.put(key, it) }
        }
        val solution = generated.solution
        val puzzle = generated.puzzle
        val board = if (p.bool("solution")) solution else puzzle
        canvas.drawText(
            "数独 · $difficulty", PAGE_W / 2f, 92f,
            textPaint(0xFF222222, 30f, Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD), Paint.Align.CENTER),
        )
        val size = min(640f, min(PAGE_W - MARGIN * 2, PAGE_H - 260f)).coerceAtLeast(240f)
        val cell = size / 9f
        val left = (PAGE_W - size) / 2f
        val top = 170f
        canvas.drawRect(left, top, left + size, top + size, strokePaint(0xFF24272B, 2.4f))
        val thin = strokePaint(0xFFB8C2CC, 0.8f)
        val thick = strokePaint(0xFF24272B, 2f)
        for (i in 1..8) {
            val paint = if (i % 3 == 0) thick else thin
            canvas.drawLine(left + i * cell, top, left + i * cell, top + size, paint)
            canvas.drawLine(left, top + i * cell, left + size, top + i * cell, paint)
        }
        val number = textPaint(0xFF24272B, cell * 0.56f, Typeface.SANS_SERIF, Paint.Align.CENTER)
        val given = textPaint(0xFF24272B, cell * 0.56f, Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD), Paint.Align.CENTER)
        for (r in 0 until 9) for (c in 0 until 9) {
            val v = board[r][c]
            if (v == 0) continue
            canvas.drawText(
                v.toString(),
                left + c * cell + cell / 2f,
                top + r * cell + cell * 0.7f,
                if (!p.bool("solution") && puzzle[r][c] != 0) given else number,
            )
        }
    }

    private fun fillSudoku(board: Array<IntArray>, random: Random): Boolean {
        for (r in 0 until 9) for (c in 0 until 9) {
            if (board[r][c] != 0) continue
            val nums = (1..9).shuffled(random)
            for (n in nums) {
                if (validSudoku(board, r, c, n)) {
                    board[r][c] = n
                    if (fillSudoku(board, random)) return true
                    board[r][c] = 0
                }
            }
            return false
        }
        return true
    }

    private fun validSudoku(board: Array<IntArray>, r: Int, c: Int, n: Int): Boolean {
        for (i in 0 until 9) {
            if (board[r][i] == n || board[i][c] == n) return false
        }
        val br = r / 3 * 3
        val bc = c / 3 * 3
        for (i in br until br + 3) for (j in bc until bc + 3) {
            if (board[i][j] == n) return false
        }
        return true
    }

    // ================= 迷宫 =================

    private data class MazeCell(var n: Boolean = true, var e: Boolean = true, var s: Boolean = true, var w: Boolean = true, var v: Boolean = false)

    private fun drawMaze(context: Context, canvas: Canvas, p: ResourceParams) {
        val cols = p.int("cols", 15).coerceIn(5, 30)
        val rows = p.int("rows", 12).coerceIn(5, 30)
        val random = Random(p.int("seed", 1))
        val cells = Array(rows) { Array(cols) { MazeCell() } }
        val stack = ArrayDeque<Pair<Int, Int>>()
        stack.addLast(0 to 0)
        cells[0][0].v = true
        while (stack.isNotEmpty()) {
            val (x, y) = stack.last()
            val options = ArrayList<Triple<Int, Int, Char>>()
            if (y > 0 && !cells[y - 1][x].v) options += Triple(0, -1, 'n')
            if (x < cols - 1 && !cells[y][x + 1].v) options += Triple(1, 0, 'e')
            if (y < rows - 1 && !cells[y + 1][x].v) options += Triple(0, 1, 's')
            if (x > 0 && !cells[y][x - 1].v) options += Triple(-1, 0, 'w')
            if (options.isEmpty()) { stack.removeLast(); continue }
            val (dx, dy, dir) = options[random.nextInt(options.size)]
            when (dir) {
                'n' -> { cells[y][x].n = false; cells[y - 1][x].s = false }
                'e' -> { cells[y][x].e = false; cells[y][x + 1].w = false }
                's' -> { cells[y][x].s = false; cells[y + 1][x].n = false }
                'w' -> { cells[y][x].w = false; cells[y][x - 1].e = false }
            }
            cells[y + dy][x + dx].v = true
            stack.addLast(x + dx to y + dy)
        }
        // 迷宫尺寸同时受页宽与页高约束，横版时不会顶出页面。
        var gridW = min(700f, PAGE_W - 120f)
        var gridH = gridW / cols * rows
        val maxH = PAGE_H - 220f
        if (gridH > maxH) {
            gridW *= maxH / gridH
            gridH = maxH
        }
        val left = (PAGE_W - gridW) / 2f
        val top = (PAGE_H - gridH) / 2f + 30f
        val cw = gridW / cols
        val ch = gridH / rows
        canvas.drawText(
            "迷宫", PAGE_W / 2f, top - 50f,
            textPaint(0xFF222222, 30f, Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD), Paint.Align.CENTER),
        )
        val wall = strokePaint(0xFF24272B, 2f)
        for (y in 0 until rows) for (x in 0 until cols) {
            val cx = left + x * cw
            val cy = top + y * ch
            val cell = cells[y][x]
            if (cell.n) canvas.drawLine(cx, cy, cx + cw, cy, wall)
            if (cell.s) canvas.drawLine(cx, cy + ch, cx + cw, cy + ch, wall)
            if (cell.w) canvas.drawLine(cx, cy, cx, cy + ch, wall)
            if (cell.e) canvas.drawLine(cx + cw, cy, cx + cw, cy + ch, wall)
        }
        val entry = strokePaint(0xFF2E7D32, 4f)
        canvas.drawLine(left + cw / 2f, top, left + cw / 2f, top + ch, entry)
        val exit = strokePaint(0xFFD0342C, 4f)
        canvas.drawLine(left + gridW - cw / 2f, top + gridH - ch, left + gridW - cw / 2f, top + gridH, exit)
    }

    // ================= 方格纸 =================

    private fun drawGridPaper(context: Context, canvas: Canvas, p: ResourceParams) {
        val type = p.str("type", "方格")
        val gap = p.int("spacing", 24).coerceIn(10, 60).toFloat()
        val left = 40f
        val top = 80f
        val right = PAGE_W - 40f
        val bottom = PAGE_H - 60f
        val paint = strokePaint(0xFFB9C6D4, 0.8f)
        canvas.drawText(
            type, PAGE_W / 2f, 52f,
            textPaint(0xFF333333, 18f, Typeface.SANS_SERIF, Paint.Align.CENTER),
        )
        when (type) {
            "方格" -> grid(canvas, left, top, right, bottom, gap, gap, paint)
            "小方格" -> grid(canvas, left, top, right, bottom, gap / 2f, gap / 2f, paint)
            "横线" -> {
                var y = top
                while (y <= bottom) { canvas.drawLine(left, y, right, y, paint); y += gap }
            }
            "竖线" -> {
                var x = left
                while (x <= right) { canvas.drawLine(x, top, x, bottom, paint); x += gap }
            }
            "点阵" -> {
                val dot = fillPaint(0xFF8A99A9)
                var y = top
                while (y <= bottom) {
                    var x = left
                    while (x <= right) { canvas.drawCircle(x, y, 1.4f, dot); x += gap }
                    y += gap
                }
            }
            "田字格", "米字格" -> {
                val cell = gap * 3
                var y = top
                while (y + cell <= bottom + 1) {
                    var x = left
                    while (x + cell <= right + 1) {
                        drawGridCell(canvas, x, y, cell, type, 0xFFB9C6D4)
                        x += cell
                    }
                    y += cell
                }
            }
            "四线格" -> {
                var y = top
                while (y + gap * 2 <= bottom) {
                    for (i in 0..3) canvas.drawLine(left, y + i * gap * 0.6f, right, y + i * gap * 0.6f, paint)
                    y += gap * 3.2f
                }
            }
            "五线谱" -> {
                var y = top
                while (y + gap * 2 <= bottom) {
                    for (i in 0..4) canvas.drawLine(left, y + i * gap * 0.5f, right, y + i * gap * 0.5f, paint)
                    y += gap * 3.2f
                }
            }
            "坐标纸" -> {
                var i = 0
                var x = left
                while (x <= right) {
                    canvas.drawLine(x, top, x, bottom, if (i % 5 == 0) strokePaint(0xFF8A99A9, 1.2f) else paint)
                    x += gap; i++
                }
                i = 0
                var y = top
                while (y <= bottom) {
                    canvas.drawLine(left, y, right, y, if (i % 5 == 0) strokePaint(0xFF8A99A9, 1.2f) else paint)
                    y += gap; i++
                }
            }
            "三角" -> {
                var y = top
                while (y <= bottom) {
                    canvas.drawLine(left, y, right, y, paint)
                    var x = left
                    while (x <= right) {
                        canvas.drawLine(x, y, x + gap, y - gap, paint)
                        x += gap
                    }
                    y += gap
                }
            }
            "菱形" -> {
                var y = top
                while (y <= bottom) {
                    var x = left
                    while (x <= right) {
                        canvas.drawLine(x, y, x + gap, y + gap, paint)
                        canvas.drawLine(x + gap, y, x, y + gap, paint)
                        x += gap
                    }
                    y += gap
                }
            }
            "砖纹" -> {
                var row = 0
                var y = top
                while (y <= bottom) {
                    canvas.drawLine(left, y, right, y, paint)
                    val offset = if (row % 2 == 0) 0f else gap * 1.5f
                    var x = left + offset
                    while (x <= right) { canvas.drawLine(x, y, x, y + gap * 1.5f, paint); x += gap * 3f }
                    y += gap * 1.5f; row++
                }
            }
            "波浪" -> {
                var y = top
                while (y <= bottom) {
                    val path = Path()
                    path.moveTo(left, y)
                    var x = left
                    while (x <= right) {
                        path.quadTo(x + gap / 2f, y - gap / 2f, x + gap, y)
                        x += gap
                    }
                    canvas.drawPath(path, paint)
                    y += gap
                }
            }
            else -> {
                var y = top
                while (y <= bottom) {
                    var x = left
                    while (x <= right) {
                        canvas.drawLine(x - 5f, y, x + 5f, y, paint)
                        canvas.drawLine(x, y - 5f, x, y + 5f, paint)
                        x += gap
                    }
                    y += gap
                }
            }
        }
    }

    private fun grid(
        canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float,
        dx: Float, dy: Float, paint: Paint,
    ) {
        var x = left
        while (x <= right) { canvas.drawLine(x, top, x, bottom, paint); x += dx }
        var y = top
        while (y <= bottom) { canvas.drawLine(left, y, right, y, paint); y += dy }
    }

    // ================= 日历 =================

    private fun drawCalendar(context: Context, canvas: Canvas, p: ResourceParams) {
        val year = p.int("year", 2026).coerceIn(1900, 2100)
        val month = p.str("month", "12月").replace("月", "").toIntOrNull()?.coerceIn(1, 12) ?: 12
        canvas.drawText(
            "$year 年 $month 月", PAGE_W / 2f, 120f,
            textPaint(0xFF222222, 40f, Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD), Paint.Align.CENTER),
        )
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val firstDay = cal.get(Calendar.DAY_OF_WEEK) - 1
        val days = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val left = 70f
        val top = 210f
        val cellW = (PAGE_W - left * 2) / 7f
        val cellH = 72f
        val week = listOf("日", "一", "二", "三", "四", "五", "六")
        val head = textPaint(0xFF555555, 20f, Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD), Paint.Align.CENTER)
        week.forEachIndexed { i, s ->
            canvas.drawText(s, left + i * cellW + cellW / 2f, top, head)
        }
        val line = strokePaint(0xFFD5DDE5, 1f)
        val num = textPaint(0xFF333333, 20f, Typeface.SANS_SERIF, Paint.Align.CENTER)
        val weekend = textPaint(0xFFD0342C, 20f, Typeface.SANS_SERIF, Paint.Align.CENTER)
        var day = 1
        for (row in 0 until 6) {
            for (col in 0 until 7) {
                val x = left + col * cellW
                val y = top + 20f + row * cellH
                canvas.drawRect(x, y, x + cellW, y + cellH, line)
                if (row == 0 && col < firstDay) continue
                if (day > days) continue
                canvas.drawText(
                    day.toString(), x + cellW / 2f, y + cellH * 0.66f,
                    if (col == 0 || col == 6) weekend else num,
                )
                day++
            }
        }
    }

    // ================= 文字效果 =================

    private fun drawTextFx(context: Context, canvas: Canvas, p: ResourceParams) {
        val text = p.str("content", "你好").ifBlank { "你好" }
        val size = p.int("size", 90).coerceIn(30, 200).toFloat()
        val fx = p.str("fx", "气泡字")
        val typeface = ResourceFonts.of(context, "brush")
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textAlign = Paint.Align.CENTER
            textSize = size
        }
        var ts = size
        val maxW = PAGE_W - MARGIN * 2
        while (paint.measureText(text) > maxW && ts > 20f) {
            ts -= 4f
            paint.textSize = ts
        }
        val x = PAGE_W / 2f
        val y = PAGE_H / 2f + ts * 0.35f
        when (fx) {
            "气泡字" -> {
                paint.style = Paint.Style.FILL
                paint.color = 0xFFF1C40F.toInt()
                canvas.drawText(text, x + 6f, y + 6f, paint)
                paint.color = Color.WHITE
                canvas.drawText(text, x, y, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 8f
                paint.color = 0xFF222222.toInt()
                canvas.drawText(text, x, y, paint)
            }
            "3D立体" -> {
                paint.style = Paint.Style.FILL
                paint.color = 0xFF1F3A93.toInt()
                for (i in 10 downTo 1) canvas.drawText(text, x + i * 2f, y + i * 2f, paint)
                paint.color = 0xFF4A90E2.toInt()
                canvas.drawText(text, x, y, paint)
            }
            "霓虹光" -> {
                paint.style = Paint.Style.STROKE
                paint.strokeCap = Paint.Cap.ROUND
                paint.strokeJoin = Paint.Join.ROUND
                val layers = listOf(0x332F80ED, 0x554A90E2, 0x777ED6FF)
                layers.forEachIndexed { i, c ->
                    paint.color = c
                    paint.strokeWidth = 34f - i * 10f
                    canvas.drawText(text, x, y, paint)
                }
                paint.style = Paint.Style.FILL
                paint.color = Color.WHITE
                canvas.drawText(text, x, y, paint)
            }
            "空心字" -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 7f
                paint.color = 0xFF4A90E2.toInt()
                canvas.drawText(text, x, y, paint)
            }
            "渐变字" -> {
                paint.style = Paint.Style.FILL
                val left = x - paint.measureText(text) / 2f
                paint.shader = LinearGradient(
                    left, y - ts, left + paint.measureText(text), y,
                    intArrayOf(0xFFE24E4E.toInt(), 0xFFF5A623.toInt(), 0xFF4A90E2.toInt(), 0xFF8E5BD9.toInt()),
                    null, Shader.TileMode.CLAMP,
                )
                canvas.drawText(text, x, y, paint)
                paint.shader = null
            }
            else -> {
                paint.style = Paint.Style.FILL
                paint.color = 0x33000000
                canvas.drawText(text, x + 5f, y + 5f, paint)
                paint.color = 0xFF8E5BD9.toInt()
                canvas.drawText(text, x, y, paint)
            }
        }
    }

    // ================= 照片线稿 =================

    private fun drawPhoto(context: Context, canvas: Canvas, p: ResourceParams, extras: RenderExtras) {
        // 未选照片时的空状态由页面 UI 负责展示，这里只画已生成的线稿。
        val bitmap = extras.photo ?: return
        val maxW = PAGE_W - MARGIN * 2
        val maxH = PAGE_H - MARGIN * 2
        val scale = min(maxW / bitmap.width, maxH / bitmap.height)
        val w = bitmap.width * scale
        val h = bitmap.height * scale
        val left = (PAGE_W - w) / 2f
        val top = (PAGE_H - h) / 2f
        canvas.drawBitmap(bitmap, null, RectF(left, top, left + w, top + h), Paint(Paint.FILTER_BITMAP_FLAG))
    }

    // ================= 工具 =================

    private fun textPaint(color: Number, size: Float, typeface: Typeface, align: Paint.Align): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color.toInt()
            textSize = size
            this.typeface = typeface
            textAlign = align
        }

    /** 系统中文字体：随包字体缺字时用于补绘。 */
    private val FALLBACK_TYPEFACE: Typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)

    /**
     * 居中对齐绘制文本，并对缺失字形做逐字回退。
     * 随包字体（如 Klee One 楷体只含日文字形、拉丁手写体只含字母）缺少常用简体字，
     * 直接绘制会显示为方框；此时该字改用系统中文字体补绘。
     */
    private fun drawTextSafe(canvas: Canvas, text: String, centerX: Float, baseline: Float, paint: Paint) {
        if (text.isEmpty()) return
        if (paint.hasGlyph(text)) {
            canvas.drawText(text, centerX, baseline, paint)
            return
        }
        val primary = Paint(paint).apply { textAlign = Paint.Align.LEFT }
        val fallback = Paint(paint).apply {
            typeface = FALLBACK_TYPEFACE
            textAlign = Paint.Align.LEFT
        }
        val widths = FloatArray(text.length)
        var total = 0f
        for (i in text.indices) {
            val ch = text[i].toString()
            val p = if (paint.hasGlyph(ch)) primary else fallback
            widths[i] = p.measureText(ch)
            total += widths[i]
        }
        var cursor = centerX - total / 2f
        for (i in text.indices) {
            val ch = text[i].toString()
            val p = if (paint.hasGlyph(ch)) primary else fallback
            canvas.drawText(ch, cursor, baseline, p)
            cursor += widths[i]
        }
    }

    private fun fillPaint(color: Number): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            this.color = color.toInt()
        }

    private fun strokePaint(color: Number, width: Float): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            this.color = color.toInt()
            strokeWidth = width
        }

    private fun dashed(canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, paint: Paint) {
        val old = paint.pathEffect
        paint.pathEffect = DashPathEffect(floatArrayOf(6f, 4f), 0f)
        canvas.drawLine(x1, y1, x2, y2, paint)
        paint.pathEffect = old
    }

    private val PINYIN = mapOf(
        "一" to "yī", "二" to "èr", "三" to "sān", "四" to "sì", "五" to "wǔ", "六" to "liù",
        "七" to "qī", "八" to "bā", "九" to "jiǔ", "十" to "shí", "天" to "tiān", "地" to "dì",
        "人" to "rén", "你" to "nǐ", "我" to "wǒ", "他" to "tā", "口" to "kǒu", "手" to "shǒu",
        "足" to "zú", "耳" to "ěr", "上" to "shàng", "中" to "zhōng", "下" to "xià", "大" to "dà",
        "小" to "xiǎo", "多" to "duō", "少" to "shǎo", "左" to "zuǒ", "右" to "yòu", "日" to "rì",
        "月" to "yuè", "水" to "shuǐ", "火" to "huǒ", "山" to "shān", "石" to "shí", "田" to "tián",
        "土" to "tǔ", "木" to "mù", "禾" to "hé", "春" to "chūn", "花" to "huā", "草" to "cǎo",
        "树" to "shù", "鸟" to "niǎo", "虫" to "chóng", "鱼" to "yú", "马" to "mǎ", "牛" to "niú",
        "羊" to "yáng", "学" to "xué", "校" to "xiào", "生" to "shēng", "老" to "lǎo", "师" to "shī",
        "同" to "tóng", "们" to "men", "爸" to "bà", "妈" to "mā", "家" to "jiā", "爱" to "ài",
        "祖" to "zǔ", "国" to "guó", "好" to "hǎo", "习" to "xí", "来" to "lái", "去" to "qù",
        "看" to "kàn", "说" to "shuō", "读" to "dú", "白" to "bái", "云" to "yún", "风" to "fēng",
        "雨" to "yǔ", "雪" to "xuě", "星" to "xīng", "阳" to "yáng", "光" to "guāng", "东" to "dōng",
        "西" to "xī", "南" to "nán", "北" to "běi", "前" to "qián", "后" to "hòu", "里" to "lǐ",
        "外" to "wài", "开" to "kāi", "关" to "guān", "门" to "mén", "窗" to "chuāng", "书" to "shū",
        "本" to "běn", "笔" to "bǐ", "纸" to "zhǐ", "字" to "zì", "画" to "huà", "歌" to "gē",
        "舞" to "wǔ", "跑" to "pǎo", "跳" to "tiào", "红" to "hóng", "黄" to "huáng", "蓝" to "lán",
        "绿" to "lǜ", "黑" to "hēi", "色" to "sè", "高" to "gāo", "矮" to "ǎi", "长" to "cháng",
        "短" to "duǎn", "太" to "tài", "河" to "hé", "海" to "hǎi", "江" to "jiāng", "湖" to "hú",
        "路" to "lù", "车" to "chē", "船" to "chuán", "飞" to "fēi", "早" to "zǎo", "晚" to "wǎn",
        "今" to "jīn", "明" to "míng", "昨" to "zuó", "午" to "wǔ", "夏" to "xià", "秋" to "qiū",
        "冬" to "dōng", "年" to "nián",
    )
}
