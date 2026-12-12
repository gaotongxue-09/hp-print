package com.hpprint.app.ui.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.print.PrintAttributes
import android.print.pdf.PrintedPdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.hpprint.app.data.ipp.PrintConfig
import com.hpprint.app.data.ipp.CapabilityRepository
import com.hpprint.app.data.render.DocumentLoader
import com.hpprint.app.data.render.DocumentPages
import com.hpprint.app.data.render.HtmlRenderer
import com.hpprint.app.data.render.OfdRenderer
import com.hpprint.app.data.ipp.PrintHelper
import com.hpprint.app.data.ipp.HpEngineSettings
import com.hpprint.app.data.ipp.HpNativeEngine
import com.hpprint.app.data.ipp.NativePrintParams
import com.hpprint.app.data.ipp.PrinterIpp
import com.hpprint.app.data.ipp.PrinterBusy
import com.hpprint.app.data.model.hp.PrintJobKind
import com.hpprint.app.data.model.hp.PrinterCaps
import com.hpprint.app.data.repository.PrinterRepositoryImpl
import com.hpprint.app.office.Office2Pdf
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt

data class PrintSpec(
    val title: String,
    val kind: PrintJobKind,
    val sourceUri: String = "",
    val webUrl: String = "",
    val copies: Int = 1,
    val colorMode: String = "color",
    val paperSize: String = "A4",
    val mediaType: String = "",
    val tray: String = "",
    val borderless: Boolean = false,
    val pin: String = "",
    /** true = 来自「打印照片」入口；无边距开关只在该入口可见。 */
    val fromPhotoEntry: Boolean = false,
    val duplex: String = "off",
    val quality: Int = 4,
    val orientation: Int = 3,
    val pageRange: String = "all",
    val pageStart: Int = 1,
    val pageEnd: Int = 1,
    val printerIp: String = "",
    val printerPort: Int = 631,
    val printerScheme: String = "http",
)

/**
 * 统一打印分发：直连 IPP（直接把 PDF 发给打印机）。
 * 返回是否成功送达打印机。
 */
object PrintDispatcher {

    private const val TAG = "HpPrintDispatcher"

    private const val TEXT_PAGE_WIDTH = 540
    private const val LINES_PER_PAGE = 40
    private const val LINE_HEIGHT = 16f
    // 文档渲染 DPI：200 比 300 的数据量少一半以上，打印机处理 JPEG 明显更快；
    // 文本仍清晰。照片走 PrintHelper/printImage，不受此值影响。
    private const val RENDER_DPI = 200

    /** 本次 dispatch 是否由 HP 原生引擎完成（引擎已自行等待作业结束，无需再做状态等待）。 */
    @Volatile
    private var engineCompletedLast = false

