package com.hpprint.app.data.repository

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.hpprint.app.data.model.hp.PrintJob
import com.hpprint.app.data.model.hp.PrintJobStatus
import com.hpprint.app.data.store.JsonFileStore

class PrintJobRepositoryImpl private constructor() : PrintJobRepository {

    private val _jobs = MutableStateFlow(load())
    override val jobs: StateFlow<List<PrintJob>> = _jobs.asStateFlow()

    private fun load(): List<PrintJob> =
        JsonFileStore.read<List<PrintJob>>("jobs", emptyList())

    private fun persist(list: List<PrintJob>) = JsonFileStore.write("jobs", list)

    /** 从磁盘重新读取任务列表（下拉刷新用）。 */
    fun reload() {
        _jobs.value = load()
    }

    private fun commit(list: List<PrintJob>) {
        _jobs.value = list
        persist(list)
    }

    override fun byId(id: String): PrintJob? = _jobs.value.firstOrNull { it.id == id }

    override suspend fun enqueue(job: PrintJob): PrintJob {
        commit(listOf(job) + _jobs.value.filterNot { it.id == job.id })
        return job
    }

    override suspend fun updateStatus(id: String, status: PrintJobStatus) {
        commit(_jobs.value.map {
            if (it.id == id) {
                // 用户已取消的任务：打印链路随后回来的成功/失败回调不能把它改回去
                // （取消时协程被中断，回调仍可能以 FAILED 到达）。
                if (it.status == PrintJobStatus.CANCELLED && status != PrintJobStatus.CANCELLED) return@map it
                it.copy(
                    status = status,
                    progress = if (status == PrintJobStatus.COMPLETED) 100 else it.progress,
                    finishedAt = if (status == PrintJobStatus.COMPLETED ||
                        status == PrintJobStatus.FAILED ||
                        status == PrintJobStatus.CANCELLED
                    ) System.currentTimeMillis() else 0L,
                )
            } else it
        })
    }

    override suspend fun updateProgress(id: String, progress: Int) {
        val p = progress.coerceIn(0, 100)
        val current = _jobs.value.firstOrNull { it.id == id } ?: return
        // 进度只对打印中的任务生效；值未变化不落盘，避免每秒写文件。
        if (current.status != PrintJobStatus.PRINTING || current.progress == p) return
        commit(_jobs.value.map { if (it.id == id) it.copy(progress = p) else it })
    }

    override suspend fun cancel(id: String) = updateStatus(id, PrintJobStatus.CANCELLED)

    override suspend fun rename(id: String, title: String) {
        val name = title.trim()
        if (name.isEmpty()) return
        commit(_jobs.value.map { if (it.id == id) it.copy(title = name) else it })
    }

    override suspend fun remove(id: String) {
        commit(_jobs.value.filterNot { it.id == id })
    }

    companion object {
        @Volatile private var INSTANCE: PrintJobRepositoryImpl? = null
        fun getInstance(): PrintJobRepositoryImpl =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: PrintJobRepositoryImpl().also { INSTANCE = it }
            }
    }
}