package com.hpprint.app.ui.component.launch

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** true 表示首页内容可以依次入场了。 */
val LocalLaunchReveal = staticCompositionLocalOf { true }

/**
 * 冷启动入场信号容器：不绘制任何启动页画面，系统启动页退场后直接就是首页。
 * 首页首帧画好之后再放开 [LocalLaunchReveal]，首页卡片才会依次弹出。
 *
 * @param enabled 只有冷启动时为 true；为 false 时直接放开入场信号，不播放任何动画。
 */
@Composable
fun LaunchSplash(enabled: Boolean, content: @Composable () -> Unit) {
    var revealStarted by remember { mutableStateOf(!enabled) }

    LaunchedEffect(enabled) {
        if (!enabled) return@LaunchedEffect
        // 等一帧，避免卡片动画和首页首次组合/布局/绘制抢同一帧。
        withFrameNanos { }
        revealStarted = true
    }

    CompositionLocalProvider(LocalLaunchReveal provides revealStarted) {
        content()
    }
}

/** 首页内容块依次上浮 + 淡入，每块间隔 60ms；非冷启动时直接显示终态。 */
@Composable
fun StaggerReveal(index: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier = modifier.staggerReveal(index)) {
        content()
    }
}

/** [StaggerReveal] 的 Modifier 版本，方便直接挂到自带 modifier 参数的组件上。 */
@Composable
fun Modifier.staggerReveal(index: Int): Modifier {
    val reveal = LocalLaunchReveal.current
    val anim = remember { Animatable(if (reveal) 1f else 0f) }

    LaunchedEffect(reveal) {
        if (reveal && anim.value < 1f) {
            delay(index * 60L)
            anim.animateTo(1f, tween(durationMillis = 260, easing = FastOutSlowInEasing))
        }
    }

    return this.graphicsLayer {
        alpha = anim.value
        translationY = (1f - anim.value) * 20.dp.toPx()
    }
}
