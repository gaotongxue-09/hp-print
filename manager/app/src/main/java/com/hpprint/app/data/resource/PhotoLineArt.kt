package com.hpprint.app.data.resource

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Log
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** 照片转线稿：本地 Sobel 边缘检测，输出白底黑线位图。 */
object PhotoLineArt {

    private const val TAG = "PhotoLineArt"

    /** 长边上限：线稿打印在这个尺寸下已足够清晰，同时把内存控制在安全范围。 */
    private const val MAX_EDGE = 1200

    /** 超过该像素总数的原图直接拒绝，避免解码即 OOM。 */
    private const val MAX_SOURCE_PIXELS = 40_000_000L

    /** 串行化处理：快速拖动阈值时旧任务不会与新任务同时占用内存。 */
    private val lock = Mutex()

    /**
     * 生成线稿。取消（协程被取消）时会直接返回 null，不会继续占用内存；
     * 解码/计算过程中的 OOM 也会被吞掉并返回 null，交由 UI 提示，而不是崩溃。
     */
    suspend fun process(context: Context, uri: Uri, threshold: Int): Bitmap? = lock.withLock {
        try {
            val bitmap = decode(context, uri) ?: return@withLock null
            render(bitmap, threshold)
        } catch (e: OutOfMemoryError) {
            Log.w(TAG, "线稿生成内存不足: ${e.message}")
            null
        } catch (e: Exception) {
            Log.w(TAG, "线稿生成失败", e)
            null
        }
    }

    private fun render(bitmap: Bitmap, threshold: Int): Bitmap? {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 3 || h < 3) {
            bitmap.recycle()
            return null
        }
        var pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        bitmap.recycle()

        var gray = IntArray(w * h)
        for (i in pixels.indices) {
            val c = pixels[i]
            gray[i] = (Color.red(c) * 0.299f + Color.green(c) * 0.587f + Color.blue(c) * 0.114f).toInt()
        }
        pixels = IntArray(0)

        val out = IntArray(w * h)
        val limit = threshold.coerceIn(5, 60) * 4
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val i = row + x
                val gx =
                    -gray[i - w - 1] + gray[i - w + 1] -
                        2 * gray[i - 1] + 2 * gray[i + 1] -
                        gray[i + w - 1] + gray[i + w + 1]
                val gy =
                    -gray[i - w - 1] - 2 * gray[i - w] - gray[i - w + 1] +
                        gray[i + w - 1] + 2 * gray[i + w] + gray[i + w + 1]
                val magnitude = sqrt((gx * gx + gy * gy).toFloat())
                val v = if (magnitude > limit) 0 else 255
                out[i] = Color.rgb(v, v, v)
            }
        }
        gray = IntArray(0)
        for (x in 0 until w) {
            out[x] = Color.WHITE
            out[(h - 1) * w + x] = Color.WHITE
        }
        for (y in 0 until h) {
            out[y * w] = Color.WHITE
            out[y * w + w - 1] = Color.WHITE
        }
        val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        result.setPixels(out, 0, w, 0, 0, w, h)
        return result
    }

    private fun decode(context: Context, uri: Uri): Bitmap? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) } }
        val srcW = bounds.outWidth
        val srcH = bounds.outHeight
        // 部分来源（HEIC/云盘流）拿不到尺寸，直接走兜底解码，避免 sample=1 全尺寸解码导致 OOM。
        if (srcW <= 0 || srcH <= 0) return decodeFallback(context, uri)
        if (srcW.toLong() * srcH > MAX_SOURCE_PIXELS) {
            Log.w(TAG, "图片尺寸过大，拒绝处理: ${srcW}x$srcH")
            return null
        }
        var sample = 1
        while (max(srcW, srcH) / sample > MAX_EDGE) sample *= 2
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            // 线稿只用到亮度，RGB_565 可省掉一半内存。
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val decoded = runCatching {
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        }.getOrNull()
        return decoded ?: decodeFallback(context, uri)
    }

    /** 无法通过 bounds 计算采样率时（HEIC、部分云端文档流）的兜底解码。 */
    private fun decodeFallback(context: Context, uri: Uri): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val decoded = runCatching {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val w = info.size.width
                    val h = info.size.height
                    if (w > 0 && h > 0) {
                        val ratio = min(1f, MAX_EDGE.toFloat() / max(w, h))
                        if (ratio < 1f) {
                            decoder.setTargetSize(
                                (w * ratio).toInt().coerceAtLeast(1),
                                (h * ratio).toInt().coerceAtLeast(1),
                            )
                        }
                    }
                }
            }.getOrNull()
            if (decoded != null) return decoded
        }
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
        }.getOrNull()
    }
}
