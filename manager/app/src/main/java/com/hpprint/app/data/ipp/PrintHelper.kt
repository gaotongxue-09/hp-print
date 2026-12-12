package com.hpprint.app.data.ipp

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/**
 * 打印配置（对应 IPP Job Template 属性，与参考项目 HpPrintScanner 保持一致）。
 * @param color       true=彩色 false=黑白
 * @param quality     3=草稿 4=标准 5=高质量
 * @param copies      份数
 * @param media       iso_a4 / na_letter 等
 * @param orientation 3=纵向 4=横向
 * @param sides       one-sided / two-sided-long-edge / two-sided-short-edge
 * @param media       IPP media 关键字（如 iso_a4_210x297mm）
 * @param mediaWidthMm / mediaHeightMm  纸张物理尺寸，用于附带 media-size collection（1/100mm）
 * @param borderless  true=无边距（仅照片路径且设备支持时有效）
 * @param scaling     IPP print-scaling：fit（等比适配）/ fill（铺满裁切）/ none
 * @param pageRanges  "1-3,5"；空=全部页
 * @param userName    IPP requesting-user-name
 */
data class PrintConfig(
    val color: Boolean = true,
    val quality: Int = 4,
    val copies: Int = 1,
    val media: String = "iso_a4_210x297mm",
    /** IPP media-type；空字符串表示不下发，由打印机使用默认类型。 */
    val mediaType: String = "",
    val orientation: Int = 3,
    val sides: String = "one-sided",
    val tray: String = "",
    val borderless: Boolean = false,
    /** 纸张物理尺寸（mm），0 表示未知，此时只发 media 关键字。 */
    val mediaWidthMm: Float = 0f,
    val mediaHeightMm: Float = 0f,
    /** IPP print-scaling：fit / fill / none，由方向规则决定，不再暴露给用户。 */
    val scaling: String = "fit",
    val pageRanges: String = "",
    val userName: String = "android",
)

/**
 * 文档生成工具：图片转 PDF / JPEG 字节、灰度转换，供自研 IPP 客户端发送。
 * 与参考项目 HpPrintScanner 的 PrintHelper 一致，使用显式纸张尺寸（点）生成 PDF，
 * 不依赖 Android 打印框架的 PrintedPdfDocument，兼容性更高。
 */
object PrintHelper {

    // 纸张尺寸（点）
    private val A4 = 595 to 842
    private val LETTER = 612 to 792

    /** 把图片转为灰度（黑白打印时在文档层面去色，即使打印机忽略色彩属性也能输出黑白）。 */
    fun toGrayscale(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint()
        val cm = ColorMatrix().apply { setSaturation(0f) }
        paint.colorFilter = ColorMatrixColorFilter(cm)
        canvas.drawBitmap(src, 0f, 0f, paint)
        return out
    }

    /** 生成单页 PDF，按配置选择纸张与方向，图片等比居中。 */
    fun bitmapToPdfBytes(bitmap: Bitmap, config: PrintConfig = PrintConfig()): ByteArray {
        val base = if (config.media == "na_letter") LETTER else A4
        val portrait = config.orientation == 3
        val pageW = if (portrait) base.first else base.second
        val pageH = if (portrait) base.second else base.first

        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, 1).create()
        val page = doc.startPage(pageInfo)
        drawCentered(page.canvas, bitmap, pageW, pageH)
        doc.finishPage(page)

