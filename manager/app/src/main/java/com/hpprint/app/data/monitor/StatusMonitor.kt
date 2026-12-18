package com.hpprint.app.data.monitor

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import com.hpprint.app.data.ipp.EwsInk
import com.hpprint.app.data.ipp.PrinterBusy
import com.hpprint.app.data.ipp.PrinterIpp
import com.hpprint.app.data.ipp.PrinterScan
import com.hpprint.app.data.ipp.SnmpInk
import com.hpprint.app.data.model.hp.Printer
import com.hpprint.app.data.model.hp.PrinterProbe
import com.hpprint.app.data.model.hp.PrinterStatus
import com.hpprint.app.data.model.hp.SupplyInfo
import com.hpprint.app.data.repository.PrinterRepositoryImpl
import java.util.concurrent.ConcurrentHashMap

/**
 * 后台状态采集：定时轮询打印机的 IPP 状态与系统打印队列，
 * 把真实结果写入共享 Repository，驱动 UI 实时刷新。
 */
object StatusMonitor {

    private const val PRINTER_INTERVAL_MS = 5_000L
    private const val OFFLINE_AFTER_FAILURES = 3

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // 每台打印机连续探测失败的次数，用于「忙碌容忍」：忙时偶发一次失败不判离线。
    private val consecutiveFailures = ConcurrentHashMap<String, Int>()

    // 墨量兜底缓存：EWS/SNMP 比 IPP 重，避免每 5 秒轮询都打打印机。key=ip，value=(时间戳, 墨量列表)。
    private val suppliesCache = ConcurrentHashMap<String, Pair<Long, List<SupplyInfo>>>()
    private const val SUPPLIES_CACHE_TTL_MS = 30_000L

    // 扫描能力（eSCL）缓存：能力基本不变；失败后 2 分钟再试，避免一次失败后长期拿不到能力。
    private val scanCapsAttempts = ConcurrentHashMap<String, Long>()
    private const val SCAN_CAPS_TTL_MS = 2 * 60 * 1000L

    // TCP 连通性兜底端口（打印/扫描服务常见端口）。
    private val PROBE_PORTS = intArrayOf(631, 80, 443, 8080, 8443)

    @Volatile
    private var started = false

    fun start() {
        if (started) return
        started = true
        scope.launch {
            while (isActive) {
                runCatching { refreshPrinters() }
                delay(PRINTER_INTERVAL_MS)
            }
        }
    }

    suspend fun refreshPrinters(force: Boolean = false) {
        // 打印/扫描期间暂停自动轮询：任务与探测共用打印机有限的 HTTP 会话，
        // 并发探测会拖慢甚至打断任务。打印结束（PrinterBusy 归零）后自动恢复。
        if (!force && PrinterBusy.active) return
        val repo = PrinterRepositoryImpl.getInstance()
        repo.printers.value.forEach { p ->
            val raw = PrinterIpp.probe(p.ip, p.port, scheme = p.scheme, timeoutMs = 5000)
            if (raw.reachable) {
                consecutiveFailures.remove(p.id)
                repo.updateProbe(p.id, enrichSupplies(p.ip, raw))
                refreshScanCapsIfNeeded(p)
            } else {
                // IPP 探测失败不等于离线：再快速判断 TCP 端口是否仍连通（打印机忙 / IPP 短暂无响应）。
                if (tcpReachable(p.ip)) {
                    consecutiveFailures[p.id] = 0
                } else {
                    val count = (consecutiveFailures[p.id] ?: 0) + 1
                    consecutiveFailures[p.id] = count
                    // 忙碌容忍：连续失败达到阈值才降级为离线，避免打印时打印机短暂无响应被误判。
                    if (count >= OFFLINE_AFTER_FAILURES) {
                        repo.updateProbe(p.id, PrinterProbe(reachable = false, status = PrinterStatus.OFFLINE))
                    }
                }
            }
        }
    }

    /**
     * TCP 连通性兜底：IPP 请求失败时，只要 631/80/443/8080/8443 有端口能建立连接，
     * 就认为打印机在线（多为忙或 IPP 短暂无响应），避免误判离线。
     */
    private fun tcpReachable(ip: String): Boolean {
        for (port in PROBE_PORTS) {
            val ok = runCatching {
                java.net.Socket().use { socket ->
                    socket.connect(java.net.InetSocketAddress(ip, port), 1200)
                }
            }.isSuccess
            if (ok) return true
        }
        return false
    }

    /**
     * 打印机能连通时补拉 eSCL 扫描能力（只探测成功才触发，能力基本不变）。
     * 失败也记录时间戳，1 小时内不再重试，避免每 5 秒轮询都打一次扫描服务。
     */
    private fun refreshScanCapsIfNeeded(p: Printer) {
        if (p.caps.scan.known) return
        val now = System.currentTimeMillis()
        val last = scanCapsAttempts[p.ip] ?: 0L
        if (now - last < SCAN_CAPS_TTL_MS) return
        scanCapsAttempts[p.ip] = now
        scope.launch {
            val caps = runCatching { PrinterScan.scannerCaps(p.ip) }.getOrNull() ?: return@launch
            PrinterRepositoryImpl.getInstance().updateScanCaps(p.id, caps)
        }
    }

    /**
     * IPP 已返回耗材（marker-levels）则直接用；否则回退 EWS REST → SNMP 读真实墨量。
     * 结果带 30 秒缓存，避免轮询频繁打打印机；读不到就保持原样（空耗材）。
     */
    private fun enrichSupplies(ip: String, probe: PrinterProbe): PrinterProbe {
        if (probe.supplies.isNotEmpty()) return probe
        val now = System.currentTimeMillis()
        suppliesCache[ip]?.let { (ts, supplies) ->
            if (now - ts < SUPPLIES_CACHE_TTL_MS) {
                return if (supplies.isEmpty()) probe else probe.copy(supplies = supplies)
            }
        }
        val supplies = EwsInk.query(ip).ifEmpty { SnmpInk.query(ip) }
        suppliesCache[ip] = now to supplies
        return if (supplies.isEmpty()) probe else probe.copy(supplies = supplies)
    }
}