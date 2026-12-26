package com.hpprint.app.ui.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import com.hpprint.app.data.ipp.CapabilityRepository
import com.hpprint.app.data.ipp.PrintDefaultsStore
import com.hpprint.app.data.model.hp.PrintJob
import com.hpprint.app.data.model.hp.PrintJobKind
import com.hpprint.app.data.model.hp.PrintJobStatus
import com.hpprint.app.data.model.hp.Printer
import com.hpprint.app.data.model.hp.PrinterCaps
import com.hpprint.app.data.repository.PrintJobRepositoryImpl
import com.hpprint.app.data.repository.PrinterRepositoryImpl
import com.hpprint.app.hpApp
import com.hpprint.app.ui.util.DispatchOutcome
import com.hpprint.app.ui.util.ManualDuplexController
import com.hpprint.app.ui.util.ManualDuplexResult
import com.hpprint.app.ui.util.MediaTypes
import com.hpprint.app.ui.util.PaperSizes
import com.hpprint.app.ui.util.PrintDispatcher
import com.hpprint.app.ui.util.PrintNotifyController
import com.hpprint.app.ui.util.PrintSpec

val PAPER_SIZES = PaperSizes.KEYS
val COLOR_MODES = listOf("color", "grayscale")
val DUPLEX_MODES = listOf("off", "long", "short", "manual")
val QUALITY_OPTIONS = listOf(3, 4, 5)      // 草稿 / 标准 / 高质量
val ORIENTATION_OPTIONS = listOf(3, 4)     // 纵向 / 横向
// 全部页面 / 自定义范围 / 只打奇数页 / 只打偶数页
val PAGE_RANGE_MODES = listOf("all", "custom", "odd", "even")

/** 打印机实际可用的选项集合；caps 未知时等于原有的全量列表。 */
@Immutable
private data class PrintOptions(
    val colorModes: List<String>,
    val paperSizes: List<String>,
    val defaultPaper: String,
    val mediaTypes: List<String>,
    val defaultMediaType: String,
    val trays: List<String>,
    val defaultTray: String,
    val borderlessSupported: Boolean,
    val securePrintSupported: Boolean,
    val pinRequired: Boolean,
    val minPinLength: Int,
    val maxPinLength: Int,
    val duplexModes: List<String>,
    val qualities: List<Int>,
    val orientations: List<Int>,
    val maxCopies: Int,
)

private val DEFAULT_OPTIONS = PrintOptions(
    colorModes = COLOR_MODES,
    paperSizes = PAPER_SIZES,
    defaultPaper = PaperSizes.DEFAULT,
    mediaTypes = emptyList(),
    defaultMediaType = "",
    trays = emptyList(),
    defaultTray = "",
    borderlessSupported = false,
    securePrintSupported = false,
    pinRequired = false,
    minPinLength = 0,
    maxPinLength = 0,
    duplexModes = DUPLEX_MODES,
    qualities = QUALITY_OPTIONS,
    orientations = ORIENTATION_OPTIONS,
    maxCopies = 99,
)

private fun optionsFor(caps: PrinterCaps?): PrintOptions {
    if (caps == null || !caps.known) return DEFAULT_OPTIONS
    val colorModes = caps.colorModes
        .filter { it == "color" || it == "grayscale" }
        .ifEmpty { if (caps.color) COLOR_MODES else listOf("grayscale") }
    // 单面打印机仍保留「手动双面」（不依赖机器双面单元）。
    val duplexModes = if (caps.duplex) DUPLEX_MODES else listOf("off", "manual")
    val paperSizes = PaperSizes.supportedKeys(caps)
    val qualities = QUALITY_OPTIONS.filter { it in caps.qualities }.ifEmpty { QUALITY_OPTIONS }
    val orientations = ORIENTATION_OPTIONS.filter { it in caps.orientations }.ifEmpty { ORIENTATION_OPTIONS }
    return PrintOptions(
        colorModes = colorModes,
        paperSizes = paperSizes,
        defaultPaper = PaperSizes.resolveDefaultKey(caps),
        mediaTypes = MediaTypes.filterSupported(caps.mediaTypes),
        defaultMediaType = caps.defaultMediaType,
        trays = caps.trays,
        defaultTray = caps.defaultTray,
        borderlessSupported = caps.borderlessSupported,
        securePrintSupported = caps.securePrintSupported,
        pinRequired = caps.pinRequired,
        minPinLength = caps.minPinLength,
        maxPinLength = caps.maxPinLength,
        duplexModes = duplexModes,
        qualities = qualities,
        orientations = orientations,
        maxCopies = caps.maxCopies.coerceAtLeast(1),
    )
}

