package com.hpprint.app.data.update

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import com.hpprint.app.BuildConfig
import com.hpprint.app.R
import com.hpprint.app.hpApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.Request
import java.io.File
import java.io.IOException

/**
 * 应用更新下载服务：下载 APK 时在通知栏实时展示进度，下载完成后点击通知即可安装。
 */
class AppUpdateService : Service() {

    companion object {
        private const val CHANNEL_ID = "app_update_channel"
        private const val PROGRESS_NOTIFICATION_ID = 7201
        private const val RESULT_NOTIFICATION_ID = 7202

        const val ACTION_START = "com.hpprint.app.action.APP_UPDATE_START"
        const val ACTION_CANCEL = "com.hpprint.app.action.APP_UPDATE_CANCEL"
        const val EXTRA_URL = "url"
        const val EXTRA_VERSION = "version"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var downloadJob: Job? = null
    private var downloadCall: Call? = null
    private var downloadRun = 0
    private lateinit var notificationManager: NotificationManager

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(NotificationManager::class.java)
        notificationManager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.update_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            )
        )
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val url = intent.getStringExtra(EXTRA_URL).orEmpty()
                val version = intent.getStringExtra(EXTRA_VERSION).orEmpty()
                if (url.isBlank()) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                notificationManager.cancel(RESULT_NOTIFICATION_ID)
                startForegroundCompat(buildProgressNotification(version, 0, indeterminate = true))
                startDownload(url, version)
            }

            ACTION_CANCEL -> {
                downloadJob?.cancel()
                downloadCall?.cancel()
                notificationManager.cancel(PROGRESS_NOTIFICATION_ID)
                stopForegroundAndSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun startDownload(url: String, version: String) {
        downloadJob?.cancel()
        downloadCall?.cancel()
        downloadCall = null
        val run = ++downloadRun
        downloadJob = scope.launch {
            var partial: File? = null
            try {
                val dir = File(cacheDir, "updates").apply { mkdirs() }
                val apkName = "HP_Print_update_${version.ifBlank { "latest" }}.apk"
                val target = File(dir, apkName)
                val partialFile = File(dir, "$apkName.$run.part")
                partial = partialFile

                val call = hpApp.okhttpClient.newCall(Request.Builder().url(url).build())
                downloadCall = call
                call.execute().use { response ->
                    if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                    val body = response.body
                    val total = body.contentLength()
                    var lastPercent = -1

                    body.byteStream().use { input ->
                        partialFile.outputStream().use { output ->
                            val buffer = ByteArray(16 * 1024)
                            var downloaded = 0L
                            while (true) {
                                ensureActive()
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                if (total > 0) {
                                    val percent =
                                        ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                                    if (percent != lastPercent) {
                                        lastPercent = percent
                                        notificationManager.notify(
                                            PROGRESS_NOTIFICATION_ID,
                                            buildProgressNotification(version, percent, indeterminate = false),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                ensureActive()
                if (target.exists()) target.delete()
                if (!partialFile.renameTo(target)) throw IOException("Failed to save update package")
                partial = null

                notificationManager.cancel(PROGRESS_NOTIFICATION_ID)
                notificationManager.notify(RESULT_NOTIFICATION_ID, buildCompletedNotification(target))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("AppUpdateService", "Update download failed", e)
                notificationManager.cancel(PROGRESS_NOTIFICATION_ID)
                notificationManager.notify(RESULT_NOTIFICATION_ID, buildFailedNotification())
            } finally {
                partial?.delete()
                if (run == downloadRun) {
                    downloadCall = null
                    stopForegroundAndSelf()
                }
            }
        }
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                PROGRESS_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            startForeground(PROGRESS_NOTIFICATION_ID, notification)
        }
    }

    private fun buildProgressNotification(
        version: String,
        percent: Int,
        indeterminate: Boolean,
    ) = NotificationCompat.Builder(this, CHANNEL_ID)
        .setContentTitle(
            getString(R.string.update_progress_title, version.ifBlank { getString(R.string.app_name) })
        )
        .setContentText(
            if (indeterminate) getString(R.string.update_progress_preparing) else "$percent%"
        )
        .setSmallIcon(android.R.drawable.stat_sys_download)
        .setProgress(100, percent, indeterminate)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setSilent(true)
        .setCategory(NotificationCompat.CATEGORY_PROGRESS)
        .addAction(
            android.R.drawable.ic_menu_close_clear_cancel,
            getString(R.string.download_cancel),
            cancelPendingIntent(),
        )
        .build()

    private fun buildCompletedNotification(file: File): Notification {
        val uri: Uri = FileProvider.getUriForFile(
            this,
            "${BuildConfig.APPLICATION_ID}.fileprovider",
            file,
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val installPendingIntent = PendingIntent.getActivity(
            this,
            RESULT_NOTIFICATION_ID,
            installIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.update_complete_title))
            .setContentText(getString(R.string.update_complete_content))
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentIntent(installPendingIntent)
            .setAutoCancel(true)
            .addAction(
                android.R.drawable.ic_menu_save,
                getString(R.string.download_install),
                installPendingIntent,
            )
            .build()
    }

    private fun buildFailedNotification() = NotificationCompat.Builder(this, CHANNEL_ID)
        .setContentTitle(getString(R.string.update_failed_title))
        .setContentText(getString(R.string.update_failed_content))
        .setSmallIcon(android.R.drawable.stat_notify_error)
        .setAutoCancel(true)
        .build()

    private fun cancelPendingIntent(): PendingIntent = PendingIntent.getService(
        this,
        PROGRESS_NOTIFICATION_ID,
        Intent(this, AppUpdateService::class.java).apply { action = ACTION_CANCEL },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun stopForegroundAndSelf() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        downloadCall?.cancel()
        super.onDestroy()
    }
}
