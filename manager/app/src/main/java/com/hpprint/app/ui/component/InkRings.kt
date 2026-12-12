package com.hpprint.app.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hpprint.app.data.model.hp.SupplyColor
import com.hpprint.app.data.model.hp.SupplyInfo
import com.hpprint.app.ui.hp.supplyColorHex
import com.hpprint.app.ui.hp.supplyColorLabel

/** 墨水量圆环：外圈按墨水颜色显示余量，环内显示百分比与颜色名称（首页与打印机详情共用）。 */
@Composable
fun InkRings(
    supplies: List<SupplyInfo>,
    secondaryColor: Color,
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val spacing = 10.dp
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val maxRingSize = if (supplies.size > 4) 64.dp else 74.dp
        val available = maxWidth - spacing * (supplies.size - 1).toFloat()
        val ringSize = minOf(maxRingSize, available / supplies.size.toFloat())
            .coerceAtLeast(40.dp)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            supplies.forEach { supply ->
                InkRing(
                    supply = supply,
                    secondaryColor = secondaryColor,
                    isDark = isDark,
                    ringSize = ringSize,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun InkRing(
    supply: SupplyInfo,
    secondaryColor: Color,
    isDark: Boolean,
    ringSize: Dp,
    modifier: Modifier = Modifier,
) {
    val color = inkRingColor(supply.color, isDark)
    val percent = supply.levelPercent.coerceIn(0, 100)
    Box(modifier = modifier, contentAlignment = Alignment.TopCenter) {
        Box(modifier = Modifier.size(ringSize), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = 7.5.dp.toPx()
                val inset = stroke / 2f
                val arcSize = Size(size.width - stroke, size.height - stroke)
                drawArc(
                    color = color.copy(alpha = 0.18f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke),
                )
                if (percent > 0) {
                    drawArc(
                        color = color,
                        startAngle = -90f,
                        sweepAngle = 360f * percent / 100f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                    )
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "$percent%",
                    color = color,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Text(
                    text = supplyColorLabel(supply.color),
                    color = secondaryColor,
                    fontSize = 11.sp,
                    maxLines = 1,
                )
            }
            if (supply.isLow) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(9.dp)
                        .background(Color(0xFFFF5C5C), CircleShape),
                )
            }
        }
    }
}

/** 墨色在不同主题下的可读版本：深色卡片上黑色用浅灰，浅色卡片上黄色加深。 */
private fun inkRingColor(color: SupplyColor, isDark: Boolean): Color = when (color) {
    SupplyColor.BLACK -> if (isDark) Color(0xFFD6D6D6) else Color(0xFF1F1F1F)
    SupplyColor.YELLOW -> if (isDark) Color(0xFFF2C744) else Color(0xFFC79A12)
    SupplyColor.PHOTO_BLACK -> if (isDark) Color(0xFF9A9A9A) else Color(0xFF5B5B5B)
    else -> supplyColorHex(color)
}
