package com.hpprint.app.data.scan.core

import android.content.Context
import android.graphics.Bitmap
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 一页扫描件：保存的是矫正后未加滤镜的原图，滤镜在显示/导出时应用 */
class Page(
    var file: File,
    var filter: Int = Filters.ORIGINAL,
    /** 未裁剪原图：首次裁切时建立，再次裁切时以它为底图，才能把裁切框往外扩回。 */
    var origin: File? = null,
    /** 相对 [origin] 的归一化裁剪矩形 [left, top, right, bottom]；null 表示满幅。 */
    var crop: FloatArray? = null,
    /** 滤镜强度 0..1 */
    var filterStrength: Float = 1f,
    /** 手动调节：亮度/对比度/饱和度 -1..1，锐度 0..1 */
    var brightness: Float = 0f,
    var contrast: Float = 0f,
    var saturation: Float = 0f,
    var sharpness: Float = 0f,
    /** 待定旋转/拉直角度（度）：只影响预览，离开旋转或保存/导出时才烘焙进 [file]。 */
    var rotation: Float = 0f,
    /** 原始未编辑底图：首次做几何编辑时建立，之后永不改写，供「重置」和「旋转始终基于原图」使用。 */
    var src: File? = null,
    /** 已经烘焙进 [file] 的累计旋转角度：再次旋转时以 [src] + 累计角度重算，避免反复裁切掉内容。 */
    var bakedAngle: Float = 0f,
) {
    /** 把另一页的滤镜与调节参数复制过来（替换页面文件时保留编辑效果） */
    fun copyEditsFrom(old: Page) {
        filter = old.filter
        filterStrength = old.filterStrength
        brightness = old.brightness
        contrast = old.contrast
        saturation = old.saturation
        sharpness = old.sharpness
    }
}

class Doc(
    val id: String,
    var name: String,
    val created: Long,
    val pages: MutableList<Page> = mutableListOf(),
    /** 文档类型：普通文档扫描 / 图片扫描 / 身份证复印，用于扫描历史分类。 */
    val type: String = TYPE_DOC,
) {
    companion object {
        const val TYPE_DOC = "doc"

        /** 图片扫描（打印机扫描输出照片、相册导入）：历史里归到「图片扫描」分类。 */
        const val TYPE_PHOTO = "photo"
        const val TYPE_IDCARD = "idcard"
    }
}

/**
 * 本地文档仓库，全部数据存在应用私有目录，不依赖账号或云服务。
 * 目录结构：files/scans/<docId>/page_x.jpg + files/scans/index.json
 */
class DocStore private constructor(private val context: Context) {

    private val root = File(context.filesDir, "scans").apply { mkdirs() }
    private val indexFile = File(root, "index.json")
    private var cache: MutableList<Doc>? = null

