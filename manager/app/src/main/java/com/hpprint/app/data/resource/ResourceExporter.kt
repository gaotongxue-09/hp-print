package com.hpprint.app.data.resource

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.hpprint.app.BuildConfig
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

/** 打印资源导出：PNG/JPEG/PDF 落盘、分享与打印缓存。 */
object ResourceExporter {

    private const val FOLDER = "HP Print/打印资源"

    fun renderBitmap(
        context: Context,
        toolId: String,
        params: Map<String, String>,
        extras: RenderExtras,
        dpi: Int = 300,
    ): Bitmap {
        val scale = dpi.coerceIn(72, 600) / 96f
        val (pageW, pageH) = ResourceRenderers.pageSize(ResourceParams(params))
        val width = (pageW * scale).roundToInt().coerceAtLeast(1)
        val height = (pageH * scale).roundToInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        canvas.scale(width / pageW, height / pageH)
        ResourceRenderers.draw(context, canvas, toolId, ResourceParams(params), extras)
        return bitmap
    }

    fun saveImage(
        context: Context,
        toolId: String,
        params: Map<String, String>,
        extras: RenderExtras,
        jpeg: Boolean,
    ): Uri? {
        val dpi = params["dpi"]?.toIntOrNull() ?: 300
        val bitmap = renderBitmap(context, toolId, params, extras, dpi)
        val name = "${ResourceCatalog.tool(toolId).name}-${System.currentTimeMillis()}"
        val mime = if (jpeg) "image/jpeg" else "image/png"
        val uri = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, "$name.${if (jpeg) "jpg" else "png"}")
                    put(MediaStore.Images.Media.MIME_TYPE, mime)
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$FOLDER")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val target = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return null
                resolver.openOutputStream(target)?.use {
                    bitmap.compress(if (jpeg) Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.PNG, 95, it)
                }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(target, values, null, null)
                target
            } else {
                val dir = File(
                    context.getExternalFilesDir(Environment.DIRECTORY_PICTURES),
                    "打印资源",
                ).apply { mkdirs() }
                val file = File(dir, "$name.${if (jpeg) "jpg" else "png"}")
                FileOutputStream(file).use {
                    bitmap.compress(if (jpeg) Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.PNG, 95, it)
                }
                FileProvider.getUriForFile(context, "${BuildConfig.APPLICATION_ID}.fileprovider", file)
            }
        }.getOrNull()
        bitmap.recycle()
        return uri
    }

    fun savePdf(
        context: Context,
        toolId: String,
        params: Map<String, String>,
        extras: RenderExtras,
    ): Uri? {
        val name = "${ResourceCatalog.tool(toolId).name}-${System.currentTimeMillis()}"
        val bytes = pdfBytes(context, toolId, params, extras)
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, "$name.pdf")
                    put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$FOLDER")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val target = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return null
                resolver.openOutputStream(target)?.use { it.write(bytes) }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(target, values, null, null)
                target
            } else {
                val dir = File(
                    context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS),
                    "打印资源",
                ).apply { mkdirs() }
                val file = File(dir, "$name.pdf")
                file.writeBytes(bytes)
                FileProvider.getUriForFile(context, "${BuildConfig.APPLICATION_ID}.fileprovider", file)
            }
        }.getOrNull()
    }

    fun pdfBytes(
        context: Context,
        toolId: String,
        params: Map<String, String>,
        extras: RenderExtras,
    ): ByteArray {
        val doc = PdfDocument()
        val rp = ResourceParams(params)
        val (pageW, pageH) = ResourceRenderers.pageSize(rp)
        // A4 300dpi 的 PDF 点尺寸：竖版 595×842，横版 842×595。
        val pdfW = if (pageW > pageH) 842 else 595
        val pdfH = if (pageW > pageH) 595 else 842
        val info = PdfDocument.PageInfo.Builder(pdfW, pdfH, 1).create()
        val page = doc.startPage(info)
        page.canvas.drawColor(Color.WHITE)
        page.canvas.scale(pdfW / pageW, pdfH / pageH)
        ResourceRenderers.draw(context, page.canvas, toolId, rp, extras)
        doc.finishPage(page)
        val file = File(context.cacheDir, "resource.pdf")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        val bytes = file.readBytes()
        file.delete()
        return bytes
    }

    /** 写入 cache，供分享/打印使用。 */
    fun cachePdf(
        context: Context,
        toolId: String,
        params: Map<String, String>,
        extras: RenderExtras,
    ): File {
        val file = File(context.cacheDir, "print-resource-${System.currentTimeMillis()}.pdf")
        file.writeBytes(pdfBytes(context, toolId, params, extras))
        return file
    }

    fun cacheImage(
        context: Context,
        toolId: String,
        params: Map<String, String>,
        extras: RenderExtras,
    ): File {
        val bitmap = renderBitmap(context, toolId, params, extras)
        val file = File(context.cacheDir, "print-resource-${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        return file
    }

    fun uriOf(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${BuildConfig.APPLICATION_ID}.fileprovider", file)

    fun share(context: Context, file: File, mime: String) {
        val uri = uriOf(context, file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "分享打印资源"))
    }
}
