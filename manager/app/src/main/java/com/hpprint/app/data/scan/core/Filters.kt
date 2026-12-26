package com.hpprint.app.data.scan.core

import android.graphics.Bitmap
import kotlin.math.max
import kotlin.math.min

/**
 * 本地滤镜引擎（纯 CPU 实现，不联网）。
 *
 * 阴影/光照不均的处理思路：先把原图大幅降采样并做半径较大的模糊，
 * 得到“背景光照图”，再用每个像素除以背景得到归一化亮度。
 * 这一步也是“去阴影”和“黑白文档”效果的基础。
 */
object Filters {

    const val ORIGINAL = 0
    const val ENHANCE = 1
    const val GRAY = 2
    const val BW = 3
    const val SHADOW = 4

    val all = intArrayOf(ORIGINAL, ENHANCE, GRAY, BW, SHADOW)

    fun apply(
        src: Bitmap,
        mode: Int,
        strength: Float = 1f,
        brightness: Float = 0f,
        contrast: Float = 0f,
        saturation: Float = 0f,
        sharpness: Float = 0f,
    ): Bitmap {
        val s = strength.coerceIn(0f, 1f)
        var cur: Bitmap
        var owned = false
        if (mode == ORIGINAL) {
            cur = src
        } else {
            val filtered = applyMode(src, mode)
            owned = filtered !== src
            cur = if (owned && s < 0.999f) {
                val blended = blend(src, filtered, s)
                filtered.recycle()
                owned = true
                blended
            } else filtered
        }

        val b = brightness.coerceIn(-1f, 1f)
        val c = contrast.coerceIn(-1f, 1f)
        val sat = saturation.coerceIn(-1f, 1f)
        val sh = sharpness.coerceIn(0f, 1f)
        if (b != 0f || c != 0f || sat != 0f || sh > 0.001f) {
            val adjusted = adjust(cur, b, c, sat, sh)
            if (owned) cur.recycle()
            cur = adjusted
            owned = true
        }

        if (!owned && cur.config != Bitmap.Config.ARGB_8888) {
            return src.copy(Bitmap.Config.ARGB_8888, false)
        }
        return cur
    }

    private fun applyMode(src: Bitmap, mode: Int): Bitmap {
        // 增强/灰度/黑白走原生扫描模型；去阴影按约定保留本地实现
        if (mode != SHADOW) {
            NativeScanEngine.filter(src, mode)?.let { return it }
        }

        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)

