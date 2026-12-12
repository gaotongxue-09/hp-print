package com.hpprint.app.ui.util

import com.hpprint.app.data.model.hp.PrinterCaps
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

/**
 * 打印纸张目录。
 *
 * 事实源只有一个：**打印机上报了什么**。本地 [PwgMediaSizes] 只负责把设备关键字
 * 翻译成展示名与物理尺寸，不用来"猜测支持哪些纸"。
 *
 * key 同时用于持久化、UI 展示与 IPP media 关键字匹配。
 * 照片纸（4×6 / 5×7 / 10×15 等）与文档纸放在同一列表里，不再单独维护「照片尺寸」。
 */
data class PaperSpec(
    val key: String,
    val keywords: List<String>,
    val widthMm: Float,
    val heightMm: Float,
    val photo: Boolean = false,
)

object PaperSizes {

    const val DEFAULT = "A4"

    /** 老版本持久化的 key → PWG 关键字，保证升级后旧设置不失效。 */
    private val LEGACY_ALIASES: Map<String, String> = mapOf(
        "A4" to "iso_a4_210x297mm",
        "A3" to "iso_a3_297x420mm",
        "A5" to "iso_a5_148x210mm",
        "B5" to "iso_b5_176x250mm",
        "Letter" to "na_letter_8.5x11in",
        "Legal" to "na_legal_8.5x14in",
        "Tabloid" to "na_tabloid_11x17in",
        "3x5" to "na_index-3x5_3x5in",
        "4x6" to "na_index-4x6_4x6in",
        "5x7" to "na_5x7_5x7in",
    )

    private fun isPhoto(keyword: String, label: String): Boolean =
        keyword.contains("photo", ignoreCase = true) ||
            label.contains("照片") ||
            label.contains("索引卡")

    /** 全量目录（120 条），仅用于「设备上报的关键字 → 展示名」翻译。 */
    val ALL: List<PaperSpec> = PwgMediaSizes.ALL.map { m ->
        PaperSpec(
            key = m.label,
            keywords = listOf(m.keyword),
            widthMm = m.widthMm,
            heightMm = m.heightMm,
            photo = isPhoto(m.keyword, m.label),
        )
    }

    /** 设备上报了表里没有的关键字时，动态生成并缓存，避免每次重新解析。 */
    private val extras = ConcurrentHashMap<String, PaperSpec>()

    val KEYS: List<String> = ALL.map { it.key }

    private fun fromMedia(media: PwgMedia): PaperSpec = PaperSpec(
        key = media.label,
        keywords = listOf(media.keyword),
        widthMm = media.widthMm,
        heightMm = media.heightMm,
        photo = isPhoto(media.keyword, media.label),
    )

    fun byKey(key: String): PaperSpec? {
        if (key.isBlank()) return null
        LEGACY_ALIASES[key]?.let { keyword ->
            PwgMediaSizes.of(keyword)?.let { return fromMedia(it) }
        }
        ALL.firstOrNull { it.key == key }?.let { return it }
        extras[key]?.let { return it }
        // 兼容「设备关键字直接当 key 用」的场景
        PwgMediaSizes.of(key)?.let { return fromMedia(it) }
        return PwgMediaSizes.match(key)?.let { fromMedia(it) }
    }

    fun isPhoto(key: String): Boolean = byKey(key)?.photo == true

    /** 作为 [PhotoSizes] 使用时的物理尺寸；非照片纸返回 null。 */
    fun photoSize(key: String): PhotoSize? = byKey(key)?.takeIf { it.photo }?.let {
        PhotoSize(it.key, it.widthMm, it.heightMm)
    }

    /** 设备上报的关键字 → 本项目 key（展示名）；无法识别时返回自定义尺寸 key。 */
    fun keyOf(media: String): String? {
        val media1 = media.trim()
        if (media1.isEmpty() || media1.equals("none", ignoreCase = true)) return null
        val matched = PwgMediaSizes.match(media1) ?: return null
        PwgMediaSizes.of(matched.keyword)?.let { return it.label }
        // 表里没有：登记为自定义尺寸项，后续 byKey 可解析
        val spec = fromMedia(matched)
        extras[spec.key] = spec
        return spec.key
    }

    /**
     * 打印机上报的可选纸张。
     *
     * 顺序按「当前纸盒已就绪 → 默认纸 → 其余支持项」，因为用户最可能选的就是盒里那张。
     * 能力未知时只给 A4/Letter 两个安全项——不假装支持本地全表。
     */
    fun supportedKeys(caps: PrinterCaps?): List<String> {
        if (caps == null || !caps.known) return fallbackKeys(null)
        val reported = buildList {
            addAll(caps.mediaReady)
            if (caps.defaultMedia.isNotBlank()) add(caps.defaultMedia)
            addAll(caps.media)
        }
        if (reported.isEmpty()) return fallbackKeys(caps)
        val keys = LinkedHashSet<String>()
        reported.forEach { media -> keyOf(media)?.let { keys.add(it) } }
        return keys.toList().ifEmpty { fallbackKeys(caps) }
    }

