package com.hpprint.app.ui.component

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.ui.graphics.vector.ImageVector
import com.hpprint.app.data.model.hp.PrintJobKind

/**
 * 打印任务类型图标：同一个任务在首页、打印页、打印历史里必须显示同一个图标。
 *
 * 因此图标只由 [PrintJobKind] 决定，不允许各处再按入口或状态自行写死。
 */
fun PrintJobKind.icon(): ImageVector = when (this) {
    PrintJobKind.IMAGE -> Icons.Rounded.Image
    PrintJobKind.PDF -> Icons.Rounded.PictureAsPdf
    PrintJobKind.TEXT -> Icons.AutoMirrored.Rounded.Article
    PrintJobKind.HTML, PrintJobKind.WEB -> Icons.Rounded.Language
    PrintJobKind.DOCX -> Icons.Rounded.Description
    PrintJobKind.XLSX -> Icons.Rounded.TableChart
    PrintJobKind.PPTX -> Icons.Rounded.Slideshow
    PrintJobKind.OFD -> Icons.Rounded.Description
}
