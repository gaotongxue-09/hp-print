package com.hpprint.app.data.model.hp

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Serializable
enum class PrintJobKind { IMAGE, PDF, TEXT, HTML, WEB, DOCX, XLSX, PPTX, OFD }

@Serializable
enum class PrintJobStatus { QUEUED, PRINTING, COMPLETED, FAILED, CANCELLED }

@Immutable
@Serializable
data class PrintJob(
    val id: String,
    val title: String,
    val printerId: String,
    val kind: PrintJobKind,
    val sourceUri: String = "",
    val pageCount: Int = 1,
    val copies: Int = 1,
    val colorMode: String = "color",
    val paperSize: String = "A4",
    val mediaType: String = "",
    val duplex: String = "off",
    /** true = 来自「打印照片」入口，图片走 JPEG 直发。 */
    val fromPhotoEntry: Boolean = false,
    /** true = 图片铺满纸张（裁切超出）；false = 完整放入纸张（不裁切）。仅打印文档入口选图片时可见。 */
    val scaleToPaper: Boolean = false,
    val status: PrintJobStatus = PrintJobStatus.QUEUED,
    val progress: Int = 0,
    val createdAt: Long = 0L,
    val finishedAt: Long = 0L,
)