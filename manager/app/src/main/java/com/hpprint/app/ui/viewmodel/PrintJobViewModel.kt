package com.hpprint.app.ui.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.hpprint.app.data.ipp.PrinterIpp
import com.hpprint.app.data.model.hp.PrintJob
import com.hpprint.app.data.model.hp.PrintJobKind
import com.hpprint.app.data.model.hp.PrintJobStatus
import com.hpprint.app.data.repository.PrintJobRepositoryImpl
import com.hpprint.app.data.repository.PrinterRepositoryImpl
import com.hpprint.app.hpApp
import com.hpprint.app.ui.util.ActivePrintRegistry
import com.hpprint.app.ui.util.DispatchOutcome
import com.hpprint.app.ui.util.ManualDuplexController
import com.hpprint.app.ui.util.ManualDuplexResult
import com.hpprint.app.ui.util.PrintDispatcher
import com.hpprint.app.ui.util.PrintNotifyController
import com.hpprint.app.ui.util.PrintSpec

@Immutable
data class PrintJobUiState(
    val active: List<PrintJob> = emptyList(),
    val history: List<PrintJob> = emptyList(),
)

class PrintJobViewModel(
    private val jobRepo: PrintJobRepositoryImpl = PrintJobRepositoryImpl.getInstance(),
    private val printerRepo: PrinterRepositoryImpl = PrinterRepositoryImpl.getInstance(),
) : ViewModel() {

    private val TAG = "PrintJobViewModel"

    private val _uiState = MutableStateFlow(PrintJobUiState())
    val uiState: StateFlow<PrintJobUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            jobRepo.jobs.collect { jobs ->
                val sorted = jobs.sortedByDescending { it.createdAt }
                _uiState.value = PrintJobUiState(
                    active = sorted.filter {
                        it.status == PrintJobStatus.QUEUED || it.status == PrintJobStatus.PRINTING
                    },
                    history = sorted.filter {
                        it.status == PrintJobStatus.COMPLETED ||
                            it.status == PrintJobStatus.FAILED ||
                            it.status == PrintJobStatus.CANCELLED
                    },
                )
            }
        }
    }

    fun printerName(id: String): String = printerRepo.byId(id)?.model ?: "-"

    /** 下拉刷新：重新从磁盘读取历史记录。 */
    fun refresh() {
        jobRepo.reload()
    }

    /**
     * 取消任务：不只改本地状态，还要真正让打印机停下来。
     *
     * 步骤：①登记取消标记（队列在下一份文件/下一页前跳过）；②本地状态置为已取消；
     * ③向打印机发 Cancel-Job（被拒时 Purge-Jobs 兜底）。
     */
    fun cancel(job: PrintJob) {
        viewModelScope.launch {
            val entry = ActivePrintRegistry.markCancelled(job.id)
            jobRepo.cancel(job.id)
            val printer = printerRepo.byId(job.printerId)
            val ip = entry?.ip ?: printer?.ip.orEmpty()
            if (ip.isBlank()) {
                Log.w(TAG, "cancel: 任务 ${job.id} 缺少打印机地址，只取消本地状态")
                return@launch
            }
            val port = entry?.port ?: printer?.port ?: 631
            val scheme = entry?.scheme ?: printer?.scheme ?: "http"
            val confirmed = withContext(Dispatchers.IO) {
                runCatching {
                    PrinterIpp.cancelJobs(ip, port, scheme, job.title)
                }.getOrDefault(false)
            }
            Log.d(
                TAG,
                "cancel: job=${job.id} title=${job.title} ip=$ip:$port " +
                    "printerConfirmed=$confirmed",
            )
        }
    }

    fun rename(job: PrintJob, title: String) {
        viewModelScope.launch { jobRepo.rename(job.id, title) }
    }

    fun remove(job: PrintJob) {
        viewModelScope.launch { jobRepo.remove(job.id) }
    }

    /**
     * 重试失败任务：沿用原任务的打印参数重新下发。
     * 手动双面仍交给 [ManualDuplexController]，保留翻面提示，避免直接连打两段。
     */
    fun retry(job: PrintJob) {
        if (job.status != PrintJobStatus.FAILED) return
        val printer = printerRepo.byId(job.printerId) ?: return
        val spec = PrintSpec(
            title = job.title,
            kind = job.kind,
            sourceUri = job.sourceUri,
            webUrl = if (job.kind == PrintJobKind.WEB) job.sourceUri else "",
            copies = job.copies,
            colorMode = job.colorMode,
            paperSize = job.paperSize,
            mediaType = job.mediaType,
            fromPhotoEntry = job.fromPhotoEntry,
            // 重试沿用当初的排版选择，避免同一张图重试后从「铺满」变回「完整放入」。
            scaleToPaper = job.scaleToPaper,
            duplex = job.duplex,
            clientJobId = job.id,
            printerIp = printer.ip,
            printerPort = printer.port,
            printerScheme = printer.scheme,
        )
        viewModelScope.launch {
            jobRepo.updateStatus(job.id, PrintJobStatus.PRINTING)
            if (job.duplex == "manual") {
                ManualDuplexController.requestNotificationPermission()
                ManualDuplexController.start(hpApp, listOf(spec)) { _, result ->
                    when (result) {
                        ManualDuplexResult.SUCCESS -> jobRepo.updateStatus(job.id, PrintJobStatus.COMPLETED)
                        ManualDuplexResult.CANCELLED -> jobRepo.updateStatus(job.id, PrintJobStatus.CANCELLED)
                        ManualDuplexResult.FAILED -> jobRepo.updateStatus(job.id, PrintJobStatus.FAILED)
                        ManualDuplexResult.PENDING -> Unit
                    }
                }
            } else {
                PrintNotifyController.requestNotificationPermission()
                PrintNotifyController.onPrintStarted(hpApp, job.id, job.title)
                PrintDispatcher.printListAsync(
                    context = hpApp,
                    specs = listOf(spec),
                    onProgress = { _, percent ->
                        jobRepo.updateProgress(job.id, percent)
                        PrintNotifyController.onPrintProgress(hpApp, job.id, percent)
                    },
                ) { _, outcome ->
                    when (outcome) {
                        DispatchOutcome.SUCCESS -> jobRepo.updateStatus(job.id, PrintJobStatus.COMPLETED)
                        DispatchOutcome.FAILED -> jobRepo.updateStatus(job.id, PrintJobStatus.FAILED)
                        DispatchOutcome.PENDING -> Unit
                    }
                    PrintNotifyController.onPrintFinished(hpApp, job.id, outcome, job.title)
                }
            }
        }
    }
}