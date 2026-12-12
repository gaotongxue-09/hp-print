package com.hpprint.app.ui.util

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import java.io.File

/**
 * Android 10 以下的存储兼容层。
 *
 * API 29 起统一走 MediaStore；API 26~28 没有分区存储，
 * 优先写入公共目录（{@code Pictures/xxx}、{@code Download/xxx}），
 * 没有写权限时退回应用专属目录，保证功能不中断。
 */
object LegacyStorage {

    /** 取得可写的目录：优先公共目录，其次应用专属外部目录。 */
    fun dir(context: Context, environmentType: String, subDir: String): File {
        val publicDir = File(
            Environment.getExternalStoragePublicDirectory(environmentType),
            subDir
        )
        val publicOk = runCatching { publicDir.mkdirs(); publicDir.canWrite() }.getOrDefault(false)
        if (publicOk) return publicDir

        val appDir = File(
            context.getExternalFilesDir(environmentType) ?: context.filesDir,
            subDir
        )
        appDir.mkdirs()
        return appDir
    }

    /** 让公共目录里的新文件立刻出现在相册/文件管理里。 */
    fun notifyMedia(context: Context, file: File) {
        runCatching {
            MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), null, null)
        }
    }
}
