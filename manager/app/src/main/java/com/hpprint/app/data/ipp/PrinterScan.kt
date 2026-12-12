package com.hpprint.app.data.ipp

import android.util.Log
import com.hpprint.app.data.model.hp.ScanCaps
import com.hpprint.app.data.scan.escl.ScanKit
import com.hpprint.app.data.scan.escl.ScanOptions
import com.hpprint.app.data.scan.escl.ScanSource
import com.hpprint.app.hpApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 打印机忙标记：扫描/打印进行期间，后台状态轮询暂停，避免与任务争抢设备有限的 HTTP 会话。
 * 扫描和打印都是「长连接 + 长时间占用」，并发探测会拖慢甚至打断任务。
 */
object PrinterBusy {
    private val count = java.util.concurrent.atomic.AtomicInteger(0)
    val active: Boolean get() = count.get() > 0
    fun enter() { count.incrementAndGet() }
    fun exit() { if (count.decrementAndGet() < 0) count.set(0) }
}

/**
 * 打印机扫描门面。
 *
 * 协议实现已整体换成随包移植的 eSCL 客户端（[com.hpprint.app.data.scan.escl]）：
 *  - 端口/scheme 探测：https:443、http:8080 优先，再兜底 80/8443，支持自签证书；
 *  - 根路径：DiscoveryTree.xml + /eSCL、/Scan 并发探测，按 host 缓存 10 分钟；
 *  - 取页：NextDocument 循环，404/410 收敛，送稿器天然支持多页；
 *  - 截断：保留已收字节并补 EOI，避免半截 JPEG 落盘。
 *
 * 这一层只做三件事：能力映射、参数映射、打印忙标记。
 */
object PrinterScan {

    private const val TAG = "HpScan"

    /** 读扫描能力（ScannerCapabilities），映射成 App 自己的 [ScanCaps]。 */
    suspend fun scannerCaps(ip: String): ScanCaps? = withContext(Dispatchers.IO) {
        runCatching {
            val caps = ScanKit.scanCaps(host = ip, onProbe = { Log.d(TAG, "caps: $it") })
            Log.d(
                TAG,
                "scannerCaps: model=${caps.makeAndModel} platen=${caps.hasPlaten} adf=${caps.hasAdf} " +
                    "adfDuplex=${caps.hasAdfDuplex} res=${caps.resolutions} formats=${caps.formats}",
            )
            ScanCaps(
                known = true,
                platen = caps.hasPlaten,
                adf = caps.hasAdf,
                adfDuplex = caps.hasAdfDuplex,
                color = caps.colorModes.isEmpty() ||
                    caps.colorModes.any { it.contains("RGB", true) || it.contains("Color", true) },
                resolutions = caps.resolutions,
                formats = caps.formats,
                maxWidth = caps.maxWidth300,
                maxHeight = caps.maxHeight300,
                version = caps.version ?: "2.0",
            )
        }.onFailure {
            Log.w(TAG, "scannerCaps 失败: ${it.javaClass.simpleName}: ${it.message}")
        }.getOrNull()
    }

    /**
     * 执行一次扫描，逐页回调。平板只出一页（第二次 NextDocument 返回 404 自然结束），
     * 送稿器连续出多页直到 404。
     */
    suspend fun scanPages(
        ip: String,
        settings: ScanSettings = ScanSettings(),
        capsWidth: Int = 0,
        capsHeight: Int = 0,
        onPage: (index: Int, bytes: ByteArray) -> Unit = { _, _ -> },
    ): List<ByteArray> = withContext(Dispatchers.IO) {
        PrinterBusy.enter()
        try {
            val options = settings.toScanOptions(capsWidth, capsHeight)
            Log.d(
                TAG,
                "scanPages: host=$ip source=${options.source} dpi=${options.dpi} color=${options.colorMode} " +
                    "duplex=${options.duplex} region=${options.width300}x${options.height300}",
            )
            val pages = mutableListOf<ByteArray>()
            ScanKit.scan(
                context = hpApp,
                host = ip,
                options = options,
                // 落盘与历史由上层（ScanSaver / ScanRepository）负责，避免相册里多出一份
                saveToGallery = false,
                onEvent = { Log.d(TAG, "scanPages: $it") },
                onProbe = { Log.d(TAG, "scanPages: $it") },
                onPage = { index, bytes, _ ->
                    Log.d(TAG, "scanPages: 第 ${index + 1} 页 ${bytes.size / 1024} KB")
                    pages += bytes
                    onPage(index, bytes)
                },
            )
            pages
        } catch (e: Exception) {
            // 网络抖动 / 打印机拒绝任务都会走这里；调用方一律按「没有拿到页面」处理（弹失败提示），
            // 不能让异常冒泡到协程外，否则整个进程会被未捕获异常带崩。
            Log.w(TAG, "scanPages 失败: ${e.javaClass.simpleName}: ${e.message}")
            emptyList()
        } finally {
            PrinterBusy.exit()
        }
    }

    /** 单页入口（证件扫描等只需要一页的场景），取本次任务的第一页。 */
    suspend fun scan(
        ip: String,
        settings: ScanSettings = ScanSettings(),
        capsWidth: Int = 0,
        capsHeight: Int = 0,
    ): ByteArray? = scanPages(ip, settings, capsWidth, capsHeight).firstOrNull()

    /**
     * 参数映射：设备端一律要 JPEG —— 设备不支持 PDF 时请求 PDF 会直接 400/409，
     * 而 PDF 输出本来就是本地用 [com.hpprint.app.data.scan.core.ScanOutputFormat] 合成的。
     */
    private fun ScanSettings.toScanOptions(capsWidth: Int, capsHeight: Int): ScanOptions = ScanOptions(
        source = if (duplex) ScanSource.ADF else ScanSource.PLATEN,
        dpi = dpi,
        colorMode = colorMode,
        format = "image/jpeg",
        compression = 25,
        duplex = duplex,
        width300 = capsWidth.takeIf { it > 0 },
        height300 = capsHeight.takeIf { it > 0 },
    )
}
