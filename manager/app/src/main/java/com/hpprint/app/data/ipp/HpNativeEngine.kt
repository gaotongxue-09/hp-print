package com.hpprint.app.data.ipp

import android.content.Context
import android.net.Uri
import android.util.Log
import com.hp.ipp.HpPrintTransport
import com.hp.ipp.HpPrinter
import com.hp.ipp.PrintOptions
import com.hp.ipp.PrinterAddress
import com.hp.mobileprint.jni.WPrintPaperSizeMappings
import com.hp.mobileprint.jni.WPrintPaperTrayMappings
import com.hp.mobileprint.jni.WPrintPaperTypeMappings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.hpprint.app.data.model.hp.PrinterCaps
import com.hpprint.app.ui.util.PaperSizes
import java.io.File
import java.util.concurrent.TimeUnit

/** 一次 native 打印需要的全部参数（唯一参数源，映射到 PrintOptions）。 */
data class NativePrintParams(
    val title: String,
    val copies: Int = 1,
    val colorMode: String = "color",
    val duplex: String = "off",
    val quality: Int = 4,
    val pageRange: String = "all",
    val pageStart: Int = 1,
    val pageEnd: Int = 1,
    val rawPageRange: String? = null,
    val paperSize: String = "A4",
    val tray: String = "",
    val mediaType: String = "",
    val orientation: Int = 3,
    val borderless: Boolean = false,
    val fitToPage: Boolean = true,
    val fillPage: Boolean = false,
    val pin: String = "",
    val userName: String = "",
    val caps: PrinterCaps? = null,
)

/**
 * HP 原生打印引擎（libhpmp）封装。
 *
 * 与原版 HP Smart 一致：PDF 直传，或由 native 用 PDFium 渲染成 PCLm / PWG-Raster / PCL3GUI，
 * 多页一份作业提交，速度接近电脑驱动，且不经过 Android 系统打印界面。
 *
 * 仅在设备 ABI 匹配、native 初始化成功、且成功打开打印机时启用；
 * 任何不可用情况返回 [Result.UNAVAILABLE]，由调用方回退现有 JPEG 链路。
 */
object HpNativeEngine {

    private const val TAG = "HpNativeEngine"

    enum class Result {
        /** 作业提交并成功完成。 */
        COMPLETED,
        /** 作业已提交但失败/被取消：不要回退重发，避免重复出纸。 */
        FAILED,
        /** 等待超时但作业已提交且仍未确认结束：不能判失败，交由调用方按 job-id 继续跟踪。 */
        TIMEOUT,
        /** 引擎不可用或作业未提交成功：可安全回退现有链路。 */
        UNAVAILABLE,
    }

    /**
     * native 打印结果；[jobId] 为打印机作业号（超时回查/后台巡检用，0=未知）。
     * [reason] 为打印机给出的结束原因（如 spool-area-full），供调用方判断是否值得退避重试。
     */
    data class PrintOutcome(val result: Result, val jobId: Int = 0, val reason: String = "")

    @Volatile
    private var initialized = false

    @Volatile
    private var available = false

    private fun ensureInit(context: Context): Boolean {
        if (initialized) return available
        synchronized(this) {
            if (initialized) return available
            available = try {
                HpPrintTransport.get().init(context.applicationContext)
                Log.d(TAG, "native init ok")
                true
            } catch (t: Throwable) {
                Log.w(TAG, "native init failed: ${t.javaClass.simpleName}: ${t.message}")
                false
            }
            initialized = true
        }
        return available
    }

    /** 多端点尝试打开打印机；成功返回打印机与其实际地址。 */
    private fun openPrinter(ip: String, port: Int): Pair<HpPrinter, PrinterAddress>? {
        // 端点回退：打印机可能只在 80 提供 IPP（本机即如此），而应用里存的是 631。
        // 依次尝试存储端口 → 80 → 631 → ipps 443，成功即用。
        val candidates = buildList {
            add(PrinterAddress.ipp(ip))
            if (port > 0 && port != PrinterAddress.PORT_IPP) {
                add(PrinterAddress.of(PrinterAddress.PROTOCOL_IPP, ip, port, PrinterAddress.DEFAULT_IPP_RESOURCE))
            }
            add(PrinterAddress.of(PrinterAddress.PROTOCOL_IPP, ip, 80, PrinterAddress.DEFAULT_IPP_RESOURCE))
            add(PrinterAddress.ipps(ip))
        }.distinctBy { it.protocol to it.port }

        for (address in candidates) {
            try {
                val printer = HpPrintTransport.get().open(address)
                Log.d(TAG, "open ok: ${address.protocolName()} ${address.host}:${address.port}")
                return printer to address
            } catch (t: Throwable) {
                Log.w(
                    TAG,
                    "open failed: ${address.protocolName()} ${address.host}:${address.port} -> " +
                        "${t.javaClass.simpleName}: ${t.message}",
                )
            }
        }
        return null
    }

