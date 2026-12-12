package com.hpprint.app.data.model.hp

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

/** eSCL 扫描能力（来自 /eSCL/ScannerCapabilities）。 */
@Immutable
@Serializable
data class ScanCaps(
    val known: Boolean = false,
    val platen: Boolean = true,
    val adf: Boolean = false,
    val adfDuplex: Boolean = false,
    val color: Boolean = true,
    val resolutions: List<Int> = listOf(200, 300, 600),
    val formats: List<String> = listOf("image/jpeg"),
    val maxWidth: Int = 0,
    val maxHeight: Int = 0,
    val version: String = "2.0",
)

/**
 * 打印机能力（来自 IPP Get-Printer-Attributes，缺失时用 printer-device-id 的 CMD 兜底）。
 * [known]=false 表示尚未成功探测，UI 按「未知=显示」处理。
 */
@Immutable
@Serializable
data class PrinterCaps(
    val known: Boolean = false,
    val color: Boolean = true,
    val duplex: Boolean = false,
    val media: List<String> = emptyList(),
    /** 当前纸盒已就绪的纸张（IPP media-ready）。 */
    val mediaReady: List<String> = emptyList(),
    /** 打印机默认纸张（IPP media-default）。 */
    val defaultMedia: String = "",
    /** 打印机支持的纸张类型（IPP media-type-supported）。 */
    val mediaTypes: List<String> = emptyList(),
    /** 打印机默认纸张类型（IPP media-type-default）。 */
    val defaultMediaType: String = "",
    /** 可选纸盒（IPP media-source-supported / native supported_media_trays）。 */
    val trays: List<String> = emptyList(),
    /** 默认纸盒（IPP media-source-default / native media_tray_default）。 */
    val defaultTray: String = "",
    /** 是否支持无边距（IPP borderless / native can_print_borderless）。 */
    val borderlessSupported: Boolean = false,
    /** 是否支持安全打印（PIN 取件）。 */
    val securePrintSupported: Boolean = false,
    /** 打印机要求 PIN/用户认证才能打印（enterprise）。 */
    val pinRequired: Boolean = false,
    /** PIN 允许的最小/最大长度；0 表示打印机未上报。 */
    val minPinLength: Int = 0,
    val maxPinLength: Int = 0,
    /** 可选颜色模式：color / grayscale。 */
    val colorModes: List<String> = emptyList(),
    /** native 上报的纸张名（可直接回填 PrintOptions.mediaSize）。 */
    val nativeMediaSizes: List<String> = emptyList(),
    val maxCopies: Int = 99,
    val qualities: List<Int> = listOf(3, 4, 5),
    val orientations: List<Int> = listOf(3, 4),
    val formats: List<String> = emptyList(),
    val deviceId: String = "",
    /** 能力来源：ipp / native。 */
    val capsSource: String = "ipp",
    val scan: ScanCaps = ScanCaps(),
) {
    fun supportsFormat(mime: String): Boolean =
        formats.any { it.equals(mime, ignoreCase = true) }

    fun supportsTray(name: String): Boolean = trays.any { it == name }
}

/** printer-device-id / SNMP device-id 解析（MFG:HP;MDL:xxx;CMD:PCLXL,PDF;）。 */
object HpDeviceId {

    fun parseModel(deviceId: String): String? =
        field(deviceId, "MDL")?.takeIf { it.isNotBlank() }

    /** 把 CMD 页面描述语言转成 IPP document-format 列表。 */
    fun formatsFromCmd(deviceId: String): List<String> {
        val cmd = field(deviceId, "CMD") ?: return emptyList()
        val tokens = cmd.split(',', ';').map { it.trim().uppercase() }.filter { it.isNotEmpty() }
        val out = linkedSetOf<String>()
        for (token in tokens) {
            when {
                token.contains("PDF") -> out.add("application/pdf")
                token.contains("PCLM") -> out.add("application/PCLm")
                token.contains("PWGRaster".uppercase()) -> out.add("image/pwg-raster")
                token.contains("APPLERASTER") -> out.add("image/urf")
                token.contains("PCLXL") -> out.add("application/vnd.hp-PCLXL")
                token.contains("PCL3GUI") -> out.add("application/vnd.hp-PCL")
            }
        }
        return out.toList()
    }

    private fun field(deviceId: String, key: String): String? =
        deviceId.split(';')
            .map { it.trim() }
            .firstOrNull { it.startsWith("$key:", ignoreCase = true) }
            ?.substringAfter(':')
            ?.trim()
}
