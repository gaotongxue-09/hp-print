package com.hpprint.app.office

import android.content.Context
import android.net.Uri
import android.util.Log
import com.hpprint.app.data.model.hp.PrintJobKind
import java.io.File
import java.util.UUID

/**
 * Office(DOCX/XLSX/PPTX) → PDF 本地转换。
 *
 * 转换由 Rust 库 office2pdf（Apache-2.0，Typst 排版引擎）完成，源码见 office2pdf-jni/。
 * 转换失败、库未打包或文件损坏时统一返回 null，由调用方回退到原有渲染链路。
 */
object Office2Pdf {

    private const val TAG = "HpOffice2Pdf"

    /** 打印期间转换产物要被引擎读取，只有超过该年龄的临时文件才会被清理。 */
    private const val CACHE_MAX_AGE_MS = 30 * 60 * 1000L

    /** 当前设备/ABI 是否带有转换库。 */
    val isAvailable: Boolean = runCatching {
        System.loadLibrary("office2pdf_jni")
    }.onFailure {
        Log.w(TAG, "加载 liboffice2pdf_jni.so 失败: ${it.message}")
    }.isSuccess

    /**
     * 仅新版 OOXML 格式在支持范围内；doc/xls/ppt 老二进制格式仍走原有解析链路。
     */
    fun supports(kind: PrintJobKind): Boolean = isAvailable && when (kind) {
        PrintJobKind.DOCX, PrintJobKind.XLSX, PrintJobKind.PPTX -> true
        else -> false
    }

    /**
     * 把 [sourceUri] 指向的 Office 文件转换为缓存目录下的 PDF 文件。
     *
     * 调用方负责在打印结束后删除返回的文件。
     */
    fun convert(context: Context, sourceUri: String, kind: PrintJobKind): File? {
        if (!supports(kind)) return null
        val startedAt = System.currentTimeMillis()
        val dir = File(context.cacheDir, "office2pdf").apply { mkdirs() }
        cleanupStaleFiles(dir)
        val token = UUID.randomUUID().toString()
        val input = File(dir, "$token.${extensionOf(kind)}")
        val output = File(dir, "$token.pdf")
        return try {
            val uri = Uri.parse(sourceUri)
            val stream = if (uri.scheme == null || uri.scheme == "file") {
                File(uri.path ?: sourceUri).inputStream()
            } else {
                context.contentResolver.openInputStream(uri)
            } ?: return null
            stream.use { src -> input.outputStream().use { src.copyTo(it) } }

            nativeConvert(
                input.absolutePath,
                output.absolutePath,
                fontDirs(context),
                lastResortFamily(),
            )
            if (output.length() > 0L) {
                Log.d(
                    TAG,
                    "转换成功 kind=$kind 耗时=${System.currentTimeMillis() - startedAt}ms " +
                        "size=${output.length()}",
                )
                output
            } else {
                Log.w(TAG, "转换产物为空 kind=$kind")
                output.delete()
                null
            }
        } catch (t: Throwable) {
            Log.w(TAG, "转换失败 kind=$kind err=${t.javaClass.simpleName}: ${t.message}")
            runCatching { output.delete() }
            null
        } finally {
            runCatching { input.delete() }
        }
    }

    /** 清理历史遗留的转换产物，避免打印长期未返回时缓存无限增长。 */
    private fun cleanupStaleFiles(dir: File) {
        val now = System.currentTimeMillis()
        dir.listFiles()?.forEach { file ->
            if (now - file.lastModified() > CACHE_MAX_AGE_MS) {
                runCatching { file.delete() }
            }
        }
    }

    private fun extensionOf(kind: PrintJobKind): String = when (kind) {
        PrintJobKind.XLSX -> "xlsx"
        PrintJobKind.PPTX -> "pptx"
        else -> "docx"
    }

    /**
     * 字体目录：只搬运系统里真正需要的几款字体到缓存目录再交给 Typst，
     * 避免每次转换都扫描 /system/fonts 下上百个字体文件（明显拖慢转换）。
     */
    private fun fontDirs(context: Context): Array<String> {
        val dir = File(context.cacheDir, "office2pdf-fonts")
        if (dir.listFiles().isNullOrEmpty()) {
            dir.mkdirs()
            SYSTEM_FONTS.forEach { name ->
                val source = File("/system/fonts", name)
                if (source.isFile) {
                    runCatching { source.copyTo(File(dir, name), overwrite = true) }
                }
            }
        }
        return if (!dir.listFiles().isNullOrEmpty()) {
            arrayOf(dir.absolutePath)
        } else {
            arrayOf("/system/fonts")
        }
    }

    /** 系统上常见的西文 / 中文 / 日韩字体文件名。 */
    private val SYSTEM_FONTS = listOf(
        "Roboto-Regular.ttf", "Roboto-Bold.ttf", "Roboto-Italic.ttf",
        "Roboto-BoldItalic.ttf", "Roboto-Medium.ttf",
        "NotoSansCJK-Regular.ttc", "NotoSansCJK-Bold.ttc",
        "NotoSansSC-Regular.otf", "NotoSansSC-Bold.otf",
        "NotoSerifCJK-Regular.ttc", "DroidSansFallbackFull.ttf",
        "DroidSansMono.ttf", "CutiveMono.ttf",
    )

    /** 兜底字体家族：优先中文，未找到则不指定（交给 Typst 默认逻辑）。 */
    private fun lastResortFamily(): String {
        val candidates = listOf(
            "NotoSansCJK-Regular.ttc" to "Noto Sans CJK SC",
            "NotoSansSC-Regular.otf" to "Noto Sans SC",
            "NotoSansSC-Regular.ttf" to "Noto Sans SC",
            "DroidSansFallbackFull.ttf" to "Droid Sans Fallback",
        )
        for ((file, family) in candidates) {
            if (File("/system/fonts", file).exists()) return family
        }
        return ""
    }

    @JvmStatic
    private external fun nativeConvert(
        inputPath: String,
        outputPath: String,
        fontDirs: Array<String>,
        lastResortFamily: String,
    ): Int
}
