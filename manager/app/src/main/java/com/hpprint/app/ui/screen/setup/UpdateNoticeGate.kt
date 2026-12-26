package com.hpprint.app.ui.screen.setup

import android.content.Context
import com.hpprint.app.BuildConfig
import com.hpprint.app.hpApp

/**
 * 「更新后首次启动」的条款确认门。
 *
 * 只在覆盖升级后弹一次：
 *  - 全新安装由引导页承担首次说明，完成引导时直接记为已读（未完成引导一律不弹）；
 *  - 已完成引导的老版本升级上来时没有版本记录（0），照样弹；
 *  - 用户确认后写入当前 versionCode，同一版本只弹一次。
 */
object UpdateNoticeGate {
    private const val PREFS_NAME = "oobe"
    private const val KEY_SEEN_VERSION = "terms_seen_version_code"

    /** 是否需要在本次启动展示条款确认。 */
    fun shouldShow(): Boolean {
        // 没走完引导就是全新安装，交给引导页说明，不要在这里拦一次。
        if (!ProvisionManager.isProvisioned()) return false
        val seen = prefs().getInt(KEY_SEEN_VERSION, 0)
        return seen < BuildConfig.VERSION_CODE
    }

    fun markSeen() {
        prefs().edit().putInt(KEY_SEEN_VERSION, BuildConfig.VERSION_CODE).apply()
    }

    fun hasSeenCurrentVersion(): Boolean =
        prefs().getInt(KEY_SEEN_VERSION, 0) >= BuildConfig.VERSION_CODE

    private fun prefs() = hpApp.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