    suspend fun dispatch(
        context: Context,
        spec: PrintSpec,
        onManualFlip: suspend () -> Boolean = { true },
    ): Boolean {
        Log.d(TAG, "dispatch 进入: kind=${spec.kind} title=${spec.title} ip=${spec.printerIp}:${spec.printerPort} duplex=${spec.duplex} uri=${spec.sourceUri}")
        engineCompletedLast = false
        // 清空上一次打印的 job 跟踪，本次打印重新计数（用于实时取消判定）。
        if (spec.printerIp.isNotBlank()) PrinterIpp.resetJobTracking()
        // 无 IPP 主机：无法直连
        if (spec.printerIp.isBlank()) {
            Log.e(TAG, "dispatch: 打印机 IP 为空，无法直连 IPP (title=${spec.title})")
            return false
        }
        // 纸张尺寸/纸盒的 native 名称来自官方能力映射；未探测过则先补一次（通常打印设置页已缓存）。
        if (CapabilityRepository.cached(spec.printerIp) == null &&
            HpEngineSettings.isEnabled() && spec.kind == PrintJobKind.PDF
        ) {
            withContext(Dispatchers.IO) {
                runCatching { CapabilityRepository.nativeCaps(context, spec.printerIp, spec.printerPort) }
            }
        }
        // Office(DOCX/XLSX/PPTX) → 本地 PDF：转换成功后完全复用既有 PDF 打印链路
        // （HP 原生引擎 / IPP 直传 / 手动双面），排版与速度都优于逐页位图渲染。
        // 转换库不可用或转换失败时保持原有渲染链路，行为不变。
        if (spec.isOffice() && spec.kind != PrintJobKind.HTML) {
            val converted = withContext(Dispatchers.IO) {
                Office2Pdf.convert(context, spec.sourceUri, spec.kind)
            }
            if (converted != null) {
                val pdfSpec = spec.copy(
                    kind = PrintJobKind.PDF,
                    sourceUri = Uri.fromFile(converted).toString(),
                )
                // 转换产物必须能被 PDF 渲染器打开才转交，否则回退原有渲染链路
                val pages = pdfPageCount(context, pdfSpec)
                if (pages != null && pages > 0) {
                    try {
                        Log.d(
                            TAG,
                            "dispatch: Office→PDF 成功，转交 PDF 链路 " +
                                "(kind=${spec.kind}, size=${converted.length()}, pages=$pages)",
                        )
                        return dispatch(
                            context = context,
                            spec = pdfSpec,
                            onManualFlip = onManualFlip,
                        )
                    } finally {
                        runCatching { converted.delete() }
                    }
                }
                Log.w(TAG, "dispatch: Office→PDF 产物不可用 (pages=$pages)，回退原生渲染链路")
                runCatching { converted.delete() }
            }
            Log.d(TAG, "dispatch: Office→PDF 不可用，沿用原有渲染链路 (kind=${spec.kind})")
        }
        // 网页：用离屏 WebView 把 URL 渲染成本地 PDF（不弹系统打印），再完全复用 PDF 链路。
        if (spec.kind == PrintJobKind.WEB) {
            val url = spec.webUrl.ifBlank { spec.sourceUri }
            val pdfFile = withContext(Dispatchers.IO) {
                runCatching { HtmlRenderer.toPdfFileFromUrl(context, url) }.getOrNull()
            }
            if (pdfFile != null) {
                val pdfSpec = spec.copy(kind = PrintJobKind.PDF, sourceUri = Uri.fromFile(pdfFile).toString())
                try {
                    Log.d(TAG, "dispatch: 网页→PDF 成功 (url=$url, size=${pdfFile.length()})")
                    return dispatch(context = context, spec = pdfSpec, onManualFlip = onManualFlip)
                } finally {
                    runCatching { pdfFile.delete() }
                }
            }
            Log.e(TAG, "dispatch: 网页→PDF 失败，无法打印 (url=$url)")
            return false
        }
        // 手动双面：拆奇偶页分两段单面打印，中间等待翻面确认
        if (spec.duplex == "manual") {
            return dispatchManualDuplex(context, spec, onManualFlip)
        }
        // 「打印照片」入口：对齐官方链路——原图字节直传（document-format = 原 MIME），
        // 客户端不解码、不裁切、不缩放，缩放/裁切/EXIF 方向全部交给打印机
        // （print-scaling = fill-page，无边距时 full-bleed = on）。
        // 只有设置 PIN（必须走 native）或直传被拒时才退回整页 PDF。
        if (spec.kind == PrintJobKind.IMAGE && spec.fromPhotoEntry) {
            // print-scaling 用 RFC 关键字：实测该固件对 fill-page/fit-to-page 回 0x0001
            // （被忽略/替换），对 fill/fit 回 0x0000（真正接受），所以不能再发 *-page 写法。
            val caps = capsFor(spec.printerIp)
            val config = spec.toPrintConfig(caps)
            if (spec.pin.isBlank()) {
                val source = withContext(Dispatchers.IO) { photoDocument(context, spec.sourceUri) }
                if (source == null) {
                    Log.e(TAG, "dispatch: 读取照片失败 (source=${spec.sourceUri})")
                    return false
                }
                val kb = (source.bytes?.size?.toLong() ?: source.length) / 1024
                Log.d(TAG, "dispatch: 照片原字节直传 mime=${source.format} ${kb}KB")
                val candidates = buildList {
                    add(source)
                    if (source.format != "image/jpeg") {
                        withContext(Dispatchers.IO) { jpegBytesOf(context, spec.sourceUri) }
                            ?.let { add(PrinterIpp.Document.of("image/jpeg", it)) }
                    }
                }
                val sent = PrinterIpp.printDocument(
                    ip = spec.printerIp,
                    port = spec.printerPort,
                    title = spec.title,
                    candidates = candidates,
                    config = config,
                    scheme = spec.printerScheme,
                    // 照片直传必须拿到确切结果：读超时不再默认成功，
                    // 由 Get-Jobs 确认未提交后回退整页 PDF，避免「显示打印中但打印机不动」。
                    confirmOnTimeout = true,
                    // 照片原图常有 20MB+，慢速端点会把整包吞掉后长时间不回应；
                    // 给整次提交一个总时限，超时按「未提交」处理并回退整页 PDF（native 链路）。
                    callTimeoutMs = 60_000,
                )
                if (sent) return true
                Log.w(TAG, "dispatch: 照片直传失败（${source.format} ${kb}KB），回退整页 PDF (ip=${spec.printerIp}:${spec.printerPort})")
            }
            // 兜底：整页 PDF，优先 HP 原生引擎（明文 ipp:631，和「打印文档」同一条已验证链路）。
            return dispatchImageAsPdf(context, spec, caps, preferNative = true)
        }
        // 「打印文档」选中图片：当作文档处理，先合成整页 PDF 再发送，不提供无边距。
        if (spec.kind == PrintJobKind.IMAGE) {
            return dispatchImageAsPdf(context, spec, capsFor(spec.printerIp), preferNative = true)
        }
        // 文档统一走 HP 原生引擎（libhpmp）：PDF 直传，或由 native 转 PCLm/PWG-Raster，
        // 多页一份作业、速度接近电脑，且不经过系统打印界面。
        // 方向规则：只有「横向打印 + 竖向内容」才在本地重排 90°；其余原 PDF 直传保矢量。
        if (spec.kind == PrintJobKind.PDF && spec.duplex != "manual" && spec.printerIp.isNotBlank() &&
            (spec.sourceUri.startsWith("content://") || spec.sourceUri.startsWith("file://"))
        ) {
            val caps = capsFor(spec.printerIp)
            var relayoutFile: File? = null
            val uriForEngine = run {
                if (!PdfRelayout.needsRotation(context, spec.sourceUri, spec.orientation)) {
                    return@run spec.sourceUri
                }
                val dims = PaperSizes.dimensionsMm(spec.paperSize)
                if (dims == null) return@run spec.sourceUri
                relayoutFile = PdfRelayout.relayoutToLandscape(
                    context = context,
                    sourceUri = spec.sourceUri,
                    paperWidthMm = dims.first,
                    paperHeightMm = dims.second,
                )
                relayoutFile?.let { Uri.fromFile(it).toString() } ?: spec.sourceUri
            }
            try {
                when (HpNativeEngine.printPdf(
                    context = context,
                    ip = spec.printerIp,
                    port = spec.printerPort,
                    uri = uriForEngine,
                    params = spec.toNativeParams(caps, fillPage = spec.orientation == 4),
                )) {
                    HpNativeEngine.Result.COMPLETED -> {
                        Log.d(TAG, "dispatch: HP 原生引擎打印完成 (ip=${spec.printerIp})")
                        engineCompletedLast = true
                        return true
                    }
                    HpNativeEngine.Result.FAILED -> {
                        Log.w(TAG, "dispatch: HP 原生引擎打印失败，不再回退以免重复出纸 (ip=${spec.printerIp})")
                        return false
                    }
                    HpNativeEngine.Result.UNAVAILABLE -> {
                        Log.d(TAG, "dispatch: HP 原生引擎不可用，回退现有链路 (ip=${spec.printerIp})")
                    }
                }
            } finally {
                runCatching { relayoutFile?.delete() }
            }
        }
        if (spec.pin.isNotBlank()) {
            Log.e(TAG, "dispatch: 安全打印需要 native 引擎，但 native 不可用")
            return false
        }

        // 其余类型（文档）：能直传 PDF 就直传（最快，不在本地渲染），否则渲染成逐页 JPEG 直连 IPP。
        // Office/HTML 走 DocumentLoader 原生渲染，其它格式先生成 PDF。
        val office = spec.isOffice()
        val pdf = if (office) {
            null
        } else {
            withContext(Dispatchers.IO) {
                Log.d(TAG, "renderPdfBytes 开始: kind=${spec.kind} uri=${spec.sourceUri}")
                renderPdfBytes(context, spec).also { Log.d(TAG, "renderPdfBytes 完成: size=${it?.size}") }
            }
        }
        val canSendPdf = pdf != null && capsFor(spec.printerIp)?.supportsFormat("application/pdf") == true
        if (canSendPdf && pdf != null) {
            Log.d(TAG, "dispatch: 打印机支持 PDF，直传 ${pdf.size / 1024} KB")
            if (PrinterIpp.printDocument(
                    ip = spec.printerIp,
                    port = spec.printerPort,
                    title = spec.title,
                    candidates = listOf(PrinterIpp.Document.of("application/pdf", pdf)),
                    config = spec.toPrintConfig(capsFor(spec.printerIp)),
                    scheme = spec.printerScheme,
                )
            ) return true
            Log.w(TAG, "dispatch: PDF 直传失败，回退逐页 JPEG (ip=${spec.printerIp})")
        }

        val jpegs = when {
            office -> {
                Log.d(TAG, "renderOfficeJpegs 开始: kind=${spec.kind} uri=${spec.sourceUri}")
                renderOfficeJpegs(context, spec).also { Log.d(TAG, "renderOfficeJpegs 完成: pages=${it.size}") }
            }
            pdf != null -> withContext(Dispatchers.IO) { renderPdfPagesToJpegs(context, pdf, spec) }
            else -> emptyList()
        }
        if (jpegs.isNotEmpty()) {
            if (sendJpegs(spec, jpegs, spec.title)) return true
            Log.e(TAG, "dispatch: IPP 直连文档(JPEG)失败 (ip=${spec.printerIp}:${spec.printerPort})")
        } else {
            Log.e(TAG, "dispatch: 文档渲染为 JPEG 失败 (title=${spec.title}, kind=${spec.kind})")
        }

        return false
    }

