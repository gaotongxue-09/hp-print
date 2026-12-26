package com.hpprint.app.data.scan.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

object BitmapUtil {

    fun decodeFile(path: String, maxLong: Int = 2600): Bitmap? {
        val f = File(path)
        if (!f.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0) return null

        var sample = 1
        var long = max(bounds.outWidth, bounds.outHeight)
        while (long / sample > maxLong * 2) sample *= 2

        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        var bmp = BitmapFactory.decodeFile(path, opts) ?: return null
        long = max(bmp.width, bmp.height)
        if (long > maxLong) {
            val k = maxLong.toFloat() / long
            val nb = Bitmap.createScaledBitmap(
                bmp, (bmp.width * k).toInt().coerceAtLeast(1),
                (bmp.height * k).toInt().coerceAtLeast(1), true
            )
            if (nb !== bmp) bmp.recycle()
            bmp = nb
        }
        return bmp
    }

    fun decodeUri(context: Context, uri: Uri, maxLong: Int = 2600): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        }
        if (opts.outWidth <= 0) return null
        var sample = 1
        while (max(opts.outWidth, opts.outHeight) / sample > maxLong * 2) sample *= 2

        val real = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        var bmp = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, real)
        } ?: return null

        val degrees = try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                when (ExifInterface(input).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL
                )) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            } ?: 0
        } catch (e: Exception) {
            0
        }

        if (degrees != 0) {
            val nb = rotate(bmp, degrees.toFloat())
            if (nb !== bmp) bmp.recycle()
            bmp = nb
        }

        val long = max(bmp.width, bmp.height)
        if (long > maxLong) {
            val k = maxLong.toFloat() / long
            val nb = Bitmap.createScaledBitmap(
                bmp, (bmp.width * k).toInt().coerceAtLeast(1),
                (bmp.height * k).toInt().coerceAtLeast(1), true
            )
            if (nb !== bmp) bmp.recycle()
            bmp = nb
        }
        return bmp
    }

    fun rotate(src: Bitmap, degrees: Float): Bitmap {
        if (degrees % 360f == 0f) return src
        val m = Matrix().apply { postRotate(degrees) }
        val out = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
        return out
    }

    /** 水平/垂直翻转 */
    fun flip(src: Bitmap, horizontal: Boolean): Bitmap {
        val m = Matrix().apply {
            if (horizontal) postScale(-1f, 1f) else postScale(1f, -1f)
        }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }

    /**
     * 任意角度旋转并自动裁掉四周空白角：
     * 先做 90° 整倍数旋转，再旋转剩余角度，最后按“最大内接同比例矩形”居中裁剪。
     */
    fun rotateCrop(src: Bitmap, degrees: Float): Bitmap {
        val d = ((degrees % 360f) + 360f) % 360f
        if (d < 0.01f) return src
        val quarter = (d / 90f).toInt().coerceIn(0, 3)
        val rem = d - quarter * 90f
        val base = if (quarter > 0) rotate(src, quarter * 90f) else src
        if (rem < 0.01f) return base

        val bw = base.width
        val bh = base.height
        val m = Matrix().apply { postRotate(rem) }
        val rotated = Bitmap.createBitmap(base, 0, 0, bw, bh, m, true)
        if (base !== src) base.recycle()

        val rad = Math.toRadians(rem.toDouble())
        val sinA = abs(sin(rad))
        val cosA = abs(cos(rad))
        val w = bw.toDouble()
        val h = bh.toDouble()
        val sideLong = max(w, h)
        val sideShort = min(w, h)
        val cw: Double
        val ch: Double
        if (sideShort <= 2.0 * sinA * cosA * sideLong || abs(sinA - cosA) < 1e-10) {
            val x = 0.5 * sideShort
            if (w >= h) {
                cw = x / sinA
                ch = x / cosA
            } else {
                cw = x / cosA
                ch = x / sinA
            }
        } else {
            val cos2 = cosA * cosA - sinA * sinA
            cw = (w * cosA - h * sinA) / cos2
            ch = (h * cosA - w * sinA) / cos2
        }
        val cropW = cw.roundToInt().coerceIn(1, rotated.width)
        val cropH = ch.roundToInt().coerceIn(1, rotated.height)
        val left = ((rotated.width - cropW) / 2).coerceAtLeast(0)
        val top = ((rotated.height - cropH) / 2).coerceAtLeast(0)
        val out = Bitmap.createBitmap(rotated, left, top, cropW, cropH)
        if (out !== rotated) rotated.recycle()
        return out
    }

    /**
     * 小角度拉直：保持画布尺寸不变（不裁切、不缩放），
     * 绕中心旋转后四周空白用原图边缘的平均色填充。
     */
    fun rotateStraighten(src: Bitmap, degrees: Float): Bitmap {
        if (abs(degrees) < 0.01f) return src
        val w = src.width
        val h = src.height
        if (w <= 0 || h <= 0) return src
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(averageEdgeColor(src))
        val m = Matrix().apply { postRotate(degrees, w / 2f, h / 2f) }
        canvas.drawBitmap(src, m, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        return out
    }

    /**
     * 保持画面完整的小角度旋转：按旋转后的外接矩形扩展画布，四周用原图边缘平均色填充，
     * 四个角不会被裁掉，也不会缩小内容。
     */
    fun rotateExpand(src: Bitmap, degrees: Float): Bitmap {
        if (abs(degrees) < 0.01f) return src
        val w = src.width
        val h = src.height
        if (w <= 0 || h <= 0) return src
        val rad = Math.toRadians(degrees.toDouble())
        val cosA = abs(cos(rad))
        val sinA = abs(sin(rad))
        val nw = (w * cosA + h * sinA).roundToInt().coerceAtLeast(1)
        val nh = (w * sinA + h * cosA).roundToInt().coerceAtLeast(1)
        val out = Bitmap.createBitmap(nw, nh, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(averageEdgeColor(src))
        val m = Matrix().apply {
            postRotate(degrees, w / 2f, h / 2f)
            postTranslate((nw - w) / 2f, (nh - h) / 2f)
        }
        canvas.drawBitmap(src, m, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        return out
    }

    /** 采样四边像素求平均色，作为旋转后空白区域的填充色。 */
    private fun averageEdgeColor(src: Bitmap): Int {
        return try {
            val w = src.width
            val h = src.height
            val step = max(1, min(w, h) / 32)
            var r = 0L
            var g = 0L
            var b = 0L
            var n = 0L
            fun add(x: Int, y: Int) {
                val c = src.getPixel(x, y)
                r += Color.red(c)
                g += Color.green(c)
                b += Color.blue(c)
                n++
            }
            var x = 0
            while (x < w) {
                add(x, 0)
                add(x, h - 1)
                x += step
            }
            var y = 0
            while (y < h) {
                add(0, y)
                add(w - 1, y)
                y += step
            }
            if (n == 0L) Color.WHITE
            else Color.rgb((r / n).toInt(), (g / n).toInt(), (b / n).toInt())
        } catch (e: Exception) {
            Color.WHITE
        }
    }

    fun saveJpeg(bitmap: Bitmap, file: File, quality: Int = 92): Boolean {
        return try {
            file.parentFile?.mkdirs()
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    fun copyToFile(bitmap: Bitmap, dir: File, name: String): File? {
        val f = File(dir, name)
        return if (saveJpeg(bitmap, f)) f else null
    }

    /** 居中裁成指定宽高比（aspect = w/h），用于旋转后保持页面原有比例 */
    fun cropCenterAspect(src: Bitmap, aspect: Float): Bitmap {
        if (aspect <= 0f) return src
        val w = src.width.toFloat()
        val h = src.height.toFloat()
        if (w <= 0f || h <= 0f) return src
        val cur = w / h
        if (abs(cur - aspect) < 0.005f) return src
        val cw: Int
        val ch: Int
        if (cur > aspect) {
            ch = src.height
            cw = (ch * aspect).toInt().coerceAtLeast(1)
        } else {
            cw = src.width
            ch = (cw / aspect).toInt().coerceAtLeast(1)
        }
        val x = (src.width - cw) / 2
        val y = (src.height - ch) / 2
        return Bitmap.createBitmap(src, x, y, cw, ch)
    }
}
