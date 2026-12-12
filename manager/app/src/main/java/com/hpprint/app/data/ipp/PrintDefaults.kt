package com.hpprint.app.data.ipp

import android.content.Context
import com.hpprint.app.HpPrintApplication
import com.hpprint.app.hpApp

/** 新建打印任务的默认参数；打印设置页打开时套用，仍可临时修改。 */
data class PrintDefaults(
    val paperSize: String = "A4",
    val mediaType: String = "",
    val tray: String = "",
    val colorMode: String = "color",
    val duplex: String = "off",
    val quality: Int = 4,
    val orientation: Int = 3,
    val copies: Int = 1,
    val borderless: Boolean = false,
)

object PrintDefaultsStore {
    private const val PREFS = "hp_print_defaults"

    private fun app(): HpPrintApplication? = runCatching { hpApp }.getOrNull()

    fun load(): PrintDefaults {
        val app = app() ?: return PrintDefaults()
        val p = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return PrintDefaults(
            paperSize = p.getString("paperSize", "A4") ?: "A4",
            mediaType = p.getString("mediaType", "") ?: "",
            tray = p.getString("tray", "") ?: "",
            colorMode = p.getString("colorMode", "color") ?: "color",
            duplex = p.getString("duplex", "off") ?: "off",
            quality = p.getInt("quality", 4),
            orientation = p.getInt("orientation", 3),
            copies = p.getInt("copies", 1),
            borderless = p.getBoolean("borderless", false),
        )
    }

    fun save(d: PrintDefaults) {
        val app = app() ?: return
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("paperSize", d.paperSize)
            .putString("mediaType", d.mediaType)
            .putString("tray", d.tray)
            .putString("colorMode", d.colorMode)
            .putString("duplex", d.duplex)
            .putInt("quality", d.quality)
            .putInt("orientation", d.orientation)
            .putInt("copies", d.copies)
            .putBoolean("borderless", d.borderless)
            .apply()
    }
}