/** 用可用集合校正当前选中值，避免隐藏选项后仍提交不支持的值。 */
private fun applyOptions(
    state: PrintSetupUiState,
    options: PrintOptions,
    usePrinterPaper: Boolean = false,
): PrintSetupUiState {
    // 进入打印页/切换打印机时，默认选中打印机当前纸盒识别到的纸张。
    val paper = if (usePrinterPaper) {
        options.defaultPaper
    } else {
        state.paperSize.takeIf { it in options.paperSizes } ?: options.defaultPaper
    }
    // caps 未就绪（没有 media-type-supported）时保留已保存的纸张类型，避免被清空。
    val mediaType = if (options.mediaTypes.isEmpty()) {
        state.mediaType
    } else {
        MediaTypes.resolve(
            paperSize = paper,
            saved = state.mediaType,
            supported = options.mediaTypes,
            defaultType = options.defaultMediaType,
        )
    }
    val tray = when {
        options.trays.isEmpty() -> ""
        state.tray in options.trays -> state.tray
        options.defaultTray in options.trays -> options.defaultTray
        else -> options.trays.first()
    }
    return state.copy(
        colorModes = options.colorModes,
        paperSizes = options.paperSizes,
        mediaTypes = options.mediaTypes,
        defaultMediaType = options.defaultMediaType,
        trays = options.trays,
        tray = tray,
        borderlessSupported = options.borderlessSupported,
        borderless = state.borderless && state.photoEntry && state.borderlessAllowed && options.borderlessSupported,
        securePrintSupported = options.securePrintSupported,
        pinRequired = options.pinRequired,
        minPinLength = options.minPinLength,
        maxPinLength = options.maxPinLength,
        pin = state.pin.filter { it.isDigit() }
            .take(if (options.maxPinLength > 0) options.maxPinLength else 12),
        duplexModes = options.duplexModes,
        qualities = options.qualities,
        orientations = options.orientations,
        maxCopies = options.maxCopies,
        copies = state.copies.coerceIn(1, options.maxCopies),
        colorMode = state.colorMode.takeIf { it in options.colorModes } ?: options.colorModes.first(),
        paperSize = paper,
        mediaType = mediaType,
        duplex = state.duplex.takeIf { it in options.duplexModes } ?: options.duplexModes.first(),
        quality = state.quality.takeIf { it in options.qualities } ?: options.qualities.first(),
        orientation = state.orientation.takeIf { it in options.orientations } ?: options.orientations.first(),
    )
}

