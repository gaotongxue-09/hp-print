package com.hpprint.app.ui.navigation3

import android.os.Parcelable
import kotlinx.parcelize.Parcelize
import kotlinx.serialization.Serializable
import top.yukonga.miuix.kmp.nav.core.NavKey

/** 单个待打印文件（kind 用 String 避免枚举跨 Parcelable 传输的序列化问题）。 */
@Parcelize
@Serializable
data class PrintFile(
    val kind: String,
    val sourceUri: String = "",
    val title: String = "",
    /** true 表示来自「打印照片」入口，走 JPEG 直发；false 表示文档入口，图片转 PDF。 */
    val fromPhotoEntry: Boolean = false,
    /** false = 该文件固定按有边距打印（证件照排版），不显示也不允许无边距。 */
    val allowBorderless: Boolean = true,
) : Parcelable

/**
 * 惠普打印机 APP 的类型安全导航键。
 * kind 用 String 而非枚举，避免枚举跨 Parcelable 传输的序列化问题。
 */
@Serializable
sealed interface Route : NavKey, Parcelable {
    @Parcelize
    @Serializable
    data object Main : Route

    @Parcelize
    @Serializable
    data object Home : Route

    @Parcelize
    @Serializable
    data object Print : Route

    @Parcelize
    @Serializable
    data object Scan : Route

    @Parcelize
    @Serializable
    data object Settings : Route

    @Parcelize
    @Serializable
    data object About : Route

    @Parcelize
    @Serializable
    data object ColorPalette : Route

    @Parcelize
    @Serializable
    data object AddPrinter : Route

    @Parcelize
    @Serializable
    data class PrinterDetail(val printerId: String) : Route

    @Parcelize
    @Serializable
    data class PrintSetup(
        val files: List<PrintFile> = emptyList(),
        val webUrl: String = "",
    ) : Route

    /** 打印历史二级页：按日期 / 按文档格式分类查看。 */
    @Parcelize
    @Serializable
    data object PrintHistory : Route

    /** 扫描历史二级页：全部 / 文档扫描 / 图片扫描 / 身份证。 */
    @Parcelize
    @Serializable
    data object ScanHistory : Route

    @Parcelize
    @Serializable
    data class PrintPreview(
        val files: List<PrintFile> = emptyList(),
        val webUrl: String = "",
        /** 与打印设置保持一致：custom 时预览只显示 pageStart..pageEnd 这些页。 */
        val pageRange: String = "all",
        val pageStart: Int = 1,
        val pageEnd: Int = 1,
        /** 预览按打印纸张生成 PDF（图片/文本），保证与打印结果一致。 */
        val paperSize: String = "A4",
        /** 图片按「缩放至当前纸张大小」排版时，预览同样铺满裁切；默认完整放入。 */
        val scaleToPaper: Boolean = false,
    ) : Route

    @Parcelize
    @Serializable
    data class ScanPreview(
        val imageUri: String,
        /** 是否做自动裁边/透视校正；打印机扫描件与历史记录已是平整页面，无需校正。 */
        val autoRectify: Boolean = true,
    ) : Route

    /** 打印机扫描结果（一次任务的全部页）：翻页查看、保存、逐页删除、整份打印。 */
    @Parcelize
    @Serializable
    data class ScanResult(val pages: List<String> = emptyList()) : Route

    @Parcelize
    @Serializable
    data class ManualDuplexConfirm(val title: String) : Route

    @Parcelize
    @Serializable
    data object ScanSettings : Route

    /** 默认打印设置：新建打印任务的纸张/颜色/双面/质量/方向/份数与 HP 原生引擎开关。 */
    @Parcelize
    @Serializable
    data object PrintDefaults : Route

    @Parcelize
    @Serializable
    data object IdPhoto : Route

    /** 证件扫描 / 复印：整合身份证复印与证件打印（相机、打印机扫描仪、相册三种来源）。 */
    @Parcelize
    @Serializable
    data object CertScan : Route

    /** 已加密保存的证件历史：预览、重命名、删除，点击条目回传给证件扫描页载入。 */
    @Parcelize
    @Serializable
    data object CertHistory : Route

    /** 相机文档扫描（多页）；[docId] 为空表示新建文档，否则继续追加到已有文档。 */
    @Parcelize
    @Serializable
    data class ScanCamera(val docId: String = "") : Route

    /** 多页扫描文档查看/编辑页。 */
    @Parcelize
    @Serializable
    data class ScanDoc(val docId: String) : Route

    /** 扫描文档文字识别页。 */
    @Parcelize
    @Serializable
    data class ScanOcr(val docId: String) : Route

    /** 纸张模板库（二级页，双列缩略图 + 搜索）。 */
    @Parcelize
    @Serializable
    data object PaperTemplateGallery : Route

    /** 纸张模板参数调整页；[typeKey] 为 PaperType.key，空串表示默认模板。 */
    @Parcelize
    @Serializable
    data class PaperTemplate(val typeKey: String = "") : Route

    /** 打印资源总览（21 个原生生成工具）。 */
    @Parcelize
    @Serializable
    data object PrintResources : Route

    /** 打印资源工具编辑页；[toolId] 对应 ResourceCatalog。 */
    @Parcelize
    @Serializable
    data class PrintResourceTool(val toolId: String) : Route
}