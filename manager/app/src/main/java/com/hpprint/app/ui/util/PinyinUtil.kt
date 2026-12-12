package com.hpprint.app.ui.util

import android.icu.text.Transliterator
import android.os.Build
import androidx.annotation.RequiresApi

object PinyinUtil {

    /**
     * 把中文转成拼音；Android 10 以下没有 android.icu 的汉字转写能力，直接返回原文
     * （仅影响应用列表的拼音排序，不影响任何功能）。
     */
    @Synchronized
    fun toPinyin(input: String): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return input
        return transliterator().transliterate(input).replace(" ", "")
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun transliterator(): Transliterator =
        Transliterator.getInstance("Han-Latin; Latin-ASCII; Lower")
}
