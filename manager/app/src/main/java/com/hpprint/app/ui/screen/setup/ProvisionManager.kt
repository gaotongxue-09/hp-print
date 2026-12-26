package com.hpprint.app.ui.screen.setup

import android.content.Context
import com.hpprint.app.hpApp

/**
 * Tracks whether the first-run onboarding has been completed.
 *
 * @author HP Print
 */
object ProvisionManager {
    private const val PREFS_NAME = "oobe"
    private const val KEY_PROVISIONED = "is_provisioned"
    private const val KEY_STEP = "onboarding_step"
    private const val KEY_LAUNCH_ANIMATED = "onboarding_launch_animated"

    private val prefs
        get() = hpApp.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isProvisioned(): Boolean = prefs.getBoolean(KEY_PROVISIONED, false)

    fun setProvisioned(value: Boolean) {
        prefs.edit().putBoolean(KEY_PROVISIONED, value).apply()
    }

    fun getStep(): Int = prefs.getInt(KEY_STEP, 0).coerceAtLeast(0)

    fun setStep(step: Int) {
        prefs.edit().putInt(KEY_STEP, step).apply()
    }

    /** 首次启动动画只在第一次进入引导时播放；中途退出重进直接回到当前步骤。 */
    fun shouldPlayLaunchAnimation(): Boolean = !prefs.getBoolean(KEY_LAUNCH_ANIMATED, false)

    fun markLaunchAnimated() {
        prefs.edit().putBoolean(KEY_LAUNCH_ANIMATED, true).apply()
    }

    fun resetForDebug() {
        prefs.edit().clear().apply()
    }
}