    private fun fallbackKeys(caps: PrinterCaps?): List<String> {
        if (caps != null && caps.defaultMedia.isNotBlank()) {
            keyOf(caps.defaultMedia)?.let { return listOf(it) }
        }
        return listOf(DEFAULT, "Letter")
    }

    /**
     * 默认纸张：优先使用打印机「当前纸盒已就绪」的尺寸（media-ready），
     * 其次打印机默认尺寸（media-default），再次已保存值，最后第一项支持纸张。
     */
    fun resolveDefaultKey(caps: PrinterCaps?, saved: String = ""): String {
        val supported = supportedKeys(caps)
        caps?.mediaReady?.firstNotNullOfOrNull { keyOf(it) }
            ?.takeIf { it in supported }
            ?.let { return it }
        keyOf(caps?.defaultMedia.orEmpty())
            ?.takeIf { it in supported }
            ?.let { return it }
        saved.takeIf { it in supported }?.let { return it }
        // 老 key 迁移：B5 / 4x6 之类的保存值换成新展示名
        byKey(saved)?.key?.takeIf { it in supported }?.let { return it }
        return supported.firstOrNull() ?: DEFAULT
    }

    /**
     * 打印机「当前纸盒已就绪」的纸张 key（IPP media-ready）。
     * 为空表示设备没上报，此时不做纸张一致性校验。
     */
    fun readyKeys(caps: PrinterCaps?): Set<String> =
        caps?.mediaReady.orEmpty().mapNotNull { keyOf(it) }.toSet()

    fun widthMils(key: String): Int {
        val mm = (byKey(key)?.widthMm ?: 0f).takeIf { it > 0f } ?: 210f
        return (mm / 25.4f * 1000f).roundToInt().coerceAtLeast(1)
    }

    fun heightMils(key: String): Int {
        val mm = (byKey(key)?.heightMm ?: 0f).takeIf { it > 0f } ?: 297f
        return (mm / 25.4f * 1000f).roundToInt().coerceAtLeast(1)
    }

    /** 设备上报里与该纸相关的候选写法（含 -borderless 变体）。 */
    private fun candidatesFor(spec: PaperSpec, caps: PrinterCaps?): List<String> {
        val base = spec.keywords.firstOrNull() ?: return emptyList()
        return caps?.media.orEmpty().filter { media ->
            media.equals(base, ignoreCase = true) ||
                media.startsWith(base, ignoreCase = true) ||
                base.startsWith(media, ignoreCase = true)
        }
    }

    /** 项目纸张 key → native 上报名（用于 PrintOptions.mediaSize(name)）。 */
    fun nativeName(key: String, caps: PrinterCaps?): String {
        val spec = byKey(key) ?: return ""
        val names = caps?.nativeMediaSizes.orEmpty()
        if (names.isEmpty()) return ""
        val base = spec.keywords.firstOrNull().orEmpty()
        names.firstOrNull { it.equals(base, ignoreCase = true) }?.let { return it }
        names.firstOrNull { it.startsWith(base, ignoreCase = true) }?.let { return it }
        names.firstOrNull { base.startsWith(it, ignoreCase = true) }?.let { return it }
        return names.firstOrNull { name ->
            spec.keywords.any { kw -> name.startsWith(kw.take(5), ignoreCase = true) }
        } ?: ""
    }

    /**
     * 项目纸张 key → IPP media 关键字。
     *
     * 优先用设备真正上报过的写法；无边距时优先挑带 -borderless 的变体。
     * 都取不到时回落到 PWG 标准关键字（绝大多数 HP 固件都认）。
     */
    fun ippMedia(key: String, borderless: Boolean, caps: PrinterCaps?): String {
        val spec = byKey(key) ?: return "iso_a4"
        val base = spec.keywords.firstOrNull() ?: "iso_a4"
        val candidates = candidatesFor(spec, caps)
        if (borderless) {
            candidates.firstOrNull { it.contains("borderless", ignoreCase = true) }?.let { return it }
        }
        candidates.firstOrNull { !it.contains("borderless", ignoreCase = true) }?.let { return it }
        // 能力未知时退回短关键字（iso_a4 / na_letter），老固件只认这种写法。
        return shortKeyword(base)
    }

    /** 去掉关键字尾部的 `_210x297mm` / `_4x6in` 尺寸后缀。 */
    private fun shortKeyword(keyword: String): String =
        keyword.replace(Regex("""_\d+(?:\.\d+)?x\d+(?:\.\d+)?(?:mm|in)$"""), "")

    /** 该纸张的物理尺寸（mm）；未知尺寸返回 null，调用方不要瞎猜。 */
    fun dimensionsMm(key: String): Pair<Float, Float>? {
        val spec = byKey(key) ?: return null
        if (spec.widthMm <= 0f || spec.heightMm <= 0f) return null
        return spec.widthMm to spec.heightMm
    }
}
