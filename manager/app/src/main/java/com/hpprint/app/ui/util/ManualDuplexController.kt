package com.hpprint.app.ui.util

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import com.hpprint.app.R
import com.hpprint.app.hpApp
import com.hpprint.app.data.monitor.StatusMonitor
import com.hpprint.app.ui.MainActivity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 手动双面打印的最终结果；[PENDING] = 作业已提交但未确认结束（由后台巡检收敛）。 */
enum class ManualDuplexResult { SUCCESS, CANCELLED, FAILED, PENDING }

/** 首页据此弹「翻面提醒」对话框/通知的状态。 */
sealed interface ManualDuplexState {
    data object Idle : ManualDuplexState
    data class AwaitingFlip(val title: String) : ManualDuplexState
}

/**
 * 手动双面打印的后台协调器（进程级，脱离打印设置页生命周期）。
 * 点击「开始打印」后立即返回首页：第一遍先打偶数页（正序），打完并等打印机空闲后
 * 把状态置为 [ManualDuplexState.AwaitingFlip] 并发送系统通知，
 * 首页弹窗/通知「继续」后再打第二遍奇数页（倒序）。
 */
object ManualDuplexController {

    private const val TAG = "ManualDuplexCtrl"
    private const val CHANNEL_ID = "manual_duplex"
    const val NOTIFY_ID = 1001
    private const val PERM_REQ = 2101

    const val ACTION_CONFIRM = "com.hpprint.app.action.MANUAL_DUPLEX_CONFIRM"
    const val ACTION_CANCEL = "com.hpprint.app.action.MANUAL_DUPLEX_CANCEL"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<ManualDuplexState>(ManualDuplexState.Idle)
    val state: StateFlow<ManualDuplexState> = _state.asStateFlow()

    private var flipGate: CompletableDeferred<Boolean>? = null

    val isBusy: Boolean get() = _state.value != ManualDuplexState.Idle

    /**
     * 后台依次执行多份手动双面打印，每份独立结算。[onResult] 运行在 IO 线程，
     * 参数是 (文档索引, 结果)，用于回写任务状态。
     */
    fun start(
        context: Context,
        specs: List<PrintSpec>,
        onResult: suspend (index: Int, result: ManualDuplexResult) -> Unit,
    ) {
        if (_state.value != ManualDuplexState.Idle) {
            Log.w(TAG, "已有手动双面任务在进行，忽略新的启动请求")
            return
        }
        val appContext = context.applicationContext
        scope.launch {
            var lastTitle = specs.firstOrNull()?.title.orEmpty()
            var lastResult = ManualDuplexResult.SUCCESS
            // 启动前台服务：手动双面期间保持应用活跃，通知栏直接显示打印状态。
            updateForegroundStatus(
                appContext, lastTitle,
                appContext.getString(R.string.hp_manual_duplex_back_printing),
            )
            specs.forEachIndexed { i, spec ->
                lastTitle = spec.title
                lastResult = runOne(appContext, spec)
                onResult(i, lastResult)
            }
            // 打印结束立即刷新一次状态，避免打印机卡片停留在打印前的旧状态。
            runCatching { StatusMonitor.refreshPrinters(force = true) }
            _state.value = ManualDuplexState.Idle
            when (lastResult) {
                ManualDuplexResult.CANCELLED -> clearNotification(appContext)
                ManualDuplexResult.SUCCESS -> finishNotification(
                    appContext, lastTitle, appContext.getString(R.string.hp_status_completed),
                )
                ManualDuplexResult.FAILED -> finishNotification(
                    appContext, lastTitle, appContext.getString(R.string.hp_status_failed),
                )
                ManualDuplexResult.PENDING -> finishNotification(
                    appContext, lastTitle, appContext.getString(R.string.hp_status_printing),
                )
            }
        }
    }

    /** 执行单份文档的手动双面（背面→等待翻面→正面），映射为结果。 */
    private suspend fun runOne(context: Context, spec: PrintSpec): ManualDuplexResult {
        val outcome = runCatching {
            PrintDispatcher.dispatch(
                context, spec,
                onManualFlip = { awaitFlip(context, spec.title) },
            )
        }
        return when {
            outcome.exceptionOrNull() is PrintDispatcher.ManualDuplexCancelledException ->
                ManualDuplexResult.CANCELLED
            outcome.getOrNull() == DispatchOutcome.SUCCESS -> ManualDuplexResult.SUCCESS
            outcome.getOrNull() == DispatchOutcome.PENDING -> ManualDuplexResult.PENDING
            else -> ManualDuplexResult.FAILED
        }
    }