    /**
     * 读取打印机官方能力（优先 native）。用于能力仓库在 UI 侧补齐纸盒/无边距/PIN 等。
     * 失败返回 null，调用方回退 IPP 探测结果。
     */
    suspend fun probeCapabilities(context: Context, ip: String, port: Int): PrinterCaps? =
        withContext(Dispatchers.IO) {
            if (ip.isBlank()) return@withContext null
            if (!ensureInit(context)) return@withContext null
            val (printer, _) = openPrinter(ip, port) ?: return@withContext null
            runCatching { capsFrom(printer) }.getOrElse { t ->
                Log.w(TAG, "probe cap 失败: ${t.javaClass.simpleName}: ${t.message}")
                null
            }
        }

    private fun capsFrom(printer: HpPrinter): PrinterCaps {
        val c = printer.capabilities()
        val sizeNames = WPrintPaperSizeMappings.getPaperSizeNames(c.supported_media_sizes).orEmpty()
        val trayNames = WPrintPaperTrayMappings
            .getPaperTrayNames(c.supported_media_trays, c.media_tray_default).orEmpty()
        val typeNames = WPrintPaperTypeMappings.getPaperTypeNames(c.supported_media_types).orEmpty()
        val offIppTypes = c.supported_ipp_media_types?.toList().orEmpty()
        val mediaTypes = (offIppTypes.ifEmpty { typeNames }).distinct()
        val defaultSize = WPrintPaperSizeMappings.getPaperSizeName(c.media_size_default).orEmpty()
        val defaultTray = WPrintPaperTrayMappings.getPaperTrayName(c.media_tray_default).orEmpty()
        val mimes = c.supported_mime_types?.toList().orEmpty()
        val qualities = buildList {
            if (c.supports_quality_draft) add(3)
            if (c.supports_quality_normal) add(4)
            if (c.supports_quality_best) add(5)
        }.ifEmpty { listOf(3, 4, 5) }
        val color = c.color_supported ||
            (c.supported_print_color_modes and PrintOptions.COLOR_COLOR) != 0
        val duplex = (c.supported_sides and
            (PrintOptions.DUPLEX_LONG_EDGE or PrintOptions.DUPLEX_SHORT_EDGE)) != 0
        val defaultCopies = printer.defaults()?.num_copies ?: 0
        Log.d(
            TAG,
            "native caps: sizes=${sizeNames.size} trays=$trayNames types=${mediaTypes.size} " +
                "borderless=${c.can_print_borderless} secure=${c.can_print_secure} color=$color duplex=$duplex",
        )
        return PrinterCaps(
            known = true,
            color = color,
            duplex = duplex,
            media = sizeNames,
            defaultMedia = defaultSize,
            mediaTypes = mediaTypes,
            defaultMediaType = c.ipp_media_type_default ?: "",
            trays = trayNames,
            defaultTray = defaultTray,
            borderlessSupported = c.can_print_borderless,
            securePrintSupported = c.can_print_secure || c.password_required,
            pinRequired = c.password_required,
            minPinLength = c.min_password_length,
            maxPinLength = c.max_password_length,
            colorModes = if (color) listOf("color", "grayscale") else listOf("grayscale"),
            nativeMediaSizes = sizeNames,
            maxCopies = if (defaultCopies in 1..999) defaultCopies else 99,
            qualities = qualities,
            orientations = listOf(3, 4),
            formats = mimes,
            capsSource = "native",
        )
    }

