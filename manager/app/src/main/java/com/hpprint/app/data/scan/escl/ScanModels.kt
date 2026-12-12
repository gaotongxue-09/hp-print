package com.hpprint.app.data.scan.escl
/**
 * eSCL 的进纸来源。线上值（ipp）就是 XML 里 `<pwg:InputSource>` 的取值，
 * 不要写 "ADF" / "Platen" 之外的自由命名 —— 设备只认 PWG 规范里的这两个词。
 */
enum class ScanSource(val wire: String) {
    PLATEN("Platen"),
    ADF("Feeder"),
}

/**
 * `GET {root}/ScannerCapabilities` 的解析结果。
 *
 * 几个字段的由来：
 * - maxWidth300 / maxHeight300：设备用 1/300 英寸为单位自报平板可扫区域
 *   （2550×3300 正好是 8.5×11in @300dpi），建扫描区域时直接透传；
 * - resolutions / colorModes / formats：填 UI 下拉框用，设备不支持的值发过去会被拒；
 * - version：设备自报的 eSCL 版本，回填到 ScanSettings/Version，比硬编码 "2.0" 稳。
 */
data class ScanCaps(
    val makeAndModel: String? = null,
    val hasPlaten: Boolean = false,
    val hasAdf: Boolean = false,
    /** 送稿器是否支持双面（ScannerCapabilities 里的 AdfDuplexInputCaps）。 */
    val hasAdfDuplex: Boolean = false,
    val maxWidth300: Int = 2550,
    val maxHeight300: Int = 3300,
    val resolutions: List<Int> = emptyList(),
    val colorModes: List<String> = emptyList(),
    val formats: List<String> = emptyList(),
    val version: String? = null,
) {
    /** UI 用：当前设备支持的最近似 300dpi 的分辨率。 */
    fun nearestResolution(target: Int = 300): Int =
        resolutions.minByOrNull { kotlin.math.abs(it - target) } ?: target
}

/**
 * 一次扫描任务的全部参数，字段与 HP 官方 ScanSettings 一一对应。
 *
 * @param compression eSCL CompressionFactor，1-100；数字越小压得越狠、文件越小、字迹越糊。
 * @param duplex 双面：HP 的写法是 InputSource=Feeder + 单独的 `<scan:Duplex>true`。
 * @param autoCrop 自动裁剪：开了之后 ScanRegions 的 MustHonor 会置 false，允许设备改写区域。
 * @param preview 预览扫描：HP 只在「平板 + 彩色 + 预览」这一种组合下发 Intent=Preview。
 * @param width300 / height300 扫描区域，单位 1/300 英寸；null 时用能力里的最大值。
 */
data class ScanOptions(
    val source: ScanSource = ScanSource.PLATEN,
    val dpi: Int = 300,
    val colorMode: String = "RGB24",
    val format: String = "image/jpeg",
    val compression: Int = 25,
    val duplex: Boolean = false,
    val autoCrop: Boolean = false,
    val autoDeskew: Boolean = false,
    val backgroundColorRemoval: Boolean = false,
    val width300: Int? = null,
    val height300: Int? = null,
    val preview: Boolean = false,
)

/** 一页扫描结果。bytes 是设备原样返回的图像，不做任何重编码。 */
data class ScanPage(
    val index: Int,
    val bytes: ByteArray,
    val mime: String,
) {
    val sizeKb: Int get() = bytes.size / 1024
}
