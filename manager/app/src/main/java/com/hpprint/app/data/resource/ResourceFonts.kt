package com.hpprint.app.data.resource

import android.content.Context
import android.graphics.Typeface
import java.util.concurrent.ConcurrentHashMap

/** 打印资源字体：10 套随包字体 + 系统宋体/黑体，失败时回退系统无衬线体。 */
object ResourceFonts {

    private const val DIR = "printresources/fonts/"
    private val cache = ConcurrentHashMap<String, Typeface>()

    fun of(context: Context, key: String): Typeface = cache.getOrPut(key) {
        runCatching {
            when (key) {
                "kai" -> load(context, "lxgw-wenkai.ttf")
                "kaiBold" -> Typeface.create(load(context, "lxgw-wenkai.ttf"), Typeface.BOLD)
                "brush" -> load(context, "mashanzheng.ttf")
                "xing" -> load(context, "zhimangxing.ttf")
                "longcang" -> load(context, "longcang.ttf")
                "xiaowei" -> load(context, "zcoolxiaowei.ttf")
                "kuaile" -> load(context, "zcoolkuaile.ttf")
                "caveat" -> load(context, "caveat.ttf")
                "dancing" -> load(context, "dancing-script.ttf")
                "shadows" -> load(context, "shadows-into-light.ttf")
                "song" -> Typeface.create(Typeface.SERIF, Typeface.NORMAL)
                "hei" -> Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                else -> Typeface.SANS_SERIF
            }
        }.getOrDefault(Typeface.SANS_SERIF)
    }

    private fun load(context: Context, name: String): Typeface =
        Typeface.createFromAsset(context.assets, DIR + name)

    fun keyOf(label: String): String = when (label) {
        "楷体" -> "kai"
        "楷体粗" -> "kaiBold"
        "毛笔楷书" -> "brush"
        "行书" -> "xing"
        "龙藏体" -> "longcang"
        "小薇体" -> "xiaowei"
        "快乐体" -> "kuaile"
        "宋体" -> "song"
        "黑体" -> "hei"
        "Caveat" -> "caveat"
        "Dancing" -> "dancing"
        "Shadows" -> "shadows"
        else -> "hei"
    }
}
