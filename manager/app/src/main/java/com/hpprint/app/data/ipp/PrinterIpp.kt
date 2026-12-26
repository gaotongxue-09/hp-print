package com.hpprint.app.data.ipp

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.util.Log
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.hpprint.app.data.model.hp.HpDeviceId
import com.hpprint.app.data.model.hp.PrinterCaps
import com.hpprint.app.data.model.hp.PrinterProbe
import com.hpprint.app.data.model.hp.PrinterStatus
import com.hpprint.app.data.model.hp.SupplyColor
import com.hpprint.app.data.model.hp.SupplyInfo
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import okio.source
import com.hpprint.app.hpApp
import com.hpprint.app.ui.util.PaperSizes
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager

/**
 * IPP（Internet Printing Protocol）客户端，连接与可靠性策略对齐参考项目 HpPrintScanner：
 *
 *  - 多端点自动探测：惠普新机型打印常走 https/443（IPPS），明文 631 可能关闭。
 *    给定主机后依次尝试首选端点与候选端点（443/631/80/8080/8443），连接失败自动切换。
 *  - HTTPS 信任打印机自签名证书（局域网直连通行做法）。
 *  - 提交 Print-Job 前先以 Get-Printer-Attributes（无副作用）探测出唯一可用端点，
 *    避免重复创建打印任务；并缓存上次成功端点，忙时跳过全端点探测。
 *  - 自动降级：文档格式不支持(0x040A)换格式；属性不支持(0x040B)去掉 Job Template 重试；
 *    打印机忙(0x0507)递增退避重试。
 *  - 完成判定：优先按 job-id → Get-Job-Attributes 权威等待（awaitJobs）；拿不到 id 时
 *    退回 printer-state 轮询。两者对 printer-state/job-state 的枚举值标签同时接受
 *    integer(0x21) 与 enum(0x23)，避免部分打印机用 0x21 编码枚举导致永远读不出状态、
 *    最终误报「等待作业完成超时」。
 *
 * 功能：
 * 1. [probe]     Get-Printer-Attributes —— 采集实时状态与耗材。
 * 2. [printPdf] / [printImage] / [printJpeg] / [printDocument] —— Print-Job 直连打印。
 * 3. [waitUntilPrinterIdle] —— 打印后等待打印机回到空闲。
 */
object PrinterIpp {

    // IPP 值标签
    private const val TAG_OPERATION = 0x01
    private const val TAG_JOB = 0x02
    private const val TAG_END = 0x03
    private const val TAG_INTEGER = 0x21
    private const val TAG_BOOLEAN = 0x22
    private const val TAG_ENUM = 0x23
    private const val TAG_OCTET_STRING = 0x30
    private const val TAG_RESOLUTION = 0x32   // resolution (x:4 y:4 units:1)
    private const val TAG_RANGE = 0x33        // rangeOfInteger (lower:4 upper:4)
    private const val TAG_BEGIN_COLLECTION = 0x34
    private const val TAG_END_COLLECTION = 0x37
    private const val TAG_MEMBER_ATTR_NAME = 0x4A
    private const val TAG_TEXT = 0x41         // textWithoutLanguage
    private const val TAG_NAME = 0x42        // nameWithoutLanguage
    private const val TAG_KEYWORD = 0x44
    private const val TAG_URI = 0x45
    private const val TAG_CHARSET = 0x47
    private const val TAG_NATURAL_LANGUAGE = 0x48
    private const val TAG_MIME = 0x49        // mimeMediaType

    // IPP 操作码
    private const val OP_GET_PRINTER_ATTRIBUTES = 0x000B
    private const val OP_GET_JOB_ATTRIBUTES = 0x0009
    private const val OP_GET_JOBS = 0x000A
    private const val OP_PRINT_JOB = 0x0002
    private const val OP_CREATE_JOB = 0x0005
    private const val OP_SEND_DOCUMENT = 0x0006
    private const val OP_CANCEL_JOB = 0x0008
    private const val OP_PURGE_JOBS = 0x0012

    private const val SUCCESS_MAX = 0x00FF      // 0x0000~0x00FF 成功类
    private const val ERR_BAD_REQUEST = 0x0400
    private const val ERR_DOC_FORMAT_NOT_SUPPORTED = 0x040A
    private const val ERR_ATTRIBUTES_NOT_SUPPORTED = 0x040B
    private const val ERR_BUSY = 0x0507
    private const val TAG = "HpIpp"

    // 每次请求递增 request-id（RFC 2911 要求唯一），避免部分打印机对此做去重判断。
    private val requestIdCounter = java.util.concurrent.atomic.AtomicInteger(1)
    private fun nextRequestId(): Int = requestIdCounter.incrementAndGet()

    // 端点候选（除首选外）：明文 http 排在 https 之前。
    // 实测部分 HP 打印机对 https/443(IPPS) 的 Get-Printer-Attributes 正常响应，
    // 但 Print-Job 大报文会断开连接（ippStatus=null），因此打印优先尝试 http 端点。
    // https/631 是官方 App 的真实路径：mDNS 发现 _ipp._tcp 的 631 端口后会原地升级为
    // _ipps._tcp（端口不变，仅换 TLS），部分新机型只在这条路上接受打印。
    private val CANDIDATES = listOf(
        "http" to 631,
        "http" to 80,
        "https" to 631,
        "http" to 8080,
        "https" to 443,
        "https" to 8443,
    )

    // 打印专用端点顺序：631 优先，80 垫底。
    // 实测 HP Smart Tank 580-590：80 端口的 IPP 只应答查询类操作（Get-Printer-Attributes、
    // Validate-Job 都正常），任何 Print-Job 一律回 HTTP 404 + 空 body，作业根本不会进队列；
    // 同一台机器 631（含 ipps）的 Print-Job 正常返回 0x0000 并建作业。
    // 打印端点只用明文 http：实测 IPPS（https:631/443）能查询，但大报文 Print-Job
    // 上传极慢且经常发不完（21MB 照片 45 秒都传不出去、4.3MB PDF 也要 30 秒以上），
    // 半截请求还会把打印机的 IPP 会话堵住，后续连新 TCP 都连不上。
    // 8080 是 Web/IPP 查询口，不接受 Print-Job，同样不作为打印端点。
    private val PRINT_CANDIDATES = listOf(
        "http" to 631,
        "http" to 80,
    )

    /** 只提供查询/Web 服务、不接受 Print-Job 的端口；保存值落在这里时打印一律改从 631 起。 */
    private val QUERY_ONLY_PRINT_PORTS = setOf(80, 8080)

    /** 明文首选端点首次连接被拒时的重试次数（打印机 IPP 会话数很少，忙时首连常被拒）。 */
    private const val PRINT_ENDPOINT_ATTEMPTS = 3

    /**
     * 一份待发送文档。[bytes] 与 [open] 二选一：
     * - 内存字节（PDF/小图）；
     * - [open] + [length] 流式上传（照片原图 20MB+，避免整包进内存，也不会一次性拼成超大数组）。
     */
    class Document(
        val format: String,
        val bytes: ByteArray? = null,
        val length: Long = 0L,
        val open: (() -> java.io.InputStream?)? = null,
    ) {
        init {
            require(bytes != null || open != null) { "Document 需要 bytes 或 open" }
        }

        companion object {
            fun of(format: String, bytes: ByteArray) = Document(format, bytes = bytes)
            fun ofStream(format: String, length: Long, open: () -> java.io.InputStream?) =
                Document(format, length = length, open = open)
        }
    }

