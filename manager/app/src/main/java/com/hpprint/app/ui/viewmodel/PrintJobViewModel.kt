package com.hpprint.app.ui.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import com.hpprint.app.data.model.hp.PrintJob
import com.hpprint.app.data.model.hp.PrintJobKind
import com.hpprint.app.data.model.hp.PrintJobStatus
import com.hpprint.app.data.repository.PrintJobRepositoryImpl
import com.hpprint.app.data.repository.PrinterRepositoryImpl
import com.hpprint.app.hpApp
import com.hpprint.app.ui.util.DispatchOutcome
import com.hpprint.app.ui.util.ManualDuplexController
import com.hpprint.app.ui.util.ManualDuplexResult
import com.hpprint.app.ui.util.PrintDispatcher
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

    fun cancel(job: PrintJob) {
        viewModelScope.launch { jobRepo.cancel(job.id) }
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
            duplex = job.duplex,
            clientJobId = job.id,
            printerIp = printer.ip,
            printerPort = printer.port,
            printerScheme = printer.scheme,
        )
        viewModelScope.launch {
            jobRepo.updateStatus(job.id, PrintJobStatus.PRINTING)
            if (job.duplex == "manual") {
                ManualDuplexController.start(hpApp, listOf(spec)) { _, result ->
                    when (result) {
                        ManualDuplexResult.SUCCESS -> jobRepo.updateStatus(job.id, PrintJobStatus.COMPLETED)
                        ManualDuplexResult.CANCELLED -> jobRepo.updateStatus(job.id, PrintJobStatus.CANCELLED)
                        ManualDuplexResult.FAILED -> jobRepo.updateStatus(job.id, PrintJobStatus.FAILED)
                        ManualDuplexResult.PENDING -> Unit
                    }
                }
            } else {
                PrintDispatcher.printListAsync(
                    context = hpApp,
                    specs = listOf(spec),
                    onProgress = { _, percent -> jobRepo.updateProgress(job.id, percent) },
                ) { _, outcome ->
                    when (outcome) {
                        DispatchOutcome.SUCCESS -> jobRepo.updateStatus(job.id, PrintJobStatus.COMPLETED)
                        DispatchOutcome.FAILED -> jobRepo.updateStatus(job.id, PrintJobStatus.FAILED)
                        DispatchOutcome.PENDING -> Unit
                    }
                }
            }
        }
    }
}