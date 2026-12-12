package com.hpprint.app.ui.screen.print

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hpprint.app.data.resource.ResourceCatalog
import com.hpprint.app.data.resource.ResourceTool
import com.hpprint.app.ui.component.material.SegmentedColumn
import com.hpprint.app.ui.component.material.SegmentedListItem
import com.hpprint.app.ui.screen.resources.ResourceThumb
import com.hpprint.app.ui.util.rememberEdgeHaptic
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 打印页底部「打印资源」入口卡片展示的示例资源。 */
private val PRINT_RESOURCE_EXAMPLES = listOf(
    "hanzi",
    "pinyin",
    "alphabet",
    "kousuan",
    "color",
    "mandala",
    "wordsearch",
    "sudoku",
    "maze",
    "calendar",
)

@Composable
internal fun PrintResourceEntryCardMiuix(
    onOpenGallery: () -> Unit,
    onOpenResource: (String) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        ArrowPreference(
            title = "打印资源",
            onClick = onOpenGallery,
        )
        Column(modifier = Modifier.padding(bottom = 12.dp)) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(PRINT_RESOURCE_EXAMPLES, key = { it }) { id ->
                    ResourceExampleItem(
                        tool = ResourceCatalog.tool(id),
                        nameStyle = MiuixTheme.textStyles.body2,
                        nameColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        onClick = { onOpenResource(id) },
                    )
                }
            }
        }
    }
}

@Composable
internal fun PrintResourceEntryCardMaterial(
    onOpenGallery: () -> Unit,
    onOpenResource: (String) -> Unit,
) {
    SegmentedColumn(modifier = Modifier.fillMaxWidth()) {
        item {
            SegmentedListItem(
                onClick = onOpenGallery,
                headlineContent = { Text("打印资源") },
                trailingContent = {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
                },
            )
        }
        item {
            Column(modifier = Modifier.padding(bottom = 12.dp)) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(PRINT_RESOURCE_EXAMPLES, key = { it }) { id ->
                        ResourceExampleItem(
                            tool = ResourceCatalog.tool(id),
                            nameStyle = MaterialTheme.typography.bodySmall,
                            nameColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            onClick = { onOpenResource(id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ResourceExampleItem(
    tool: ResourceTool,
    nameStyle: TextStyle,
    nameColor: Color,
    onClick: () -> Unit,
) {
    val haptic = rememberEdgeHaptic()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = if (pressed) tween(70) else spring(dampingRatio = 0.6f, stiffness = 600f),
        label = "resourcePressScale",
    )
    Column(
        modifier = Modifier
            .width(88.dp)
            .scale(pressScale)
            .clickable(
                interactionSource = interaction,
                indication = null,
            ) {
                haptic()
                onClick()
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(116.dp),
            contentAlignment = Alignment.Center,
        ) {
            ResourceThumb(toolId = tool.id, modifier = Modifier.fillMaxHeight())
        }
        MiuixText(
            text = tool.name,
            style = nameStyle,
            color = nameColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
        )
    }
}
