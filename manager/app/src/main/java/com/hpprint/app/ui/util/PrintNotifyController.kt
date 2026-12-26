package com.hpprint.app.ui.util

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.content.ContextCompat
import com.hpprint.app.R
import com.hpprint.app.data.model.hp.PrintJobStatus
import com.hpprint.app.hpApp
import com.hpprint.app.ui.MainActivity
import java.util.concurrent.ConcurrentHashMap

/**
 * 打印状态通知控制器。
 * - 普通打印：通知栏显示当前打印的文件名与状态（打印中/进度），完成后显示文件名 + 已完成；
 * - 状态为 PENDING（已提交未确认）时保持打印中，由 [PendingPrintTracker] 收敛后补发结果。
 * 手动双面前台服务通知由 [ManualDuplexController] 直接驱动 [PrintNotifyService]。
 */
object PrintNotifyController {

    private const val TAG = "PrintNotify"
    private const val CHANNEL_PRINT = "print_status"
    private const val NOTIFY_ID = 1002
    private const val PERM_REQ = 2102

    /** clientJobId -> 文件名，用于进度/完成通知回填标题及待定任务收敛。 */
    private val activeTitles = ConcurrentHashMap<String, String>()

    fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33) {
            hpApp.currentActivity?.requestPermissions(
                arrayOf(Manifest.permission.POST_NOTIFICATIONS), PERM_REQ,
            )
        }
    }

    /** 多文件批量打印：先登记全部标题，进度/完成按各自 clientJobId 取用。 */
    fun trackJob(clientJobId: String, title: String) {
        if (clientJobId.isNotBlank()) activeTitles[clientJobId] = title
    }

    fun onPrintStarted(context: Context, clientJobId: String, title: String) {
        trackJob(clientJobId, title)
        postState(context, title, context.getString(R.string.hp_status_printing), ongoing = true)
    }

    fun onPrintProgress(context: Context, clientJobId: String, percent: Int) {
        val title = activeTitles[clientJobId] ?: return
        val text = if (percent in 1..99) {
            context.getString(R.string.hp_print_notify_progress, percent)
        } else {
            context.getString(R.string.hp_status_printing)
        }
        postState(context, title, text, ongoing = true)
    }

    fun onPrintFinished(
        context: Context,
        clientJobId: String,
        outcome: DispatchOutcome,
        fallbackTitle: String = "",
    ) {
        if (outcome == DispatchOutcome.PENDING) return // 保持「打印中」，等待巡检收敛
        val title = activeTitles.remove(clientJobId) ?: fallbackTitle
        val text = when (outcome) {
            DispatchOutcome.SUCCESS -> context.getString(R.string.hp_status_completed)
            else -> context.getString(R.string.hp_status_failed)
        }
        postState(context, title, text, ongoing = false)
    }

    /** 巡检确认待定任务最终状态时补发完成通知。 */
    fun onPendingResolved(context: Context, clientJobId: String, status: PrintJobStatus) {
        val title = activeTitles.remove(clientJobId) ?: return
        val text = when (status) {
            PrintJobStatus.COMPLETED -> context.getString(R.string.hp_status_completed)
            PrintJobStatus.FAILED -> context.getString(R.string.hp_status_failed)
            PrintJobStatus.CANCELLED -> context.getString(R.string.hp_status_cancelled)
            else -> return
        }
        postState(context, title, text, ongoing = false)
    }

    private fun postState(context: Context, title: String, text: String, ongoing: Boolean) {
        runCatching {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) return
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_PRINT,
                        context.getString(R.string.hp_print_notify_channel),
                        NotificationManager.IMPORTANCE_LOW,
                    ),
                )
            }
            val contentPi = PendingIntent.getActivity(
                context, 4,
                Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val notification = Notification.Builder(context, CHANNEL_PRINT)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(contentPi)
                .setOngoing(ongoing)
                .setAutoCancel(!ongoing)
                .setOnlyAlertOnce(true)
                .build()
            nm.notify(NOTIFY_ID, notification)
        }.onFailure { Log.w(TAG, "更新打印通知失败：${it.message}") }
    }
}

/**
 * 打印通知前台服务（dataSync）：手动双面打印期间保持应用活跃，
 * 通知内容由 [ManualDuplexController] 通过 [startOrUpdate] / [update] 持续更新。
 */
class PrintNotifyService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        isRunning = true
        val notification = pendingNotification
        if (notification != null) {
            runCatching {
                if (Build.VERSION.SDK_INT >= 29) {
                    startForeground(NOTIFY_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
                } else {
                    startForeground(NOTIFY_ID, notification)
                }
            }.onFailure { Log.w(TAG, "startForeground 失败：${it.message}") }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        isRunning = false
        runCatching {
            if (Build.VERSION.SDK_INT >= 24) {
                stopForeground(if (keepNotificationOnDestroy) STOP_FOREGROUND_DETACH else STOP_FOREGROUND_REMOVE)
            }
        }
        keepNotificationOnDestroy = false
        super.onDestroy()
    }

    companion object {
        private const val TAG = "PrintNotifySvc"
        private const val NOTIFY_ID = ManualDuplexController.NOTIFY_ID

        @Volatile
        var isRunning: Boolean = false
            private set

        @Volatile
        private var pendingNotification: Notification? = null

        @Volatile
        private var keepNotificationOnDestroy: Boolean = false

        /** 启动（或更新）前台服务通知。 */
        fun startOrUpdate(context: Context, notification: Notification) {
            pendingNotification = notification
            keepNotificationOnDestroy = false
            runCatching {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.notify(NOTIFY_ID, notification)
                ContextCompat.startForegroundService(context, Intent(context, PrintNotifyService::class.java))
            }.onFailure { Log.w(TAG, "启动前台服务失败：${it.message}") }
        }

        /** 服务已在前台运行时刷新通知内容。 */
        fun update(context: Context, notification: Notification) {
            pendingNotification = notification
            runCatching {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.notify(NOTIFY_ID, notification)
            }.onFailure { Log.w(TAG, "更新前台通知失败：${it.message}") }
        }

        /** 结束后台服务：保留最终通知或直接清除。 */
        fun stop(context: Context, finalNotification: Notification?, keepNotification: Boolean) {
            runCatching {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                if (keepNotification && finalNotification != null) {
                    keepNotificationOnDestroy = true
                    nm.notify(NOTIFY_ID, finalNotification)
                    context.stopService(Intent(context, PrintNotifyService::class.java))
                } else {
                    keepNotificationOnDestroy = false
                    context.stopService(Intent(context, PrintNotifyService::class.java))
                    nm.cancel(NOTIFY_ID)
                }
            }.onFailure { Log.w(TAG, "停止前台服务失败：${it.message}") }
            pendingNotification = null
        }
    }
}
