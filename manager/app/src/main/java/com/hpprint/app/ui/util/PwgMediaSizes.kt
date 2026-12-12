package com.hpprint.app.ui.util

/**
 * PWG 5101.1 纸张关键字全表（120 条），逐条对齐 HP `ConstantsMediaSize`。
 *
 * 为什么需要这张表：IPP 的 `media` 只接受关键字，关键字里的物理尺寸是设备认的写法
 * （`iso_a4_210x297mm`、`na_index-4x6_4x6in`），自己拼错设备会回 0x0401。
 * 表的作用只有两个：把设备上报的关键字翻译成人看懂的标签，以及给 `media-size`
 * collection 提供 1/100mm 的物理尺寸。是否显示某个尺寸，永远由打印机上报决定。
 */
data class PwgMedia(
    val keyword: String,
    val widthMm: Float,
    val heightMm: Float,
    val label: String,
) {
    /** 自定义/卷筒等无固定尺寸的条目记 0，不参与尺寸换算。 */
    val known: Boolean get() = widthMm > 0f && heightMm > 0f

    /** HP 判据：宽度大于高度即横版条目。 */
    val landscape: Boolean get() = widthMm > heightMm
}

object PwgMediaSizes {

    val ALL: List<PwgMedia> = listOf(
        PwgMedia("iso_a0_841x1189mm", 841.0f, 1189.0f, "A0"),
        PwgMedia("iso_a1_594x841mm", 594.0f, 841.0f, "A1"),
        PwgMedia("iso_a10_26x37mm", 26.0f, 37.0f, "A10"),
        PwgMedia("iso_a2_420x594mm", 420.0f, 594.0f, "A2"),
        PwgMedia("na_a2_4.375x5.75in", 111.1f, 146.0f, "A2 信封（旧）"),
        PwgMedia("iso_a3_297x420mm", 297.0f, 420.0f, "A3"),
        PwgMedia("iso_a4_210x297mm", 210.0f, 297.0f, "A4"),
        PwgMedia("iso_a5_148x210mm", 148.0f, 210.0f, "A5"),
        PwgMedia("iso_a6_105x148mm", 105.0f, 148.0f, "A6"),
        PwgMedia("iso_a7_74x105mm", 74.0f, 105.0f, "A7"),
        PwgMedia("iso_a8_52x74mm", 52.0f, 74.0f, "A8"),
        PwgMedia("iso_a9_37x52mm", 37.0f, 52.0f, "A9"),
        PwgMedia("na_c_17x22in", 431.8f, 558.8f, "ANSI C"),
        PwgMedia("na_d_22x34in", 558.8f, 863.6f, "ANSI D"),
        PwgMedia("na_e_34x44in", 863.6f, 1117.6f, "ANSI E"),
        PwgMedia("asme_f_28x40in", 711.2f, 1016.0f, "ANSI F"),
        PwgMedia("na_arch-a_9x12in", 228.6f, 304.8f, "Arch A"),
        PwgMedia("na_arch-b_12x18in", 304.8f, 457.2f, "Arch B"),
        PwgMedia("na_arch-c_18x24in", 457.2f, 609.6f, "Arch C"),
        PwgMedia("na_arch-d_24x36in", 609.6f, 914.4f, "Arch D"),
        PwgMedia("na_arch-e_36x48in", 914.4f, 1219.2f, "Arch E"),
        PwgMedia("jis_b0_1030x1456mm", 1030.0f, 1456.0f, "JIS B0"),
        PwgMedia("jis_b1_728x1030mm", 728.0f, 1030.0f, "JIS B1"),
        PwgMedia("jis_b10_32x45mm", 32.0f, 45.0f, "JIS B10"),
        PwgMedia("jis_b2_515x728mm", 515.0f, 728.0f, "JIS B2"),
        PwgMedia("jis_b3_364x515mm", 364.0f, 515.0f, "JIS B3"),
        PwgMedia("jis_b4_257x364mm", 257.0f, 364.0f, "JIS B4"),
        PwgMedia("jis_b5_182x257mm", 182.0f, 257.0f, "JIS B5"),
        PwgMedia("jis_b6_128x182mm", 128.0f, 182.0f, "JIS B6"),
        PwgMedia("jis_b7_91x128mm", 91.0f, 128.0f, "JIS B7"),
        PwgMedia("jis_b8_64x91mm", 64.0f, 91.0f, "JIS B8"),
        PwgMedia("jis_b9_45x64mm", 45.0f, 64.0f, "JIS B9"),
        PwgMedia("na_tabloid_11x17in", 279.4f, 431.8f, "B Tabloid"),
        PwgMedia("jpn_chou2_119x277mm", 119.0f, 277.0f, "日式长 2 号"),
        PwgMedia("jpn_chou3_120x235mm", 120.0f, 235.0f, "日式长 3 号"),
        PwgMedia("jpn_chou4_90x205mm", 90.0f, 205.0f, "日式长 4 号"),
        PwgMedia("na_number-10_4.125x9.5in", 104.8f, 241.3f, "10 号信封"),
        PwgMedia("na_number-9_3.875x8.875in", 98.4f, 225.4f, "9 号信封"),
        PwgMedia("custom_size", 0f, 0f, "自定义尺寸"),
        PwgMedia("om_dai_pa_kai_275x395mm", 275.0f, 395.0f, "Dai Pa Kai"),
        PwgMedia("na_edp_11x14in", 279.4f, 355.6f, "EDP 11×14"),
        PwgMedia("na_personal_3.625x6.5in", 92.1f, 165.1f, "Envelope No 6 75"),
        PwgMedia("jis_exec_216x330mm", 216.0f, 330.0f, "Exec"),
        PwgMedia("na_executive_7.25x10.5in", 184.1f, 266.7f, "Executive"),
        PwgMedia("na_foolscap_8.5x13in", 215.9f, 330.2f, "Foolscap"),
        PwgMedia("na_govt-letter_8x10in", 203.2f, 254.0f, "政府信纸 8×10"),
        PwgMedia("na_govt_letter_8x10.5in", 203.2f, 266.7f, "政府信纸 8×10.5"),
        PwgMedia("jpn_hagaki_100x148mm", 100.0f, 148.0f, "日式明信片"),
        PwgMedia("na_index-3x5_3x5in", 76.2f, 127.0f, "3×5 索引卡"),
        PwgMedia("iso_dl_110x220mm", 110.0f, 220.0f, "DL 信封"),
        PwgMedia("iso_b0_1000x1414mm", 1000.0f, 1414.0f, "ISO B0"),
        PwgMedia("iso_b1_707x1000mm", 707.0f, 1000.0f, "ISO B1"),
        PwgMedia("iso_b2_500x707mm", 500.0f, 707.0f, "ISO B2"),
        PwgMedia("iso_b3_353x500mm", 353.0f, 500.0f, "ISO B3"),
        PwgMedia("iso_b4_250x353mm", 250.0f, 353.0f, "ISO B4"),
        PwgMedia("iso_b5_176x250mm", 176.0f, 250.0f, "ISO B5"),
        PwgMedia("iso_b6_125x176mm", 125.0f, 176.0f, "ISO B6"),
        PwgMedia("iso_b7_88x125mm", 88.0f, 125.0f, "ISO B7"),
        PwgMedia("iso_b8_62x88mm", 62.0f, 88.0f, "ISO B8"),
        PwgMedia("iso_b9_44x62mm", 44.0f, 62.0f, "ISO B9"),
        PwgMedia("iso_c0_917x1297mm", 917.0f, 1297.0f, "ISO C0"),
        PwgMedia("iso_c1_648x917mm", 648.0f, 917.0f, "ISO C1"),
        PwgMedia("iso_c10_28x40mm", 28.0f, 40.0f, "ISO C10"),
        PwgMedia("iso_c2_458x648mm", 458.0f, 648.0f, "ISO C2"),
        PwgMedia("iso_c3_324x458mm", 324.0f, 458.0f, "ISO C3"),
        PwgMedia("iso_c4_229x324mm", 229.0f, 324.0f, "ISO C4"),
        PwgMedia("iso_c5_162x229mm", 162.0f, 229.0f, "ISO C5"),
        PwgMedia("iso_c6_114x162mm", 114.0f, 162.0f, "ISO C6"),
        PwgMedia("iso_b10_31x44mm", 31.0f, 44.0f, "ISO C7"),
        PwgMedia("iso_c7_81x114mm", 81.0f, 114.0f, "ISO C8"),
        PwgMedia("iso_c9_40x57mm", 40.0f, 57.0f, "ISO C9"),
        PwgMedia("iso_ra3_305x430mm", 305.0f, 430.0f, "ISO Ra3"),
        PwgMedia("iso_ra4_215x305mm", 215.0f, 305.0f, "ISO Ra4"),
        PwgMedia("iso_sra3_320x450mm", 320.0f, 450.0f, "ISO Sra3"),
        PwgMedia("iso_sra4_225x320mm", 225.0f, 320.0f, "ISO Sra4"),
        PwgMedia("na_jr_letter_8x5in", 203.2f, 127.0f, "Jr Letter"),
        PwgMedia("om_jurro_ku_kai_198x275mm", 198.0f, 275.0f, "Jurro Ku Kai"),
        PwgMedia("om_16k_184x260mm", 184.0f, 260.0f, "K16 184×260mm"),
        PwgMedia("om_8k_260x369mm", 260.0f, 369.0f, "8K 260×369mm"),
        PwgMedia("jpn_kahu_240x322.1mm", 240.0f, 322.1f, "Kahu"),
        PwgMedia("jpn_kaku2_240x332mm", 240.0f, 332.0f, "日式角形 2 号"),
        PwgMedia("na_ledger_11x17in", 279.4f, 431.8f, "Ledger"),
        PwgMedia("architecture-a", 0f, 0f, "Legacy Arch A"),
        PwgMedia("architecture-b", 0f, 0f, "Legacy Arch B"),
        PwgMedia("iso_envelope_114x162mm", 114.0f, 162.0f, "Legacy ISO C6"),
        PwgMedia("oe_l_3.5x5in", 88.9f, 127.0f, "Legacy Photo L"),
        PwgMedia("na_legal_8.5x14in", 215.9f, 355.6f, "Legal"),
        PwgMedia("na_letter_8.5x11in", 215.9f, 279.4f, "Letter"),
        PwgMedia("na_invoice_5.5x8.5in", 139.7f, 215.9f, "5.5×8.5 小号"),
        PwgMedia("na_monarch_3.875x7.5in", 98.4f, 190.5f, "Monarch 信封"),
        PwgMedia("jpn_oufuku_148x200mm", 148.0f, 200.0f, "日式往复信封"),
        PwgMedia("om_pa_kai_267x389mm", 267.0f, 389.0f, "Pa Kai"),
        PwgMedia("om_small-photo_100x150mm", 100.0f, 150.0f, "10×15 照片"),
        PwgMedia("jpn_photo-2l_127x177.8mm", 127.0f, 177.8f, "Photo 2L"),
        PwgMedia("oe_photo_4x12in", 101.6f, 304.8f, "4×12 全景"),
        PwgMedia("oe_photo_4x5in", 101.6f, 127.0f, "4×5 照片"),
        PwgMedia("na_index-4x6_4x6in", 101.6f, 152.4f, "4×6 照片"),
        PwgMedia("oe_photo_4x8in", 101.6f, 203.2f, "4×8 照片"),
        PwgMedia("oe_photo_5x5in", 127.0f, 127.0f, "5×5 照片"),
        PwgMedia("na_5x7_5x7in", 127.0f, 177.8f, "5×7 照片"),
        PwgMedia("na_index-5x8_5x8in", 127.0f, 203.2f, "5×8 照片"),
        PwgMedia("oe_photo-l_3.5x5in", 88.9f, 127.0f, "Photo L"),
        PwgMedia("prc_2_102x176mm", 102.0f, 176.0f, "PRC 2"),
        PwgMedia("prc_3_125x176mm", 125.0f, 176.0f, "PRC 3"),
        PwgMedia("prc_4_110x208mm", 110.0f, 208.0f, "PRC 4"),
        PwgMedia("prc_5_110x220mm", 110.0f, 220.0f, "PRC 5"),
        PwgMedia("prc_6_120x320mm", 120.0f, 320.0f, "PRC 6"),
        PwgMedia("prc_7_160x230mm", 160.0f, 230.0f, "PRC 7"),
        PwgMedia("prc_8_120x309mm", 120.0f, 309.0f, "PRC 8"),
        PwgMedia("prc_9_229x324mm", 229.0f, 324.0f, "PRC 9"),
        PwgMedia("prc_1_102x165mm", 102.0f, 165.0f, "PRC 1"),
        PwgMedia("prc_10_324x458mm", 324.0f, 458.0f, "PRC 10"),
        PwgMedia("prc_16k_146x215mm", 146.0f, 215.0f, "PRC 16K"),
        PwgMedia("na_quarto_8x10in", 203.2f, 254.0f, "Quarto"),
        PwgMedia("om_16k_195x270mm", 195.0f, 270.0f, "正度 16K"),
        PwgMedia("roc_16k_7.75x10.75in", 196.8f, 273.1f, "正度 16K Inches"),
        PwgMedia("om_8k_270x390mm", 270.0f, 390.0f, "正度 8K"),
        PwgMedia("roc_8k_10.75x15.5in", 273.1f, 393.7f, "正度 8K Inches"),
        PwgMedia("na_super-b_13x19in", 330.2f, 482.6f, "Super B"),
        PwgMedia("jpn_you4_105x235mm", 105.0f, 235.0f, "日式洋 4 号"),
    )