    /** 信任所有证书（仅用于局域网打印机自签证书）。 */
    private val trustAllManager = object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
        override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
    }

    private val http: OkHttpClient = run {
        val ssl = SSLContext.getInstance("TLS").apply {
            init(null, arrayOf(trustAllManager), SecureRandom())
        }
        OkHttpClient.Builder()
            .sslSocketFactory(ssl.socketFactory, trustAllManager)
            .hostnameVerifier(HostnameVerifier { _, _ -> true })
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    // 探测专用：短超时，仅用于无副作用的 Get-Printer-Attributes / Get-Job-Attributes
    private val probeClient: OkHttpClient = http.newBuilder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    // IPP printer-state 枚举值
    private const val STATE_IDLE = 3
    private const val STATE_PROCESSING = 4
    private const val STATE_STOPPED = 5

    // IPP job-state 枚举值（RFC 2911）
    private const val JOB_PENDING = 3
    private const val JOB_PENDING_HELD = 4
    private const val JOB_PROCESSING = 5
    private const val JOB_PROCESSING_STOPPED = 6
    private const val JOB_CANCELED = 7
    private const val JOB_ABORTED = 8
    private const val JOB_COMPLETED = 9

    // -------------------------------------------------------------- 端点

    private data class Endpoint(val scheme: String, val ip: String, val port: Int) {
        val httpUrl get() = "$scheme://$ip:$port/ipp/print"
        val ippUri get() = "${if (scheme == "https") "ipps" else "ipp"}://$ip:$port/ipp/print"
    }

    /** 已下发任务句柄，用于取消 / 按 job-id 权威等待完成。 */
    private data class JobHandle(
        val scheme: String,
        val ip: String,
        val port: Int,
        val jobId: Int,
        val jobUri: String,
    )

    /** Get-Job-Attributes 解析出的单个作业状态。 */
    private data class JobStateInfo(
        val jobId: Int,
        val state: Int,
        val reasons: List<String>,
        val impressionsCompleted: Int = -1,
        val impressionsTotal: Int = -1,
    )

    /** 按 host 记住上次成功的打印端点：下次直连，跳过全端点探测（忙时探测会被挂起超时）。 */
    private val endpointCache = HashMap<String, Endpoint>()

    /**
     * 已确认「只应答查询、不接受 Print-Job」的端点（ip → "scheme:port"）。
     * 实测 80/8080 这类 Web 服务端口：Get-Printer-Attributes 正常、Print-Job 一律 HTTP 404 + 空 body。
     * 记下来后本次进程内不再优先往这些端点提交，避免每次打印都先失败一轮。
     */
    private val printRejected = java.util.Collections.synchronizedMap(HashMap<String, MutableSet<String>>())

    /** 最近一次成功下发/超时下发的任务句柄，供 [waitUntilPrinterIdle] 按 job-id 权威等待。 */
    @Volatile
    private var lastHandle: JobHandle? = null

    /** 本次打印已提交的全部 job-id（多页 = 多个 Print-Job），用于实时判断取消/中止。 */
    private val recentJobIds = java.util.Collections.synchronizedList(mutableListOf<Int>())

    /** 最近一次按 job-id 等待时，是否检测到作业被取消/中止（用于跳过 printer-state 兜底空等）。 */
    @Volatile
    private var lastJobTerminated = false

    /** 开始新一次打印前清空任务跟踪，避免上一份文件的 job-id 干扰。 */
    fun resetJobTracking() {
        recentJobIds.clear()
        lastHandle = null
        lastJobTerminated = false
    }

    /** 检查本次打印已提交的作业里是否有被取消/中止的；用于每页发送前及时停下，不再继续提交。 */
    suspend fun hasCanceledOrAbortedJob(ip: String, port: Int, scheme: String): Boolean =
        withContext(Dispatchers.IO) {
            val handle = lastHandle ?: return@withContext false
            if (handle.ip != ip) return@withContext false
            val ids = recentJobIds.toList()
            if (ids.isEmpty()) return@withContext false
            val ep = endpointCache[ip] ?: Endpoint(handle.scheme, handle.ip, handle.port)
            ids.any { id ->
                getJobState(ep, id)?.let { it.state == JOB_CANCELED || it.state == JOB_ABORTED } == true
            }
        }

    /**
     * 取消打印机队列里本机提交的作业（用户在 App 里点「取消」时调用）。
     *
     * Print-Job 是整包提交，点取消时数据早已进打印机队列，只改本地状态不会让打印机停下来，
     * 必须显式发 Cancel-Job(0x0008)。部分固件对已在处理的作业回 `client-error-not-possible`，
     * 此时用 Purge-Jobs(0x0012) 兜底清空队列（已获产品确认）。
     *
     * @param title 仅用于日志与优先顺序，不参与过滤（队列里都是本机作业）。
     * @return true=打印机确认队列已无未完成作业
     */
    suspend fun cancelJobs(
        ip: String,
        port: Int,
        scheme: String,
        title: String = "",
    ): Boolean = withContext(Dispatchers.IO) {
        if (ip.isBlank()) return@withContext false
        val ep = endpointFor(ip, port, scheme)
        val queue = queryJobList(ep)
        if (queue == null) {
            // 固件不支持 Get-Jobs：无法按作业号取消，直接用 Purge-Jobs 兜底清空队列。
            Log.w(TAG, "cancel: Get-Jobs 不可用，改用 Purge-Jobs (ip=$ip:$port)")
            val st = sendPurgeJobs(ep)
            Log.d(TAG, "cancel: Purge-Jobs → 0x${st.toString(16)} (title=$title)")
            return@withContext st in 0..SUCCESS_MAX
        }
        if (queue.isEmpty()) {
            Log.d(TAG, "cancel: 队列里已无未完成作业 (title=$title)")
            return@withContext true
        }
        val targets = queue.sortedByDescending { it.second == title.take(255) }.map { it.first }
        var rejected = false
        targets.forEach { jobId ->
            val st = sendCancelJob(ep, jobId)
            Log.d(TAG, "cancel: Cancel-Job jobId=$jobId → 0x${st.toString(16)}")
            if (st !in 0..SUCCESS_MAX) rejected = true
        }
        if (rejected) {
            val st = sendPurgeJobs(ep)
            Log.w(TAG, "cancel: Cancel-Job 被拒，改用 Purge-Jobs 兜底 → 0x${st.toString(16)}")
        }
        delay(600)
        val left = queryJobList(ep)?.size ?: -1
        Log.d(TAG, "cancel: 复查队列剩余=$left (title=$title, 已取消=${targets.size})")
        left == 0
    }

    private fun endpointFor(ip: String, port: Int, scheme: String): Endpoint {
        val cached = endpointCache[ip]
        if (cached != null && cached.ip == ip) return cached
        return Endpoint(scheme, ip, port)
    }

    /** Get-Jobs(0x000A) 列出未完成作业：jobId → jobName；固件不支持时返回 null。 */
    private fun queryJobList(ep: Endpoint): List<Pair<Int, String>>? {
        val out = ByteArrayOutputStream()
        out.write(0x01); out.write(0x01)
        writeShort(out, OP_GET_JOBS)
        writeInt(out, nextRequestId())
        out.write(TAG_OPERATION)
        writeAttr(out, TAG_CHARSET, "attributes-charset", "utf-8")
        writeAttr(out, TAG_NATURAL_LANGUAGE, "attributes-natural-language", "en-us")
        writeAttr(out, TAG_URI, "printer-uri", ep.ippUri)
        writeAttr(out, TAG_KEYWORD, "which-jobs", "not-completed")
        writeAttr(out, TAG_KEYWORD, "requested-attributes", "job-id")
        writeAttr(out, TAG_KEYWORD, "", "job-name")
        out.write(TAG_END)

        val req = Request.Builder()
            .url(ep.httpUrl)
            .post(out.toByteArray().toRequestBody("application/ipp".toMediaType()))
            .header("Accept", "application/ipp")
            .build()
        return try {
            probeClient.newCall(req).execute().use { resp ->
                val body = resp.body?.bytes() ?: return null
                if (body.size < 8 || body[0] != 0x01.toByte() || body[1] != 0x01.toByte()) return null
                if (statusCode(body) > SUCCESS_MAX) return null
                val list = mutableListOf<Pair<Int, String>>()
                var pendingName = ""
                forEachAttr(body) { _, name, value ->
                    when (name) {
                        "job-name" -> pendingName = value.toString(Charsets.UTF_8).trim()
                        "job-id" -> if (value.size >= 4) {
                            list.add(readInt(value, 0) to pendingName)
                            pendingName = ""
                        }
                    }
                }
                list
            }
        } catch (e: IOException) {
            Log.d(TAG, "Get-Jobs ${ep.httpUrl} 失败: ${e.javaClass.simpleName}: ${e.message}")
            null
        }
    }

    private fun sendCancelJob(ep: Endpoint, jobId: Int): Int {
        val out = ByteArrayOutputStream()
        out.write(0x01); out.write(0x01)
        writeShort(out, OP_CANCEL_JOB)
        writeInt(out, nextRequestId())
        out.write(TAG_OPERATION)
        writeAttr(out, TAG_CHARSET, "attributes-charset", "utf-8")
        writeAttr(out, TAG_NATURAL_LANGUAGE, "attributes-natural-language", "en-us")
        writeAttr(out, TAG_URI, "printer-uri", ep.ippUri)
        writeIntegerAttr(out, "job-id", jobId)
        writeAttr(out, TAG_NAME, "requesting-user-name", deviceName())
        out.write(TAG_END)
        return postStatus(ep, out.toByteArray())
    }

    private fun sendPurgeJobs(ep: Endpoint): Int {
        val out = ByteArrayOutputStream()
        out.write(0x01); out.write(0x01)
        writeShort(out, OP_PURGE_JOBS)
        writeInt(out, nextRequestId())
        out.write(TAG_OPERATION)
        writeAttr(out, TAG_CHARSET, "attributes-charset", "utf-8")
        writeAttr(out, TAG_NATURAL_LANGUAGE, "attributes-natural-language", "en-us")
        writeAttr(out, TAG_URI, "printer-uri", ep.ippUri)
        writeAttr(out, TAG_NAME, "requesting-user-name", deviceName())
        out.write(TAG_END)
        return postStatus(ep, out.toByteArray())
    }

    private fun postStatus(ep: Endpoint, ippBytes: ByteArray): Int {
        val req = Request.Builder()
            .url(ep.httpUrl)
            .post(ippBytes.toRequestBody("application/ipp".toMediaType()))
            .header("Accept", "application/ipp")
            .build()
        return try {
            probeClient.newCall(req).execute().use { resp ->
                val body = resp.body?.bytes() ?: return -1
                if (body.size < 4) -1 else statusCode(body)
            }
        } catch (e: IOException) {
            Log.w(TAG, "cancel: 请求失败 ${e.javaClass.simpleName}: ${e.message}")
            -1
        }
    }

    private fun deviceName(): String =
        android.os.Build.MODEL?.takeIf { it.isNotBlank() } ?: "android"

    private sealed class SendResult {
        data class Ok(val handle: JobHandle) : SendResult()
        data class ConnectFail(val msg: String, val timeout: Boolean = false) : SendResult()
        data class Reject(val status: Int) : SendResult()
    }

    /** 首选端点（用调用方显式传入的 scheme+port）在前，候选端点去重后跟在后面。 */
    private fun endpointList(ip: String, port: Int, scheme: String): List<Endpoint> {
        val preferred = Endpoint(if (scheme == "https") "https" else "http", ip, port)
        val candidates = CANDIDATES.map { Endpoint(it.first, ip, it.second) }
        return (listOf(preferred) + candidates).distinctBy { it.scheme to it.port }
    }

    /**
     * 打印专用端点顺序。传入端口不是 80 时先尊重它；是 80 时直接跳过（该端口只做查询），
     * 从 631 开始探测，80 作为最后兜底（部分机型只在 80 提供 IPP 打印）。
     */
    private fun printEndpointList(ip: String, port: Int, scheme: String): List<Endpoint> {
        val candidates = PRINT_CANDIDATES.map { Endpoint(it.first, ip, it.second) }
        // 保存端口是 80/8080（只查询不打印）时直接跳过它，从 631 起按候选顺序探测打印。
        val ordered = if (port in QUERY_ONLY_PRINT_PORTS) {
            candidates.distinctBy { it.scheme to it.port }
        } else {
            // 首选端点固定用明文 http：历史上被写成 https 的配置也不会再走 IPPS 传大报文。
            val preferred = Endpoint("http", ip, port)
            (listOf(preferred) + candidates).distinctBy { it.scheme to it.port }
        }
        // 已知拒绝 Print-Job 的端点排到最后：排序稳定，其余顺序不变。
        return ordered.sortedBy { if (isPrintRejected(ip, it)) 1 else 0 }
    }

    private fun endpointKey(ep: Endpoint): String = "${ep.scheme}:${ep.port}"

    private fun isPrintRejected(ip: String, ep: Endpoint): Boolean =
        printRejected[ip]?.contains(endpointKey(ep)) == true

    private fun markPrintRejected(ip: String, ep: Endpoint) {
        printRejected.getOrPut(ip) { java.util.Collections.synchronizedSet(mutableSetOf()) }
            .add(endpointKey(ep))
    }

    /** 端点是否还能接 IPP 请求（能查询或返回「忙」都算可用；忙时 Print-Job 会被重试）。 */
    private fun isEndpointUsable(ep: Endpoint): Boolean =
        when (val s = probeEndpoint(ep)) {
            in 0..SUCCESS_MAX, ERR_BUSY -> true
            else -> false
        }

    // -------------------------------------------------------------- 探测

    /**
     * Get-Printer-Attributes（无副作用）。只探测缓存端点（无缓存时探测首选端点），
     * 单次请求即判在线/离线，保证状态实时；失败返回 [PrinterProbe.reachable] = false。
     */
    suspend fun probe(ip: String, port: Int, scheme: String = "http", timeoutMs: Int = 8000): PrinterProbe =
        withContext(Dispatchers.IO) {
            // Android 17（API 37）起，访问局域网设备必须持有「本地网络」权限；没有权限时
            // 所有 IPP 请求都会被系统拦截，这里直接按离线返回并给出明确日志。
            if (Build.VERSION.SDK_INT >= 37 &&
                hpApp.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                Log.w(TAG, "probe $ip: 缺少本地网络权限 ACCESS_LOCAL_NETWORK（Android 17+）")
                return@withContext PrinterProbe(reachable = false, status = PrinterStatus.OFFLINE)
            }
            runCatching {
                // 优先复用打印时缓存的已知端点，只发一次探测，快速反映在线/离线。
                // 缓存端点探测失败即判离线（不再遍历其余候选端点），避免打印机断网时
                // 每个候选端点都要等一次连接超时，导致状态长时间停留「在线」。
                // 失败时清除缓存，下一轮（5 秒后）无缓存会重新遍历候选端点，可自愈。
                endpointCache[ip]?.let { cached ->
                    val body = probeGetAttributes(cached, timeoutMs)
                    return@runCatching if (body != null) {
                        parseResponse(body).copy(endpointScheme = cached.scheme, endpointPort = cached.port)
                    } else {
                        endpointCache.remove(ip)
                        Log.d(
                            TAG,
                            "probe $ip: 缓存端点 ${cached.scheme}:${cached.port} 失败，已清除缓存待重试",
                        )
                        PrinterProbe(reachable = false, status = PrinterStatus.OFFLINE)
                    }
                }
                // 无缓存（首次探测 / 手动添加）：依次尝试全部候选端点（短超时），任一成功即在线并缓存，
                // 避免打印机实际端口不是 631/80 时被直接判离线。
                for (ep in endpointList(ip, port, scheme)) {
                    val body = probeGetAttributes(ep, minOf(timeoutMs, 5000))
                    if (body != null) {
                        endpointCache[ip] = ep
                        return@runCatching parseResponse(body)
                            .copy(endpointScheme = ep.scheme, endpointPort = ep.port)
                    }
                }
                Log.d(TAG, "probe $ip: 所有候选端点均不可达")
                PrinterProbe(reachable = false, status = PrinterStatus.OFFLINE)
            }.getOrNull() ?: PrinterProbe(reachable = false, status = PrinterStatus.OFFLINE)
        }

    private fun probeGetAttributes(ep: Endpoint, callTimeoutMs: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        out.write(0x01); out.write(0x01)
        writeShort(out, OP_GET_PRINTER_ATTRIBUTES)
        writeInt(out, nextRequestId())
        out.write(TAG_OPERATION)
        writeAttr(out, TAG_CHARSET, "attributes-charset", "utf-8")
        writeAttr(out, TAG_NATURAL_LANGUAGE, "attributes-natural-language", "en-us")
        writeAttr(out, TAG_URI, "printer-uri", ep.ippUri)
        // 明确请求能力相关属性：部分固件默认只返回基础状态，不主动带 document-format-supported。
        val requested = listOf(
            "printer-state", "printer-state-reasons", "printer-make-and-model", "printer-device-id",
            "color-supported", "sides-supported", "media-supported", "media-ready", "media-default",
            "media-type-supported", "media-type-default",
            "copies-supported", "document-format-supported", "printer-resolution-supported",
            "marker-levels", "marker-names", "print-color-mode-supported", "print-color-mode-default",
            "sides-default", "print-quality-supported", "print-quality-default",
            "orientation-requested-supported", "orientation-requested-default",
            "media-source-supported", "media-source-default",
            "borderless-printing-supported", "print-borderless-supported", "full-bleed-supported",
            "print-scaling-supported", "print-scaling-default",
            "job-password-supported", "job-password-encryption-supported",
        )
        requested.forEachIndexed { index, name ->
            out.write(TAG_KEYWORD)
            val head = if (index == 0) "requested-attributes" else ""
            val headBytes = head.toByteArray(Charsets.UTF_8)
            writeShort(out, headBytes.size); out.write(headBytes)
            val valueBytes = name.toByteArray(Charsets.UTF_8)
            writeShort(out, valueBytes.size); out.write(valueBytes)
        }
        out.write(TAG_END)

        val req = Request.Builder()
            .url(ep.httpUrl)
            .post(out.toByteArray().toRequestBody("application/ipp".toMediaType()))
            .header("Accept", "application/ipp")
            .build()
        return try {
            val call = probeClient.newCall(req)
            call.timeout().timeout(callTimeoutMs.toLong(), TimeUnit.MILLISECONDS)
            call.execute().use { resp ->
                val body = resp.body?.bytes() ?: ByteArray(0)
                if (body.size < 8) return null
                if (statusCode(body) > SUCCESS_MAX) return null
                body
            }
        } catch (e: IOException) {
            Log.d(TAG, "probe ${ep.httpUrl} 失败: ${e.javaClass.simpleName}: ${e.message}")
            null
        } catch (e: SecurityException) {
            Log.w(TAG, "probe ${ep.httpUrl} 被系统拦截（本地网络权限）: ${e.message}")
            null
        }
    }

    /**
     * 无副作用端点探测：发送 Get-Printer-Attributes(0x000B)。
     * @return IPP 状态码；-1=连接失败；-2=非 IPP 响应；-3=连接成功但响应超时（打印机忙）
     */
    private fun probeEndpoint(ep: Endpoint): Int {
        val out = ByteArrayOutputStream()
        out.write(0x01); out.write(0x01)
        writeShort(out, OP_GET_PRINTER_ATTRIBUTES)
        writeInt(out, nextRequestId())
        out.write(TAG_OPERATION)
        writeAttr(out, TAG_CHARSET, "attributes-charset", "utf-8")
        writeAttr(out, TAG_NATURAL_LANGUAGE, "attributes-natural-language", "en-us")
        writeAttr(out, TAG_URI, "printer-uri", ep.ippUri)
        out.write(TAG_END)

        val req = Request.Builder()
            .url(ep.httpUrl)
            .post(out.toByteArray().toRequestBody("application/ipp".toMediaType()))
            .header("Accept", "application/ipp")
            .build()
        return try {
            probeClient.newCall(req).execute().use { resp ->
                val body = resp.body?.bytes() ?: ByteArray(0)
                if (body.size < 4 || body[0] != 0x01.toByte() || body[1] != 0x01.toByte()) return -2
                statusCode(body)
            }
        } catch (e: SocketTimeoutException) {
            -3
        } catch (e: IOException) {
            -1
        }
    }

    /**
     * 确定唯一可用端点：
     *  ① 优先复用上次成功端点（忙/超时直接用，惠普忙时会把探测连接挂起）。
     *  ② 否则全端点探测，且用时间预算反复探测——打印机打完一页后网络栈会短暂拒绝新 TCP 连接，
     *     几秒到十几秒内反复探测可避免中途判死导致多页打印失败。
     */
    private suspend fun probeChosenEndpoint(ip: String, port: Int, scheme: String): Endpoint {
        // 缓存的 80/8080/加密端点只证明“能查询”，不证明“能打印”，因此不参与直连；
        // 已被 Print-Job 拒绝过的端点同样跳过。
        endpointCache[ip]?.takeIf {
            it.scheme == "http" && it.port !in QUERY_ONLY_PRINT_PORTS && !isPrintRejected(ip, it)
        }?.let { cached ->
            Log.d(TAG, "print: 使用上次成功端点 ${cached.httpUrl} ...")
            when (val s = probeEndpoint(cached)) {
                in 0..SUCCESS_MAX -> {
                    Log.d(TAG, "  端点可用 ✓ (status=0x${s.toString(16)})")
                    return cached
                }
                ERR_BUSY, -3 -> {
                    Log.d(TAG, "  打印机忙（探测未及时返回），直接用该端点提交打印")
                    return cached
                }
                else -> {
                    Log.d(TAG, "  缓存端点已失效，重新探测")
                    endpointCache.remove(ip)
                }
            }
        }

        // 首选明文端点（保存端口是 80/8080 时强制 631）：打印机 IPP 会话很少，
        // 明文首连常被拒，多试几次比直接换加密端点稳（加密端点大报文发不出去）。
        val primary = Endpoint("http", ip, if (port in QUERY_ONLY_PRINT_PORTS) 631 else port)
        repeat(PRINT_ENDPOINT_ATTEMPTS) { attempt ->
            if (attempt > 0) delay(2000)
            Log.d(TAG, "探测端点 ${primary.httpUrl} ...（第 ${attempt + 1} 次）")
            when (val s = probeEndpoint(primary)) {
                in 0..SUCCESS_MAX -> {
                    Log.d(TAG, "  端点可用 ✓ (status=0x${s.toString(16)})")
                    endpointCache[ip] = primary
                    return primary
                }
                ERR_BUSY, -3 -> {
                    Log.d(TAG, "  打印机忙（探测未及时返回），直接用该端点提交打印")
                    endpointCache[ip] = primary
                    return primary
                }
                -2 -> Log.d(TAG, "  非 IPP 服务，稍后重试")
                else -> Log.d(TAG, "  连接失败，稍后重试")
            }
        }

        // 兜底：其余明文候选（部分机型只在 80 提供 IPP 打印）。
        var busyFallback: Endpoint? = null
        for (ep in printEndpointList(ip, port, scheme)) {
            if (ep == primary || isPrintRejected(ip, ep)) continue
            Log.d(TAG, "探测端点 ${ep.httpUrl} ...")
            when (val s = probeEndpoint(ep)) {
                in 0..SUCCESS_MAX -> {
                    Log.d(TAG, "  端点可用 ✓ (status=0x${s.toString(16)})")
                    endpointCache[ip] = ep
                    return ep
                }
                ERR_BUSY -> if (busyFallback == null) busyFallback = ep
                -3 -> Log.d(TAG, "  响应超时（打印机可能忙）")
                -2 -> Log.d(TAG, "  非 IPP 服务")
                else -> Log.d(TAG, "  连接失败")
            }
        }
        // 探测到至少一个“忙”端点：说明端点有效，交给 submitFormats 做忙重试即可。
        busyFallback?.let {
            endpointCache[ip] = it
            return it
        }
        throw IOException("未找到可用的 IPP 打印端点 $ip")
    }

    // -------------------------------------------------------------- 打印

    /** 把 PDF 字节直接作为 Print-Job 发给打印机（兼容入口，实际走 [printDocument]）。 */
    suspend fun printPdf(
        ip: String,
        port: Int,
        title: String,
        pdfBytes: ByteArray,
        copies: Int = 1,
        colorMode: String = "color",
        paperSize: String = "A4",
        duplex: String = "off",
        quality: Int = 4,
        orientation: Int = 3,
        scheme: String = "http",
        timeoutMs: Int = 20000,
    ): Boolean = printDocument(
        ip = ip,
        port = port,
        title = title,
        candidates = listOf(Document.of("application/pdf", pdfBytes)),
        config = PrintConfig(
            color = colorMode == "color",
            quality = quality,
            copies = copies,
            media = mediaKeyword(paperSize),
            orientation = orientation,
            sides = sidesKeyword(duplex),
        ),
        scheme = scheme,
        timeoutMs = timeoutMs,
    )

    /**
     * 直连打印：把若干文档候选（图片场景 JPEG 优先、PDF 兜底）依次尝试，
     * 与参考项目 HpPrintScanner 的打印策略一致。
     */
    suspend fun printDocument(
        ip: String,
        port: Int,
        title: String,
        candidates: List<Document>,
        config: PrintConfig = PrintConfig(),
        scheme: String = "http",
        timeoutMs: Int = 20000,
        confirmOnTimeout: Boolean = false,
        callTimeoutMs: Long = 0,
    ): Boolean = withContext(Dispatchers.IO) {
        if (candidates.isEmpty()) return@withContext false
        // 每次新打印任务前清理连接池：HP 打印机打印完成后会关闭 keep-alive 连接，
        // 复用旧连接会导致下次请求挂起或直接断开，这里强制新建连接。
        http.connectionPool.evictAll()
        // 整包时限：大文件（照片原图）提交给慢速 IPP 服务时可能长时间不返回，
        // 由调用方给一个总预算，超时即按「未提交」处理，避免界面一直卡在「打印中」。
        val client = if (callTimeoutMs > 0) {
            http.newBuilder().callTimeout(callTimeoutMs, TimeUnit.MILLISECONDS).build()
        } else {
            http
        }
        runCatching {
            val target = probeChosenEndpoint(ip, port, scheme)
            val endpoints = printEndpointList(ip, port, scheme)
            val handle = submitFormats(target, endpoints, title, candidates, config, confirmOnTimeout, client)
            lastHandle = handle
            if (handle.jobId > 0) recentJobIds.add(handle.jobId)
            true
        }.getOrElse { e ->
            Log.w(TAG, "print: 失败 ${e.javaClass.simpleName}: ${e.message}")
            false
        }
    }

    /** 图片直连打印：JPEG 优先、PDF 兜底（参考项目验证过的可靠路径）。 */
    suspend fun printImage(
        ip: String,
        port: Int,
        title: String,
        bitmap: Bitmap,
        config: PrintConfig = PrintConfig(),
        scheme: String = "http",
        timeoutMs: Int = 20000,
    ): Boolean = withContext(Dispatchers.IO) {
        // 黑白打印时生成灰度副本；用毕即回收，避免连续多图打印时原生内存耗尽。
        val grayscale = if (config.color) null else PrintHelper.toGrayscale(bitmap)
        val effective = grayscale ?: bitmap
        try {
            // 优先下发 PDF（已按纸张等比居中排版，带 A4/Letter 页框），
            // 避免裸 JPEG 无页框时被打印机按默认“铺满”拉伸变形；JPEG 仅作降级兜底。
            val pdf = PrintHelper.bitmapToPdfBytes(effective, config)
            val jpg = PrintHelper.bitmapToJpegBytes(effective)
            printDocument(
                ip, port, title,
                listOf(Document.of("application/pdf", pdf), Document.of("image/jpeg", jpg)),
                config, scheme, timeoutMs,
            )
        } finally {
            grayscale?.recycle()
        }
    }

    /** 单张 JPEG 直连打印：HP 打印机普遍拒绝 application/pdf，文档逐页转 JPEG 后走此入口。 */
    suspend fun printJpeg(
        ip: String,
        port: Int,
        title: String,
        jpegBytes: ByteArray,
        config: PrintConfig = PrintConfig(),
        scheme: String = "http",
        timeoutMs: Int = 20000,
    ): Boolean = printDocument(
        ip = ip,
        port = port,
        title = title,
        candidates = listOf(Document.of("image/jpeg", jpegBytes)),
        config = config,
        scheme = scheme,
        timeoutMs = timeoutMs,
    )

    /**
     * 多页 JPEG 合并为一个打印任务：Create-Job 建任务，再逐页 Send-Document（末页 last-document=true）。
     * 比每页一个 Print-Job 少建 N-1 个任务、无需页间等待，明显提速。
     *
     * @return true=全部页已下发；false=建任务后发送失败（不重复回退，避免重复打印）；
     *         null=打印机不支持 Create-Job，调用方应回退到逐页 Print-Job。
     */
    suspend fun printMultiPageJpeg(
        ip: String,
        port: Int,
        scheme: String,
        title: String,
        pages: List<ByteArray>,
        config: PrintConfig = PrintConfig(),
    ): Boolean? = withContext(Dispatchers.IO) {
        if (pages.isEmpty()) return@withContext false
        http.connectionPool.evictAll()
        return@withContext runCatching {
            val target = probeChosenEndpoint(ip, port, scheme)
            var createBody = postIpp(target, encodeCreateJob(target, title, config))
            var status = createBody?.let { statusCode(it) } ?: -1
            // 仍被拒：去掉整个 Job Template 再试一次（作业未被接受，不会重复出纸）。
            if (status == ERR_ATTRIBUTES_NOT_SUPPORTED) {
                createBody = postIpp(target, encodeCreateJob(target, title, config, includeTemplate = false))
                status = createBody?.let { statusCode(it) } ?: -1
            }
            if (createBody == null || status !in 0..SUCCESS_MAX) {
                Log.w(TAG, "printMulti: Create-Job 不可用 (status=0x${status.toString(16)})，回退逐页 Print-Job")
                return@runCatching null
            }
            val handle = parseJobHandle(createBody, target)
            if (handle.jobId <= 0 && handle.jobUri.isEmpty()) {
                Log.w(TAG, "printMulti: Create-Job 响应缺少 job-id/job-uri，回退逐页 Print-Job")
                return@runCatching null
            }
            Log.d(TAG, "printMulti: Create-Job ✓ jobId=${handle.jobId}，开始发送 ${pages.size} 页")
            pages.forEachIndexed { i, page ->
                val isLast = i == pages.lastIndex
                val resp = postIpp(
                    target,
                    encodeSendDocument(target, handle, title, page, "image/jpeg", isLast, config.userName),
                )
                val st = resp?.let { statusCode(it) } ?: -1
                if (st !in 0..SUCCESS_MAX) {
                    Log.w(TAG, "printMulti: 第 ${i + 1}/${pages.size} 页 Send-Document 失败 (0x${st.toString(16)})")
                    // 首页就失败说明该固件不支持 Send-Document：回退逐页任务；已发出部分页则不能重发。
                    return@runCatching if (i == 0) null else false
                }
            }
            lastHandle = handle
            if (handle.jobId > 0) recentJobIds.add(handle.jobId)
            Log.d(TAG, "printMulti: 全部 ${pages.size} 页已下发 ✓")
            true
        }.getOrElse { e ->
            Log.w(TAG, "printMulti: 失败 ${e.javaClass.simpleName}: ${e.message}")
            false
        }
    }

    private fun postIpp(target: Endpoint, ippBytes: ByteArray): ByteArray? {
        val req = Request.Builder()
            .url(target.httpUrl)
            .post(ippBytes.toRequestBody("application/ipp".toMediaType()))
            .header("Accept", "application/ipp")
            .build()
        return try {
            http.newCall(req).execute().use { resp -> resp.body?.bytes() }
        } catch (e: IOException) {
            Log.w(TAG, "postIpp: 请求失败 ${e.message}")
            null
        }
    }

    private fun encodeCreateJob(
        ep: Endpoint,
        title: String,
        config: PrintConfig,
        includeTemplate: Boolean = true,
        includeMediaCol: Boolean = true,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(0x01); out.write(0x01)
        writeShort(out, OP_CREATE_JOB)
        writeInt(out, nextRequestId())
        out.write(TAG_OPERATION)
        writeAttr(out, TAG_CHARSET, "attributes-charset", "utf-8")
        writeAttr(out, TAG_NATURAL_LANGUAGE, "attributes-natural-language", "en-us")
        writeAttr(out, TAG_URI, "printer-uri", ep.ippUri)
        writeAttr(out, TAG_NAME, "requesting-user-name", config.userName.ifBlank { "android" })
        writeAttr(out, TAG_NAME, "job-name", title.take(255))
        if (includeTemplate) {
            out.write(TAG_JOB)
            writeJobTemplate(out, config, includeMediaCol)
        }
        out.write(TAG_END)
        return out.toByteArray()
    }

    /**
     * 作业属性模板的唯一写入点。
     *
     * 无边距用 `media-col`（media-size + 四边 0 边距）表达 —— 该固件的
     * `job-creation-attributes-supported` 里没有 `full-bleed`，发它只会得到 0x0001（被忽略）；
     * 真正生效的是 `media-col` 的四边 margin=0。
     * 非无边距仍用 `media` 关键字，并保留旧固件的 `full-bleed` 兜底。
     * `includeMediaCol=false` 用于设备不认 media-col（0x0400）时的降级重试。
     */
    private fun writeJobTemplate(
        out: ByteArrayOutputStream,
        config: PrintConfig,
        includeMediaCol: Boolean,
    ) {
        writeAttr(out, TAG_KEYWORD, "print-color-mode", if (config.color) "color" else "monochrome")
        writeEnumAttr(out, "print-quality", config.quality)
        writeIntegerAttr(out, "copies", config.copies.coerceIn(1, 99))
        val useMediaCol = config.borderless && includeMediaCol &&
            config.mediaWidthMm > 0f && config.mediaHeightMm > 0f
        if (useMediaCol) {
            writeMediaCol(out, config)
        } else {
            if (config.media.isNotBlank()) {
                writeAttr(out, TAG_KEYWORD, "media", config.media)
            }
            if (config.mediaType.isNotBlank()) {
                writeAttr(out, TAG_KEYWORD, "media-type", config.mediaType)
            }
            if (config.tray.isNotBlank()) {
                writeAttr(out, TAG_KEYWORD, "media-source", config.tray)
            }
            if (config.borderless) {
                writeBooleanAttr(out, "full-bleed", true)
            }
        }
        writeEnumAttr(out, "orientation-requested", config.orientation)
        writeAttr(out, TAG_KEYWORD, "sides", config.sides)
        if (config.pageRanges.isNotBlank()) {
            writeAttr(out, TAG_KEYWORD, "page-ranges", config.pageRanges)
        }
        writeAttr(out, TAG_KEYWORD, "print-scaling", config.scaling)
    }

    /**
     * `media-col` collection：`media-size` + 四边 `margin=0`（无边距）+ `media-type` + `media-source`。
     *
     * 编码要点：集合成员必须先写 `0x4A memberAttrName`（属性名长度 0，值就是成员名），
     * 再写“属性名长度为 0”的值属性。漏掉这一步 HP Smart Tank 580-590 会直接回
     * 0x0400 bad-request —— 旧的 `media-size` 一直发不出去就是这个原因。
     * 实测该写法 + `print-scaling=fill` 返回 0x0000（属性全部被接受、无替换）。
     */
    private fun writeMediaCol(out: ByteArrayOutputStream, config: PrintConfig) {
        out.write(TAG_BEGIN_COLLECTION)
        val nameBytes = "media-col".toByteArray(Charsets.UTF_8)
        writeShort(out, nameBytes.size); out.write(nameBytes)
        writeShort(out, 0) // collection 没有内联值

        // 嵌套 media-size { x-dimension, y-dimension }，单位 1/100 mm
        writeMemberName(out, "media-size")
        out.write(TAG_BEGIN_COLLECTION); writeShort(out, 0); writeShort(out, 0)
        writeMemberInteger(out, "x-dimension", (config.mediaWidthMm * 100f).roundToInt())
        writeMemberInteger(out, "y-dimension", (config.mediaHeightMm * 100f).roundToInt())
        out.write(TAG_END_COLLECTION); writeShort(out, 0); writeShort(out, 0)

        // 四边边距全为 0 = 无边距；这是该固件唯一认可的表达方式
        writeMemberInteger(out, "media-top-margin", 0)
        writeMemberInteger(out, "media-bottom-margin", 0)
        writeMemberInteger(out, "media-left-margin", 0)
        writeMemberInteger(out, "media-right-margin", 0)
        if (config.mediaType.isNotBlank()) writeMemberKeyword(out, "media-type", config.mediaType)
        if (config.tray.isNotBlank()) writeMemberKeyword(out, "media-source", config.tray)

        out.write(TAG_END_COLLECTION); writeShort(out, 0); writeShort(out, 0)
    }

    /** 集合成员名：0x4A + 属性名长度 0 + 值（成员名）。 */
    private fun writeMemberName(out: ByteArrayOutputStream, name: String) {
        out.write(TAG_MEMBER_ATTR_NAME)
        val nameBytes = name.toByteArray(Charsets.UTF_8)
        writeShort(out, 0)
        writeShort(out, nameBytes.size); out.write(nameBytes)
    }

    private fun writeMemberInteger(out: ByteArrayOutputStream, name: String, value: Int) {
        writeMemberName(out, name)
        out.write(TAG_INTEGER); writeShort(out, 0); writeShort(out, 4); writeInt(out, value)
    }

    private fun writeMemberKeyword(out: ByteArrayOutputStream, name: String, value: String) {
        writeMemberName(out, name)
        val valueBytes = value.toByteArray(Charsets.UTF_8)
        out.write(TAG_KEYWORD); writeShort(out, 0); writeShort(out, valueBytes.size); out.write(valueBytes)
    }

    private fun encodeSendDocument(
        ep: Endpoint,
        handle: JobHandle,
        title: String,
        document: ByteArray,
        documentFormat: String,
        lastDocument: Boolean,
        userName: String,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(0x01); out.write(0x01)
        writeShort(out, OP_SEND_DOCUMENT)
        writeInt(out, nextRequestId())
        out.write(TAG_OPERATION)
        writeAttr(out, TAG_CHARSET, "attributes-charset", "utf-8")
        writeAttr(out, TAG_NATURAL_LANGUAGE, "attributes-natural-language", "en-us")
        writeAttr(out, TAG_URI, "printer-uri", ep.ippUri)
        if (handle.jobId > 0) writeIntegerAttr(out, "job-id", handle.jobId)
        else if (handle.jobUri.isNotEmpty()) writeAttr(out, TAG_URI, "job-uri", handle.jobUri)
        writeAttr(out, TAG_NAME, "requesting-user-name", userName.ifBlank { "android" })
        writeAttr(out, TAG_MIME, "document-format", documentFormat)
        writeBooleanAttr(out, "last-document", lastDocument)
        out.write(TAG_END)
        out.write(document)
        return out.toByteArray()
    }

    private fun writeBooleanAttr(out: ByteArrayOutputStream, name: String, value: Boolean) {
        out.write(TAG_BOOLEAN)
        val nameBytes = name.toByteArray(Charsets.UTF_8)
        writeShort(out, nameBytes.size); out.write(nameBytes)
        writeShort(out, 1); out.write(if (value) 1 else 0)
    }

    private fun sidesKeyword(duplex: String): String = when (duplex) {
        "long" -> "two-sided-long-edge"
        "short" -> "two-sided-short-edge"
        else -> "one-sided"
    }

    /** 对唯一端点提交，含格式/属性降级与忙重试。 */
    private suspend fun submitFormats(
        target: Endpoint,
        endpoints: List<Endpoint>,
        title: String,
        candidates: List<Document>,
        config: PrintConfig,
        confirmOnTimeout: Boolean = false,
        client: OkHttpClient = http,
    ): JobHandle {
        var ep = target
        // 本次打印已经提交过的端点：同一个端点不重复尝试，避免 404 死循环。
        val tried = mutableSetOf(ep.httpUrl)
        var formatIdx = 0
        var includeTemplate = true
        var includeMediaCol = true
        var busyRetries = 0
        var connectRetries = 0
        // 模板实际取值必须落日志：边距/无边距问题只看 "template=true" 查不出原因。
        Log.d(
            TAG,
            "print: 模板 media=${config.media} type=${config.mediaType} source=${config.tray} " +
                "size=${config.mediaWidthMm}x${config.mediaHeightMm}mm borderless=${config.borderless} " +
                "scaling=${config.scaling} quality=${config.quality} color=${config.color} " +
                "orientation=${config.orientation} sides=${config.sides}",
        )
        while (true) {
            val doc = candidates[formatIdx]
            val fmt = doc.format
            val kb = (doc.bytes?.size?.toLong() ?: doc.length) / 1024
            Log.d(TAG, "print: 提交 $fmt → ${ep.httpUrl} (template=$includeTemplate, media-col=$includeMediaCol, $kb KB)")
            when (val r = send(ep, client, doc, title, config, includeTemplate, includeMediaCol)) {
                is SendResult.Ok -> {
                    Log.d(TAG, "print: 任务已成功下发 ✓ ($fmt, jobId=${r.handle.jobId})")
                    return r.handle
                }
                is SendResult.ConnectFail ->
                    if (r.timeout) {
                        if (!confirmOnTimeout) {
                            // 文档已发出但等响应超时：打印机多半正在打印，转入完成状态轮询，避免重复提交
                            Log.w(TAG, "print: 文档已发送，等待响应超时，转入完成状态轮询")
                            return JobHandle(ep.scheme, ep.ip, ep.port, -1, ep.ippUri)
                        }
                        // 照片直传：对齐官方 native「无响应即失败」的判定，但不能靠猜——
                        // 先查作业队列确认是否真的被接收：查到按已发送处理，查不到则判失败，
                        // 交给上层回退整页 PDF（否则会一直显示「打印中」而打印机毫无动静）。
                        when (val lookup = findJobByTitle(ep, title)) {
                            is JobLookup.Found -> {
                                Log.w(TAG, "print: 读超时，但队列中已有该作业 (jobId=${lookup.jobId})，按已发送处理")
                                return JobHandle(ep.scheme, ep.ip, ep.port, lookup.jobId, ep.ippUri)
                            }
                            JobLookup.NotFound -> {
                                Log.w(TAG, "print: 读超时且队列中查不到该作业，判定未提交")
                                throw IOException("打印机未确认接收（读超时且队列中无此作业）")
                            }
                            JobLookup.Unknown -> {
                                Log.w(TAG, "print: 读超时，且固件不支持 Get-Jobs，无法确认；按已发送处理")
                                return JobHandle(ep.scheme, ep.ip, ep.port, -1, ep.ippUri)
                            }
                        }
                    } else if (r.msg == "空响应") {
                        // 打印机对 Print-Job 回 HTTP 404 + 空 body：说明这个端点只应答查询类请求
                        // （实测 80、8080 就是如此），换一个能真正接作业的端点重试，
                        // 而不是死磕同一端口、只换文档格式。
                        markPrintRejected(ep.ip, ep)
                        val next = endpoints.firstOrNull {
                            it.httpUrl !in tried && !isPrintRejected(it.ip, it) && isEndpointUsable(it)
                        }
                        if (next != null) {
                            Log.w(
                                TAG,
                                "print: ${ep.httpUrl} 只应答查询、拒绝 Print-Job（HTTP 404/空响应），" +
                                    "改用 ${next.httpUrl} 重新提交",
                            )
                            tried += next.httpUrl
                            ep = next
                            formatIdx = 0
                            includeTemplate = true
                            includeMediaCol = true
                            connectRetries = 0
                        } else if (formatIdx + 1 < candidates.size) {
                            // 没有别的可用端点：退回「换文档格式」的老策略。
                            Log.w(TAG, "print: 空响应，改用下一种格式 ${candidates[formatIdx + 1].format}")
                            formatIdx++
                            includeTemplate = true
                            connectRetries = 0
                        } else {
                            throw IOException("打印机未返回有效响应（可能不支持 ${candidates[formatIdx].format}）")
                        }
                    } else {
                        // 打印机打完一页后会短暂拒绝新 TCP 连接（连接中断/复位），立即判失败会让
                        // 多页打印 / 手动双面在后续页被误判为整份失败。这里做有界退避重试。
                        connectRetries++
                        if (connectRetries > 6) throw IOException("已选定端点但连接中断：${r.msg}")
                        val wait = minOf(1500L * connectRetries, 6000L)
                        Log.w(TAG, "print: 连接中断「${r.msg}」，${wait / 1000} 秒后重试（第 $connectRetries 次）...")
                        delay(wait)
                    }
                is SendResult.Reject -> when (r.status) {
                    ERR_DOC_FORMAT_NOT_SUPPORTED -> {
                        Log.w(TAG, "print: 不支持 $fmt，换下一种格式")
                        formatIdx++
                        includeTemplate = true
                        if (formatIdx >= candidates.size) throw IOException("文档格式均不被支持")
                    }
                    ERR_ATTRIBUTES_NOT_SUPPORTED -> {
                        // 作业未被接受（client-error），重发不会重复出纸：先去掉整个 Job Template 重试一次，
                        // 仍被拒再换下一种格式。
                        if (includeTemplate) {
                            Log.w(TAG, "print: 不支持部分配置，去掉配置属性重试")
                            includeTemplate = false
                        } else {
                            formatIdx++
                            includeTemplate = true
                            if (formatIdx >= candidates.size) throw IOException("属性不支持")
                        }
                    }
                    ERR_BUSY -> {
                        busyRetries++
                        if (busyRetries > 30)
                            throw IOException("打印机持续忙：请重启打印机（关机 10 秒再开）以清空队列后重试")
                        val waitMs = minOf(2000L * busyRetries, 5000L)
                        Log.w(TAG, "print: 打印机忙，${waitMs / 1000} 秒后重试（第 $busyRetries 次）...")
                        delay(waitMs)
                    }
                    ERR_BAD_REQUEST -> {
                        // 0x0400：作业被整体判为非法。最可能的来源是设备不认 media-col，
                        // 退化成 media 关键字重发一次（作业未被接受，不会重复出纸）。
                        if (includeMediaCol) {
                            Log.w(TAG, "print: 设备判请求非法，去掉 media-col 改用 media 关键字重试")
                            includeMediaCol = false
                        } else {
                            throw IOException("打印被拒绝 status=0x400")
                        }
                    }
                    else -> throw IOException("打印被拒绝 status=0x${r.status.toString(16)}")
                }
            }
        }
    }

    /** 发送构建好的 IPP 打印请求；连接/读取超时与连接失败区分返回。 */
    private fun send(
        target: Endpoint,
        client: OkHttpClient,
        document: Document,
        title: String,
        config: PrintConfig,
        includeTemplate: Boolean,
        includeMediaCol: Boolean = true,
    ): SendResult {
        val header = encodePrintJob(
            target, title, config, includeTemplate, document.format, includeMediaCol,
        )
        // 头 + 正文一起流式写出：照片原图不会整包进内存，也不会先拼成一个 20MB+ 的数组再发。
        val body = object : RequestBody() {
            override fun contentType() = "application/ipp".toMediaType()
            override fun contentLength(): Long =
                header.size.toLong() + (document.bytes?.size?.toLong() ?: document.length)

            override fun writeTo(sink: BufferedSink) {
                sink.write(header)
                val inline = document.bytes
                if (inline != null) {
                    sink.write(inline)
                    return
                }
                val input = document.open?.invoke() ?: throw IOException("无法打开待打印文档")
                input.use { sink.writeAll(it.source()) }
            }
        }
        val req = Request.Builder()
            .url(target.httpUrl)
            .post(body)
            .header("Accept", "application/ipp")
            .build()
        return try {
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.bytes() ?: ByteArray(0)
                if (body.size < 4) {
                    // 这一段以前不记 HTTP 码，导致"作业没进队列"查不出原因。
                    // 实测 HP Smart Tank 580 的 80 端口就是 404 + 空 body。
                    Log.w(
                        TAG,
                        "print: 空响应 HTTP ${resp.code}, Content-Type=${resp.header("Content-Type")}, " +
                            "${body.size} 字节 → ${target.httpUrl}",
                    )
                    return SendResult.ConnectFail("空响应")
                }
                val status = statusCode(body)
                Log.d(TAG, "print: HTTP ${resp.code}, IPP status=0x${status.toString(16)}")
                if (status in 0..SUCCESS_MAX) SendResult.Ok(parseJobHandle(body, target))
                else SendResult.Reject(status)
            }
        } catch (e: InterruptedIOException) {
            // 含 SocketTimeoutException 与 callTimeout（整包时限）：都按「没拿到响应」处理，
            // 由 submitFormats 决定是轮询完成状态（文档）还是查队列确认是否已提交（照片）。
            SendResult.ConnectFail(e.message ?: "读取超时", timeout = true)
        } catch (e: IOException) {
            SendResult.ConnectFail(e.message ?: "连接失败", timeout = false)
        }
    }

    // -------------------------------------------------------------- 空闲 / 完成等待

    /** 打印机状态快照：printer-state + queued-job-count。 */
    private data class StateSnapshot(val printerState: Int, val queuedCount: Int)

    /**
     * 提交打印后阻塞轮询，直到打印机处理完当前任务并回到空闲（idle 且队列为空）。
     * 手动双面必须用它：正面打完、机器真正空闲后再提示用户翻面，避免边打印边翻面。
     * 优先用最近一次任务的 job-id 走 Get-Job-Attributes 权威等待；拿不到 id 时退回 printer-state 轮询。
     * @return true = 已回到空闲；false = 未检测到任务或等待超时
     */
    suspend fun waitUntilPrinterIdle(
        ip: String,
        port: Int,
        scheme: String = "http",
        timeoutMs: Int = 180000,
        onProgress: (suspend (completed: Int, total: Int) -> Unit)? = null,
    ): Boolean = withContext(Dispatchers.IO) {
        // ① 有明确 job-id 时，权威等待本次打印提交的全部作业 finish（completed/aborted/canceled）。
        //    多页文档是多个 Print-Job，必须全部跟踪，否则只等最后一页会漏掉取消。
        val handle = lastHandle
        var jobConfirmed = false
        val ids = if (handle != null && handle.ip == ip) {
            recentJobIds.toList().filter { it > 0 }.ifEmpty { listOf(handle.jobId) }
        } else {
            emptyList()
        }
        if (handle != null && handle.ip == ip && ids.any { it > 0 }) {
            val ep = endpointCache[ip] ?: Endpoint(handle.scheme, handle.ip, handle.port)
            jobConfirmed = awaitJobs(ep, ids, timeoutMs, onProgress)
            if (!jobConfirmed && lastJobTerminated) {
                // 作业被取消/中止：立即结束，不要再走 printer-state 兜底空等。
                Log.w(TAG, "waitIdle: 作业已取消/中止，立即结束等待")
                return@withContext false
            }
            if (!jobConfirmed) Log.w(TAG, "waitIdle: 按 job-id 等待未确认完成，退回 printer-state 轮询兜底")
        }
        // ② 作业状态完成不代表纸张已打完（HP 可能提前上报 completed），
        //    再确认打印机物理空闲（idle 且队列为空）后才算真正打完。
        //    已确认作业完成时跳过「确认任务被接收」阶段，避免空等 25 秒。
        waitByPrinterState(ip, port, scheme, timeoutMs, requireAccept = !jobConfirmed)
    }

    // -------------------------------------------------------------- 超时作业回查

    /** 单个作业的收敛结果（超时回查 / 后台巡检用）。 */
    enum class JobOutcome { COMPLETED, FAILED, PENDING, UNKNOWN }

    /** 查询单个作业状态；查询不可用或作业不存在时返回 [JobOutcome.UNKNOWN]。 */
    suspend fun queryJobOutcome(
        ip: String,
        port: Int,
        scheme: String = "http",
        jobId: Int,
    ): JobOutcome = withContext(Dispatchers.IO) {
        if (ip.isBlank() || jobId <= 0) return@withContext JobOutcome.UNKNOWN
        val info = jobStateOf(ip, port, scheme, jobId) ?: return@withContext JobOutcome.UNKNOWN
        when (info.state) {
            JOB_COMPLETED -> JobOutcome.COMPLETED
            JOB_CANCELED, JOB_ABORTED -> JobOutcome.FAILED
            JOB_PENDING, JOB_PENDING_HELD, JOB_PROCESSING, JOB_PROCESSING_STOPPED -> JobOutcome.PENDING
            else -> JobOutcome.UNKNOWN
        }
    }

    /**
     * 按 job-id 等待作业收敛（completed / aborted / canceled）。
     * 查询不可用但打印机已空闲且队列为空时，按已完成处理；超时仍无法确认返回 [JobOutcome.UNKNOWN]。
     */
    suspend fun awaitJobOutcome(
        ip: String,
        port: Int,
        scheme: String = "http",
        jobId: Int,
        timeoutMs: Int = 180_000,
    ): JobOutcome = withContext(Dispatchers.IO) {
        if (ip.isBlank() || jobId <= 0) return@withContext JobOutcome.UNKNOWN
        val deadline = System.currentTimeMillis() + timeoutMs
        var last = JobOutcome.UNKNOWN
        while (System.currentTimeMillis() < deadline) {
            when (val outcome = queryJobOutcome(ip, port, scheme, jobId)) {
                JobOutcome.COMPLETED, JobOutcome.FAILED -> return@withContext outcome
                JobOutcome.PENDING -> last = JobOutcome.PENDING
                JobOutcome.UNKNOWN -> {
                    // 作业已从队列消失且打印机空闲：视为打印完成，避免把正常出纸误判成失败。
                    if (isPrinterIdle(ip, port, scheme)) return@withContext JobOutcome.COMPLETED
                }
            }
            delay(2000)
        }
        last
    }

    /** 轻量判断打印机是否空闲（idle 且队列为空）；查询失败按“非空闲”处理。 */
    suspend fun isPrinterIdle(
        ip: String,
        port: Int,
        scheme: String = "http",
    ): Boolean = withContext(Dispatchers.IO) {
        if (ip.isBlank()) return@withContext false
        val snapshot = endpointList(ip, port, scheme).firstNotNullOfOrNull { probeState(it) }
            ?: return@withContext false
        snapshot.printerState == STATE_IDLE && snapshot.queuedCount == 0
    }

    /** 多端点尝试按 job-id 查询作业状态；全部失败返回 null。 */
    private fun jobStateOf(ip: String, port: Int, scheme: String, jobId: Int): JobStateInfo? {
        val endpoints = buildList {
            endpointCache[ip]?.let { add(it) }
            add(Endpoint(scheme, ip, port))
            add(Endpoint("http", ip, 631))
            add(Endpoint("http", ip, 80))
        }.distinct()
        return endpoints.firstNotNullOfOrNull { getJobState(it, jobId) }
    }

    /** 按 job-id 权威等待作业完成（completed=9）。aborted/canceled 判失败；其余继续等。 */
    private suspend fun awaitJobs(
        ep: Endpoint,
        jobIds: List<Int>,
        timeoutMs: Int,
        onProgress: (suspend (completed: Int, total: Int) -> Unit)? = null,
    ): Boolean {
        val ids = jobIds.filter { it > 0 }
        if (ids.isEmpty()) return false
        lastJobTerminated = false
        val lastStates = HashMap<Int, JobStateInfo>()
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            ids.forEach { id -> getJobState(ep, id)?.let { lastStates[id] = it } }
            val infos = ids.mapNotNull { lastStates[it] }
            if (infos.size == ids.size) {
                // 页数进度：job-impressions-completed / job-impressions（打印机上报后才有值）
                val completed = infos.sumOf { it.impressionsCompleted.coerceAtLeast(0) }
                val total = infos.sumOf { it.impressionsTotal.coerceAtLeast(0) }
                if (onProgress != null && total > 0 && completed >= 0) {
                    onProgress.invoke(completed.coerceAtMost(total), total)
                }
                val aborted = infos.firstOrNull { it.state == JOB_ABORTED }
                val canceled = infos.firstOrNull { it.state == JOB_CANCELED }
                when {
                    aborted != null -> {
                        Log.w(TAG, "waitIdle: 作业 ${aborted.jobId} 被打印机中止，原因：${aborted.reasons.joinToString().ifEmpty { "未提供" }}")
                        lastJobTerminated = true
                        return false
                    }
                    canceled != null -> {
                        Log.w(TAG, "waitIdle: 作业 ${canceled.jobId} 已取消")
                        lastJobTerminated = true
                        return false
                    }
                    infos.all { it.state == JOB_COMPLETED } -> {
                        Log.d(TAG, "waitIdle: 作业全部完成 ✓ (${ids.size} 个)")
                        return true
                    }
                    else -> {
                        val doing = infos.count { it.state == JOB_PROCESSING || it.state == JOB_PROCESSING_STOPPED }
                        val queued = infos.count { it.state == JOB_PENDING || it.state == JOB_PENDING_HELD }
                        Log.d(TAG, "waitIdle: 打印中… 处理中 $doing / 排队 $queued / 共 ${ids.size}")
                    }
                }
            }
            delay(1500)
        }
        Log.w(TAG, "waitIdle: 等待作业完成超时")
        return false
    }

    /** 按 printer-state 轮询：先确认任务被接收（[requireAccept]），再等空闲。 */
    private suspend fun waitByPrinterState(
        ip: String,
        port: Int,
        scheme: String,
        timeoutMs: Int,
        requireAccept: Boolean = true,
    ): Boolean {
        val endpoints = endpointList(ip, port, scheme)

        fun query(): StateSnapshot? {
            for (ep in endpoints) {
                probeState(ep)?.let { return it }
            }
            return null
        }

        // 阶段1：确认任务被接收（processing 或队列>0），最多 25s
        if (requireAccept) {
            var saw = false
            val t1 = System.currentTimeMillis()
            while (System.currentTimeMillis() - t1 < 25000) {
                val q = query()
                if (q != null && (q.printerState == STATE_PROCESSING || q.queuedCount > 0)) {
                    saw = true
                    break
                }
                delay(1000)
            }
            if (!saw) {
                Log.w(TAG, "waitIdle: 未检测到任务被接收")
                return false
            }
            Log.d(TAG, "waitIdle: 打印机已开始处理，等待物理打印完成 ...")
        }

        // 阶段2：等待空闲（idle 且队列为空）
        val t2 = System.currentTimeMillis()
        while (System.currentTimeMillis() - t2 < timeoutMs) {
            val q = query()
            if (q != null && q.printerState == STATE_IDLE && q.queuedCount == 0) {
                Log.d(TAG, "waitIdle: 打印完成，打印机已空闲 ✓")
                return true
            }
            delay(2000)
        }
        Log.w(TAG, "waitIdle: 等待空闲超时")
        return false
    }

    /** 查询 printer-state / queued-job-count（短超时、无副作用），失败返回 null。 */
    private fun probeState(ep: Endpoint): StateSnapshot? {
        val out = ByteArrayOutputStream()
        out.write(0x01); out.write(0x01)
        writeShort(out, OP_GET_PRINTER_ATTRIBUTES)
        writeInt(out, nextRequestId())
        out.write(TAG_OPERATION)
        writeAttr(out, TAG_CHARSET, "attributes-charset", "utf-8")
        writeAttr(out, TAG_NATURAL_LANGUAGE, "attributes-natural-language", "en-us")
        writeAttr(out, TAG_URI, "printer-uri", ep.ippUri)
        out.write(TAG_END)

        val req = Request.Builder()
            .url(ep.httpUrl)
            .post(out.toByteArray().toRequestBody("application/ipp".toMediaType()))
            .header("Accept", "application/ipp")
            .build()
        return try {
            probeClient.newCall(req).execute().use { resp ->
                val body = resp.body?.bytes() ?: ByteArray(0)
                if (body.size < 8) return null
                if (statusCode(body) > SUCCESS_MAX) return null
                var state = -1
                var queued = -1
                forEachAttr(body) { tag, name, value ->
                    if (name == "printer-state" && (tag == TAG_ENUM || tag == TAG_INTEGER) && value.size >= 4)
                        state = readInt(value, 0)
                    if (name == "queued-job-count" && tag == TAG_INTEGER && value.size >= 4)
                        queued = readInt(value, 0)
                }
                if (state < 0) null else StateSnapshot(state, if (queued < 0) 0 else queued)
            }
        } catch (e: IOException) {
            null
        }
    }

    /** Get-Job-Attributes(0x0009)：按 job-id 查询单个作业的 job-state / job-state-reasons。 */
    private fun getJobState(ep: Endpoint, jobId: Int): JobStateInfo? {
        val out = ByteArrayOutputStream()
        out.write(0x01); out.write(0x01)
        writeShort(out, OP_GET_JOB_ATTRIBUTES)
        writeInt(out, nextRequestId())
        out.write(TAG_OPERATION)
        writeAttr(out, TAG_CHARSET, "attributes-charset", "utf-8")
        writeAttr(out, TAG_NATURAL_LANGUAGE, "attributes-natural-language", "en-us")
        writeAttr(out, TAG_URI, "printer-uri", ep.ippUri)
        writeIntegerAttr(out, "job-id", jobId)
        out.write(TAG_END)

        val req = Request.Builder()
            .url(ep.httpUrl)
            .post(out.toByteArray().toRequestBody("application/ipp".toMediaType()))
            .header("Accept", "application/ipp")
            .build()
        return try {
            probeClient.newCall(req).execute().use { resp ->
                val body = resp.body?.bytes() ?: return null
                if (body.size < 4 || body[0] != 0x01.toByte() || body[1] != 0x01.toByte()) return null
                if (statusCode(body) > SUCCESS_MAX) return null
                var state = -1
                var completed = -1
                var total = -1
                val reasons = mutableListOf<String>()
                forEachAttr(body) { tag, name, value ->
                    if (name == "job-state" && (tag == TAG_ENUM || tag == TAG_INTEGER) && value.size >= 4)
                        state = readInt(value, 0)
                    if (name == "job-state-reasons" && tag == TAG_KEYWORD && value.isNotEmpty())
                        reasons.add(value.toString(Charsets.UTF_8))
                    if (name == "job-impressions-completed" && (tag == TAG_INTEGER || tag == TAG_ENUM) && value.size >= 4)
                        completed = readInt(value, 0)
                    if (name == "job-impressions" && (tag == TAG_INTEGER || tag == TAG_ENUM) && value.size >= 4)
                        total = readInt(value, 0)
                }
                if (state < 0) null else JobStateInfo(jobId, state, reasons, completed, total)
            }
        } catch (e: IOException) {
            null
        }
    }

    /** Get-Jobs 查询结果：Found=队列里有本作业；NotFound=确认没有；Unknown=查询本身不可用。 */
    private sealed class JobLookup {
        data class Found(val jobId: Int) : JobLookup()
        object NotFound : JobLookup()
        object Unknown : JobLookup()
    }

    /**
     * 按 job-name 在打印机队列里查本次提交的作业（Get-Jobs 0x000A）。
     * 仅用于照片直传「读超时」后的确认：打印机解析完报文才会把作业登记进队列，
     * 因此短间隔重查几次，避免把正在登记的作业误判成未提交而重复出纸。
     */
    private suspend fun findJobByTitle(ep: Endpoint, title: String): JobLookup {
        var sawResponse = false
        // 两次即可：超时后立刻查一次，3 秒后再确认一次；固件若不响应 Get-Jobs 也别拖太久。
        repeat(2) { attempt ->
            if (attempt > 0) delay(3000)
            when (val r = queryJobs(ep, title)) {
                is JobLookup.Found -> return r
                JobLookup.NotFound -> sawResponse = true
                JobLookup.Unknown -> Unit
            }
        }
        return if (sawResponse) JobLookup.NotFound else JobLookup.Unknown
    }

    private fun queryJobs(ep: Endpoint, title: String): JobLookup {
        val wanted = title.take(255)
        val out = ByteArrayOutputStream()
        out.write(0x01); out.write(0x01)
        writeShort(out, OP_GET_JOBS)
        writeInt(out, nextRequestId())
        out.write(TAG_OPERATION)
        writeAttr(out, TAG_CHARSET, "attributes-charset", "utf-8")
        writeAttr(out, TAG_NATURAL_LANGUAGE, "attributes-natural-language", "en-us")
        writeAttr(out, TAG_URI, "printer-uri", ep.ippUri)
        writeAttr(out, TAG_KEYWORD, "which-jobs", "all")
        writeAttr(out, TAG_KEYWORD, "requested-attributes", "job-id")
        writeAttr(out, TAG_KEYWORD, "", "job-name")
        out.write(TAG_END)

        val req = Request.Builder()
            .url(ep.httpUrl)
            .post(out.toByteArray().toRequestBody("application/ipp".toMediaType()))
            .header("Accept", "application/ipp")
            .build()
        return try {
            probeClient.newCall(req).execute().use { resp ->
                val body = resp.body?.bytes() ?: return JobLookup.Unknown
                if (body.size < 8 || body[0] != 0x01.toByte() || body[1] != 0x01.toByte()) {
                    return JobLookup.Unknown
                }
                if (statusCode(body) > SUCCESS_MAX) return JobLookup.Unknown
                var lastJobId = -1
                var matched = -1
                forEachAttr(body) { tag, name, value ->
                    if (name == "job-id" && (tag == TAG_INTEGER || tag == TAG_ENUM) && value.size >= 4) {
                        lastJobId = readInt(value, 0)
                    }
                    if (matched <= 0 && lastJobId > 0 && name == "job-name" &&
                        value.toString(Charsets.UTF_8).trim() == wanted
                    ) {
                        matched = lastJobId
                    }
                }
                if (matched > 0) JobLookup.Found(matched) else JobLookup.NotFound
            }
        } catch (e: IOException) {
            Log.d(TAG, "Get-Jobs ${ep.httpUrl} 失败: ${e.javaClass.simpleName}: ${e.message}")
            JobLookup.Unknown
        }
    }

    // -------------------------------------------------------------- 请求构建

    /** 只编码 IPP 头（operation + 属性组），文档正文由 [send] 单独流式写入。 */
    private fun encodePrintJob(
        ep: Endpoint,
        title: String,
        config: PrintConfig,
        includeTemplate: Boolean,
        documentFormat: String,
        includeMediaCol: Boolean = true,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(0x01); out.write(0x01)
        writeShort(out, OP_PRINT_JOB)
        writeInt(out, nextRequestId())

        out.write(TAG_OPERATION)
        writeAttr(out, TAG_CHARSET, "attributes-charset", "utf-8")
        writeAttr(out, TAG_NATURAL_LANGUAGE, "attributes-natural-language", "en-us")
        writeAttr(out, TAG_URI, "printer-uri", ep.ippUri)
        writeAttr(out, TAG_NAME, "requesting-user-name", config.userName.ifBlank { "android" })
        writeAttr(out, TAG_NAME, "job-name", title.take(255))
        writeAttr(out, TAG_MIME, "document-format", documentFormat)

        // 作业属性组（打印配置）。
        // 不要发 job-impressions：HP Smart Tank 580-590 固件把它判为 0x0400 bad-request，
        // 单发该属性即被拒，整个作业都进不了队列。
        if (includeTemplate) {
            out.write(TAG_JOB)
            writeJobTemplate(out, config, includeMediaCol)
        }

        out.write(TAG_END)
        return out.toByteArray()
    }

    private fun mediaKeyword(paper: String): String = PaperSizes.ippMedia(paper, false, null)

    private fun writeAttr(out: ByteArrayOutputStream, tag: Int, name: String, value: String) {
        out.write(tag)
        val nameBytes = name.toByteArray(Charsets.UTF_8)
        writeShort(out, nameBytes.size); out.write(nameBytes)
        val valueBytes = value.toByteArray(Charsets.UTF_8)
        writeShort(out, valueBytes.size); out.write(valueBytes)
    }

    private fun writeIntegerAttr(out: ByteArrayOutputStream, name: String, value: Int) {
        out.write(TAG_INTEGER)
        val nameBytes = name.toByteArray(Charsets.UTF_8)
        writeShort(out, nameBytes.size); out.write(nameBytes)
        writeShort(out, 4); writeInt(out, value)
    }

    private fun writeEnumAttr(out: ByteArrayOutputStream, name: String, value: Int) {
        out.write(TAG_ENUM)
        val nameBytes = name.toByteArray(Charsets.UTF_8)
        writeShort(out, nameBytes.size); out.write(nameBytes)
        writeShort(out, 4); writeInt(out, value)
    }

    private fun writeShort(out: ByteArrayOutputStream, v: Int) {
        out.write((v shr 8) and 0xFF); out.write(v and 0xFF)
    }

    private fun writeInt(out: ByteArrayOutputStream, v: Int) {
        out.write((v shr 24) and 0xFF); out.write((v shr 16) and 0xFF)
        out.write((v shr 8) and 0xFF); out.write(v and 0xFF)
    }

    // -------------------------------------------------------------- 响应解析

    private fun statusCode(data: ByteArray): Int =
        ((data[2].toInt() and 0xff) shl 8) or (data[3].toInt() and 0xff)

    /** 从 Print-Job 成功响应中解析 job-id / job-uri，供按 job-id 权威等待与取消。 */
    private fun parseJobHandle(body: ByteArray, ep: Endpoint): JobHandle {
        var jobId = -1
        var jobUri = ""
        forEachAttr(body) { tag, name, value ->
            if (name == "job-id" && (tag == TAG_INTEGER || tag == TAG_ENUM) && value.size >= 4)
                jobId = readInt(value, 0)
            if (name == "job-uri" && tag == TAG_URI)
                jobUri = value.toString(Charsets.UTF_8)
        }
        return JobHandle(ep.scheme, ep.ip, ep.port, jobId, jobUri)
    }

    private fun parseResponse(data: ByteArray): PrinterProbe {
        if (data.size < 8) return PrinterProbe(reachable = false, status = PrinterStatus.OFFLINE)
        if (statusCode(data) > SUCCESS_MAX) return PrinterProbe(reachable = true, status = PrinterStatus.ERROR)

        var printerState = 3 // idle
        var makeModel: String? = null
        val levels = mutableListOf<Int>()
        val markerNames = mutableListOf<String>()
        var color: Boolean? = null
        var duplex: Boolean? = null
        val media = linkedSetOf<String>()
        val mediaReady = linkedSetOf<String>()
        var defaultMedia = ""
        val mediaTypes = linkedSetOf<String>()
        var defaultMediaType = ""
        val formats = linkedSetOf<String>()
        val reasons = linkedSetOf<String>()
        var deviceId = ""
        var maxCopies = 99
        val trays = linkedSetOf<String>()
        var defaultTray = ""
        var borderless = false
        var securePrint = false
        var minPin = 0
        var maxPin = 0
        val colorModes = linkedSetOf<String>()
        var sidesDefault = ""
        val qualities = linkedSetOf<Int>()
        var defaultQuality = -1
        val orientations = linkedSetOf<Int>()
        var defaultOrientation = -1
        var sawCapabilities = false

        // 1setOf 多值属性（marker-levels/marker-names）：第一个值带属性名，
        // 后续值 name 为空，需沿用前一个已命名属性名归并，否则只读到第一个墨盒。
        var lastName: String? = null
        var pos = 8
        while (pos + 1 < data.size) {
            val tag = data[pos].toInt() and 0xff
            if (tag == TAG_END) break
            if (tag <= 0x0f) { pos++; continue }          // 属性组标签
            if (tag == 0x7f) { pos += 5; continue }       // 扩展值标签
            if (pos + 3 > data.size) break

            val nameLen = ((data[pos + 1].toInt() and 0xff) shl 8) or (data[pos + 2].toInt() and 0xff)
            val nameStart = pos + 3
            if (nameStart + nameLen + 2 > data.size) break
            val name = String(data, nameStart, nameLen, Charsets.UTF_8)
            val vp = nameStart + nameLen
            val valLen = ((data[vp].toInt() and 0xff) shl 8) or (data[vp + 1].toInt() and 0xff)
            val vs = vp + 2
            if (vs + valLen > data.size) break
            val value = data.copyOfRange(vs, vs + valLen)

            val attrName = if (name.isNotEmpty()) name.also { lastName = it } else (lastName ?: "")

            when (attrName) {
                "printer-state" -> if ((tag == TAG_ENUM || tag == TAG_INTEGER) && valLen >= 4) printerState = readInt(value, 0)
                "printer-state-reasons" -> {
                    val reason = textValue(tag, value).trim()
                    if (reason.isNotEmpty() && reason != "none") reasons.add(reason)
                }
                "printer-make-and-model" -> makeModel = textValue(tag, value).ifBlank { null }
                "printer-device-id" -> deviceId = textValue(tag, value)
                "marker-levels" -> levels.addAll(parseIntegerValues(value))
                "marker-names" -> markerNames.addAll(parseNames(value))
                "color-supported" -> if (tag == TAG_BOOLEAN && valLen >= 1) {
                    color = value[0].toInt() != 0
                    sawCapabilities = true
                }
                "sides-supported" -> if (tag == TAG_KEYWORD || tag == TAG_NAME) {
                    val s = textValue(tag, value)
                    when {
                        s.contains("two-sided") -> duplex = true
                        s.contains("one-sided") -> if (duplex == null) duplex = false
                    }
                    sawCapabilities = true
                }
                "media-supported" -> if (tag == TAG_KEYWORD || tag == TAG_NAME) {
                    val s = textValue(tag, value)
                    if (s.isNotEmpty()) media.add(s)
                    sawCapabilities = true
                }
                "media-ready" -> if (tag == TAG_KEYWORD || tag == TAG_NAME) {
                    val s = textValue(tag, value)
                    if (s.isNotEmpty()) {
                        media.add(s)
                        mediaReady.add(s)
                    }
                    sawCapabilities = true
                }
                "media-default" -> if (tag == TAG_KEYWORD || tag == TAG_NAME) {
                    defaultMedia = textValue(tag, value)
                    sawCapabilities = true
                }
                "media-type-supported" -> if (tag == TAG_KEYWORD || tag == TAG_NAME) {
                    val s = textValue(tag, value)
                    if (s.isNotEmpty()) mediaTypes.add(s)
                    sawCapabilities = true
                }
                "media-type-default" -> if (tag == TAG_KEYWORD || tag == TAG_NAME) {
                    defaultMediaType = textValue(tag, value)
                    sawCapabilities = true
                }
                "copies-supported" -> if (tag == TAG_RANGE && valLen >= 8) {
                    maxCopies = readInt(value, 4).coerceIn(1, 999)
                    sawCapabilities = true
                }
                "document-format-supported" -> if (tag == TAG_MIME || tag == TAG_KEYWORD) {
                    val s = textValue(tag, value)
                    if (s.isNotEmpty()) formats.add(s)
                    sawCapabilities = true
                }
                "print-color-mode-supported" -> if (tag == TAG_KEYWORD || tag == TAG_NAME) {
                    val s = textValue(tag, value)
                    when {
                        s.equals("color", true) -> colorModes.add("color")
                        s.equals("monochrome", true) -> colorModes.add("grayscale")
                    }
                    sawCapabilities = true
                }
                "sides-default" -> if (tag == TAG_KEYWORD || tag == TAG_NAME) {
                    sidesDefault = textValue(tag, value)
                    sawCapabilities = true
                }
                "print-quality-supported" -> if (tag == TAG_ENUM || tag == TAG_INTEGER) {
                    val q = if (valLen >= 4) readInt(value, 0) else -1
                    if (q in 3..5) qualities.add(q)
                    sawCapabilities = true
                }
                "print-quality-default" -> if (tag == TAG_ENUM || tag == TAG_INTEGER) {
                    if (valLen >= 4) defaultQuality = readInt(value, 0)
                    sawCapabilities = true
                }
                "orientation-requested-supported" -> if (tag == TAG_ENUM || tag == TAG_INTEGER) {
                    val o = if (valLen >= 4) readInt(value, 0) else -1
                    if (o == 3 || o == 4) orientations.add(o)
                    sawCapabilities = true
                }
                "orientation-requested-default" -> if (tag == TAG_ENUM || tag == TAG_INTEGER) {
                    if (valLen >= 4) defaultOrientation = readInt(value, 0)
                    sawCapabilities = true
                }
                "media-source-supported" -> if (tag == TAG_KEYWORD || tag == TAG_NAME) {
                    val s = textValue(tag, value)
                    if (s.isNotEmpty()) trays.add(s)
                    sawCapabilities = true
                }
                "media-source-default" -> if (tag == TAG_KEYWORD || tag == TAG_NAME) {
                    defaultTray = textValue(tag, value)
                    sawCapabilities = true
                }
                "borderless-printing-supported", "print-borderless-supported", "full-bleed-supported" ->
                    if (tag == TAG_BOOLEAN && valLen >= 1) {
                        if (value[0].toInt() != 0) borderless = true
                        sawCapabilities = true
                    }
                "job-password-supported" -> if (tag == TAG_INTEGER || tag == TAG_ENUM) {
                    if (valLen >= 4) {
                        maxPin = readInt(value, 0)
                        if (maxPin > 0) securePrint = true
                    }
                    sawCapabilities = true
                }
                "job-password-encryption-supported" -> if (tag == TAG_KEYWORD || tag == TAG_NAME) {
                    if (textValue(tag, value).isNotEmpty()) securePrint = true
                    sawCapabilities = true
                }
            }
            pos = vs + valLen
        }

        // document-format-supported 缺失时用 printer-device-id 的 CMD 兜底（老机型常见）。
        val cmdFormats = HpDeviceId.formatsFromCmd(deviceId)
        val allFormats = (formats + cmdFormats).distinct()
        val caps = PrinterCaps(
            known = sawCapabilities || deviceId.isNotBlank(),
            color = color ?: true,
            duplex = duplex ?: sidesDefault.contains("two-sided"),
            media = media.toList(),
            mediaReady = mediaReady.toList(),
            defaultMedia = defaultMedia,
            mediaTypes = mediaTypes.toList(),
            defaultMediaType = defaultMediaType,
            trays = trays.toList(),
            defaultTray = defaultTray,
            borderlessSupported = borderless,
            securePrintSupported = securePrint,
            minPinLength = minPin.coerceAtLeast(0),
            maxPinLength = maxPin.coerceAtLeast(0),
            colorModes = colorModes.toList().ifEmpty {
                if ((color ?: true)) listOf("color", "grayscale") else listOf("grayscale")
            },
            maxCopies = maxCopies,
            qualities = qualities.toList().ifEmpty { listOf(3, 4, 5) }.sorted(),
            orientations = orientations.toList().ifEmpty { listOf(3, 4) }.sorted(),
            formats = allFormats,
            deviceId = deviceId,
            capsSource = "ipp",
        )

        val status = resolvePrinterStatus(printerState, reasons)
        Log.d(TAG, "probe supplies: levels=$levels names=$markerNames color=$color duplex=$duplex capsKnown=${caps.known} formats=$allFormats media=${caps.media.size}")
        Log.d(TAG, "probe media-type supported=$mediaTypes default=$defaultMediaType")
        return PrinterProbe(
            reachable = true,
            status = status,
            supplies = mapLevels(levels, markerNames),
            model = makeModel ?: HpDeviceId.parseModel(deviceId),
            isColor = color,
            isDuplex = duplex,
            caps = caps,
            blockedReasons = reasons.toList(),
        )
    }

    /**
     * 按官方状态判定规则（文档 04 §5.3 / §5.4 / §8）把
     * `printer-state` + `printer-state-reasons` 归并成 UI 状态：
     *  - 3=idle：只有出现 error 级原因才判错误，否则就是在线可用；
     *  - 4=processing：忙碌（打印中）；
     *  - 5=stopped：只有 spool-area-full 时官方明确不当阻塞（§5.3），按忙碌处理；
     *    双面/墨水干燥等待（mediaDryTimeWait）官方也当「打印中」显示（06 §6），不算故障；
     *    其余（含 error 级原因）判错误，原因由 `PrinterProbe.blockedReasons` 原文展示。
     */
    private fun resolvePrinterStatus(state: Int, reasons: Collection<String>): PrinterStatus =
        when (state) {
            5 -> if (reasons.isNotEmpty() &&
                reasons.all { it.equals("spool-area-full", true) || isDryWaitReason(it) }
            ) {
                PrinterStatus.BUSY
            } else {
                PrinterStatus.ERROR
            }
            4 -> PrinterStatus.BUSY
            3 -> if (reasons.any { isErrorReason(it) }) PrinterStatus.ERROR else PrinterStatus.ONLINE
            else -> PrinterStatus.ONLINE
        }

    /** 干燥等待类原因：设备在两批双面之间等墨水干，属于「打印中」而不是故障。 */
    private fun isDryWaitReason(reason: String): Boolean {
        val r = reason.lowercase()
        return r.contains("drytimewait") || (r.contains("dry") && r.contains("wait"))
    }

    /**
     * 原因是否代表错误：优先看官方 `-error` 后缀；
     * `media-empty` / `media-needed` 不带 `-error` 时不算缺纸（文档 §5.4）；
     * 少数固件不下发后缀，按经典阻塞词兜底。
     */
    private fun isErrorReason(reason: String): Boolean {
        val r = reason.lowercase()
        if (r.endsWith("-error")) return true
        return r in ERROR_REASON_KEYWORDS
    }

    private val ERROR_REASON_KEYWORDS = setOf(
        "cover-open", "door-open", "interlock-open",
        "jam", "media-jam",
        "marker-ink-empty", "marker-toner-empty", "cartridge-missing",
        "service-request", "device-offline",
        "input-media-supply-empty",
    )

    /** 取字符串属性值；nameWithLanguage(0x36) 需跳过语言前缀。 */
    private fun textValue(tag: Int, value: ByteArray): String {
        if (tag == 0x36) {
            if (value.size < 2) return ""
            val langLen = ((value[0].toInt() and 0xff) shl 8) or (value[1].toInt() and 0xff)
            if (value.size < 2 + langLen) return ""
            return String(value, 2 + langLen, value.size - 2 - langLen, Charsets.UTF_8)
        }
        return value.toString(Charsets.UTF_8)
    }

    /** 遍历 IPP 响应属性，回调 (value-tag, name, value)；多值属性沿用前一个已命名属性名归并。 */
    private inline fun forEachAttr(body: ByteArray, cb: (Int, String, ByteArray) -> Unit) {
        var lastName: String? = null
        var pos = 8
        while (pos + 1 < body.size) {
            val tag = body[pos].toInt() and 0xff
            if (tag == TAG_END) break
            if (tag <= 0x0f) { pos++; continue }      // 属性组标签
            if (tag == 0x7f) { pos += 5; continue }   // 扩展值标签
            if (pos + 3 > body.size) break
            val nameLen = ((body[pos + 1].toInt() and 0xff) shl 8) or (body[pos + 2].toInt() and 0xff)
            val nameStart = pos + 3
            if (nameStart + nameLen + 2 > body.size) break
            val name = String(body, nameStart, nameLen, Charsets.UTF_8)
            val vp = nameStart + nameLen
            val valLen = ((body[vp].toInt() and 0xff) shl 8) or (body[vp + 1].toInt() and 0xff)
            val vs = vp + 2
            if (vs + valLen > body.size) break
            val attrName = if (name.isNotEmpty()) name.also { lastName = it } else (lastName ?: "")
            cb(tag, attrName, body.copyOfRange(vs, vs + valLen))
            pos = vs + valLen
        }
    }

    private fun parseIntegerValues(value: ByteArray): List<Int> {
        if (value.size < 4 || value.size % 4 != 0) return emptyList()
        return (value.indices step 4).map { readInt(value, it) }.filter { it in 0..100 }
    }

    private fun parseNames(value: ByteArray): List<String> =
        value.toString(Charsets.UTF_8)
            .split(',', '|', ';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

    private fun mapLevels(levels: List<Int>, names: List<String>): List<SupplyInfo> {
        if (levels.isEmpty()) return emptyList()
        return levels.mapIndexed { i, lvl ->
            val rawName = names.getOrNull(i).orEmpty()
            val color = inferColor(rawName, i, levels.size)
            SupplyInfo(
                color = color,
                name = rawName.ifBlank { defaultName(color) },
                levelPercent = lvl.coerceIn(0, 100),
            )
        }
    }

    private fun inferColor(name: String, index: Int, total: Int): SupplyColor {
        val n = name.lowercase()
        return when {
            "black" in n -> SupplyColor.BLACK
            "cyan" in n || "青" in name || "蓝" in name -> SupplyColor.CYAN
            "magenta" in n || "品红" in name || "洋红" in name -> SupplyColor.MAGENTA
            "yellow" in n || "黄" in name -> SupplyColor.YELLOW
            "photo" in n || "照片" in name -> SupplyColor.PHOTO_BLACK
            total == 1 -> SupplyColor.BLACK
            index == total - 1 -> SupplyColor.BLACK
            else -> when (index % 3) {
                0 -> SupplyColor.CYAN
                1 -> SupplyColor.MAGENTA
                else -> SupplyColor.YELLOW
            }
        }
    }

    private fun defaultName(color: SupplyColor): String = when (color) {
        SupplyColor.BLACK -> "Black"
        SupplyColor.CYAN -> "Cyan"
        SupplyColor.MAGENTA -> "Magenta"
        SupplyColor.YELLOW -> "Yellow"
        SupplyColor.PHOTO_BLACK -> "Photo Black"
    }

    private fun readInt(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xff) shl 24) or
            ((b[off + 1].toInt() and 0xff) shl 16) or
            ((b[off + 2].toInt() and 0xff) shl 8) or
            (b[off + 3].toInt() and 0xff)
}