        if (mode == GRAY) {
            for (i in px.indices) {
                val c = px[i]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val y = (r * 299 + g * 587 + b * 114) / 1000
                px[i] = (0xFF shl 24) or (y shl 16) or (y shl 8) or y
            }
        } else {
            val bg = background(px, w, h)
            when (mode) {
                ENHANCE -> enhance(px, w, h, bg)
                BW -> document(px, w, h, bg, binary = true)
                SHADOW -> document(px, w, h, bg, binary = false)
            }
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    /** 按强度把滤镜结果与底图混合（k=1 完全使用滤镜结果） */
    private fun blend(base: Bitmap, filtered: Bitmap, k: Float): Bitmap {
        val w = base.width
        val h = base.height
        val a = IntArray(w * h)
        base.getPixels(a, 0, w, 0, 0, w, h)
        val b = IntArray(w * h)
        if (filtered.width != w || filtered.height != h) {
            val scaled = Bitmap.createScaledBitmap(filtered, w, h, true)
            scaled.getPixels(b, 0, w, 0, 0, w, h)
            if (scaled !== filtered) scaled.recycle()
        } else {
            filtered.getPixels(b, 0, w, 0, 0, w, h)
        }
        val inv = 1f - k
        for (i in a.indices) {
            val ca = a[i]
            val cb = b[i]
            val r = (((ca shr 16) and 0xFF) * inv + ((cb shr 16) and 0xFF) * k).toInt().coerceIn(0, 255)
            val g = (((ca shr 8) and 0xFF) * inv + ((cb shr 8) and 0xFF) * k).toInt().coerceIn(0, 255)
            val bl = ((ca and 0xFF) * inv + (cb and 0xFF) * k).toInt().coerceIn(0, 255)
            a[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(a, 0, w, 0, 0, w, h)
        return out
    }

    /** 手动调节：亮度 / 对比度 / 饱和度 / 锐度 */
    private fun adjust(
        src: Bitmap,
        brightness: Float,
        contrast: Float,
        saturation: Float,
        sharpness: Float,
    ): Bitmap {
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val bright = brightness * 128f
        val ck = 1f + contrast * 0.8f
        val sk = 1f + saturation * 0.8f
        for (i in px.indices) {
            val col = px[i]
            var r = ((col shr 16) and 0xFF).toFloat()
            var g = ((col shr 8) and 0xFF).toFloat()
            var b = (col and 0xFF).toFloat()
            if (brightness != 0f) {
                r += bright
                g += bright
                b += bright
            }
            if (contrast != 0f) {
                r = (r - 128f) * ck + 128f
                g = (g - 128f) * ck + 128f
                b = (b - 128f) * ck + 128f
            }
            if (saturation != 0f) {
                val y = r * 0.299f + g * 0.587f + b * 0.114f
                r = y + (r - y) * sk
                g = y + (g - y) * sk
                b = y + (b - y) * sk
            }
            px[i] = argb(
                r.toInt().coerceIn(0, 255),
                g.toInt().coerceIn(0, 255),
                b.toInt().coerceIn(0, 255),
            )
        }
        if (sharpness > 0.001f) sharpen(px, w, h, sharpness * 1.6f)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    /** 3x3 反锐化掩模（十字邻域），原地写回 [px] */
    private fun sharpen(px: IntArray, w: Int, h: Int, amount: Float) {
        val src = px.copyOf()
        for (y in 0 until h) {
            val row = y * w
            val up = (if (y > 0) y - 1 else 0) * w
            val down = (if (y < h - 1) y + 1 else h - 1) * w
            for (x in 0 until w) {
                val left = if (x > 0) x - 1 else 0
                val right = if (x < w - 1) x + 1 else w - 1
                val c = src[row + x]
                val u = src[up + x]
                val d = src[down + x]
                val l = src[row + left]
                val r = src[row + right]
                val cr = (c shr 16) and 0xFF
                val cg = (c shr 8) and 0xFF
                val cb = c and 0xFF
                val nr = cr + ((4 * cr - (((u shr 16) and 0xFF) + ((d shr 16) and 0xFF) + ((l shr 16) and 0xFF) + ((r shr 16) and 0xFF))) * amount / 4f).toInt()
                val ng = cg + ((4 * cg - (((u shr 8) and 0xFF) + ((d shr 8) and 0xFF) + ((l shr 8) and 0xFF) + ((r shr 8) and 0xFF))) * amount / 4f).toInt()
                val nb = cb + ((4 * cb - ((u and 0xFF) + (d and 0xFF) + (l and 0xFF) + (r and 0xFF))) * amount / 4f).toInt()
                px[row + x] = argb(nr.coerceIn(0, 255), ng.coerceIn(0, 255), nb.coerceIn(0, 255))
            }
        }
    }

    /** 返回 [w,h] 尺度上的背景亮度（仅亮度通道，降采样后双线性放大） */
    private class Bg(val w: Int, val h: Int, val data: IntArray, val srcW: Int, val srcH: Int)

    private fun background(px: IntArray, w: Int, h: Int): Bg {
        val step = 8
        val bw = max(8, w / step)
        val bh = max(8, h / step)
        val small = IntArray(bw * bh)

        for (by in 0 until bh) {
            val y0 = by * h / bh
            val y1 = max(y0 + 1, (by + 1) * h / bh)
            for (bx in 0 until bw) {
                val x0 = bx * w / bw
                val x1 = max(x0 + 1, (bx + 1) * w / bw)
                var sum = 0L
                var n = 0
                var y = y0
                while (y < y1) {
                    var x = x0
                    while (x < x1) {
                        val c = px[y * w + x]
                        sum += ((c shr 16) and 0xFF) * 299 + ((c shr 8) and 0xFF) * 587 + (c and 0xFF) * 114
                        n++
                        x += 2
                    }
                    y += 2
                }
                small[by * bw + bx] = if (n == 0) 200 else (sum / (n * 1000)).toInt()
            }
        }

        val r = max(3, min(bw, bh) / 10)
        val blurred = boxBlur(small, bw, bh, r)
        return Bg(bw, bh, blurred, w, h)
    }

    private fun sampleBg(bg: Bg, x: Int, y: Int): Int {
        val bx = (x * bg.w / bg.srcW).coerceIn(0, bg.w - 1)
        val by = (y * bg.h / bg.srcH).coerceIn(0, bg.h - 1)
        return bg.data[by * bg.w + bx]
    }

    private fun boxBlur(src: IntArray, w: Int, h: Int, r: Int): IntArray {
        if (r <= 0) return src
        val tmp = IntArray(w * h)
        val out = IntArray(w * h)
        val win = 2 * r + 1
        for (y in 0 until h) {
            val row = y * w
            var sum = 0
            for (i in -r..r) sum += src[row + i.coerceIn(0, w - 1)]
            for (x in 0 until w) {
                tmp[row + x] = sum / win
                sum += src[row + (x + r + 1).coerceIn(0, w - 1)] - src[row + (x - r).coerceIn(0, w - 1)]
            }
        }
        for (x in 0 until w) {
            var sum = 0
            for (i in -r..r) sum += tmp[i.coerceIn(0, h - 1) * w + x]
            for (y in 0 until h) {
                out[y * w + x] = sum / win
                sum += tmp[(y + r + 1).coerceIn(0, h - 1) * w + x] - tmp[(y - r).coerceIn(0, h - 1) * w + x]
            }
        }
        return out
    }

    /** 彩色增亮：按背景归一化后再拉一点对比 */
    private fun enhance(px: IntArray, w: Int, h: Int, bg: Bg) {
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val i = row + x
                val c = px[i]
                val b = sampleBg(bg, x, y).coerceAtLeast(1)
                val gain = 235f / b
                val r = ((c shr 16) and 0xFF) * gain
                val g = ((c shr 8) and 0xFF) * gain
                val bl = (c and 0xFF) * gain
                px[i] = argb(contrast(r, 1.06f), contrast(g, 1.06f), contrast(bl, 1.06f))
            }
        }
    }

    /** 文档模式：binary=true 纯黑白，false 灰度去阴影 */
    private fun document(px: IntArray, w: Int, h: Int, bg: Bg, binary: Boolean) {
        val threshold = 0.78f
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val i = row + x
                val c = px[i]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b0 = (c and 0xFF)
                val lum = (r * 299 + g * 587 + b0 * 114) / 1000
                val bgv = sampleBg(bg, x, y).coerceAtLeast(1)
                val ratio = lum.toFloat() / bgv.toFloat()

                if (binary) {
                    val v = if (ratio >= threshold) 255 else 0
                    px[i] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
                } else {
                    var v = (ratio * 255f).coerceIn(0f, 255f)
                    v = (v - 128f) * 1.18f + 128f
                    val iv = v.toInt().coerceIn(0, 255)
                    px[i] = (0xFF shl 24) or (iv shl 16) or (iv shl 8) or iv
                }
            }
        }
    }

    private fun contrast(v: Float, k: Float): Int = ((v - 128f) * k + 128f).toInt().coerceIn(0, 255)

    private fun argb(r: Int, g: Int, b: Int): Int =
        (0xFF shl 24) or (r shl 16) or (g shl 8) or b
}