    suspend fun printPdf(
        context: Context,
        ip: String,
        port: Int,
        uri: String,
        params: NativePrintParams,
        timeoutSeconds: Long = 0,
        sheets: Int = 0,
    ): PrintOutcome = withContext(Dispatchers.IO) {
        if (ip.isBlank() || uri.isBlank()) return@withContext PrintOutcome(Result.UNAVAILABLE)
        if (!ensureInit(context)) return@withContext PrintOutcome(Result.UNAVAILABLE)

        val (printer, used) = openPrinter(ip, port) ?: return@withContext PrintOutcome(Result.UNAVAILABLE)

        // 格式抉择交给 native：它按 document-format-supported 自行决定 PDF 直传或本地渲染。
        val options = PrintOptions()
            .jobName(params.title)
            .fitToPage(params.fitToPage)
            .fillPage(params.fillPage)
            .borderless(params.borderless)
            .copies(params.copies.coerceAtLeast(1))
            .colorSpace(
                if (params.colorMode == "grayscale") PrintOptions.COLOR_MONOCHROME
                else PrintOptions.COLOR_COLOR
            )
            .duplex(
                when (params.duplex) {
                    "long" -> PrintOptions.DUPLEX_LONG_EDGE
                    "short" -> PrintOptions.DUPLEX_SHORT_EDGE
                    else -> PrintOptions.DUPLEX_SIMPLEX
                }
            )
            .quality(
                when (params.quality) {
                    3 -> PrintOptions.QUALITY_DRAFT
                    5 -> PrintOptions.QUALITY_BEST
                    else -> PrintOptions.QUALITY_NORMAL
                }
            )
            .orientation(
                if (params.orientation == 4) PrintOptions.ORIENT_LANDSCAPE
                else PrintOptions.ORIENT_PORTRAIT
            )
        val mediaName = PaperSizes.nativeName(params.paperSize, params.caps)
        if (mediaName.isNotBlank()) options.mediaSize(mediaName)
        if (params.tray.isNotBlank()) options.mediaTray(params.tray)
        if (params.mediaType.isNotBlank()) options.mediaType(params.mediaType)
        if (params.userName.isNotBlank()) options.userName(params.userName)
        if (params.pin.isNotBlank()) options.pinCode(params.pin)
        if (!params.rawPageRange.isNullOrBlank()) {
            options.pageRange(params.rawPageRange)
        } else if (params.pageRange == "custom" && params.pageEnd >= params.pageStart && params.pageStart > 0) {
            options.pageRange("${params.pageStart}-${params.pageEnd}")
        }

        // 打印期间暂停后台状态轮询，避免与作业争抢打印机有限的 IPP 会话。
        PrinterBusy.enter()
        val handle = try {
            // 本地文件直接走 printFile，省掉 ContentResolver 一次拷贝。
            val file = if (uri.startsWith("file://")) File(Uri.parse(uri).path ?: "") else null
            if (file != null && file.isFile) {
                printer.printFile(file, HpPrinter.MIME_PDF, options)
            } else {
                printer.printPdf(Uri.parse(uri), options)
            }
        } catch (t: Throwable) {
            // 提交前失败：安全回退旧链路。
            PrinterBusy.exit()
            Log.w(TAG, "printPdf rejected: ${t.javaClass.simpleName}: ${t.message}")
            return@withContext PrintOutcome(Result.UNAVAILABLE)
        }

        // 超时≠失败：按实际张数动态放宽（每张 45 秒，下限 5 分钟、上限 1 小时），
        // 避免长文档（如 63 页手册）固定 300 秒被误判失败。
        val effectiveTimeout = if (timeoutSeconds > 0) {
            timeoutSeconds
        } else {
            maxOf(300L, sheets.coerceAtLeast(0) * 45L).coerceAtMost(3600L)
        }
        val done = try {
            handle.awaitCompletion(effectiveTimeout, TimeUnit.SECONDS)
        } catch (e: InterruptedException) {
            false
        } finally {
            PrinterBusy.exit()
        }
        val state = handle.lastState
        val jobId = handle.jobId
        handle.release()
        Log.d(
            TAG,
            "job $jobId done=$done timeout=${effectiveTimeout}s ep=${used.protocolName()}:${used.port} state=${state?.state} " +
                "result=${state?.doneResult} page=${state?.currentPage}/${state?.totalPages} " +
                "printerState=${state?.printerState} blocked=${state?.blockedReasons?.joinToString(",")} " +
                "params(media=$mediaName tray=${params.tray} type=${params.mediaType} " +
                "orient=${params.orientation} borderless=${params.borderless} fit=${params.fitToPage} " +
                "duplex=${params.duplex} pin=${params.pin.isNotBlank()})",
        )
        // 打印机已完成作业（state=print-job-complete）但只回相对无害的 print-job-cancelled 时，
        // 实际纸已出来，不能判失败（本机出现过 result=job-failed + blocked=print-job-cancelled 但正常出纸）。
        val blocked = state?.blockedReasons
        val completedWithCancelled = done &&
            state?.state == "print-job-complete" &&
            !blocked.isNullOrEmpty() &&
            blocked.all { it == "print-job-cancelled" }
        // 打印机给出的结束原因：固件中止作业时这里有值（如 spool-area-full），
        // 上层据此决定「退避后重试当前批次」而不是直接判失败。
        val endReason = buildString {
            state?.doneResult?.takeIf { it.isNotBlank() }?.let { append(it) }
            if (!blocked.isNullOrEmpty()) {
                if (isNotEmpty()) append(';')
                append(blocked.joinToString(","))
            }
        }
        if (done && state?.isSuccess == true || completedWithCancelled || state?.state == "print-job-complete") {
            return@withContext PrintOutcome(Result.COMPLETED, jobId)
        }
        if (!done) {
            // 只是「没等到」：按 job-id 回查打印机上的真实作业状态，仍在打印则交回上层继续跟踪。
            val scheme = if (used.protocolName().contains("ipps", ignoreCase = true)) "https" else "http"
            val outcome = if (jobId > 0) {
                PrinterIpp.awaitJobOutcome(ip, used.port, scheme, jobId, 60_000)
            } else {
                // 没有作业号时无法回查：作业确实已提交，按完成处理，避免「还在打印却报失败」。
                Log.w(TAG, "job 无 jobId，超时后无法回查，按已提交完成处理")
                PrinterIpp.JobOutcome.COMPLETED
            }
            Log.d(TAG, "job $jobId 超时回查: $outcome (ip=$ip:${used.port})")
            return@withContext when (outcome) {
                PrinterIpp.JobOutcome.COMPLETED -> PrintOutcome(Result.COMPLETED, jobId)
                PrinterIpp.JobOutcome.FAILED -> PrintOutcome(Result.FAILED, jobId, endReason)
                else -> PrintOutcome(Result.TIMEOUT, jobId)
            }
        }
        PrintOutcome(Result.FAILED, jobId, endReason)
    }
}