    // 进程级协程作用域：后台打印不随打印设置页关闭而取消
    private val printScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * 后台依次直连打印多份文档；完成后按索引回调结果（回调运行在 IO 线程）。
     * 用于把打印与「返回上一页」解耦，避免网络卡顿把用户困在打印页。
     */
    fun printListAsync(
        context: Context,
        specs: List<PrintSpec>,
        onProgress: suspend (index: Int, percent: Int) -> Unit = { _, _ -> },
        onResult: suspend (index: Int, sent: Boolean) -> Unit = { _, _ -> },
    ): Job = printScope.launch {
        specs.forEachIndexed { i, spec ->
            Log.d(TAG, "printListAsync[$i/${specs.size}]: kind=${spec.kind} title=${spec.title} ip=${spec.printerIp}")
            // 下发阶段暂停后台状态轮询：这台打印机 IPP 会话数极少，5 秒一次的探测会抢占连接，
            // 导致打印首连被拒、被误判成端点不可用（进而掉到 IPPS 上把大报文传废）。
            PrinterBusy.enter()
            // 后台直连打印，并捕获任何异常避免崩溃进程。
            val sent = try {
                runCatching {
                    dispatch(context, spec)
                }.getOrDefault(false)
            } finally {
                PrinterBusy.exit()
            }
            // 对齐参考项目 PrintQueueManager：串行下发，每个任务完成后等打印机真正空闲再放行下一个，
            // 避免多文件连续提交触发 0x0507 打印机忙或页序错乱。等待期间用作业页数上报真实进度。
            // 同时用空闲结果判定作业是否真的完成：被取消/中止会立即返回 false，不再一直显示“打印中”。
            // HP 原生引擎已自行等待作业结束，不能再按我们自己的 job 跟踪去等（会把成功误判为失败）。
            val engineDone = engineCompletedLast
            val idleOk = if (!engineDone && sent && spec.printerIp.isNotBlank()) {
                runCatching {
                    PrinterIpp.waitUntilPrinterIdle(
                        spec.printerIp, spec.printerPort, spec.printerScheme,
                        // 照片是单张单页，90 秒足够；文档仍按 180 秒等待，不改其他链路行为。
                        timeoutMs = if (spec.kind == PrintJobKind.IMAGE && spec.fromPhotoEntry) 90_000 else 180_000,
                    ) { completed, total ->
                        if (total > 0) onProgress(i, (completed * 100 / total).coerceIn(0, 100))
                    }
                }.getOrDefault(false)
            } else false
            // 系统打印回退（无 IP）没有可等待的 job，保持按发送成功计。
            onResult(i, sent && (engineDone || spec.printerIp.isBlank() || idleOk))
        }
    }

    /** 按 IP 找能力：native 优先（含真实纸张名/纸盒），回退 IPP 探测结果。 */
    private fun capsFor(ip: String): PrinterCaps? {
        val ipp = PrinterRepositoryImpl.getInstance().printers.value.firstOrNull { it.ip == ip }?.caps
        return CapabilityRepository.merge(ipp, CapabilityRepository.cached(ip))
    }

    private suspend fun sendJpegs(spec: PrintSpec, jpegs: List<ByteArray>, baseTitle: String): Boolean {
        if (jpegs.isEmpty()) return false
        val config = spec.toPrintConfig(capsFor(spec.printerIp))
        Log.d(
            TAG,
            "sendJpegs: 共 ${jpegs.size} 页，逐页 Print-Job " +
                "(ip=${spec.printerIp}:${spec.printerPort}, duplex=${spec.duplex})",
        )
        // 说明：曾尝试用 Create-Job + Send-Document 把多页合并成一个任务，但部分 HP 固件会
        // 在收到后续文档前就进纸，导致白纸 + 作业中止。这里恢复为逐页 Print-Job 的可靠链路。
        jpegs.forEachIndexed { i, jpg ->
            // 用户在打印机上取消后，及时停止，不再继续提交剩余页（否则会长时间停在“打印中”）。
            if (spec.printerIp.isNotBlank() &&
                PrinterIpp.hasCanceledOrAbortedJob(spec.printerIp, spec.printerPort, spec.printerScheme)
            ) {
                Log.w(TAG, "sendJpegs: 检测到已提交作业被取消/中止，停止后续页 (第 ${i + 1}/${jpegs.size} 页)")
                return false
            }
            val safe = sanitizeJpeg(jpg)
            if (safe == null) {
                Log.e(TAG, "sendJpegs: 第 ${i + 1}/${jpegs.size} 页 JPEG 数据无效 (size=${jpg.size})，中止")
                return false
            }
            val title = if (jpegs.size > 1) "$baseTitle (${i + 1}/${jpegs.size})" else baseTitle
            Log.d(TAG, "sendJpegs: 发送第 ${i + 1}/${jpegs.size} 页 ${safe.size / 1024} KB → $title")
            val ok = PrinterIpp.printJpeg(
                ip = spec.printerIp,
                port = spec.printerPort,
                title = title,
                jpegBytes = safe,
                config = config,
                scheme = spec.printerScheme,
            )
            if (!ok) {
                Log.e(TAG, "sendJpegs: 第 ${i + 1}/${jpegs.size} 页发送失败 (ip=${spec.printerIp}:${spec.printerPort})")
                return false
            }
        }
        return true
    }

