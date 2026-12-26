package com.hpprint.app.ui.screen.setup

import androidx.compose.runtime.Composable

/**
 * 首次引导入口：使用 HyperLight 同款启动动画、页面切换、玻璃按钮与震感，
 * 并在声明步骤内完成用户免责协议确认。
 */
@Composable
fun SetupScreen(onComplete: () -> Unit) {
    HyperLightOnboarding(onComplete = onComplete)
}
