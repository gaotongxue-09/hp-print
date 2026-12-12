package com.hpprint.app.ui.screen.scan

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint

/** 取景页的三种色彩模式。 */
enum class ScanFilter {
    Original,
    BlackWhite,
    Enhance,
}

object ScanFilterProcessor {
    /**
     * 按 [filter] 处理位图。Original 直接返回原图；其它模式返回新位图，
     * 调用方需要在用完后回收原图。
     */
    fun apply(bitmap: Bitmap, filter: ScanFilter): Bitmap {
        val matrix = when (filter) {
            ScanFilter.Original -> return bitmap
            ScanFilter.BlackWhite -> ColorMatrix().apply { setSaturation(0f) }
            ScanFilter.Enhance -> {
                val contrast = 1.22f
                val translate = (-0.5f * contrast + 0.5f) * 255f
                ColorMatrix().apply {
                    setSaturation(1.35f)
                    postConcat(
                        ColorMatrix(
                            floatArrayOf(
                                contrast, 0f, 0f, 0f, translate,
                                0f, contrast, 0f, 0f, translate,
                                0f, 0f, contrast, 0f, translate,
                                0f, 0f, 0f, 1f, 0f,
                            ),
                        ),
                    )
                }
            }
        }
        val out = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(matrix)
        }
        canvas.drawBitmap(bitmap, 0f, 0f, paint)
        return out
    }
}