    /** 校验 JPEG 完整性：非空、以 SOI 开头；缺少 EOI 时补齐，避免打印机收到坏数据打白纸。 */
    private fun sanitizeJpeg(bytes: ByteArray): ByteArray? {
        if (bytes.size < 4) return null
        if (bytes[0] != 0xFF.toByte() || bytes[1] != 0xD8.toByte()) return null
        val n = bytes.size
        if (bytes[n - 2] == 0xFF.toByte() && bytes[n - 1] == 0xD9.toByte()) return bytes
        return bytes + byteArrayOf(0xFF.toByte(), 0xD9.toByte())
    }

    /**
     * 图片按「整页 PDF」发送：文档入口选图片必须走这里；照片直传失败时也回退到这里。
     * [preferNative] = true 时先试 HP 原生引擎，否则直接 IPP（PDF 优先，JPEG 仅作格式兜底）。
     */
    private suspend fun dispatchImageAsPdf(
        context: Context,
        spec: PrintSpec,
        caps: PrinterCaps?,
        preferNative: Boolean,
    ): Boolean {
        val bitmap = withContext(Dispatchers.IO) { decodeImage(context, spec.sourceUri) }
        if (bitmap == null) {
            Log.e(TAG, "dispatch: 解码图片失败 (source=${spec.sourceUri})")
            return false
        }
        try {
            val config = spec.toPrintConfig(caps)
            val landscape = spec.orientation == 4
            val contentLandscape = bitmap.width > bitmap.height
            // 只有「横向打印 + 竖向内容」才旋转 90°；竖向打印永不旋转。
            val rotate = landscape && !contentLandscape
            // 铺满语义：横向打印或无边距时 cover，其余 fit（保持比例，居中留白）。
            val fill = landscape || spec.borderless

            val wMils = PaperSizes.widthMils(spec.paperSize)
            val hMils = PaperSizes.heightMils(spec.paperSize)
            val shortPx = (minOf(wMils, hMils) / 1000f * PhotoSizes.PPI).roundToInt().coerceAtLeast(1)
            val longPx = (maxOf(wMils, hMils) / 1000f * PhotoSizes.PPI).roundToInt().coerceAtLeast(1)
            val pageWpx = if (landscape) longPx else shortPx
            val pageHpx = if (landscape) shortPx else longPx

            val composed = PdfRelayout.composeImagePage(
                source = bitmap,
                pageWidthPx = pageWpx,
                pageHeightPx = pageHpx,
                rotate = rotate,
                fill = fill,
            )
            val effective = if (config.color) composed else PrintHelper.toGrayscale(composed)
            // 超大图编码后体积过大时部分 HP 固件会静默丢弃，按页面上限降采样一次。
            val printable = PrintHelper.limitMaxEdge(effective, maxOf(pageWpx, pageHpx))
            try {
                val pageWpt = (pageWpx.toFloat() / PhotoSizes.PPI * 72f).roundToInt().coerceAtLeast(1)
                val pageHpt = (pageHpx.toFloat() / PhotoSizes.PPI * 72f).roundToInt().coerceAtLeast(1)
                val pdf = PrintHelper.bitmapToPdfBytesExact(printable, pageWpt, pageHpt)
                if (preferNative && spec.printerIp.isNotBlank()) {
                    val pdfFile = File(context.cacheDir, "print-img-${System.currentTimeMillis()}.pdf")
                    try {
                        withContext(Dispatchers.IO) { pdfFile.writeBytes(pdf) }
                        when (HpNativeEngine.printPdf(
                            context = context,
                            ip = spec.printerIp,
                            port = spec.printerPort,
                            uri = Uri.fromFile(pdfFile).toString(),
                            params = spec.toNativeParams(caps, fillPage = fill, singlePage = true),
                        )) {
                            HpNativeEngine.Result.COMPLETED -> {
                                engineCompletedLast = true
                                return true
                            }
                            HpNativeEngine.Result.FAILED -> return false
                            HpNativeEngine.Result.UNAVAILABLE -> Unit
                        }
                    } finally {
                        runCatching { pdfFile.delete() }
                    }
                }
                // 已设置 PIN 时不能走无保护链路，避免绕过安全打印。
                if (spec.pin.isNotBlank()) {
                    Log.e(TAG, "dispatch: 安全打印需要 native 引擎，但 native 不可用")
                    return false
                }
                val jpg = PrintHelper.bitmapToJpegBytes(printable)
                // 设备声明支持 PDF 时 PDF 优先（矢量、翻页快），否则 JPEG 优先：
                // HP Smart Tank 580-590 的 document-format-supported 里没有 application/pdf，
                // 先发 PDF 只会白传一遍再被 0x040A 拒掉。
                val candidates = if (caps?.supportsFormat("application/pdf") == true) {
                    listOf(
                        PrinterIpp.Document.of("application/pdf", pdf),
                        PrinterIpp.Document.of("image/jpeg", jpg),
                    )
                } else {
                    listOf(
                        PrinterIpp.Document.of("image/jpeg", jpg),
                        PrinterIpp.Document.of("application/pdf", pdf),
                    )
                }
                val sent = PrinterIpp.printDocument(
                    ip = spec.printerIp,
                    port = spec.printerPort,
                    title = spec.title,
                    candidates = candidates,
                    config = config,
                    scheme = spec.printerScheme,
                )
                if (!sent) Log.e(TAG, "dispatch: 图片 PDF 发送失败 (ip=${spec.printerIp})")
                return sent
            } finally {
                if (printable !== effective) runCatching { printable.recycle() }
                if (effective !== composed) runCatching { effective.recycle() }
                runCatching { composed.recycle() }
            }
        } finally {
            runCatching { bitmap.recycle() }
        }
    }

