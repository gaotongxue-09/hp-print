package com.hpprint.app.ui.util

import android.view.HapticFeedbackConstants
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

/**
 * 统一的「临界反馈」触感：与列表上下滑动到边界时一致的清脆短震。
 *
 * 走系统 [android.view.View.performHapticFeedback]（CLOCK_TICK），
 * 跟随系统「触感反馈」开关，不再用 Vibrator 绕过系统设置。
 */
@Composable
fun rememberEdgeHaptic(): () -> Unit {
    val view = LocalView.current
    return remember(view) {
        { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
    }
}
