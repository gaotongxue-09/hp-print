package com.hpprint.app.ui.screen.scan

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.graphics.Bitmap
import androidx.compose.animation.core.Easing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale

/** 取景页统一的强调色与底部控制台底色。 */
internal val ScanCaptureYellow = Color(0xFFFF453A)
private val ConsoleBg = Color(0xFF0A0A0A)

/**
 * 屏幕底部的控制台：圆角面板略微上叠取景区，包含设置行与主操作行。
 */
@Composable
internal fun CaptureConsole(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .offset(y = (-22).dp)
            .background(ConsoleBg, RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
            .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 10.dp),
        content = content,
    )
}

/** 设置行胶囊：等宽、34dp 高，激活时用黄色描边配色。 */
@Composable
internal fun CaptureSettingChip(
    text: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(17.dp))
            .background(
                if (active) ScanCaptureYellow.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.09f)
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (active) ScanCaptureYellow else Color.White.copy(alpha = 0.78f),
            fontSize = 12.sp,
            maxLines = 1,
        )
    }
}

/** 取景区底部的状态提示胶囊，[active] 表示当前已识别到文档边缘。 */
@Composable
internal fun CaptureHintRow(
    text: String,
    active: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.48f), RoundedCornerShape(50))
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(6.dp)
                .background(
                    if (active) ScanCaptureYellow else Color.White.copy(alpha = 0.4f),
                    CircleShape,
                )
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = text,
            color = Color.White.copy(alpha = 0.92f),
            fontSize = 12.sp,
            maxLines = 1,
        )
    }
}

@Composable
internal fun CaptureAlbumButton(
    label: String,
    modifier: Modifier = Modifier,
    thumbnail: Bitmap? = null,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier.width(60.dp).clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFFFDFCF6)),
            contentAlignment = Alignment.Center,
        ) {
            if (thumbnail != null) {
                Image(
                    bitmap = thumbnail.asImageBitmap(),
                    contentDescription = label,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Icon(
                    Icons.Rounded.PhotoLibrary,
                    contentDescription = label,
                    tint = Color(0xFF2A2A24),
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(label, color = Color.White.copy(alpha = 0.75f), fontSize = 11.sp, maxLines = 1)
    }
}

/** 复刻 docmode 快门：外环 0.95、内圆按下 0.65→0.55，140ms 减速回弹。 */
@Composable
internal fun ScanShutter(
    busy: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val decelerate = Easing { t -> 1f - (1f - t) * (1f - t) }
    val press by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = tween(durationMillis = 140, easing = decelerate),
        label = "scanShutterPress",
    )
    Box(
        modifier = modifier
            .size(78.dp)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = !busy,
                onClick = onClick,
            ),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val r = minOf(size.width, size.height) / 2f
            drawCircle(
                color = Color.White.copy(alpha = 1f - 0.25f * press),
                radius = r * 0.95f,
                center = Offset(cx, cy),
                style = Stroke(width = 3.dp.toPx()),
            )
            val inner = 0.65f + (0.55f - 0.65f) * press
            drawCircle(
                color = Color.White.copy(alpha = 1f - 0.08f * press),
                radius = r * inner,
                center = Offset(cx, cy),
            )
        }
    }
}

@Composable
internal fun CaptureShutter(
    busy: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .size(78.dp)
            .border(3.dp, Color.White, CircleShape)
            .padding(7.dp)
            .background(if (busy) Color(0xFF8A8A8A) else Color.White, CircleShape)
            .clickable(enabled = !busy, onClick = onClick),
    )
}

@Composable
internal fun CaptureDoneBadge(
    count: Int,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier.width(60.dp).clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .background(
                    if (count > 0) Color.White else Color.White.copy(alpha = 0.16f),
                    RoundedCornerShape(14.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "$count",
                color = if (count > 0) Color.Black else Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
            )
        }
        Spacer(Modifier.height(7.dp))
        Text(label, color = Color.White.copy(alpha = 0.75f), fontSize = 11.sp, maxLines = 1)
    }
}

/** 参考系统相机文档模式的顶部：左闪光灯、中收起胶囊、右识别状态点。 */
@Composable
internal fun ScanCameraTopBar(
    flashOn: Boolean,
    detected: Boolean,
    expanded: Boolean,
    onFlash: () -> Unit,
    onToggleSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "scanTopArrow",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding())
            .height(56.dp),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 18.dp)
                .size(40.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onFlash,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (flashOn) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(23.dp),
            )
        }
        // 设置胶囊：独立居中，不受左右控件宽度影响
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .height(32.dp)
                .widthIn(min = 72.dp)
                .clip(RoundedCornerShape(50))
                .background(Color(0xFF1F1F1F))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onToggleSettings,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier
                    .size(20.dp)
                    .rotate(arrowRotation),
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 18.dp)
                .size(9.dp)
                .background(
                    if (detected) Color(0xFF34C759) else Color.White.copy(alpha = 0.35f),
                    CircleShape,
                ),
        )
    }
}

/** 顶部胶囊展开后的设置面板：浮在取景区上方，不遮挡底部快门区。 */
@Composable
internal fun ScanTopSettingsPanel(
    expanded: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    AnimatedVisibility(
        visible = expanded,
        modifier = modifier.fillMaxWidth(),
        enter = fadeIn(tween(160)) + expandVertically(tween(180)),
        exit = fadeOut(tween(120)) + shrinkVertically(tween(160)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 28.dp)
                .background(Color(0xF2161616), RoundedCornerShape(22.dp))
                .padding(horizontal = 14.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
    }
}

/** 原图 / 黑白 / 增强 滤镜条。 */
@Composable
internal fun ScanFilterStrip(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(Color.Black.copy(alpha = 0.45f))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        labels.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (selected) Color.White else Color.Transparent)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onSelect(index) },
                    )
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            ) {
                Text(
                    text = label,
                    color = if (selected) Color(0xFF111111) else Color.White.copy(alpha = 0.85f),
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1,
                )
            }
        }
    }
}

/** 0.6 / 1x / 2 变焦条，选中为红色。 */
@Composable
internal fun ScanZoomStrip(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(28.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        labels.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Text(
                text = label,
                color = if (selected) ScanCaptureYellow else Color.White.copy(alpha = 0.9f),
                fontSize = if (selected) 15.sp else 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                modifier = Modifier
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onSelect(index) },
                    )
                    .padding(vertical = 6.dp, horizontal = 2.dp),
            )
        }
    }
}

/** 拍照 / 文档 模式栏已移除：本页固定为文档扫描，参数改由顶部胶囊展开。 */
