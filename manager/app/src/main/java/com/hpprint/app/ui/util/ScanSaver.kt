package com.hpprint.app.ui.util

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream

/** 把扫描结果保存到系统相册 Pictures/HP打印。 */
object ScanSaver {

    fun saveBitmap(context: Context, bitmap: Bitmap, displayName: String): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return runCatching {
                val dir = LegacyStorage.dir(context, Environment.DIRECTORY_PICTURES, "HP打印")
                val file = File(dir, displayName)
                FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                LegacyStorage.notifyMedia(context, file)
                file.absolutePath
            }.getOrNull()
        }

        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/HP打印")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, values) ?: return null
        return runCatching {
            resolver.openOutputStream(uri)?.use {
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it)
            }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri.toString()
        }.getOrNull()
    }

    /** 把扫描得到的 PDF 复制到系统下载目录 Downloads/HP打印。 */
    fun savePdf(context: Context, source: String, displayName: String): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return runCatching {
                val dir = LegacyStorage.dir(context, Environment.DIRECTORY_DOWNLOADS, "HP打印")
                val file = File(dir, displayName)
                val input = if (source.startsWith("content://")) {
                    context.contentResolver.openInputStream(Uri.parse(source))
                } else {
                    java.io.FileInputStream(java.io.File(source))
                }
                input?.use { i -> FileOutputStream(file).use { o -> i.copyTo(o) } }
                    ?: return null
                LegacyStorage.notifyMedia(context, file)
                file.absolutePath
            }.getOrNull()
        }

        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, displayName)
            put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/HP打印")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = runCatching {
            resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        }.getOrNull() ?: return null
        return runCatching {
            val input = if (source.startsWith("content://")) {
                resolver.openInputStream(Uri.parse(source))
            } else {
                java.io.FileInputStream(java.io.File(source))
            }
            input?.use { i -> resolver.openOutputStream(uri)?.use { o -> i.copyTo(o) } }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri.toString()
        }.getOrNull()
    }

    fun copyUri(context: Context, source: Uri, displayName: String): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return runCatching {
                val dir = LegacyStorage.dir(context, Environment.DIRECTORY_PICTURES, "HP打印")
                val file = File(dir, displayName)
                context.contentResolver.openInputStream(source)?.use { input ->
                    FileOutputStream(file).use { output -> input.copyTo(output) }
                } ?: return null
                LegacyStorage.notifyMedia(context, file)
                file.absolutePath
            }.getOrNull()
        }

        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/HP打印")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, values) ?: return null
        return runCatching {
            resolver.openInputStream(source)?.use { input ->
                resolver.openOutputStream(uri)?.use { output -> input.copyTo(output) }
            }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri.toString()
        }.getOrNull()
    }
}