    /**
     * 照片直传的文档源：JPEG/PNG 走流式（已知文件长度），不再把 20MB+ 原图整包读进内存，
     * 也不会拼成一个超大请求数组；HEIC/WEBP 这类打印机不吃的格式才重编码成 JPEG。
     */
    private fun photoDocument(context: Context, sourceUri: String): PrinterIpp.Document? {
        val uri = runCatching { Uri.parse(sourceUri) }.getOrNull() ?: return null
        val declared = runCatching { context.contentResolver.getType(uri) }.getOrNull()
            ?.lowercase()
            ?.takeIf { it.startsWith("image/") }
        val mime = normalizeImageMime(declared, uri)
        if (mime != "image/jpeg" && mime != "image/png") {
            val jpeg = jpegBytesOf(context, sourceUri) ?: return null
            return PrinterIpp.Document.of("image/jpeg", jpeg)
        }
        // 长度必须准确（Content-Length 不能错），拿不到才退回内存字节。
        val length = runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
        }.getOrNull() ?: -1L
        if (length <= 0L) {
            val bytes = runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.getOrNull() ?: return null
            if (bytes.isEmpty()) return null
            return PrinterIpp.Document.of(mime, bytes)
        }
        return PrinterIpp.Document.ofStream(mime, length) {
            runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()
        }
    }

    private fun normalizeImageMime(declared: String?, uri: Uri): String {
        val ext = uri.lastPathSegment?.substringAfterLast('.', "")?.lowercase().orEmpty()
        val fromExt = when (ext) {
            "jpg", "jpeg", "jpe" -> "image/jpeg"
            "png" -> "image/png"
            "heic", "heif" -> "image/heic"
            "webp" -> "image/webp"
            else -> ""
        }
        val mime = when {
            declared == "image/jpg" || declared == "image/pjpeg" -> "image/jpeg"
            declared != null && declared.contains("hpimage") -> fromExt.ifBlank { "image/jpeg" }
            declared != null -> declared
            else -> fromExt.ifBlank { "image/jpeg" }
        }
        return if (mime.startsWith("image/")) mime else "image/jpeg"
    }

    private fun jpegBytesOf(context: Context, sourceUri: String): ByteArray? {
        val bitmap = decodeImage(context, sourceUri) ?: return null
        return try {
            val maxEdge = (PaperSizes.widthMils("A4") / 1000f * PhotoSizes.PPI).roundToInt()
            val limited = PrintHelper.limitMaxEdge(bitmap, maxEdge)
            try {
                PrintHelper.bitmapToJpegBytes(limited)
            } finally {
                if (limited !== bitmap) limited.recycle()
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun PrintSpec.toPrintConfig(caps: PrinterCaps? = null): PrintConfig {
        val landscape = orientation == 4
        val dims = PaperSizes.dimensionsMm(paperSize)
        return PrintConfig(
            color = colorMode == "color",
            quality = quality,
            copies = copies,
            media = PaperSizes.ippMedia(paperSize, borderless, caps),
            mediaType = mediaType,
            orientation = orientation,
            sides = ippSides(duplex),
            tray = tray,
            borderless = borderless,
            mediaWidthMm = dims?.first ?: 0f,
            mediaHeightMm = dims?.second ?: 0f,
            // 与本地排版保持一致：横向打印/无边距 = 铺满，其余 = 等比适配。
            scaling = if (landscape || borderless) "fill" else "fit",
            pageRanges = if (pageRange == "custom" && pageEnd >= pageStart) "$pageStart-$pageEnd" else "",
            userName = deviceUserName(),
        )
    }

    private fun deviceUserName(): String =
        android.os.Build.MODEL?.takeIf { it.isNotBlank() } ?: "android"

    /** 统一映射到 native 参数；[singlePage] 用于单页图片，忽略自定义页码。 */
    private fun PrintSpec.toNativeParams(
        caps: PrinterCaps?,
        fillPage: Boolean = false,
        singlePage: Boolean = false,
    ): NativePrintParams = NativePrintParams(
        title = title,
        copies = copies,
        colorMode = colorMode,
        duplex = duplex,
        quality = quality,
        pageRange = if (singlePage) "all" else pageRange,
        pageStart = if (singlePage) 1 else pageStart,
        pageEnd = if (singlePage) 1 else pageEnd,
        paperSize = paperSize,
        tray = tray,
        mediaType = mediaType,
        orientation = orientation,
        borderless = borderless,
        fitToPage = true,
        fillPage = fillPage,
        pin = pin,
        userName = deviceUserName(),
        caps = caps,
    )

    private fun ippSides(duplex: String): String = when (duplex) {
        "long" -> "two-sided-long-edge"
        "short" -> "two-sided-short-edge"
        else -> "one-sided"
    }

    // ------------------------------------------------------------ 手动双面

    /** 用户在翻面提示中取消手动双面打印时抛出的标记异常，用于与“打印失败”区分。 */
    class ManualDuplexCancelledException : Exception("用户取消手动双面打印")

    /**
     * 手动双面打印（IPP 专属流程）：先把整份文档渲染成逐页 JPEG，再按奇偶页拆分——
     * 背面（第2、4、6…页，正序）先打，等打印机真正空闲后提示翻面，确认后打正面
     * （第1、3、5…页，倒序），使长边翻转后的页序正确。
     * 用户在翻面提示中取消时抛 [ManualDuplexCancelledException]；打印失败返回 false。
     */
    private suspend fun dispatchManualDuplex(
        context: Context,
        spec: PrintSpec,
        onManualFlip: suspend () -> Boolean,
    ): Boolean {
        // 实验：PDF 手动双面优先走 HP 原生引擎（偶数页作业 → 翻面 → 奇数页倒序作业）。
        // 返回 null 表示引擎不适用或作业未提交成功，安全回退下方 JPEG 链路。
        if (HpEngineSettings.isEnabled()) {
            val engineResult = dispatchManualDuplexByEngine(context, spec, onManualFlip)
            if (engineResult != null) return engineResult
        }

        // ① 渲染待打印范围内的逐页 JPEG（renderDocJpegs 内部已按 pageRange 筛选）
        val pages = renderDocJpegs(context, spec)
        if (pages.isEmpty()) {
            Log.e(TAG, "手动双面: 无法渲染文档页，中止 (title=${spec.title})")
            return false
        }
        // 范围内仅一页时退化为普通单面直连打印
        if (pages.size <= 1) {
            val ok = sendJpegs(spec, pages, spec.title)
            if (!ok) Log.e(TAG, "手动双面(单页): IPP 直连失败 (ip=${spec.printerIp}:${spec.printerPort})")
            return ok
        }

        // ② 拆奇偶页：背面（偶数页）正序先打，翻面后正面（奇数页）倒序
        val backIndices = pages.indices.filter { it % 2 == 1 }
        val frontIndices = pages.indices.filter { it % 2 == 0 }.reversed()
        Log.d(TAG, "手动双面: 共 ${pages.size} 页 → 背面 ${backIndices.size} 页、正面 ${frontIndices.size} 页")

        // ③ 背面（偶数页）
        val back = backIndices.map { pages[it] }
        if (!sendJpegs(spec, back, "${spec.title} (1/2 背面)")) {
            Log.e(TAG, "手动双面: 背面打印失败 (ip=${spec.printerIp}:${spec.printerPort})")
            return false
        }
        // 关键：等背面真正打完（作业完成 + 打印机物理空闲）再提示翻面，避免边打印边提示。
        // 若背面被取消/中止，backIdle=false：直接结束，不再提示翻面、不再发送正面。
        val backIdle = PrinterIpp.waitUntilPrinterIdle(spec.printerIp, spec.printerPort, spec.printerScheme)
        Log.d(TAG, "手动双面: 背面等待打印机空闲结果=$backIdle (ip=${spec.printerIp})")
        if (!backIdle) {
            Log.w(TAG, "手动双面: 背面未正常完成（可能被取消/中止），停止后续流程")
            return false
        }

        // ④ 提示翻面，用户取消则中止，不再打印正面
        if (!onManualFlip()) throw ManualDuplexCancelledException()

        // ⑤ 正面（奇数页，倒序）
        val front = frontIndices.map { pages[it] }
        val frontOk = sendJpegs(spec, front, "${spec.title} (2/2 正面)")
        if (frontOk) {
            PrinterIpp.waitUntilPrinterIdle(spec.printerIp, spec.printerPort, spec.printerScheme)
        }
        return frontOk
    }

    /**
     * 用 HP 原生引擎打印手动双面：偶数页一个任务 → 等作业完成 → 提示翻面 → 奇数页倒序一个任务。
     * 返回 null 表示引擎不适用/不可用/未提交作业，调用方应回退现有 JPEG 手动双面。
     */
    private suspend fun dispatchManualDuplexByEngine(
        context: Context,
        spec: PrintSpec,
        onManualFlip: suspend () -> Boolean,
    ): Boolean? {
        if (spec.kind != PrintJobKind.PDF) return null
        // 自定义页码范围交给现有链路，避免与奇偶拆分的语义冲突。
        if (spec.pageRange == "custom") return null
        if (spec.printerIp.isBlank()) return null
        if (!spec.sourceUri.startsWith("content://") && !spec.sourceUri.startsWith("file://")) return null
        val pageCount = pdfPageCount(context, spec) ?: return null
        if (pageCount <= 0) return null
        val caps = capsFor(spec.printerIp)
        fun nativeParams(title: String, raw: String?): NativePrintParams =
            spec.toNativeParams(caps).copy(title = title, duplex = "off", rawPageRange = raw)
        if (pageCount == 1) {
            // 单页没有“背面”：直接用引擎打印这一页，不弹翻面、不退回 JPEG 链路。
            val single = HpNativeEngine.printPdf(
                context = context,
                ip = spec.printerIp,
                port = spec.printerPort,
                uri = spec.sourceUri,
                params = nativeParams(spec.title, "1-1"),
            )
            Log.d(TAG, "手动双面(引擎): 单页直接打印 result=$single")
            return when (single) {
                HpNativeEngine.Result.COMPLETED -> true
                HpNativeEngine.Result.FAILED -> false
                HpNativeEngine.Result.UNAVAILABLE -> null
            }
        }

        val evenPages = (1..pageCount).filter { it % 2 == 0 }
        val oddPages = (pageCount downTo 1).filter { it % 2 == 1 }
        Log.d(TAG, "手动双面(引擎): 共 $pageCount 页 → 背面 $evenPages、正面 $oddPages")

        val back = HpNativeEngine.printPdf(
            context = context,
            ip = spec.printerIp,
            port = spec.printerPort,
            uri = spec.sourceUri,
            params = nativeParams(
                "${spec.title} (1/2 背面)",
                evenPages.joinToString(",") { "$it-$it" },
            ),
        )
        when (back) {
            HpNativeEngine.Result.UNAVAILABLE -> {
                Log.d(TAG, "手动双面(引擎): 不可用，回退 JPEG 链路")
                return null
            }
            HpNativeEngine.Result.FAILED -> {
                Log.w(TAG, "手动双面(引擎): 背面失败，停止后续流程")
                return false
            }
            HpNativeEngine.Result.COMPLETED -> Unit
        }

        if (!onManualFlip()) throw ManualDuplexCancelledException()

        val front = HpNativeEngine.printPdf(
            context = context,
            ip = spec.printerIp,
            port = spec.printerPort,
            uri = spec.sourceUri,
            params = nativeParams(
                "${spec.title} (2/2 正面)",
                oddPages.joinToString(",") { "$it-$it" },
            ),
        )
        if (front == HpNativeEngine.Result.FAILED) Log.w(TAG, "手动双面(引擎): 正面失败")
        return front == HpNativeEngine.Result.COMPLETED
    }

    /** 读取 PDF 总页数；无法读取（非本地/不支持 seek）时返回 null。 */
    private suspend fun pdfPageCount(context: Context, spec: PrintSpec): Int? = withContext(Dispatchers.IO) {
        runCatching {
            val pfd = if (spec.sourceUri.startsWith("content://")) {
                context.contentResolver.openFileDescriptor(Uri.parse(spec.sourceUri), "r")
            } else {
                val path = Uri.parse(spec.sourceUri).path ?: return@runCatching null
                ParcelFileDescriptor.open(File(path), ParcelFileDescriptor.MODE_READ_ONLY)
            }
            pfd?.use { descriptor -> PdfRenderer(descriptor).use { it.pageCount } }
        }.getOrNull()
    }

    /** 把整份文档渲染成逐页 JPEG（PDF 走 PdfRenderer，Office/HTML 走 DocumentLoader）。 */
    private suspend fun renderDocJpegs(context: Context, spec: PrintSpec): List<ByteArray> {
        if (spec.isOffice()) return renderOfficeJpegs(context, spec)
        val pdf = withContext(Dispatchers.IO) { renderPdfBytes(context, spec) } ?: return emptyList()
        return withContext(Dispatchers.IO) { renderPdfPagesToJpegs(context, pdf, spec) }
    }

    /** 计算本次打印实际要渲染的页（0 基索引）。打印范围为「全部」时返回全部页，否则按起始/结束页截取。 */
    private fun PrintSpec.pageIndices(total: Int): List<Int> {
        if (total <= 0) return emptyList()
        if (pageRange != "custom") return (0 until total).toList()
        val s = pageStart.coerceIn(1, total)
        val e = pageEnd.coerceIn(s, total)
        return (s - 1 until e).toList()
    }

    /** 把文档 PDF 逐页渲染成带纸张白底页框的 JPEG（等比居中、不拉伸），规避 HP 打印机拒收 application/pdf。 */
    private fun renderPdfPagesToJpegs(
        context: Context,
        pdfBytes: ByteArray,
        spec: PrintSpec,
        indices: List<Int>? = null,
    ): List<ByteArray> {
        val temp = java.io.File.createTempFile("hp_doc", ".pdf", context.cacheDir)
        temp.writeBytes(pdfBytes)
        val pfd: ParcelFileDescriptor = ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY)
        val renderer = PdfRenderer(pfd)
        return try {
            val media = mediaSize(spec.paperSize)
            val landscape = spec.orientation == 4
            // 页框永远等于整页；横向打印时交换宽高，与本地排版/原生引擎保持一致。
            val shortPx = (minOf(media.widthMils, media.heightMils) / 1000f * RENDER_DPI)
                .roundToInt().coerceAtLeast(1)
            val longPx = (maxOf(media.widthMils, media.heightMils) / 1000f * RENDER_DPI)
                .roundToInt().coerceAtLeast(1)
            val frameW = if (landscape) longPx else shortPx
            val frameH = if (landscape) shortPx else longPx
            val selected = indices ?: spec.pageIndices(renderer.pageCount)
            val out = mutableListOf<ByteArray>()
            for (idx in selected) {
                if (idx < 0 || idx >= renderer.pageCount) continue
                val page = renderer.openPage(idx)
                val content = Bitmap.createBitmap(
                    page.width, page.height, Bitmap.Config.ARGB_8888,
                )
                content.eraseColor(Color.WHITE)
                page.render(content, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                val rotate = landscape && page.height > page.width
                page.close()
                // 竖向打印：不旋转、等比缩小居中；横向打印：需要时旋转 90° 后铺满。
                val frame = PdfRelayout.composeImagePage(
                    source = content,
                    pageWidthPx = frameW,
                    pageHeightPx = frameH,
                    rotate = rotate,
                    fill = landscape,
                )
                content.recycle()

                val bos = ByteArrayOutputStream()
                frame.compress(Bitmap.CompressFormat.JPEG, 80, bos)
                frame.recycle()
                out.add(bos.toByteArray())
                Log.d(TAG, "renderPdfPages: page=${idx + 1}/${renderer.pageCount} frame=${frameW}x$frameH rotate=$rotate")
            }
            out
        } finally {
            runCatching { renderer.close() }
            runCatching { pfd.close() }
            runCatching { temp.delete() }
        }
    }

    // ------------------------------------------------------------ IPP 渲染

    /** 把源文件渲染成 PDF 字节，用于直连 IPP 打印；Office/HTML 现走 DocumentLoader 直出 JPEG，WEB 在 dispatch 前置转 PDF。 */
    private suspend fun renderPdfBytes(context: Context, spec: PrintSpec): ByteArray? = when (spec.kind) {
        PrintJobKind.PDF -> readUriBytes(context, spec.sourceUri)
        PrintJobKind.IMAGE -> imageToPdf(context, spec)
        PrintJobKind.TEXT -> textToPdf(context, spec)
        PrintJobKind.OFD -> ofdToPdf(context, spec)
        // DOCX/XLSX/PPTX/HTML：走 DocumentLoader 原生渲染直出 JPEG，不再生成 PDF；WEB 已在 dispatch 前置转 PDF
        PrintJobKind.DOCX, PrintJobKind.XLSX, PrintJobKind.PPTX, PrintJobKind.HTML, PrintJobKind.WEB -> null
    }

    /** OFD（电子发票）→ PDF 字节，复用轻量渲染器只提取文本。 */
    private suspend fun ofdToPdf(context: Context, spec: PrintSpec): ByteArray? =
        withContext(Dispatchers.IO) { OfdRenderer.toPdfBytes(context, spec.sourceUri) }

    /** Office/HTML 类型集合：这些格式走 DocumentLoader 原生渲染逐页位图 → JPEG。 */
    private val OFFICE_KINDS = setOf(PrintJobKind.DOCX, PrintJobKind.XLSX, PrintJobKind.PPTX, PrintJobKind.HTML)

    private fun PrintSpec.isOffice(): Boolean = kind in OFFICE_KINDS

    private fun officeMime(kind: PrintJobKind): String? =
        if (kind == PrintJobKind.HTML) "text/html" else null

    /** Office/HTML 文档逐页渲染成整页 JPEG（套纸张白底框、等比居中），供 IPP 直连打印。 */
    private suspend fun renderOfficeJpegs(
        context: Context,
        spec: PrintSpec,
        indices: List<Int>? = null,
    ): List<ByteArray> {
        val pages = withContext(Dispatchers.IO) {
            DocumentLoader.load(context, Uri.parse(spec.sourceUri), officeMime(spec.kind), RENDER_DPI)
        }
        return withContext(Dispatchers.IO) {
            try {
                renderOfficePagesToJpegs(pages, spec, indices)
            } finally {
                runCatching { pages.close() }
            }
        }
    }

    /** 已加载的 Office/HTML 页面按索引渲染为 JPEG（纸面白底 + 等比居中，不拉伸）。 */
    private fun renderOfficePagesToJpegs(
        pages: DocumentPages,
        spec: PrintSpec,
        indices: List<Int>? = null,
    ): List<ByteArray> {
        val selected = indices ?: spec.pageIndices(pages.pageCount)
        val media = mediaSize(spec.paperSize)
        val landscape = spec.orientation == 4
        val shortPx = (minOf(media.widthMils, media.heightMils) / 1000f * RENDER_DPI)
            .roundToInt().coerceAtLeast(1)
        val longPx = (maxOf(media.widthMils, media.heightMils) / 1000f * RENDER_DPI)
            .roundToInt().coerceAtLeast(1)
        val frameW = if (landscape) longPx else shortPx
        val frameH = if (landscape) shortPx else longPx
        val out = mutableListOf<ByteArray>()
        for (idx in selected) {
            if (idx < 0 || idx >= pages.pageCount) continue
            val content = pages.renderPage(idx)
            val rotate = landscape && content.height > content.width
            val frame = PdfRelayout.composeImagePage(
                source = content,
                pageWidthPx = frameW,
                pageHeightPx = frameH,
                rotate = rotate,
                fill = landscape,
            )
            content.recycle()
            val bos = ByteArrayOutputStream()
            frame.compress(Bitmap.CompressFormat.JPEG, 80, bos)
            frame.recycle()
            out.add(bos.toByteArray())
        }
        return out
    }

    private fun readUriBytes(context: Context, sourceUri: String): ByteArray? = runCatching {
        // 扫描件/临时文件是绝对路径，contentResolver 只能读 content://，必须走 openInput 兼容两种情况
        openInput(context, sourceUri)?.use { it.readBytes() }
    }.getOrElse { e ->
        Log.e(TAG, "readUriBytes 失败: uri=$sourceUri err=${e.javaClass.simpleName}:${e.message}")
        null
    }

    /** 解码图片流（带 2 的幂采样，避免大图 OOM）；扫描结果以绝对路径保存，需同时支持文件路径。 */
    private fun decodeImage(context: Context, sourceUri: String): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        openInput(context, sourceUri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        var w = bounds.outWidth
        var h = bounds.outHeight
        while (w > 0 && h > 0 && w / 2 >= 2048 && h / 2 >= 2048) {
            w /= 2; h /= 2; sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        openInput(context, sourceUri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }.getOrNull()

    private fun openInput(context: Context, sourceUri: String): java.io.InputStream? {
        val uri = Uri.parse(sourceUri)
        return if (uri.scheme == null || uri.scheme == "file") {
            runCatching { java.io.FileInputStream(java.io.File(uri.path ?: sourceUri)) }.getOrNull()
        } else {
            runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()
        }
    }

    /** 打开 PDF 的随机读取描述符：同样要同时支持 content:// 与绝对路径。 */
    private fun openPdfDescriptor(context: Context, sourceUri: String): ParcelFileDescriptor? {
        val uri = Uri.parse(sourceUri)
        return runCatching {
            if (uri.scheme == null || uri.scheme == "file") {
                ParcelFileDescriptor.open(java.io.File(uri.path ?: sourceUri), ParcelFileDescriptor.MODE_READ_ONLY)
            } else {
                context.contentResolver.openFileDescriptor(uri, "r")
            }
        }.getOrNull()
    }

    private fun imageToPdf(context: Context, spec: PrintSpec): ByteArray? {
        val bitmap = decodeImage(context, spec.sourceUri) ?: return null
        return runCatching {
            val out = ByteArrayOutputStream()
            val doc = PrintedPdfDocument(context, buildAttributes(spec))
            val page = doc.startPage(0)
            val canvas = page.canvas
            canvas.drawColor(Color.WHITE)
            val cw = canvas.width.toFloat()
            val ch = canvas.height.toFloat()
            val scale = min(cw / bitmap.width, ch / bitmap.height).coerceAtMost(1f)
            val left = (cw - bitmap.width * scale) / 2f
            val top = (ch - bitmap.height * scale) / 2f
            canvas.drawBitmap(bitmap, null, RectF(left, top, left + bitmap.width * scale, top + bitmap.height * scale), Paint(Paint.FILTER_BITMAP_FLAG))
            doc.finishPage(page)
            doc.writeTo(out)
            doc.close()
            bitmap.recycle()
            out.toByteArray()
        }.getOrNull()
    }

    private fun textToPdf(context: Context, spec: PrintSpec): ByteArray? {
        val text = readText(context, spec.sourceUri) ?: return null
        return runCatching {
            val measurePaint = TextPaint().apply { textSize = 12f }
            val static = StaticLayout(text, measurePaint, TEXT_PAGE_WIDTH, Layout.Alignment.ALIGN_NORMAL, 1f, 0f, false)
            val lines = (0 until static.lineCount).map {
                text.substring(static.getLineStart(it), static.getLineEnd(it))
            }
            val pageCount = maxOf(1, ceil(lines.size.toDouble() / LINES_PER_PAGE).toInt())

            val out = ByteArrayOutputStream()
            val doc = PrintedPdfDocument(context, buildAttributes(spec))
            val paint = TextPaint().apply { textSize = 12f; isAntiAlias = true; color = Color.BLACK }
            for (pageIndex in 0 until pageCount) {
                val page = doc.startPage(pageIndex)
                val canvas: Canvas = page.canvas
                canvas.drawColor(Color.WHITE)
                val startLine = pageIndex * LINES_PER_PAGE
                var y = 72f
                for (j in 0 until LINES_PER_PAGE) {
                    val idx = startLine + j
                    if (idx >= lines.size) break
                    canvas.drawText(lines[idx], 72f, y, paint)
                    y += LINE_HEIGHT
                }
                doc.finishPage(page)
            }
            doc.writeTo(out)
            doc.close()
            out.toByteArray()
        }.getOrNull()
    }

    private fun buildAttributes(spec: PrintSpec): PrintAttributes {
        return PrintAttributes.Builder()
            .setColorMode(
                if (spec.colorMode == "grayscale") PrintAttributes.COLOR_MODE_MONOCHROME
                else PrintAttributes.COLOR_MODE_COLOR
            )
            .setMediaSize(mediaSize(spec.paperSize))
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .setDuplexMode(
                when (spec.duplex) {
                    "long" -> PrintAttributes.DUPLEX_MODE_LONG_EDGE
                    "short" -> PrintAttributes.DUPLEX_MODE_SHORT_EDGE
                    else -> PrintAttributes.DUPLEX_MODE_NONE
                }
            )
            .build()
    }

    private fun mediaSize(paper: String): PrintAttributes.MediaSize {
        val spec = PaperSizes.byKey(paper) ?: return PrintAttributes.MediaSize.ISO_A4
        return PrintAttributes.MediaSize(
            spec.key,
            spec.key,
            PaperSizes.widthMils(spec.key),
            PaperSizes.heightMils(spec.key),
        )
    }

    private fun readText(context: Context, uriString: String): String? = runCatching {
        openInput(context, uriString)?.bufferedReader()?.readText()
    }.getOrNull()
}