package com.hpprint.app.data.scan.escl
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class SavedPage(
    val uri: Uri,
    val thumb: Bitmap,
    val name: String,
    val sizeBytes: Int,
)

/**
 * 扫描结果落盘。走 MediaStore 让扫描件直接出现在系统相册，
 * 不需要用户额外授权；Android 9 及以下退回公共 Pictures 目录。
 *
 * @param subFolder 相册里的子目录名，默认 "ScanKit"，移植时改成自己 App 的名字即可。
 */
object ScanStore {

    const val DEFAULT_FOLDER = "ScanKit"

    suspend fun save(
        context: Context,
        jpeg: ByteArray,
        index: Int,
        subFolder: String = DEFAULT_FOLDER,
    ): SavedPage = withContext(Dispatchers.IO) {
        val stamp = System.currentTimeMillis()
        val name = "Scan_${stamp}_${index + 1}.jpg"
        val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveViaMediaStore(context, jpeg, name, subFolder)
        } else {
            saveViaFile(jpeg, name, subFolder)
        }
        val thumb = decodeThumb(jpeg, jpeg.size)
        if (thumb.width <= 1 && thumb.height <= 1) {
            throw IllegalStateException("扫描图无法解码（收到 ${jpeg.size} 字节），可能是传输被中断")
        }
        SavedPage(
            uri = uri,
            thumb = thumb,
            name = name,
            sizeBytes = jpeg.size,
        )
    }

    private fun saveViaMediaStore(context: Context, bytes: ByteArray, name: String, folder: String): Uri {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(
                MediaStore.Images.Media.RELATIVE_PATH,
                Environment.DIRECTORY_PICTURES + File.separator + folder,
            )
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("无法写入相册")
        resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error("无法写入相册")
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        return uri
    }

    private fun saveViaFile(bytes: ByteArray, name: String, folder: String): Uri {
        val dir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
            folder,
        )
        if (!dir.exists()) dir.mkdirs()
        val file = File(dir, name)
        file.writeBytes(bytes)
        return Uri.fromFile(file)
    }

    /** 扫描件通常是 300dpi 的大图，缩略图必须降采样，否则列表会 OOM。 */
    fun decodeThumb(bytes: ByteArray, byteCount: Int, target: Int = 480): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, byteCount, bounds)

        var sample = 1
        while (bounds.outWidth / sample > target || bounds.outHeight / sample > target) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, byteCount, options)
            ?: return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        return applyExifRotation(bytes, bitmap)
    }

    private fun applyExifRotation(bytes: ByteArray, bitmap: Bitmap): Bitmap {
        val degrees = runCatching {
            val exif = ExifInterface(bytes.inputStream())
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)
        if (degrees == 0f) return bitmap
        val matrix = Matrix().apply { postRotate(degrees) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }
}
