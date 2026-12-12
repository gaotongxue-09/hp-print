package com.hpprint.app.data.ipp

import android.content.Context
import com.hpprint.app.HpPrintApplication
import com.hpprint.app.data.model.hp.ScanCaps
import com.hpprint.app.hpApp

/** eSCL 扫描参数（分辨率 / 色彩 / 双面 / 输出格式）。 */
data class ScanSettings(
    val dpi: Int = 300,
    val colorMode: String = "RGB24",
    val duplex: Boolean = false,
    val format: String = "image/jpeg",
)

/**
 * 按扫描仪真实能力归一化参数（能力未知时原样返回）：
 *  - 无 ADF 双面时强制 duplex=false（否则会走送稿器等待纸张，出现扫描头停住/超时）；
 *  - dpi / 色彩 / 格式收敛到设备支持的集合。
 */
fun ScanSettings.normalizedFor(caps: ScanCaps?): ScanSettings {
    if (caps == null || !caps.known) return this
    val supportedDpi = listOf(150, 200, 300, 600).filter { it in caps.resolutions }
    val dpiOk = if (supportedDpi.isEmpty()) dpi else dpi.takeIf { it in supportedDpi } ?: supportedDpi.first()
    val colorOk = if (caps.color) colorMode else if (colorMode.equals("RGB24", true)) "Grayscale8" else colorMode
    val formatOk = when {
        caps.formats.any { it.equals(format, true) } -> format
        caps.formats.any { it.equals("image/jpeg", true) } -> "image/jpeg"
        caps.formats.any { it.equals("application/pdf", true) } -> "application/pdf"
        // 能力里没有我们支持的格式时保持原值，避免改成设备不认识的格式。
        else -> format
    }
    return copy(
        dpi = dpiOk,
        colorMode = colorOk,
        duplex = if (caps.adf && caps.adfDuplex) duplex else false,
        format = formatOk,
    )
}

object ScanSettingsStore {
    private const val PREFS = "hp_scan_settings"

    private fun app(): HpPrintApplication? = runCatching { hpApp }.getOrNull()

    fun load(): ScanSettings {
        val app = app() ?: return ScanSettings()
        val p = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return ScanSettings(
            dpi = p.getInt("dpi", 300),
            colorMode = p.getString("colorMode", "RGB24") ?: "RGB24",
            duplex = p.getBoolean("duplex", false),
            format = p.getString("format", "image/jpeg") ?: "image/jpeg",
        )
    }

    fun save(s: ScanSettings) {
        val app = app() ?: return
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt("dpi", s.dpi)
            .putString("colorMode", s.colorMode)
            .putBoolean("duplex", s.duplex)
            .putString("format", s.format)
            .apply()
    }

    /** 读取并按当前打印机扫描能力归一化；有变化时写回，避免旧设置（如 ADF 双面）长期残留。 */
    fun loadFor(caps: ScanCaps?): ScanSettings {
        val loaded = load()
        val normalized = loaded.normalizedFor(caps)
        if (normalized != loaded) save(normalized)
        return normalized
    }
}