    companion object {
        @Volatile
        private var instance: DocStore? = null

        fun get(context: Context): DocStore =
            instance ?: synchronized(this) {
                instance ?: DocStore(context.applicationContext).also { instance = it }
            }

        fun defaultName(): String {
            val fmt = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)
            return "扫描 " + fmt.format(Date())
        }
    }

    fun docs(): MutableList<Doc> {
        cache?.let { return it }
        val list = mutableListOf<Doc>()
        if (indexFile.exists()) {
            try {
                val arr = JSONArray(indexFile.readText())
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val id = o.getString("id")
                    val name = o.optString("name", "扫描文档")
                    val created = o.optLong("created", System.currentTimeMillis())
                    val type = o.optString("type", Doc.TYPE_DOC)
                    val doc = Doc(id, name, created, type = type)
                    val pages = o.optJSONArray("pages") ?: JSONArray()
                    for (j in 0 until pages.length()) {
                        val po = pages.getJSONObject(j)
                        val f = File(root, po.getString("file"))
                        if (f.exists()) {
                            val originPath = po.optString("origin", "")
                            val origin = if (originPath.isNotEmpty()) {
                                File(root, originPath).takeIf { it.exists() }
                            } else null
                            val cropArr = po.optJSONArray("crop")
                            val crop = if (origin != null && cropArr != null && cropArr.length() == 4) {
                                FloatArray(4) { cropArr.optDouble(it).toFloat() }
                            } else null
                            doc.pages.add(
                                Page(
                                    f,
                                    po.optInt("filter", Filters.ORIGINAL),
                                    origin,
                                    crop,
                                    filterStrength = po.optDouble("strength", 1.0).toFloat(),
                                    brightness = po.optDouble("brightness", 0.0).toFloat(),
                                    contrast = po.optDouble("contrast", 0.0).toFloat(),
                                    saturation = po.optDouble("saturation", 0.0).toFloat(),
                                    sharpness = po.optDouble("sharpness", 0.0).toFloat(),
                                    rotation = po.optDouble("rotation", 0.0).toFloat(),
                                    src = po.optString("src", "")
                                        .takeIf { it.isNotEmpty() }
                                        ?.let { File(root, it).takeIf { f2 -> f2.exists() } },
                                    bakedAngle = po.optDouble("bakedAngle", 0.0).toFloat(),
                                )
                            )
                        }
                    }
                    if (doc.pages.isNotEmpty()) list.add(doc)
                }
            } catch (e: Exception) {
                // 索引损坏时忽略，重新开始
            }
        }
        list.sortByDescending { it.created }
        cache = list
        return list
    }

    fun persist() {
        val list = cache ?: return
        val arr = JSONArray()
        for (d in list) {
            val o = JSONObject()
            o.put("id", d.id)
            o.put("name", d.name)
            o.put("created", d.created)
            o.put("type", d.type)
            val pages = JSONArray()
            for (p in d.pages) {
                val po = JSONObject()
                po.put("file", p.file.relativeTo(root).path.replace('\\', '/'))
                po.put("filter", p.filter)
                if (p.filterStrength != 1f) po.put("strength", p.filterStrength.toDouble())
                if (p.brightness != 0f) po.put("brightness", p.brightness.toDouble())
                if (p.contrast != 0f) po.put("contrast", p.contrast.toDouble())
                if (p.saturation != 0f) po.put("saturation", p.saturation.toDouble())
                if (p.sharpness != 0f) po.put("sharpness", p.sharpness.toDouble())
                if (p.rotation != 0f) po.put("rotation", p.rotation.toDouble())
                if (p.bakedAngle != 0f) po.put("bakedAngle", p.bakedAngle.toDouble())
                p.src?.let { po.put("src", it.relativeTo(root).path.replace('\\', '/')) }
                p.origin?.let { po.put("origin", it.relativeTo(root).path.replace('\\', '/')) }
                p.crop?.takeIf { it.size == 4 }?.let { c ->
                    po.put("crop", JSONArray().apply { c.forEach { put(it.toDouble()) } })
                }
                pages.put(po)
            }
            o.put("pages", pages)
            arr.put(o)
        }
        try {
            indexFile.writeText(arr.toString())
        } catch (e: Exception) {
        }
    }

    fun createDoc(
        name: String = defaultName(),
        type: String = Doc.TYPE_DOC,
        id: String = "",
        created: Long = System.currentTimeMillis(),
    ): Doc {
        // 指定 id 时优先复用已存在的文档：旧历史记录反复打开不会生成多份副本
        if (id.isNotBlank()) docs().firstOrNull { it.id == id }?.let { return it }
        val docId = id.ifBlank { "d" + System.currentTimeMillis() }
        File(root, docId).mkdirs()
        val doc = Doc(docId, name, created, type = type)
        docs().add(0, doc)
        persist()
        return doc
    }

    fun findDoc(id: String): Doc? = docs().firstOrNull { it.id == id }

    /** 文档目录（图片 + 识别结果都在里面，删除文档时一并清掉） */
    fun docDir(doc: Doc): File = File(root, doc.id).apply { mkdirs() }

    fun readText(doc: Doc): String? {
        val f = File(docDir(doc), "ocr.txt")
        return if (f.exists()) runCatching { f.readText() }.getOrNull() else null
    }

    fun writeText(doc: Doc, text: String) {
        runCatching { File(docDir(doc), "ocr.txt").writeText(text) }
    }

    fun clearText(doc: Doc) {
        runCatching { File(docDir(doc), "ocr.txt").delete() }
    }

    fun addPage(doc: Doc, bitmap: Bitmap): Page? {
        val dir = File(root, doc.id).apply { mkdirs() }
        var n = doc.pages.size + 1
        var f = File(dir, "page_$n.jpg")
        while (f.exists()) {
            n++
            f = File(dir, "page_$n.jpg")
        }
        if (!BitmapUtil.saveJpeg(bitmap, f)) return null
        val page = Page(f, Filters.ORIGINAL)
        doc.pages.add(page)
        persist()
        return page
    }

    /** 直接把已有的图片文件收进文档（打印机扫描输出、旧记录迁移用），不重新编码。 */
    fun importPageFile(doc: Doc, src: File, move: Boolean = true): Page? {
        if (!src.exists() || src.length() == 0L) return null
        val dir = File(root, doc.id).apply { mkdirs() }
        var n = doc.pages.size + 1
        var f = File(dir, "page_$n.jpg")
        while (f.exists()) {
            n++
            f = File(dir, "page_$n.jpg")
        }
        val copied = try {
            src.copyTo(f, overwrite = true)
            true
        } catch (e: Exception) {
            false
        }
        if (!copied) {
            f.delete()
            return null
        }
        if (move) runCatching { src.delete() }
        val page = Page(f, Filters.ORIGINAL)
        doc.pages.add(page)
        persist()
        return page
    }

    /** 插入到指定位置（用于重新排序/重拍） */
    fun replacePage(doc: Doc, index: Int, bitmap: Bitmap): Page? {
        val dir = File(root, doc.id).apply { mkdirs() }
        val f = File(dir, "page_${System.currentTimeMillis()}.jpg")
        if (!BitmapUtil.saveJpeg(bitmap, f)) return null
        val old = doc.pages.getOrNull(index)
        val page = Page(f, old?.filter ?: Filters.ORIGINAL)
        old?.let { page.copyEditsFrom(it) }
        if (index in doc.pages.indices) {
            doc.pages[index] = page
            old?.file?.delete()
            old?.origin?.takeIf { it != old.file }?.delete()
        } else {
            doc.pages.add(page)
        }
        persist()
        return page
    }

    /** 用外部图片文件替换某一页（手动裁切后用），保留原来的滤镜设置 */
    fun replacePageFile(doc: Doc, index: Int, src: File): Page? {
        if (index !in doc.pages.indices) return null
        if (!src.exists() || src.length() == 0L) return null
        val dir = File(root, doc.id).apply { mkdirs() }
        val f = File(dir, "page_${System.currentTimeMillis()}.jpg")
        try {
            src.copyTo(f, overwrite = true)
            src.delete()
        } catch (e: Exception) {
            f.delete()
            return null
        }
        val old = doc.pages[index]
        val page = Page(f, old.filter)
        page.copyEditsFrom(old)
        doc.pages[index] = page
        old.file.delete()
        old.origin?.takeIf { it != old.file }?.delete()
        persist()
        return page
    }

    /**
     * 建立（或复用）该页的「原始未编辑底图」：首次做几何/旋转编辑时复制当前文件。
     * 之后所有旋转都从它按累计角度重算，二次调节仍然作用在同一张原图上。
     */
    fun ensureSrc(doc: Doc, index: Int): File? {
        val page = doc.pages.getOrNull(index) ?: return null
        page.src?.takeIf { it.exists() }?.let { return it }
        val dir = File(root, doc.id).apply { mkdirs() }
        val f = File(dir, "raw_${System.nanoTime()}.jpg")
        return runCatching {
            page.file.copyTo(f, overwrite = true)
            page.src = f
            persist()
            f
        }.getOrElse {
            f.delete()
            null
        }
    }

    /** 从原始底图恢复这一页（重置用）：清空裁切、旋转与累计角度。 */
    fun restoreSource(doc: Doc, index: Int): Boolean {
        val page = doc.pages.getOrNull(index) ?: return false
        val src = page.src?.takeIf { it.exists() } ?: return false
        val dir = File(root, doc.id).apply { mkdirs() }
        val f = File(dir, "page_${System.currentTimeMillis()}.jpg")
        val copied = runCatching { src.copyTo(f, overwrite = true) }.isSuccess
        if (!copied) {
            f.delete()
            return false
        }
        val old = page.file
        val oldOrigin = page.origin
        page.file = f
        page.origin = null
        page.crop = null
        page.rotation = 0f
        page.bakedAngle = 0f
        if (old != f) old.delete()
        oldOrigin?.takeIf { it != src }?.let { runCatching { it.delete() } }
        persist()
        return true
    }

    /**
     * 建立（或复用）该页的未裁剪原图基准：首次裁切时把当前页面文件复制一份。
     * 后续裁切都以它为底图，才能把裁切框重新扩回原始画面。
     */
    fun ensureOrigin(doc: Doc, index: Int): File? {
        val page = doc.pages.getOrNull(index) ?: return null
        page.origin?.takeIf { it.exists() }?.let { return it }
        val dir = File(root, doc.id).apply { mkdirs() }
        val f = File(dir, "${page.file.nameWithoutExtension}_src.jpg")
        return runCatching {
            page.file.copyTo(f, overwrite = true)
            page.origin = f
            persist()
            f
        }.getOrElse {
            f.delete()
            null
        }
    }

    /** 裁切写回：替换页面文件并登记原图基准与裁剪矩形（[crop] 为 null 表示满幅）。 */
    fun applyCropResult(doc: Doc, index: Int, bitmap: Bitmap, origin: File?, crop: FloatArray?): Boolean {
        val page = doc.pages.getOrNull(index) ?: return false
        val dir = File(root, doc.id).apply { mkdirs() }
        val f = File(dir, "page_${System.currentTimeMillis()}.jpg")
        if (!BitmapUtil.saveJpeg(bitmap, f)) return false
        val old = page.file
        page.file = f
        page.origin = origin
        page.crop = crop
        if (old != f && old != origin) old.delete()
        persist()
        return true
    }

    /** 裁切框拉到满幅：直接把原图基准恢复成页面文件，并清空裁切记录。 */
    fun restoreOriginal(doc: Doc, index: Int): Boolean {
        val page = doc.pages.getOrNull(index) ?: return false
        val origin = page.origin?.takeIf { it.exists() } ?: return false
        val dir = File(root, doc.id).apply { mkdirs() }
        val f = File(dir, "page_${System.currentTimeMillis()}.jpg")
        val copied = runCatching { origin.copyTo(f, overwrite = true) }.isSuccess
        if (!copied) {
            f.delete()
            return false
        }
        val old = page.file
        page.file = f
        page.origin = null
        page.crop = null
        if (old != f) old.delete()
        origin.delete()
        persist()
        return true
    }

    fun removePage(doc: Doc, index: Int) {
        val p = doc.pages.getOrNull(index) ?: return
        doc.pages.removeAt(index)
        p.file.delete()
        p.origin?.takeIf { it != p.file }?.delete()
        p.src?.takeIf { it != p.file }?.delete()
        persist()
    }

    fun movePage(doc: Doc, from: Int, to: Int) {
        if (from !in doc.pages.indices || to !in doc.pages.indices) return
        val p = doc.pages.removeAt(from)
        doc.pages.add(to, p)
        persist()
    }

    fun renameDoc(doc: Doc, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        doc.name = trimmed
        persist()
    }

    fun deleteDoc(doc: Doc) {
        doc.pages.forEach { it.file.delete() }
        File(root, doc.id).deleteRecursively()
        docs().remove(doc)
        persist()
    }
}