@Immutable
data class PrintSetupUiState(
    val printers: List<Printer> = emptyList(),
    val selectedPrinter: Printer? = null,
    /** native 能力（优先于 IPP；未探测到为 null）。 */
    val nativeCaps: PrinterCaps? = null,
    val copies: Int = 1,
    val colorMode: String = "color",
    val paperSize: String = "A4",
    val mediaType: String = "",
    val tray: String = "",
    val borderless: Boolean = false,
    /** true = 图片铺满纸张（裁切超出）；false = 完整放入纸张（不裁切）。仅「打印文档」选图片时可见。 */
    val scaleToPaper: Boolean = false,
    /** true = 从「打印照片」入口进入；无边距只在该入口显示。 */
    val photoEntry: Boolean = false,
    /** false = 当前任务固定有边距（证件照排版），无边距开关不显示也不允许提交。 */
    val borderlessAllowed: Boolean = true,
    val pin: String = "",
    val duplex: String = "off",
    val quality: Int = 4,
    val orientation: Int = 3,
    val pageRange: String = "all",
    val pageStart: Int = 1,
    val pageEnd: Int = 1,
    val isDispatching: Boolean = false,
    val showManualDuplexGuide: Boolean = false,
    /** 非空 = 待确认「所选纸张与打印机纸盒里的纸不一致」；值为纸盒里检测到的纸张 key。 */
    val paperMismatch: String = "",
    val colorModes: List<String> = COLOR_MODES,
    // 能力未读取前不展示全量纸张，避免"猜"出设备不支持的尺寸。
    val paperSizes: List<String> = listOf(PaperSizes.DEFAULT),
    val mediaTypes: List<String> = emptyList(),
    val defaultMediaType: String = "",
    val trays: List<String> = emptyList(),
    val borderlessSupported: Boolean = false,
    val securePrintSupported: Boolean = false,
    val pinRequired: Boolean = false,
    val minPinLength: Int = 0,
    val maxPinLength: Int = 0,
    val duplexModes: List<String> = DUPLEX_MODES,
    val qualities: List<Int> = QUALITY_OPTIONS,
    val orientations: List<Int> = ORIENTATION_OPTIONS,
    val maxCopies: Int = 99,
) {
    /** UI/派发使用的有效能力：native 优先，回退打印机 IPP 能力。 */
    val effectiveCaps: PrinterCaps?
        get() = CapabilityRepository.merge(selectedPrinter?.caps, nativeCaps)

    /** 无边距只在「打印照片」入口、打印机支持且该任务允许时出现；文档/其他文件不显示。 */
    val showBorderless: Boolean
        get() = photoEntry && borderlessSupported && borderlessAllowed

    /** 相纸只允许单面（官方 creative duplex photo 默认关闭），双面选项直接隐藏。 */
    val effectiveDuplexModes: List<String>
        get() = if (MediaTypes.isPhotoMedia(mediaType)) duplexModes.filter { it == "off" } else duplexModes
}

