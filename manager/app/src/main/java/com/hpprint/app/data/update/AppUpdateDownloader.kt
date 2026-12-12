package com.hpprint.app.data.update

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.hpprint.app.R
import com.hpprint.app.hpApp

/** 启动应用更新下载：前台服务会在通知栏实时展示下载进度。 */
object AppUpdateDownloader {

    private const val NOTIFICATION_PERMISSION_REQUEST = 4301

    fun start(context: Context, url: String, versionName: String) {
        if (url.isBlank()) return
        requestNotificationPermission()
        val intent = Intent(context, AppUpdateService::class.java).apply {
            action = AppUpdateService.ACTION_START
            putExtra(AppUpdateService.EXTRA_URL, url)
            putExtra(AppUpdateService.EXTRA_VERSION, versionName)
        }
        ContextCompat.startForegroundService(context, intent)
        Toast.makeText(context, R.string.update_download_started, Toast.LENGTH_SHORT).show()
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(
            hpApp,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) return
        hpApp.currentActivity?.requestPermissions(
            arrayOf(Manifest.permission.POST_NOTIFICATIONS),
            NOTIFICATION_PERMISSION_REQUEST,
        )
    }
}
