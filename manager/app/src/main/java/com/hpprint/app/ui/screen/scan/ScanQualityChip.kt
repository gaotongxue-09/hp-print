package com.hpprint.app.ui.screen.scan

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hpprint.app.R
import com.hpprint.app.data.scan.camera.ScanQuality
import com.hpprint.app.data.scan.camera.ScanTier
import com.hpprint.app.ui.component.glass.GlassDialogActionButton
import com.hpprint.app.ui.component.glass.GlassDialogHost
import com.hpprint.app.ui.component.glass.glassMotionNode
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 取景页的扫描清晰度胶囊：显示当前档位，点击弹出玻璃选择面板。
 * 外观与底部设置行其他胶囊一致。
 */
@Composable
fun ScanQualityChip(
    tier: ScanTier,
    modifier: Modifier = Modifier,
    onChange: (ScanTier) -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = MiuixTheme.colorScheme
    var showDialog by remember { mutableStateOf(false) }

    CaptureSettingChip(
        text = stringResource(tier.labelRes),
        active = false,
        modifier = modifier,
    ) { showDialog = true }

    GlassDialogHost(
        show = showDialog,
        title = stringResource(R.string.hp_scan_quality_title),
        onDismissRequest = { showDialog = false },
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            ScanTier.entries.forEach { item ->
                val selected = item == tier
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .glassMotionNode(key = "dialog_tier_${item.name}", horizontalOnly = true, pressEffect = false)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            onChange(item)
                            showDialog = false
                        }
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(item.labelRes),
                        color = if (selected) colorScheme.primary else colorScheme.onSurface,
                        fontSize = 16.sp,
                    )
                    Text(
                        text = stringResource(
                            R.string.hp_scan_quality_px,
                            ScanQuality.megaPixels(context, item),
                        ),
                        color = if (selected) {
                            colorScheme.primary
                        } else {
                            colorScheme.onSurfaceVariantSummary
                        },
                        fontSize = 13.sp,
                    )
                }
            }
            GlassDialogActionButton(
                text = stringResource(R.string.hp_cancel),
                onClick = { showDialog = false },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
            )
        }
    }
}
