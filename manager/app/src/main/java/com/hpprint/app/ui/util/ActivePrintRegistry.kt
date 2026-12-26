package com.hpprint.app.ui.util

import java.util.concurrent.ConcurrentHashMap

/**
 * 活动打印作业登记表。
 *
 * 之前「取消」只改本地任务状态，正在执行的打印链路和打印机队列都毫不知情，
 * 于是用户点了取消，打印机还在继续收/打。这里把「客户端任务 id → 打印机端点」记下来，
 * 取消时能立刻知道往哪台打印机发 Cancel-Job；同时提供取消标记，让队列在每份文件/每页前跳过。
 */
object ActivePrintRegistry {

    data class Entry(val ip: String, val port: Int, val scheme: String, val title: String)

    private val entries = ConcurrentHashMap<String, Entry>()
    private val cancelled = ConcurrentHashMap.newKeySet<String>()

    /**
     * 登记一次打印。注意不能在这里清除取消标记：用户可能在文件排队、尚未下发时就点了取消，
     * 一旦清掉就会照常提交。任务 id 不会复用（取消的任务也不能重试），不会残留脏标记。
     */
    fun register(clientJobId: String, ip: String, port: Int, scheme: String, title: String) {
        if (clientJobId.isBlank()) return
        entries[clientJobId] = Entry(ip, port, scheme, title)
    }

    /** 打印结束（成功/失败/取消）后注销。 */
    fun unregister(clientJobId: String) {
        if (clientJobId.isBlank()) return
        entries.remove(clientJobId)
    }

    fun isCancelled(clientJobId: String): Boolean =
        clientJobId.isNotBlank() && cancelled.contains(clientJobId)

    /** 标记取消并返回打印机端点（未登记时返回 null，但取消标记仍然生效）。 */
    fun markCancelled(clientJobId: String): Entry? {
        if (clientJobId.isBlank()) return null
        cancelled.add(clientJobId)
        return entries[clientJobId]
    }
}
