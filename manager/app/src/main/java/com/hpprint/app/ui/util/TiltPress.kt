package com.hpprint.app.ui.util

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer

/**
 * 按压倾斜反馈：Material 列表项用，观感对齐 Miuix 的 PressFeedbackType.Tilt。
 * 不消费触摸事件，仅观察 [interactionSource]，因此不影响原有的点击/长按。
 */
fun Modifier.tiltPress(
    interactionSource: InteractionSource,
    maxDegrees: Float = 4f,
    pressedScale: Float = 0.98f,
): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val progress by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = tween(durationMillis = if (pressed) 90 else 160),
        label = "tiltPress",
    )
    graphicsLayer {
        rotationX = maxDegrees * progress
        rotationY = -maxDegrees * progress
        val scale = 1f - (1f - pressedScale) * progress
        scaleX = scale
        scaleY = scale
        cameraDistance = 12f * density
    }
}