class PrintSetupViewModel(
    private val printerRepo: PrinterRepositoryImpl = PrinterRepositoryImpl.getInstance(),
    private val jobRepo: PrintJobRepositoryImpl = PrintJobRepositoryImpl.getInstance(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(PrintSetupUiState())
    val uiState: StateFlow<PrintSetupUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            printerRepo.printers.collect { printers ->
                val def = printers.firstOrNull { it.isDefault } ?: printers.firstOrNull()
                _uiState.update { state ->
                    val selected = def ?: state.selectedPrinter
                    val changed = state.selectedPrinter?.id != selected?.id
                    val native = if (changed) selected?.ip?.let { CapabilityRepository.cached(it) } else state.nativeCaps
                    applyOptions(
                        state.copy(printers = printers, selectedPrinter = selected, nativeCaps = native),
                        optionsFor(CapabilityRepository.merge(selected?.caps, native)),
                        usePrinterPaper = changed,
                    )
                }
                (def ?: _uiState.value.selectedPrinter)?.let { refreshNativeCaps(it) }
            }
        }
    }

    private var capsJob: Job? = null

    /** 后台读取 native 能力（纸盒/无边距/PIN），成功后用其重建可选项。 */
    private fun refreshNativeCaps(printer: Printer) {
        if (printer.ip.isBlank() || CapabilityRepository.cached(printer.ip) != null) return
        capsJob?.cancel()
        capsJob = viewModelScope.launch {
            val caps = CapabilityRepository.nativeCaps(hpApp, printer.ip, printer.port) ?: return@launch
            _uiState.update { state ->
                if (state.selectedPrinter?.id != printer.id) {
                    state
                } else {
                    applyOptions(
                        state.copy(nativeCaps = caps),
                        optionsFor(CapabilityRepository.merge(state.selectedPrinter?.caps, caps)),
                    )
                }
            }
        }
    }

    fun selectPrinter(id: String) {
        val printer = _uiState.value.printers.firstOrNull { it.id == id }
        _uiState.update { state ->
            val native = printer?.ip?.let { CapabilityRepository.cached(it) }
            applyOptions(
                state.copy(selectedPrinter = printer, nativeCaps = native),
                optionsFor(CapabilityRepository.merge(printer?.caps, native)),
                usePrinterPaper = true,
            )
        }
        printer?.let { refreshNativeCaps(it) }
    }

    fun setCopies(value: Int) = _uiState.update { it.copy(copies = value.coerceIn(1, it.maxCopies)) }
    fun setColorMode(value: String) = _uiState.update { it.copy(colorMode = value) }
    fun setPaperSize(value: String) = _uiState.update { state ->
        // 纸张类型与照片纸联动：选照片纸自动切照片类型，离开照片纸恢复打印机默认类型。
        val mediaType = MediaTypes.resolve(
            paperSize = value,
            saved = state.mediaType,
            supported = state.mediaTypes,
            defaultType = state.defaultMediaType,
        )
        applyPreset(state.copy(paperSize = value, mediaType = mediaType), mediaType)
    }
    fun setMediaType(value: String) =
        _uiState.update { state -> applyPreset(state.copy(mediaType = value), value) }
    fun setTray(value: String) = _uiState.update { it.copy(tray = value) }
    fun setBorderless(value: Boolean) = _uiState.update { it.copy(borderless = value) }
    fun setScaleToPaper(value: Boolean) = _uiState.update { it.copy(scaleToPaper = value) }
    fun setPhotoEntry(value: Boolean, allowBorderless: Boolean = true) = _uiState.update { state ->
        state.copy(
            photoEntry = value,
            borderlessAllowed = allowBorderless,
            borderless = state.borderless && value && allowBorderless,
        )
    }
    fun setPin(value: String) = _uiState.update { state ->
        val max = if (state.maxPinLength > 0) state.maxPinLength else 12
        state.copy(pin = value.filter { it.isDigit() }.take(max))
    }
    fun setDuplex(value: String) = _uiState.update { state ->
        // 相纸只支持单面：忽略非单面的选择（双面选项在 UI 上已隐藏，这里兜底）。
        val requested = if (MediaTypes.isPhotoMedia(state.mediaType)) "off" else value
        // 手动双面要拆正反面，「只打奇数/偶数页」无法拆分：启用手动双面时回到全部页面。
        val pageRange = if (requested == "manual" && (state.pageRange == "odd" || state.pageRange == "even")) {
            "all"
        } else {
            state.pageRange
        }
        state.copy(duplex = requested, pageRange = pageRange)
    }
    fun setQuality(value: Int) = _uiState.update { it.copy(quality = value) }
    fun setOrientation(value: Int) = _uiState.update { it.copy(orientation = value) }
    fun setPageRange(value: String) = _uiState.update { state ->
        // 与手动双面互斥：选奇偶页时退回单面，避免拆页语义冲突。
        val duplex = if ((value == "odd" || value == "even") && state.duplex == "manual") "off" else state.duplex
        state.copy(pageRange = value, duplex = duplex)
    }
    fun setPageStart(value: Int) = _uiState.update { it.copy(pageStart = value.coerceIn(1, 99999)) }
    fun setPageEnd(value: Int) = _uiState.update { it.copy(pageEnd = value.coerceIn(1, 99999)) }

    /** 纸张类型联动：强制单面 / 最佳质量 / 无边距。 */
    private fun applyPreset(state: PrintSetupUiState, mediaType: String): PrintSetupUiState {
        val p = MediaTypes.presetFor(mediaType)
        if (!p.forceSimplex && p.quality == null && !p.preferBorderless) {
            return state
        }
        return state.copy(
            duplex = if (p.forceSimplex) "off" else state.duplex,
            quality = p.quality?.takeIf { it in state.qualities } ?: state.quality,
            borderless = if (p.preferBorderless && state.showBorderless) true else state.borderless,
        )
    }

    /** 套用「默认打印设置」：进入打印设置页时调用一次，再按当前打印机能力裁剪。 */
    fun applyDefaults() {
        val d = PrintDefaultsStore.load()
        _uiState.update { state ->
            val merged = CapabilityRepository.merge(state.selectedPrinter?.caps, state.nativeCaps)
            val withOptions = applyOptions(
                state.copy(
                    mediaType = d.mediaType,
                    colorMode = d.colorMode,
                    duplex = d.duplex,
                    quality = d.quality,
                    orientation = d.orientation,
                    copies = d.copies,
                    tray = d.tray,
                    borderless = d.borderless,
                ),
                optionsFor(merged),
                // 纸张默认跟随打印机当前纸盒，而不是固定套用已保存值。
                usePrinterPaper = true,
            )
            applyPreset(withOptions, withOptions.mediaType)
        }
    }

    private var guideGate: CompletableDeferred<Boolean>? = null

    /** 挂起当前协程，直到用户在手动双面「使用说明」中点击开始（true）或取消（false）。 */
    private suspend fun awaitManualGuide(): Boolean {
        val gate = CompletableDeferred<Boolean>()
        guideGate = gate
        _uiState.update { it.copy(showManualDuplexGuide = true) }
        try {
            return gate.await()
        } finally {
            _uiState.update { it.copy(showManualDuplexGuide = false) }
            guideGate = null
        }
    }

    fun confirmManualDuplexGuide() {
        guideGate?.complete(true)
    }

    fun cancelManualDuplexGuide() {
        guideGate?.complete(false)
    }

    private var paperGate: CompletableDeferred<Boolean>? = null

    /** 弹「纸张与纸盒不一致」确认框；用户确认继续返回 true。 */
    private suspend fun awaitPaperConfirm(readyPaper: String): Boolean {
        val gate = CompletableDeferred<Boolean>()
        paperGate = gate
        _uiState.update { it.copy(paperMismatch = readyPaper) }
        try {
            return gate.await()
        } finally {
            _uiState.update { it.copy(paperMismatch = "") }
            paperGate = null
        }
    }

    fun confirmPaperMismatch() {
        paperGate?.complete(true)
    }

    fun cancelPaperMismatch() {
        paperGate?.complete(false)
    }

    fun dispatch(
        titles: List<String>,
        kinds: List<PrintJobKind>,
        sourceUris: List<String>,
        webUrl: String = "",
        fromPhotoEntry: Boolean = false,
        onDispatched: () -> Unit = {},
    ) {
        val state = _uiState.value
        val printer = state.selectedPrinter ?: return
        // 打印机要求 PIN/认证时，未填写不得提交，避免作业被固件丢弃。
        if (state.pinRequired && state.pin.isBlank()) return
        val isManual = state.duplex == "manual"

        _uiState.update { it.copy(isDispatching = true) }

        // 提交前校验纸张：打印机上报「纸盒已就绪」的纸张与所选不一致时先让用户确认，
        // 避免作业被固件按「纸张不匹配」取消（表现为空吐一张白纸）。
        val readyKeys = PaperSizes.readyKeys(state.effectiveCaps)
        val readyPaper = PaperSizes.resolveDefaultKey(state.effectiveCaps)
        val paperMismatch = readyKeys.isNotEmpty() && state.paperSize !in readyKeys

        val jobs = titles.mapIndexed { i, title ->
            PrintJob(
                id = "job-${System.currentTimeMillis()}-$i",
                title = title,
                printerId = printer.id,
                kind = kinds.getOrNull(i) ?: PrintJobKind.PDF,
                sourceUri = sourceUris.getOrNull(i) ?: "",
                copies = state.copies,
                colorMode = state.colorMode,
                paperSize = state.paperSize,
                mediaType = state.mediaType,
                fromPhotoEntry = fromPhotoEntry,
                scaleToPaper = state.scaleToPaper,
                duplex = state.duplex,
                status = PrintJobStatus.QUEUED,
                createdAt = System.currentTimeMillis(),
            )
        }

        fun specFor(job: PrintJob) = PrintSpec(
            title = job.title,
            kind = job.kind,
            sourceUri = job.sourceUri,
            webUrl = webUrl,
            copies = job.copies,
            colorMode = job.colorMode,
            paperSize = job.paperSize,
            mediaType = job.mediaType,
            tray = state.tray,
            borderless = state.borderless && state.borderlessAllowed,
            pin = state.pin,
            fromPhotoEntry = job.fromPhotoEntry,
            scaleToPaper = job.scaleToPaper,
            duplex = job.duplex,
            quality = state.quality,
            orientation = state.orientation,
            pageRange = state.pageRange,
            pageStart = state.pageStart,
            pageEnd = state.pageEnd,
            clientJobId = job.id,
            printerIp = printer.ip,
            printerPort = printer.port,
            printerScheme = printer.scheme,
        )

        viewModelScope.launch {
            if (paperMismatch && !awaitPaperConfirm(readyPaper)) {
                _uiState.update { it.copy(isDispatching = false) }
                return@launch
            }
            jobs.forEach { jobRepo.enqueue(it) }

            if (isManual) {
                // 手动双面：打印开始前先弹「使用说明」；用户在说明中取消则整批标记取消。
                val proceed = awaitManualGuide()
                if (!proceed) {
                    jobs.forEach { jobRepo.updateStatus(it.id, PrintJobStatus.CANCELLED) }
                    _uiState.update { it.copy(isDispatching = false) }
                    return@launch
                }
                // 请求通知权限（拒绝则静默降级为仅首页弹窗）
                ManualDuplexController.requestNotificationPermission()
                // 交给进程级后台协调器执行，立即返回首页，不再困在打印页；
                // 偶数页在后台打印，翻面提示改由首页承担。
                jobs.forEach { jobRepo.updateStatus(it.id, PrintJobStatus.PRINTING) }
                ManualDuplexController.start(hpApp, jobs.map { specFor(it) }) { i, result ->
                    when (result) {
                        ManualDuplexResult.SUCCESS -> jobRepo.updateStatus(jobs[i].id, PrintJobStatus.COMPLETED)
                        ManualDuplexResult.CANCELLED -> jobRepo.updateStatus(jobs[i].id, PrintJobStatus.CANCELLED)
                        ManualDuplexResult.FAILED -> jobRepo.updateStatus(jobs[i].id, PrintJobStatus.FAILED)
                        // 已提交但未确认结束：保持「打印中」，由 PendingPrintTracker 收敛。
                        ManualDuplexResult.PENDING -> Unit
                    }
                }
                _uiState.update { it.copy(isDispatching = false) }
                onDispatched()
            } else {
                // 普通打印：先启动后台直连打印，再返回上一页；网络耗时不再阻塞 UI
                jobs.forEach { jobRepo.updateStatus(it.id, PrintJobStatus.PRINTING) }
                // 软件通知：打印中显示文件名与状态，完成后显示文件名 + 已完成。
                PrintNotifyController.requestNotificationPermission()
                jobs.forEach { PrintNotifyController.trackJob(it.id, it.title) }
                PrintNotifyController.onPrintStarted(hpApp, jobs.first().id, jobs.first().title)
                PrintDispatcher.printListAsync(
                    hpApp,
                    jobs.map { specFor(it) },
                    onProgress = { i, percent ->
                        jobRepo.updateProgress(jobs[i].id, percent)
                        PrintNotifyController.onPrintProgress(hpApp, jobs[i].id, percent)
                    },
                ) { i, outcome ->
                    when (outcome) {
                        DispatchOutcome.SUCCESS -> jobRepo.updateStatus(jobs[i].id, PrintJobStatus.COMPLETED)
                        DispatchOutcome.FAILED -> jobRepo.updateStatus(jobs[i].id, PrintJobStatus.FAILED)
                        // 已提交但未确认结束：保持「打印中」，由 PendingPrintTracker 收敛。
                        DispatchOutcome.PENDING -> Unit
                    }
                    PrintNotifyController.onPrintFinished(hpApp, jobs[i].id, outcome, jobs[i].title)
                }
                _uiState.update { it.copy(isDispatching = false) }
                onDispatched()
            }
        }
    }
}