        val out = ByteArrayOutputStream()
        doc.writeTo(out)
        doc.close()
        return out.toByteArray()
    }

    /**
     * 长边超过 [maxEdge] 时等比缩小，返回可能为同一个对象（未超限时不复制）。
     * 用于避免把超大图（数千万像素）编码成 JPEG/PDF 后整套发给打印机：
     * 数据量过大时部分 HP 固件会直接丢弃作业，表现为「打印机无反应」。
     */
    fun limitMaxEdge(src: Bitmap, maxEdge: Int): Bitmap {
        if (maxEdge <= 0) return src
        val longEdge = maxOf(src.width, src.height)
        if (longEdge <= maxEdge) return src
        val scale = maxEdge.toFloat() / longEdge
        val w = (src.width * scale).roundToInt().coerceAtLeast(1)
        val h = (src.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, w, h, true)
    }

    /** 压缩为 JPEG 字节。 */
    fun bitmapToJpegBytes(bitmap: Bitmap, quality: Int = 92): ByteArray {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
        return out.toByteArray()
    }

    /** 居中裁切到目标宽高比并缩放到目标像素尺寸（证件照/照片定尺寸打印用）。 */
    fun cropCover(src: Bitmap, targetW: Int, targetH: Int): Bitmap {
        val srcAspect = src.width.toFloat() / src.height
        val targetAspect = targetW.toFloat() / targetH
        var cropW = src.width.toFloat()
        var cropH = src.height.toFloat()
        if (srcAspect > targetAspect) {
            cropW = src.height * targetAspect
        } else if (srcAspect < targetAspect) {
            cropH = src.width / targetAspect
        }
        val left = ((src.width - cropW) / 2f).toInt().coerceIn(0, src.width - 1)
        val top = ((src.height - cropH) / 2f).toInt().coerceIn(0, src.height - 1)
        val w = cropW.toInt().coerceIn(1, src.width - left)
        val h = cropH.toInt().coerceIn(1, src.height - top)
        val cropped = Bitmap.createBitmap(src, left, top, w, h)
        if (cropped.width == targetW && cropped.height == targetH) return cropped
        val scaled = Bitmap.createScaledBitmap(cropped, targetW, targetH, true)
        if (scaled !== cropped) cropped.recycle()
        return scaled
    }

    /** 指定页面尺寸（点）的单页 PDF，图片按比例居中适配（文档入口图片用）。 */
    fun bitmapToPdfBytesFit(bitmap: Bitmap, pageW: Int, pageH: Int): ByteArray {
        val doc = PdfDocument()
        val info = PdfDocument.PageInfo.Builder(pageW, pageH, 1).create()
        val page = doc.startPage(info)
        page.canvas.drawColor(android.graphics.Color.WHITE)
        drawCentered(page.canvas, bitmap, pageW, pageH)
        doc.finishPage(page)
        val out = ByteArrayOutputStream()
        doc.writeTo(out)
        doc.close()
        return out.toByteArray()
    }

    /** 生成精确页面尺寸（点）的单页 PDF，图片铺满整页（照片/证件的 1:1 物理打印）。 */
    fun bitmapToPdfBytesExact(bitmap: Bitmap, pageW: Int, pageH: Int): ByteArray {
        val doc = PdfDocument()
        val info = PdfDocument.PageInfo.Builder(pageW, pageH, 1).create()
        val page = doc.startPage(info)
        page.canvas.drawColor(android.graphics.Color.WHITE)
        page.canvas.drawBitmap(bitmap, null, RectF(0f, 0f, pageW.toFloat(), pageH.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
        doc.finishPage(page)
        val out = ByteArrayOutputStream()
        doc.writeTo(out)
        doc.close()
        return out.toByteArray()
    }

    /**
     * 原始尺寸居中（关闭「缩放内容以适合纸张」）：按 [ppi] 把像素换算成点数，不缩放，
     * 超出页面的部分居中裁切。与打印机的 print-scaling=none 语义一致。
     */
    fun bitmapToPdfBytesOriginal(
        bitmap: Bitmap,
        pageW: Int,
        pageH: Int,
        ppi: Float = 300f,
    ): ByteArray {
        val doc = PdfDocument()
        val info = PdfDocument.PageInfo.Builder(pageW, pageH, 1).create()
        val page = doc.startPage(info)
        val canvas = page.canvas
        canvas.drawColor(android.graphics.Color.WHITE)
        val drawW = bitmap.width / ppi * 72f
        val drawH = bitmap.height / ppi * 72f
        val left = (pageW - drawW) / 2f
        val top = (pageH - drawH) / 2f
        canvas.drawBitmap(
            bitmap,
            null,
            RectF(left, top, left + drawW, top + drawH),
            Paint(Paint.FILTER_BITMAP_FLAG),
        )
        doc.finishPage(page)
        val out = ByteArrayOutputStream()
        doc.writeTo(out)
        doc.close()
        return out.toByteArray()
    }

    private fun drawCentered(
        canvas: Canvas, bitmap: Bitmap, pageW: Int, pageH: Int,
    ) {
        val margin = 30
        val maxW = pageW - margin * 2
        val maxH = pageH - margin * 2
        val scale = minOf(maxW.toFloat() / bitmap.width, maxH.toFloat() / bitmap.height)
        val drawW = bitmap.width * scale
        val drawH = bitmap.height * scale
        val left = (pageW - drawW) / 2
        val top = (pageH - drawH) / 2
        canvas.drawBitmap(bitmap, null, RectF(left, top, left + drawW, top + drawH), null)
    }
}