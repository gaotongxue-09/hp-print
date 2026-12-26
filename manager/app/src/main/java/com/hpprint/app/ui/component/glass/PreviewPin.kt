package com.hpprint.app.ui.component.glass

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hpprint.app.ui.LocalUiMode
import com.hpprint.app.ui.UiMode
import com.hpprint.app.ui.util.pressShrink
import com.hpprint.app.ui.util.rememberEdgeHaptic
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 预览右上角的「固定」小胶囊按钮：钉住后预览常驻顶部，参数区独立滚动。
 * 交互与页面其它按钮一致：按压缩放 + 触感反馈，无灰色水波纹。
 */
@Composable
fun PreviewPinBadge(
    pinned: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isMiuix = LocalUiMode.current == UiMode.Miuix
    val onSurface = if (isMiuix) MiuixTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurface
    val haptic = rememberEdgeHaptic()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val bg by animateColorAsState(
        targetValue = when {
            pinned -> onSurface.copy(alpha = 0.14f)
            pressed -> onSurface.copy(alpha = 0.12f)
            else -> onSurface.copy(alpha = 0.06f)
        },
        animationSpec = tween(140),
        label = "previewPinBg",
    )
    val fg by animateColorAsState(
        targetValue = if (pinned) onSurface else onSurface.copy(alpha = 0.72f),
        animationSpec = tween(140),
        label = "previewPinFg",
    )
    Box(
        modifier = modifier
            .pressShrink()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(0.5.dp, onSurface.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
            .clickable(interactionSource = interaction, indication = null) {
                haptic()
                onToggle()
            }
            .padding(horizontal = 9.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (pinned) "已固定" else "固定",
            color = fg,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}
