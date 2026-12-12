package com.hpprint.app.data.repository

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.hpprint.app.data.ipp.PrinterIpp
import com.hpprint.app.data.model.hp.Printer
import com.hpprint.app.data.model.hp.PrinterCaps
import com.hpprint.app.data.model.hp.PrinterProbe
import com.hpprint.app.data.model.hp.PrinterStatus
import com.hpprint.app.data.model.hp.PrinterType
import com.hpprint.app.data.model.hp.ScanCaps
import com.hpprint.app.data.store.JsonFileStore

class PrinterRepositoryImpl private constructor() : PrinterRepository {

    private val _printers = MutableStateFlow(load())
    override val printers: StateFlow<List<Printer>> = _printers.asStateFlow()

    private fun load(): List<Printer> {
        if (JsonFileStore.read<Boolean>("printers_demo_cleanup_v2", false)) {
            return JsonFileStore.read<List<Printer>>("printers", emptyList())
        }
        // 一次性清理：清空之前测试/演示遗留的所有打印机，只保留用户后续自己添加、连接的打印机。
        JsonFileStore.write("printers_demo_cleanup_v2", true)
        JsonFileStore.write("printers", emptyList<Printer>())
        return emptyList()
    }

    private fun persist(list: List<Printer>) = JsonFileStore.write("printers", list)

    private fun commit(list: List<Printer>) {
        _printers.value = list
        persist(list)
    }

    override fun byId(id: String): Printer? = _printers.value.firstOrNull { it.id == id }

    override fun default(): Printer? =
        _printers.value.firstOrNull { it.isDefault } ?: _printers.value.firstOrNull()

    override suspend fun addManual(name: String, model: String, ip: String, port: Int): Printer {
        val makeDefault = _printers.value.isEmpty()
        // 添加时先真实探测一次：避免先显示 ONLINE、回主页又被监控判离线。
        val probe = runCatching { PrinterIpp.probe(ip, port, timeoutMs = 8000) }.getOrNull()
        val reachable = probe?.reachable == true
        // 扫描能力由 StatusMonitor 在连通后台补拉（避免添加流程被 eSCL 探测拖慢几十秒）。
        val caps = probe?.caps ?: PrinterCaps()
        val printer = Printer(
            id = "manual-${System.currentTimeMillis()}",
            name = name,
            model = probe?.model ?: model,
            ip = ip,
            // 写回真实连通端点：打印机可能只在 80 提供 IPP，而用户填的是 631。
            // 8080 只做查询不接 Print-Job，不能当打印端口存。
            port = probe?.endpointPort?.takeIf { it != 8080 } ?: port,
            scheme = probe?.endpointScheme ?: "http",
            type = PrinterType.MANUAL,
            status = if (reachable) (probe?.status ?: PrinterStatus.ONLINE) else PrinterStatus.OFFLINE,
            isDefault = makeDefault,
            isColor = if (caps.known) caps.color else true,
            isDuplex = if (caps.known) caps.duplex else true,
            supplies = probe?.supplies ?: emptyList(),
            caps = caps,
        )
        commit(_printers.value + printer)
        return printer
    }

    override suspend fun remove(id: String) {
        commit(_printers.value.filterNot { it.id == id })
    }

    override suspend fun setDefault(id: String) {
        commit(_printers.value.map { it.copy(isDefault = it.id == id) })
    }

    override suspend fun rename(id: String, name: String) {
        commit(_printers.value.map { if (it.id == id) it.copy(name = name) else it })
    }

    override suspend fun updateProbe(id: String, probe: PrinterProbe) {
        var changed = false
        val updated = _printers.value.map {
            if (it.id == id) {
                // 能力只有探测成功（known）才覆盖，失败时保留上次结果，避免选项凭空消失。
                val caps = probe.caps?.takeIf { c -> c.known } ?: it.caps
                // 注意：这里不能再把探测端点写回 port/scheme。状态探测的成功只证明该端点
                // 「能查询」（Get-Printer-Attributes），不证明「能打印」——实测 8080 能查询，
                // Print-Job 却一律 HTTP 404；写回后打印端口被改成 8080，照片/文档直连全部失败。
                // 另外把历史版本写错的 8080 归一回标准 IPP 端口，避免每次开机第一次打印先撞它。
                val next = it.copy(
                    status = probe.status,
                    supplies = probe.supplies,
                    model = probe.model ?: it.model,
                    port = if (it.port == 8080) 631 else it.port,
                    isColor = if (caps.known) caps.color else (probe.isColor ?: it.isColor),
                    isDuplex = if (caps.known) caps.duplex else (probe.isDuplex ?: it.isDuplex),
                    caps = caps,
                )
                if (next != it) { changed = true; next } else it
            } else it
        }
        if (changed) commit(updated)
    }

    override suspend fun updateScanCaps(id: String, scan: ScanCaps) {
        if (!scan.known) return
        var changed = false
        val updated = _printers.value.map {
            if (it.id == id && it.caps.scan != scan) {
                changed = true
                it.copy(caps = it.caps.copy(scan = scan))
            } else it
        }
        if (changed) commit(updated)
    }

    override fun mergeDiscovered(items: List<Printer>) {
        if (items.isEmpty()) return
        val existingIps = _printers.value.map { it.ip }.toSet()
        val newItems = items.filter { it.ip !in existingIps }
        if (newItems.isEmpty()) return
        commit(_printers.value + newItems)
    }

    companion object {
        @Volatile private var INSTANCE: PrinterRepositoryImpl? = null
        fun getInstance(): PrinterRepositoryImpl =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: PrinterRepositoryImpl().also { INSTANCE = it }
            }
    }
}