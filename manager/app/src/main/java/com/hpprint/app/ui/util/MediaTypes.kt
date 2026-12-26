package com.hpprint.app.ui.util

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.hpprint.app.R

/** IPP media-type 的本地化与联动规则。空字符串表示「自动（打印机默认）」。 */
object MediaTypes {

    /** 标准 PWG 纸张类型前缀；HP 私有值（com.* 等）不展示、不下发。 */
    private val KNOWN_PREFIXES = listOf(
        "stationery", "photographic", "envelope", "labels", "cardstock",
        "transparency", "letterhead", "preprinted", "prepunched", "bond",
        "recycled", "rough", "vellum", "other",
    )

    fun isKnown(type: String): Boolean =
        type.isNotBlank() && KNOWN_PREFIXES.any { type.startsWith(it, ignoreCase = true) }

    /** 照片纸（photographic-*、glossy 等）。相纸双面会蹭脏，按官方默认（creative duplex photo 关闭）只允许单面。 */
    fun isPhotoMedia(type: String): Boolean {
        val n = type.lowercase()
        return n.contains("photo") || n.contains("glossy")
    }

    /** 只保留可本地化的标准类型，去掉厂商私有值，并按原顺序去重。 */
    fun filterSupported(types: List<String>): List<String> =
        types.filter { isKnown(it) }.distinct()

    fun preferredPhotoType(types: List<String>): String =
        types.firstOrNull { it.startsWith("photographic-glossy", ignoreCase = true) }
            ?: types.firstOrNull { it.startsWith("photographic", ignoreCase = true) }
            ?: ""

    /**
     * 纸张类型选择：
     * - 照片纸：自动切到打印机支持的照片纸类型；
     * - 普通纸：尊重用户已选类型（空字符串=自动，不下发 media-type），失效时回退打印机默认类型。
     */
    fun resolve(
        paperSize: String,
        saved: String,
        supported: List<String>,
        defaultType: String,
    ): String {
        if (PaperSizes.isPhoto(paperSize)) {
            preferredPhotoType(supported).takeIf { it.isNotBlank() }?.let { return it }
            saved.takeIf { it.isNotBlank() && it in supported }?.let { return it }
            return defaultType.takeIf { it in supported } ?: ""
        }
        if (saved.isBlank()) return ""
        // 从照片纸切回普通纸时，照片类型不再适用。
        val valid = saved.takeIf {
            it in supported && !it.startsWith("photographic", ignoreCase = true)
        }
        return valid ?: defaultType.takeIf { it in supported } ?: ""
    }

    /** 纸张类型联动的参数预设（移植官方 PaperTypePreset）。 */
    data class PaperPreset(
        val forceSimplex: Boolean = false,
        val quality: Int? = null,
        val preferBorderless: Boolean = false,
        val disableFitToPage: Boolean = false,
        val noteRes: Int? = null,
    )

    /** 按纸张类型返回需要联动的参数；普通纸返回空预设。 */
    fun presetFor(mediaType: String): PaperPreset {
        val n = mediaType.lowercase()
        return when {
            isPhotoMedia(mediaType) -> PaperPreset(
                forceSimplex = true,
                quality = 5,
                preferBorderless = true,
                noteRes = R.string.hp_preset_photo_note,
            )
            n.contains("label") -> PaperPreset(
                forceSimplex = true,
                quality = 4,
                disableFitToPage = true,
                noteRes = R.string.hp_preset_label_note,
            )
            n.contains("envelope") -> PaperPreset(
                forceSimplex = true,
                disableFitToPage = true,
                noteRes = R.string.hp_preset_envelope_note,
            )
            n.contains("cardstock") -> PaperPreset(
                forceSimplex = true,
                quality = 5,
                noteRes = R.string.hp_preset_cardstock_note,
            )
            n.contains("transparency") || n.contains("preprinted") || n.contains("letterhead") ->
                PaperPreset(
                    forceSimplex = true,
                    noteRes = R.string.hp_preset_simplex_note,
                )
            else -> PaperPreset()
        }
    }
}

@Composable
fun mediaTypeLabel(key: String): String = when {
    key.isBlank() -> stringResource(R.string.hp_media_type_auto)
    key.startsWith("photographic-glossy") -> stringResource(R.string.hp_media_type_photographic_glossy)
    key.startsWith("photographic-matte") -> stringResource(R.string.hp_media_type_photographic_matte)
    key.startsWith("photographic-satin") -> stringResource(R.string.hp_media_type_photographic_satin)
    key.startsWith("photographic-high-gloss") -> stringResource(R.string.hp_media_type_photographic_high_gloss)
    key.startsWith("photographic") -> stringResource(R.string.hp_media_type_photographic)
    key.startsWith("stationery-lightweight") -> stringResource(R.string.hp_media_type_stationery_light)
    key.startsWith("stationery-heavyweight") -> stringResource(R.string.hp_media_type_stationery_heavy)
    key.startsWith("stationery") -> stringResource(R.string.hp_media_type_stationery)
    key.startsWith("envelope") -> stringResource(R.string.hp_media_type_envelope)
    key.startsWith("labels") -> stringResource(R.string.hp_media_type_labels)
    key.startsWith("cardstock") -> stringResource(R.string.hp_media_type_cardstock)
    key.startsWith("transparency") -> stringResource(R.string.hp_media_type_transparency)
    key.startsWith("letterhead") -> stringResource(R.string.hp_media_type_letterhead)
    key.startsWith("preprinted") -> stringResource(R.string.hp_media_type_preprinted)
    key.startsWith("prepunched") -> stringResource(R.string.hp_media_type_prepunched)
    key.startsWith("bond") -> stringResource(R.string.hp_media_type_bond)
    key.startsWith("recycled") -> stringResource(R.string.hp_media_type_recycled)
    key.startsWith("rough") -> stringResource(R.string.hp_media_type_rough)
    key.startsWith("vellum") -> stringResource(R.string.hp_media_type_vellum)
    else -> key.substringAfterLast('.').ifBlank { key }
}