    /** 在后台打印协程里被调用：进入翻面等待，直到用户「继续」或「取消」。 */
    private suspend fun awaitFlip(context: Context, title: String): Boolean {
        val gate = CompletableDeferred<Boolean>()
        flipGate = gate
        _state.value = ManualDuplexState.AwaitingFlip(title)
        showFlipNotification(context, title)
        return try {
            val proceed = gate.await()
            if (proceed) {
                updateForegroundStatus(
                    context, title,
                    context.getString(R.string.hp_manual_duplex_front_printing),
                )
            }
            proceed
        } finally {
            flipGate = null
            _state.value = ManualDuplexState.Idle
        }
    }

    /** 首页弹窗/通知「继续」——打印背面。 */
    fun confirmFlip() {
        flipGate?.complete(true)
    }

    /** 首页弹窗/通知「取消」——不再打印背面。 */
    fun cancelFlip() {
        flipGate?.complete(false)
    }

    /** 在开始手动双面打印前请求通知权限（Android 13+），拒绝则静默降级为仅首页弹窗。 */
    fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33) {
            hpApp.currentActivity?.requestPermissions(
                arrayOf(Manifest.permission.POST_NOTIFICATIONS), PERM_REQ,
            )
        }
    }

    // ------------------------------------------------ 系统通知（前台服务）

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "手动双面打印", NotificationManager.IMPORTANCE_HIGH),
            )
        }
    }

    private fun contentIntent(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 3,
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** 普通状态通知：标题为文件名，正文为打印状态。 */
    private fun statusNotification(context: Context, title: String, status: String, ongoing: Boolean): Notification {
        ensureChannel(context)
        return Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(status)
            .setStyle(Notification.BigTextStyle().bigText(status))
            .setContentIntent(contentIntent(context))
            .setOngoing(ongoing)
            .setAutoCancel(!ongoing)
            .setOnlyAlertOnce(true)
            .build()
    }

    /** 等待翻面通知：长按展开通知即可选择「继续打印」或「取消」。 */
    private fun flipNotification(context: Context, title: String): Notification {
        ensureChannel(context)
        val confirmPi = PendingIntent.getBroadcast(
            context, 1,
            Intent(context, ManualDuplexNotificationReceiver::class.java).setAction(ACTION_CONFIRM),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val cancelPi = PendingIntent.getBroadcast(
            context, 2,
            Intent(context, ManualDuplexNotificationReceiver::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = context.getString(R.string.hp_manual_duplex_notify_text, title)
        return Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(context.getString(R.string.hp_manual_duplex_notify_title))
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(contentIntent(context))
            .addAction(
                Notification.Action.Builder(
                    null, context.getString(R.string.hp_manual_duplex_continue_print), confirmPi,
                ).build(),
            )
            .addAction(
                Notification.Action.Builder(
                    null, context.getString(R.string.hp_manual_duplex_cancel), cancelPi,
                ).build(),
            )
            .setOngoing(true)
            .setAutoCancel(false)
            .build()
    }

    /** 打印中：刷新前台服务通知内容。 */
    private fun updateForegroundStatus(context: Context, title: String, status: String) {
        runCatching {
            val notification = statusNotification(context, title, status, ongoing = true)
            if (PrintNotifyService.isRunning) {
                PrintNotifyService.update(context, notification)
            } else {
                PrintNotifyService.startOrUpdate(context, notification)
            }
        }.onFailure { Log.w(TAG, "更新打印状态通知失败：${it.message}") }
    }

    /** 翻面等待：更新前台服务通知为「请翻面 + 继续打印/取消」。 */
    private fun showFlipNotification(context: Context, title: String) {
        runCatching {
            val notification = flipNotification(context, title)
            if (PrintNotifyService.isRunning) {
                PrintNotifyService.update(context, notification)
            } else {
                PrintNotifyService.startOrUpdate(context, notification)
            }
        }.onFailure { Log.w(TAG, "发送翻面通知失败：${it.message}") }
    }

    /** 全部结束：停止前台服务并保留最终状态通知（可点击自动消失）。 */
    private fun finishNotification(context: Context, title: String, status: String) {
        runCatching {
            val notification = statusNotification(context, title, status, ongoing = false)
            if (PrintNotifyService.isRunning) {
                PrintNotifyService.stop(context, notification, keepNotification = true)
            } else {
                // 极端情况：服务未起来（未经翻面即失败），直接发一条普通通知。
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.notify(NOTIFY_ID, notification)
            }
        }.onFailure { Log.w(TAG, "发送完成通知失败：${it.message}") }
    }

    private fun clearNotification(context: Context) {
        runCatching {
            PrintNotifyService.stop(context, null, keepNotification = false)
        }.onFailure { Log.w(TAG, "清除通知失败：${it.message}") }
    }
}

/** 通知栏「继续 / 取消」按钮的广播接收器，直接完成翻面等待。 */
class ManualDuplexNotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ManualDuplexController.ACTION_CONFIRM -> ManualDuplexController.confirmFlip()
            ManualDuplexController.ACTION_CANCEL -> ManualDuplexController.cancelFlip()
        }
    }
}