    private val byKeyword: Map<String, PwgMedia> = ALL.associateBy { it.keyword }
    private val byLabel: Map<String, PwgMedia> = ALL.associateBy { it.label }

    private val MM_PATTERN = Regex("""_(\d+(?:\.\d+)?)x(\d+(?:\.\d+)?)mm""")
    private val IN_PATTERN = Regex("""_(\d+(?:\.\d+)?)x(\d+(?:\.\d+)?)in""")

    fun of(keyword: String?): PwgMedia? = keyword?.let { byKeyword[it] }

    fun ofLabel(label: String): PwgMedia? = byLabel[label]

    fun keywords(): List<String> = ALL.map { it.keyword }

    fun labels(): List<String> = ALL.map { it.label }

    /**
     * 关键字 → 表项。设备上报的写法并不统一（有时省掉尺寸后缀、有时带 -borderless），
     * 所以按「精确 → 去后缀 → 前缀 → 关键字尾部尺寸」四级回退。
     */
    fun match(keyword: String): PwgMedia? {
        val raw = keyword.trim()
        if (raw.isEmpty()) return null
        byKeyword[raw]?.let { return it }
        val stripped = raw
            .removeSuffix("-borderless")
            .removeSuffix("_borderless")
            .substringBefore("-borderless")
        byKeyword[stripped]?.let { return it }
        // 设备只发 `iso_a4` / `na_index-4x6` 这类短写法时，用前缀匹配最接近的表项
        ALL.firstOrNull { it.keyword.startsWith(stripped, ignoreCase = true) }
            ?.let { return it }
        ALL.firstOrNull { stripped.startsWith(it.keyword, ignoreCase = true) }
            ?.let { return it }
        val (w, h) = dimensions(stripped) ?: return null
        return PwgMedia(stripped, w, h, customLabel(w, h))
    }

    /** 从关键字尾部的 `_210x297mm` / `_4x6in` 解析物理尺寸，与内置表无关。 */
    fun dimensions(keyword: String): Pair<Float, Float>? {
        MM_PATTERN.find(keyword)?.let { m ->
            return m.groupValues[1].toFloat() to m.groupValues[2].toFloat()
        }
        IN_PATTERN.find(keyword)?.let { m ->
            return m.groupValues[1].toFloat() * 25.4f to m.groupValues[2].toFloat() * 25.4f
        }
        return null
    }

    fun customLabel(widthMm: Float, heightMm: Float): String {
        fun fmt(v: Float): String =
            if (v % 1f == 0f) v.toInt().toString() else String.format(java.util.Locale.US, "%.1f", v)
        return "自定义 ${fmt(widthMm)}×${fmt(heightMm)}mm"
    }
}
