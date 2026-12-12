package com.hpprint.app.ui.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * PDF 逐页重排：把源页按「目标方向 + 保持比例」摆到目标纸张上。
 *
 * 什么时候会用到它：只有「横向打印 + 内容为竖向」才需要旋转 90°，
 * 其余组合直接原 PDF 直传（保留矢量、速度不受影响）。
 *
 * 规则（与打印设置的方向语义一致）：
 * - 竖向打印：不旋转，等比缩放到纸张内，居中留白；
 * - 横向打印：内容与纸向不一致时旋转 90°，然后等比放大铺满，溢出部分裁掉。
 *
 * 代价：重排后的页面是位图（默认 200DPI），文字不再是矢量。
 */
object PdfRelayout {

    private const val TAG = "HpPdfRelayout"

    /** 是否需要重排：横向打印且存在竖向页。 */
    fun needsRotation(context: Context, sourceUri: String, orientation: Int): Boolean {
        if (orientation != 4) return false
        return withPdf(context, sourceUri) { renderer ->
            (0 until renderer.pageCount).any { index ->
                renderer.openPage(index).use { page -> page.height > page.width }
            }
        } ?: false
    }

    /**
     * 逐页重排为横向纸张。返回 null 表示无需/无法重排，调用方应继续用原文件。
     */
    suspend fun relayoutToLandscape(
        context: Context,
        sourceUri: String,
        paperWidthMm: Float,
        paperHeightMm: Float,
        dpi: Int = 200,
    ): File? = withContext(Dispatchers.IO) {
        if (paperWidthMm <= 0f || paperHeightMm <= 0f) return@withContext null
        // 横向纸张：宽高互换
        val pageW = (max(paperWidthMm, paperHeightMm) / 25.4f * dpi).roundToInt().coerceAtLeast(1)
        val pageH = (min(paperWidthMm, paperHeightMm) / 25.4f * dpi).roundToInt().coerceAtLeast(1)
        val out = File(context.cacheDir, "print-relayout-${System.currentTimeMillis()}.pdf")
        val doc = PdfDocument()
        var wrote = 0
        try {
            withPdf(context, sourceUri) { renderer ->
                for (index in 0 until renderer.pageCount) {
                    renderer.openPage(index).use { page ->
                        val rotate = page.height > page.width
                        val srcW = if (rotate) page.height else page.width
                        val srcH = if (rotate) page.width else page.height
                        val bitmap = Bitmap.createBitmap(
                            page.width, page.height, Bitmap.Config.ARGB_8888,
                        )
                        bitmap.eraseColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)

                        val oriented = if (rotate) rotate90(bitmap) else bitmap
                        var ew = oriented.width.toFloat()
                        var eh = oriented.height.toFloat()
                        val scale = max(pageW / ew, pageH / eh)
                        ew *= scale
                        eh *= scale
                        val left = (pageW - ew) / 2f
                        val top = (pageH - eh) / 2f

                        val info = PdfDocument.PageInfo.Builder(pageW, pageH, index + 1).create()
                        val outPage = doc.startPage(info)
                        outPage.canvas.drawColor(Color.WHITE)
                        outPage.canvas.drawBitmap(
                            oriented, null,
                            RectF(left, top, left + ew, top + eh),
                            Paint(Paint.FILTER_BITMAP_FLAG),
                        )
                        doc.finishPage(outPage)
                        if (oriented !== bitmap) bitmap.recycle()
                        oriented.recycle()
                        wrote++
                        Log.d(TAG, "relayout page=${index + 1} src=${srcW}x$srcH rotate=$rotate page=${pageW}x$pageH")
                    }
                }
            }
            if (wrote == 0) {
                runCatching { out.delete() }
                return@withContext null
            }
            out.outputStream().use { doc.writeTo(it) }
            out
        } catch (t: Throwable) {
            Log.w(TAG, "relayout 失败: ${t.javaClass.simpleName}: ${t.message}")
            runCatching { out.delete() }
            null
        } finally {
            runCatching { doc.close() }
        }
    }

    /** 图片路径复用同一套几何：旋转 90° 后按 fill/fit 摆到整页。 */
    fun composeImagePage(
        source: Bitmap,
        pageWidthPx: Int,
        pageHeightPx: Int,
        rotate: Boolean,
        fill: Boolean,
    ): Bitmap {
        val out = Bitmap.createBitmap(pageWidthPx, pageHeightPx, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(out)
        canvas.drawColor(Color.WHITE)
        val oriented = if (rotate) rotate90(source) else source
        try {
            val scale = if (fill) {
                max(pageWidthPx / oriented.width.toFloat(), pageHeightPx / oriented.height.toFloat())
            } else {
                min(pageWidthPx / oriented.width.toFloat(), pageHeightPx / oriented.height.toFloat())
            }
            val w = oriented.width * scale
            val h = oriented.height * scale
            val left = (pageWidthPx - w) / 2f
            val top = (pageHeightPx - h) / 2f
            canvas.drawBitmap(
                oriented, null,
                RectF(left, top, left + w, top + h),
                Paint(Paint.FILTER_BITMAP_FLAG),
            )
        } finally {
            if (oriented !== source) oriented.recycle()
        }
        return out
    }

    private fun rotate90(src: Bitmap): Bitmap {
        val matrix = Matrix().apply { postRotate(90f) }
        val rotated = Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
        return rotated
    }

    private fun <T> withPdf(context: Context, sourceUri: String, block: (PdfRenderer) -> T): T? {
        val uri = Uri.parse(sourceUri)
        var pfd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        return try {
            pfd = if (uri.scheme == "file") {
                ParcelFileDescriptor.open(
                    File(uri.path ?: return null),
                    ParcelFileDescriptor.MODE_READ_ONLY,
                )
            } else {
                context.contentResolver.openFileDescriptor(uri, "r")
            } ?: return null
            renderer = PdfRenderer(pfd)
            block(renderer)
        } catch (t: Throwable) {
            Log.w(TAG, "打开 PDF 失败: ${t.javaClass.simpleName}: ${t.message}")
            null
        } finally {
            runCatching { renderer?.close() }
            runCatching { pfd?.close() }
        }
    }
}
