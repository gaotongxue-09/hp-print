package com.hpprint.app.ui.screen.certscan

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.PointF
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.captionBar
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBox
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.hpprint.app.R
import com.hpprint.app.data.ipp.PrinterScan
import com.hpprint.app.data.ipp.ScanSettingsStore
import com.hpprint.app.data.repository.PrinterRepositoryImpl
import com.hpprint.app.data.scan.core.BitmapUtil
import com.hpprint.app.data.scan.core.CardDetector
import com.hpprint.app.data.scan.core.CardKind
import com.hpprint.app.data.scan.core.CardOrientation
import com.hpprint.app.data.scan.core.CardTrimmer
import com.hpprint.app.data.scan.core.CertEntry
import com.hpprint.app.data.scan.core.CertStore
import com.hpprint.app.data.scan.core.Exporter
import com.hpprint.app.data.scan.core.IdCardComposer
import com.hpprint.app.data.scan.core.NativeScanEngine
import com.hpprint.app.data.scan.core.Perspective
import com.hpprint.app.data.scan.core.Quad
import com.hpprint.app.ui.LocalUiMode
import com.hpprint.app.ui.UiMode
import com.hpprint.app.ui.component.glass.GlassDialogActionButton
import com.hpprint.app.ui.component.glass.GlassDialogHost
import com.hpprint.app.ui.component.glass.glassMotionNode
import com.hpprint.app.ui.component.glass.GlassPageIconButton
import com.hpprint.app.ui.component.glass.GlassPageTopAppBar
import com.hpprint.app.ui.component.glass.OverlayDropdownPreference
import com.hpprint.app.ui.component.material.ExpressiveDialog
import com.hpprint.app.ui.component.material.ExpressiveScaffold
import com.hpprint.app.ui.component.material.SegmentedColumn
import com.hpprint.app.ui.component.material.SegmentedDropdownItem
import com.hpprint.app.ui.component.material.SegmentedListItem
import com.hpprint.app.ui.component.material.SegmentedSwitchItem
import com.hpprint.app.ui.navigation3.LocalNavigator
import com.hpprint.app.ui.navigation3.PrintFile
import com.hpprint.app.ui.navigation3.Route
import com.hpprint.app.ui.screen.idcard.CardAdjustDialog
import com.hpprint.app.ui.screen.scan.CardCameraCapture
import com.hpprint.app.ui.theme.LocalEnableBlur
import com.hpprint.app.ui.util.DocumentRectify
import com.hpprint.app.ui.util.rememberBlurBackdrop
import com.hpprint.app.ui.util.rememberEdgeHaptic
import com.hpprint.app.ui.util.scrollEndVibration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.hpprint.app.ui.component.glass.pageNestedScroll
import com.hpprint.app.ui.component.glass.rememberPageScrollBehavior

/**
 * 证件扫描 / 复印：整合原「身份证复印」与「证件打印」。
 *
 * 证件类型 → 相机 / 打印机稿台 / 相册 → 自动裁边校正 + 圆角 → A4 排版 → 加密缓存 / 打印 / PDF。
 * 进入页面不验证身份；只有打开「历史证件」时才做系统身份验证。设备没有锁屏时进入页面提醒风险。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CertScanScreen() {
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { CertStore.get(context) }
    val auth = rememberCertAuth()

    var kindName by rememberSaveable { mutableStateOf(CardKind.default.name) }
    val kind = remember(kindName) {
        runCatching { CardKind.valueOf(kindName) }.getOrDefault(CardKind.default)
    }

    var frontUri by remember { mutableStateOf<Uri?>(null) }
    var frontName by remember { mutableStateOf<String?>(null) }
    var backUri by remember { mutableStateOf<Uri?>(null) }
    var backName by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var readyFront by remember { mutableStateOf<Bitmap?>(null) }
    var readyBack by remember { mutableStateOf<Bitmap?>(null) }
    var scanFront by remember { mutableStateOf<Bitmap?>(null) }
    var scanBack by remember { mutableStateOf<Bitmap?>(null) }
    var scanStage by remember { mutableIntStateOf(0) }
    var scanBusy by remember { mutableStateOf(false) }
    var showScanSource by remember { mutableStateOf(false) }
    var cameraFront by remember { mutableStateOf<Boolean?>(null) }
    var layout by remember { mutableIntStateOf(IdCardComposer.LAYOUT_VERTICAL) }
    var border by remember { mutableStateOf(true) }
    var adjustSource by remember { mutableStateOf<Bitmap?>(null) }
    var adjustFront by remember { mutableStateOf(true) }
    var adjustFromPrinter by remember { mutableStateOf(false) }
    val haptic = rememberEdgeHaptic()

    var entries by remember { mutableStateOf<List<CertEntry>>(emptyList()) }
    var unlocked by remember { mutableStateOf(false) }
    var authBusy by remember { mutableStateOf(false) }
    var noLockHint by remember { mutableStateOf(false) }
    var backgroundAt by remember { mutableStateOf(0L) }

    fun refreshEntries() {
        scope.launch {
            entries = withContext(Dispatchers.IO) { store.entries() }
        }
    }

    fun openHistory() {
        navigator.navigateForResult(Route.CertHistory, CERT_HISTORY_RESULT_KEY)
    }

    /**
     * 只在打开「历史证件」时调用，进入页面本身不验证身份。
     * 设备没有锁屏时无法验证，进入页面已提醒过风险，这里直接放行。
     */
    fun requestUnlock(onSuccess: () -> Unit) {
        if (authBusy) return
        if (!isDeviceSecure(context)) {
            onSuccess()
            return
        }
        authBusy = true
        auth.request(
            context.getString(R.string.hp_cert_auth_title),
            context.getString(R.string.hp_cert_auth_subtitle),
        ) { ok ->
            authBusy = false
            if (ok) {
                unlocked = true
                onSuccess()
            }
            // 取消 / 失败：留在证件扫描页，拍照、合成、打印照常可用。
        }
    }

    fun openSecuritySettings() {
        runCatching { context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) }
            .onFailure { Toast.makeText(context, R.string.hp_cert_no_lock_msg, Toast.LENGTH_SHORT).show() }
    }

    LaunchedEffect(Unit) {
        entries = withContext(Dispatchers.IO) { store.entries() }
        // 没有锁屏时证件只有应用级加密保护：进入页面即提醒，但不阻断任何功能。
        if (!isDeviceSecure(context)) noLockHint = true
    }

    // 后台超过 1 分钟回来需要重新验证；短暂离开（如相册选图）不打断流程。
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (entries.isNotEmpty()) backgroundAt = SystemClock.elapsedRealtime()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        if (backgroundAt > 0L && SystemClock.elapsedRealtime() - backgroundAt > 60_000L &&
            entries.isNotEmpty()
        ) {
            unlocked = false
        }
        backgroundAt = 0L
    }

    fun effectiveLayout(): Int =
        if (kind.sideBySide) IdCardComposer.LAYOUT_HORIZONTAL else layout

    fun generatePreview() {
        val fUri = frontUri
        val fScan = scanFront
        val bUri = backUri
        val bScan = scanBack
        if (fScan == null && fUri == null) return
        if (kind.twoSides && bScan == null && bUri == null) return
        scope.launch {
            val out = withContext(Dispatchers.IO) {
                val fb = fScan ?: (fUri?.let { decodeBitmap(context, it) })
                val bb = if (kind.twoSides) (bScan ?: (bUri?.let { decodeBitmap(context, it) })) else null
                if (fb == null) {
                    bb?.takeIf { it !== bScan }?.recycle()
                    Triple<Bitmap?, Bitmap?, Bitmap?>(null, null, null)
                } else {
                    val fr = rectifyFor(kind, fb, CardOrientation.SIDE_FRONT)
                    val br = bb?.let { rectifyFor(kind, it, CardOrientation.SIDE_BACK) }
                    if (fr !== fb && fb !== fScan) fb.recycle()
                    if (br != null && br !== bb && bb !== bScan) bb.recycle()
                    val sheet = IdCardComposer.compose(
                        fr, br, effectiveLayout(), IdCardComposer.DPI_PRINT, border,
                        kind.widthMm, kind.heightMm, kind.cornerMm,
                    )
                    Triple(sheet, fr, br)
                }
            }
            preview?.recycle()
            preview = out.first
            readyFront?.takeIf { it !== out.second }?.recycle()
            readyBack?.takeIf { it !== out.third }?.recycle()
            readyFront = out.second
            readyBack = out.third
        }
    }

    val frontPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            frontUri = uri
            frontName = uri.lastPathSegment
            preview = null
            if (kind.twoSides && scanBack == null && backUri == null) {
                // 相册选完正面后同样直接进入第二面取景
                cameraFront = false
            } else {
                generatePreview()
            }
        }
    }
    val backPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            backUri = uri
            backName = uri.lastPathSegment
            preview = null
            generatePreview()
        }
    }

    fun print() {
        val p = preview ?: return
        scope.launch {
            val path = withContext(Dispatchers.IO) {
                val f = File(context.cacheDir, "certscan.jpg")
                if (BitmapUtil.saveJpeg(p, f, 95)) f.absolutePath else null
            } ?: return@launch
            navigator.push(Route.PrintSetup(files = listOf(PrintFile("IMAGE", path, ""))))
        }
    }

    fun saveLocal() {
        val p = preview ?: return
        val saveFront = readyFront ?: scanFront
        val saveBack = readyBack ?: scanBack
        scope.launch {
            val saved = withContext(Dispatchers.IO) { store.save(kind, saveFront, saveBack, p) }
            Toast.makeText(
                context,
                context.getString(
                    if (saved != null) R.string.hp_cert_saved_ok else R.string.hp_scan_export_failed
                ),
                Toast.LENGTH_SHORT,
            ).show()
            if (saved != null) refreshEntries()
        }
    }

    fun exportPdf() {
        val p = preview ?: return
        scope.launch {
            val path = withContext(Dispatchers.IO) {
                Exporter.savePdfToDownloads(context, listOf(p), "cert")
            }
            Toast.makeText(
                context,
                if (path != null) context.getString(R.string.hp_scan_export_ok, path)
                else context.getString(R.string.hp_scan_export_failed),
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    fun openSaved(entry: CertEntry) {
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                Triple(store.loadFront(entry), store.loadBack(entry), store.loadA4(entry))
            }
            if (loaded.first == null && loaded.second == null && loaded.third == null) {
                Toast.makeText(context, context.getString(R.string.hp_scan_failed), Toast.LENGTH_SHORT).show()
                return@launch
            }
            scanFront?.takeIf { it !== loaded.first }?.recycle()
            scanBack?.takeIf { it !== loaded.second }?.recycle()
            readyFront?.takeIf { it !== loaded.first }?.recycle()
            readyBack?.takeIf { it !== loaded.second }?.recycle()
            scanFront = loaded.first
            scanBack = loaded.second
            readyFront = loaded.first
            readyBack = loaded.second
            frontUri = null
            backUri = null
            frontName = if (loaded.first != null) context.getString(R.string.hp_scan_saved) else null
            backName = if (loaded.second != null) context.getString(R.string.hp_scan_saved) else null
            kindName = entry.kind.name
            preview?.recycle()
            preview = loaded.third
            if (loaded.third == null) generatePreview()
        }
    }

    fun startPrinterScan() {
        val printer = PrinterRepositoryImpl.getInstance().default()
        if (printer == null) {
            Toast.makeText(context, context.getString(R.string.hp_no_printer), Toast.LENGTH_SHORT).show()
            return
        }
        scanStage = if (kind.twoSides && scanFront != null) 2 else 1
    }

    fun startCameraScan() {
        cameraFront = if (kind.twoSides) {
            if (scanFront == null) true else if (scanBack == null) false else true
        } else {
            true
        }
    }

    fun applyAdjusted(bmp: Bitmap, front: Boolean) {
        val old = if (front) scanFront else scanBack
        if (front) {
            scanFront = bmp
            frontName = context.getString(R.string.hp_scan_saved)
        } else {
            scanBack = bmp
            backName = context.getString(R.string.hp_scan_saved)
        }
        if (old != null && old !== bmp) old.recycle()
        preview = null
        val ready = scanFront != null && (!kind.twoSides || scanBack != null)
        if (ready) {
            generatePreview()
        } else if (front && kind.twoSides) {
            // 第一面确认后直接进入第二面取景，不再插入中间确认页
            if (adjustFromPrinter) scanStage = 2 else cameraFront = false
        }
    }

    fun scanSide(front: Boolean) {
        val printer = PrinterRepositoryImpl.getInstance().default() ?: return
        scanBusy = true
        scope.launch {
            val settings = ScanSettingsStore.loadFor(printer.caps.scan)
            val bytes = withContext(Dispatchers.IO) { PrinterScan.scan(printer.ip, settings) }
            val raw = bytes?.let { decodeBitmapBytes(it) }
            val bmp = raw?.let { withContext(Dispatchers.IO) { autoCropIdCard(it) } }
            scanBusy = false
            if (bmp == null) {
                Toast.makeText(context, context.getString(R.string.hp_scan_failed), Toast.LENGTH_SHORT).show()
                scanStage = 0
            } else {
                scanStage = 0
                adjustFromPrinter = true
                adjustFront = front
                adjustSource = bmp
            }
        }
    }

    val onBack = { navigator.pop() }
    val onPickFront = { frontPicker.launch("image/*") }
    val onPickBack = { backPicker.launch("image/*") }
    val onPickLayout: (Int) -> Unit = { picked ->
        layout = picked
        if (preview != null) generatePreview()
    }
    val readyCount =
        (if (scanFront != null || frontUri != null) 1 else 0) +
            (if (scanBack != null || backUri != null) 1 else 0)
    val scanSummary = when {
        !kind.twoSides && readyCount >= 1 -> stringResource(R.string.hp_id_card_scan_ready)
        readyCount == 1 -> stringResource(R.string.hp_id_card_scan_need_back)
        readyCount == 2 -> stringResource(R.string.hp_id_card_scan_ready)
        else -> stringResource(R.string.hp_id_card_scan_entry_desc)
    }
    val onBorderChange: (Boolean) -> Unit = { checked ->
        border = checked
        if (preview != null) generatePreview()
    }
    val onPickKind: (CardKind) -> Unit = { picked ->
        if (picked != kind) {
            kindName = picked.name
            preview?.recycle()
            preview = null
            if (scanFront != null || frontUri != null) generatePreview()
        }
    }
    val onOpenHistory = {
        // 本次已验证过就直接进；否则先做一次系统身份验证，取消/失败留在本页。
        if (unlocked) openHistory() else requestUnlock { openHistory() }
    }

    // 历史页点击条目后回传 id：载入该证件（历史页自身已 pop）。
    LaunchedEffect(Unit) {
        while (true) {
            val id = navigator.observeResult<String>(CERT_HISTORY_RESULT_KEY).first()
            navigator.clearResult(CERT_HISTORY_RESULT_KEY)
            store.find(id)?.let { openSaved(it) }
        }
    }

    // 从历史页返回（含系统返回手势）时刷新已保存数量，与删除/重命名保持同步。
    val routeOnTop = navigator.backStack.lastOrNull()
    LaunchedEffect(routeOnTop) {
        if (routeOnTop == Route.CertScan) {
            entries = withContext(Dispatchers.IO) { store.entries() }
        }
    }

    when (LocalUiMode.current) {
        UiMode.Miuix -> CertScanMiuix(
            kind = kind,
            frontName = frontName,
            backName = backName,
            preview = preview,
            layout = layout,
            border = border,
            scanSummary = scanSummary,
            historyCount = entries.size,
            onPickKind = onPickKind,
            onGenerate = ::generatePreview,
            onPrint = ::print,
            onSaveDoc = ::saveLocal,
            onExportPdf = ::exportPdf,
            onPickLayout = onPickLayout,
            onBorderChange = onBorderChange,
            onPickFront = onPickFront,
            onPickBack = onPickBack,
            onScan = { showScanSource = true },
            onOpenHistory = onOpenHistory,
            onBack = onBack,
        )

        UiMode.Material -> CertScanMaterial(
            kind = kind,
            frontName = frontName,
            backName = backName,
            preview = preview,
            layout = layout,
            border = border,
            scanSummary = scanSummary,
            historyCount = entries.size,
            onPickKind = onPickKind,
            onGenerate = ::generatePreview,
            onPrint = ::print,
            onSaveDoc = ::saveLocal,
            onExportPdf = ::exportPdf,
            onPickLayout = onPickLayout,
            onBorderChange = onBorderChange,
            onPickFront = onPickFront,
            onPickBack = onPickBack,
            onScan = { showScanSource = true },
            onOpenHistory = onOpenHistory,
            onBack = onBack,
        )
    }

    if (scanStage != 0 || scanBusy) {
        val scanningFront = !scanBusy && scanStage == 1
        val step2Res = if (scanningFront) {
            R.string.hp_id_card_scan_step2_front
        } else {
            R.string.hp_id_card_scan_step2_back
        }
        val steps = when {
            scanBusy -> listOf(stringResource(R.string.hp_scanning))
            else -> listOf(
                stringResource(R.string.hp_id_card_scan_step1),
                stringResource(step2Res),
                stringResource(R.string.hp_id_card_scan_step3),
                stringResource(R.string.hp_id_card_scan_step4),
            )
        }
        val progress = stringResource(R.string.hp_id_card_scanned_count, if (scanningFront) 0 else 1)
        val guideText = (listOf(progress) + steps).joinToString("\n\n")
        when (LocalUiMode.current) {
            UiMode.Miuix -> GlassDialogHost(
                show = true,
                title = stringResource(R.string.hp_id_card_scan),
                onDismissRequest = {
                    if (!scanBusy) {
                        haptic()
                        scanStage = 0
                    }
                },
                content = {
                    // 在弹窗内容作用域内读取扫描状态，保证引导文案与按钮实时刷新
                    val busyNow = scanBusy
                    val frontNow = !busyNow && scanStage == 1
                    val stepsNow = when {
                        busyNow -> listOf(stringResource(R.string.hp_scanning))
                        else -> listOf(
                            stringResource(R.string.hp_id_card_scan_step1),
                            stringResource(
                                if (frontNow) R.string.hp_id_card_scan_step2_front
                                else R.string.hp_id_card_scan_step2_back
                            ),
                            stringResource(R.string.hp_id_card_scan_step3),
                            stringResource(R.string.hp_id_card_scan_step4),
                        )
                    }
                    val progressNow = stringResource(
                        R.string.hp_id_card_scanned_count,
                        if (frontNow) 0 else 1,
                    )
                    val guideNow = (listOf(progressNow) + stepsNow).joinToString("\n\n")
                    MiuixText(
                        text = guideNow,
                        modifier = Modifier.glassMotionNode(key = "dialog_guide", pressEffect = true),
                    )
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(top = 12.dp),
                    ) {
                        GlassDialogActionButton(
                            text = stringResource(R.string.hp_cancel),
                            onClick = { scanStage = 0 },
                            enabled = !busyNow,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(20.dp))
                        GlassDialogActionButton(
                            text = stringResource(R.string.hp_id_card_scan_start),
                            onClick = { scanSide(frontNow) },
                            enabled = !busyNow,
                            modifier = Modifier.weight(1f),
                            role = GlassDialogButtonRole.Primary,
                        )
                    }
                },
            )

            UiMode.Material -> ExpressiveDialog(
                onDismissRequest = {
                    if (!scanBusy) {
                        haptic()
                        scanStage = 0
                    }
                },
                title = { Text(stringResource(R.string.hp_id_card_scan)) },
                text = { Text(guideText) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            haptic()
                            scanSide(scanningFront)
                        },
                        enabled = !scanBusy,
                    ) {
                        Text(stringResource(R.string.hp_id_card_scan_start))
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            haptic()
                            scanStage = 0
                        },
                        enabled = !scanBusy,
                    ) {
                        Text(stringResource(R.string.hp_cancel))
                    }
                },
            )
        }
    }

    if (showScanSource) {
        when (LocalUiMode.current) {
            UiMode.Miuix -> GlassDialogHost(
                show = true,
                title = stringResource(R.string.hp_scan_source_title),
                onDismissRequest = {
                    haptic()
                    showScanSource = false
                },
                content = {
                    MiuixText(
                        text = stringResource(R.string.hp_scan_source_hint),
                        modifier = Modifier.glassMotionNode(key = "dialog_hint", pressEffect = true),
                    )
                    GlassDialogActionButton(
                        text = stringResource(R.string.hp_scan_source_printer),
                        onClick = {
                            showScanSource = false
                            startPrinterScan()
                        },
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                        role = GlassDialogButtonRole.Primary,
                    )
                    GlassDialogActionButton(
                        text = stringResource(R.string.hp_scan_source_camera),
                        onClick = {
                            showScanSource = false
                            startCameraScan()
                        },
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        role = GlassDialogButtonRole.Primary,
                    )
                },
            )

            UiMode.Material -> ExpressiveDialog(
                onDismissRequest = {
                    haptic()
                    showScanSource = false
                },
                title = { Text(stringResource(R.string.hp_scan_source_title)) },
                text = { Text(stringResource(R.string.hp_scan_source_hint)) },
                confirmButton = {
                    TextButton(onClick = {
                        haptic()
                        showScanSource = false
                        startCameraScan()
                    }) {
                        Text(stringResource(R.string.hp_scan_source_camera))
                    }
                },
                dismissButton = {
                    TextButton(onClick = {
                        haptic()
                        showScanSource = false
                        startPrinterScan()
                    }) {
                        Text(stringResource(R.string.hp_scan_source_printer))
                    }
                },
            )
        }
    }

    if (noLockHint) {
        when (LocalUiMode.current) {
            UiMode.Miuix -> GlassDialogHost(
                show = true,
                title = stringResource(R.string.hp_cert_no_lock_title),
                onDismissRequest = { noLockHint = false },
                content = {
                    MiuixText(
                        text = stringResource(R.string.hp_cert_no_lock_msg),
                        modifier = Modifier.glassMotionNode(key = "dialog_hint", pressEffect = true),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        GlassDialogActionButton(
                            text = stringResource(R.string.hp_ok),
                            onClick = { noLockHint = false },
                            modifier = Modifier.weight(1f),
                        )
                        GlassDialogActionButton(
                            text = stringResource(R.string.hp_cert_no_lock_action),
                            onClick = {
                                noLockHint = false
                                openSecuritySettings()
                            },
                            modifier = Modifier.weight(1f),
                            role = GlassDialogButtonRole.Primary,
                        )
                    }
                },
            )

            UiMode.Material -> ExpressiveDialog(
                onDismissRequest = { noLockHint = false },
                title = { Text(stringResource(R.string.hp_cert_no_lock_title)) },
                text = { Text(stringResource(R.string.hp_cert_no_lock_msg)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            noLockHint = false
                            openSecuritySettings()
                        },
                    ) {
                        Text(stringResource(R.string.hp_cert_no_lock_action))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { noLockHint = false }) {
                        Text(stringResource(R.string.hp_ok))
                    }
                },
            )
        }
    }

    val captureFront = cameraFront
    if (captureFront != null) {
        CardCameraCapture(
            title = stringResource(
                if (captureFront) R.string.hp_id_card_shot_front_title
                else R.string.hp_id_card_shot_back_title,
            ),
            onCancel = { cameraFront = null },
            onCaptured = { bmp ->
                cameraFront = null
                adjustFromPrinter = false
                adjustFront = captureFront
                adjustSource = bmp
            },
        )
    }

    val adjusting = adjustSource
    if (adjusting != null) {
        CardAdjustDialog(
            title = stringResource(
                if (adjustFront) R.string.hp_id_card_side_front else R.string.hp_id_card_side_back,
            ),
            source = adjusting,
            onCancel = {
                adjustSource = null
                if (adjustFromPrinter) scanStage = if (adjustFront) 1 else 2
                if (adjusting !== scanFront && adjusting !== scanBack) adjusting.recycle()
            },
            onConfirm = { out ->
                adjustSource = null
                if (adjusting !== scanFront && adjusting !== scanBack) adjusting.recycle()
                applyAdjusted(out, adjustFront)
            },
        )
    }
}

@Composable
private fun CertScanMiuix(
    kind: CardKind,
    frontName: String?,
    backName: String?,
    preview: Bitmap?,
    layout: Int,
    border: Boolean,
    scanSummary: String,
    historyCount: Int,
    onPickKind: (CardKind) -> Unit,
    onGenerate: () -> Unit,
    onPrint: () -> Unit,
    onSaveDoc: () -> Unit,
    onExportPdf: () -> Unit,
    onPickLayout: (Int) -> Unit,
    onBorderChange: (Boolean) -> Unit,
    onPickFront: () -> Unit,
    onPickBack: () -> Unit,
    onScan: () -> Unit,
    onOpenHistory: () -> Unit,
    onBack: () -> Unit,
) {
    val enableBlur = LocalEnableBlur.current
    val backdrop = rememberBlurBackdrop(enableBlur)
    val scrollBehavior = rememberPageScrollBehavior()
    val kindItems = CardKind.all.map { stringResource(it.labelRes) }
    val kindIndex = CardKind.all.indexOf(kind)

    Scaffold(
        topBar = {
            GlassPageTopAppBar(
                title = stringResource(R.string.hp_cert_scan_title),
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    GlassPageIconButton(onClick = onBack) {
                        Icon(MiuixIcons.Symbol.Back.toImageVector(), null, tint = MiuixTheme.colorScheme.onBackground)
                    }
                },
            )
        },
        popupHost = { },
        contentWindowInsets = WindowInsets.systemBars.add(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        Box(modifier = if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .scrollEndVibration()
                    .overScrollVertical()
                    .pageNestedScroll(scrollBehavior)
                    .verticalScroll(rememberScrollState())
                    .padding(innerPadding)
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Card(modifier = Modifier.padding(top = 12.dp).fillMaxWidth()) {
                    OverlayDropdownPreference(
                        title = stringResource(R.string.hp_cert_kind),
                        summary = stringResource(kind.labelRes),
                        items = kindItems,
                        selectedIndex = kindIndex,
                        startAction = {
                            Icon(
                                Icons.Rounded.Badge,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 6.dp),
                                tint = MiuixTheme.colorScheme.onBackground,
                            )
                        },
                        onSelectedIndexChange = { index -> onPickKind(CardKind.all[index]) },
                    )
                }

                Card(modifier = Modifier.fillMaxWidth()) {
                    ArrowPreference(
                        title = stringResource(R.string.hp_id_card_pick_front),
                        summary = frontName ?: stringResource(R.string.hp_id_card_front),
                        startAction = {
                            Icon(
                                Icons.Rounded.Image,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 12.dp),
                                tint = MiuixTheme.colorScheme.onBackground,
                            )
                        },
                        onClick = onPickFront,
                    )
                    if (kind.twoSides) {
                        ArrowPreference(
                            title = stringResource(R.string.hp_id_card_pick_back),
                            summary = backName ?: stringResource(R.string.hp_id_card_back),
                            startAction = {
                                Icon(
                                    Icons.Rounded.Image,
                                    contentDescription = null,
                                    modifier = Modifier.padding(end = 12.dp),
                                    tint = MiuixTheme.colorScheme.onBackground,
                                )
                            },
                            onClick = onPickBack,
                        )
                    }
                    ArrowPreference(
                        title = stringResource(R.string.hp_id_card_scan_entry),
                        summary = scanSummary,
                        startAction = {
                            Icon(
                                Icons.Rounded.Print,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 12.dp),
                                tint = MiuixTheme.colorScheme.onBackground,
                            )
                        },
                        onClick = onScan,
                    )
                }

                Card(modifier = Modifier.fillMaxWidth()) {
                    ArrowPreference(
                        title = stringResource(R.string.hp_generate_preview),
                        startAction = {
                            Icon(
                                Icons.Rounded.AccountBox,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 12.dp),
                                tint = MiuixTheme.colorScheme.onBackground,
                            )
                        },
                        enabled = frontName != null && (!kind.twoSides || backName != null),
                        onClick = onGenerate,
                    )
                    if (!kind.sideBySide) {
                        OverlayDropdownPreference(
                            title = stringResource(R.string.hp_id_card_layout),
                            summary = stringResource(
                                if (layout == IdCardComposer.LAYOUT_HORIZONTAL) R.string.hp_id_card_layout_horizontal
                                else R.string.hp_id_card_layout_vertical
                            ),
                            items = listOf(
                                stringResource(R.string.hp_id_card_layout_vertical),
                                stringResource(R.string.hp_id_card_layout_horizontal),
                            ),
                            selectedIndex = if (layout == IdCardComposer.LAYOUT_HORIZONTAL) 1 else 0,
                            startAction = {
                                Icon(
                                    Icons.Rounded.Folder,
                                    contentDescription = null,
                                    modifier = Modifier.padding(end = 6.dp),
                                    tint = MiuixTheme.colorScheme.onBackground,
                                )
                            },
                            onSelectedIndexChange = { index ->
                                onPickLayout(
                                    if (index == 1) IdCardComposer.LAYOUT_HORIZONTAL
                                    else IdCardComposer.LAYOUT_VERTICAL,
                                )
                            },
                        )
                    }
                    SwitchPreference(
                        title = stringResource(R.string.hp_id_card_border),
                        checked = border,
                        onCheckedChange = onBorderChange,
                    )
                }

                preview?.let { bmp ->
                    Card(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxWidth().aspectRatio(210f / 297f).padding(6.dp),
                        )
                    }
                }

                Card(modifier = Modifier.fillMaxWidth()) {
                    ArrowPreference(
                        title = stringResource(R.string.hp_scan_export_print),
                        startAction = {
                            Icon(
                                Icons.Rounded.Print,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 12.dp),
                                tint = MiuixTheme.colorScheme.onBackground,
                            )
                        },
                        enabled = preview != null,
                        onClick = onPrint,
                    )
                    ArrowPreference(
                        title = stringResource(R.string.hp_cert_save),
                        startAction = {
                            Icon(
                                Icons.Rounded.Lock,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 12.dp),
                                tint = MiuixTheme.colorScheme.onBackground,
                            )
                        },
                        enabled = preview != null,
                        onClick = onSaveDoc,
                    )
                    ArrowPreference(
                        title = stringResource(R.string.hp_id_card_export_pdf),
                        startAction = {
                            Icon(
                                Icons.Rounded.Image,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 12.dp),
                                tint = MiuixTheme.colorScheme.onBackground,
                            )
                        },
                        enabled = preview != null,
                        onClick = onExportPdf,
                    )
                }

                if (historyCount > 0) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        ArrowPreference(
                            title = stringResource(R.string.hp_cert_history),
                            summary = stringResource(R.string.hp_cert_history_hint, historyCount),
                            startAction = {
                                Icon(
                                    Icons.Rounded.Folder,
                                    contentDescription = null,
                                    modifier = Modifier.padding(end = 12.dp),
                                    tint = MiuixTheme.colorScheme.onBackground,
                                )
                            },
                            onClick = onOpenHistory,
                        )
                    }
                }

                Spacer(
                    Modifier.height(
                        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() +
                            WindowInsets.captionBar.asPaddingValues().calculateBottomPadding(),
                    ),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CertScanMaterial(
    kind: CardKind,
    frontName: String?,
    backName: String?,
    preview: Bitmap?,
    layout: Int,
    border: Boolean,
    scanSummary: String,
    historyCount: Int,
    onPickKind: (CardKind) -> Unit,
    onGenerate: () -> Unit,
    onPrint: () -> Unit,
    onSaveDoc: () -> Unit,
    onExportPdf: () -> Unit,
    onPickLayout: (Int) -> Unit,
    onBorderChange: (Boolean) -> Unit,
    onPickFront: () -> Unit,
    onPickBack: () -> Unit,
    onScan: () -> Unit,
    onOpenHistory: () -> Unit,
    onBack: () -> Unit,
) {
    val scrollBehavior = rememberPageScrollBehavior()
    val backdrop = rememberLayerBackdrop()
    ExpressiveScaffold(
        topBar = {
            GlassPageTopAppBar(
                title = stringResource(R.string.hp_cert_scan_title),
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                compact = true,
                navigationIcon = {
                    GlassPageIconButton(onClick = onBack) {
                        Icon(MiuixIcons.Symbol.Back.toImageVector(), null, tint = MiuixTheme.colorScheme.onBackground)
                    }
                },
            )
        },
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .layerBackdrop(backdrop)
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            SegmentedColumn(modifier = Modifier.fillMaxWidth()) {
                item {
                    SegmentedDropdownItem(
                        icon = Icons.Rounded.Badge,
                        title = stringResource(R.string.hp_cert_kind),
                        summary = stringResource(kind.labelRes),
                        items = CardKind.all.map { stringResource(it.labelRes) },
                        selectedIndex = CardKind.all.indexOf(kind),
                        onItemSelected = { index -> onPickKind(CardKind.all[index]) },
                    )
                }
                item {
                    SegmentedListItem(
                        onClick = onPickFront,
                        headlineContent = { Text(stringResource(R.string.hp_id_card_pick_front)) },
                        supportingContent = { Text(frontName ?: stringResource(R.string.hp_id_card_front)) },
                        leadingContent = { Icon(Icons.Rounded.Image, null) },
                    )
                }
                if (kind.twoSides) {
                    item {
                        SegmentedListItem(
                            onClick = onPickBack,
                            headlineContent = { Text(stringResource(R.string.hp_id_card_pick_back)) },
                            supportingContent = { Text(backName ?: stringResource(R.string.hp_id_card_back)) },
                            leadingContent = { Icon(Icons.Rounded.Image, null) },
                        )
                    }
                }
                item {
                    SegmentedListItem(
                        onClick = onScan,
                        headlineContent = { Text(stringResource(R.string.hp_id_card_scan_entry)) },
                        supportingContent = { Text(scanSummary) },
                        leadingContent = { Icon(Icons.Rounded.Print, null) },
                    )
                }
            }

            Button(
                onClick = onGenerate,
                enabled = frontName != null && (!kind.twoSides || backName != null),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.hp_generate_preview))
            }

            SegmentedColumn(modifier = Modifier.fillMaxWidth()) {
                if (!kind.sideBySide) {
                    item {
                        SegmentedDropdownItem(
                            icon = Icons.Rounded.Folder,
                            title = stringResource(R.string.hp_id_card_layout),
                            summary = stringResource(
                                if (layout == IdCardComposer.LAYOUT_HORIZONTAL) R.string.hp_id_card_layout_horizontal
                                else R.string.hp_id_card_layout_vertical
                            ),
                            items = listOf(
                                stringResource(R.string.hp_id_card_layout_vertical),
                                stringResource(R.string.hp_id_card_layout_horizontal),
                            ),
                            selectedIndex = if (layout == IdCardComposer.LAYOUT_HORIZONTAL) 1 else 0,
                            onItemSelected = { index ->
                                onPickLayout(
                                    if (index == 1) IdCardComposer.LAYOUT_HORIZONTAL
                                    else IdCardComposer.LAYOUT_VERTICAL,
                                )
                            },
                        )
                    }
                }
                item {
                    SegmentedSwitchItem(
                        title = stringResource(R.string.hp_id_card_border),
                        checked = border,
                        onCheckedChange = onBorderChange,
                    )
                }
            }

            preview?.let { bmp ->
                SegmentedColumn(modifier = Modifier.fillMaxWidth()) {
                    item {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxWidth().aspectRatio(210f / 297f).padding(8.dp),
                        )
                    }
                }
            }

            SegmentedColumn(modifier = Modifier.fillMaxWidth()) {
                item {
                    SegmentedListItem(
                        onClick = onPrint,
                        enabled = preview != null,
                        headlineContent = { Text(stringResource(R.string.hp_scan_export_print)) },
                        leadingContent = { Icon(Icons.Rounded.Print, null) },
                    )
                }
                item {
                    SegmentedListItem(
                        onClick = onSaveDoc,
                        enabled = preview != null,
                        headlineContent = { Text(stringResource(R.string.hp_cert_save)) },
                        leadingContent = { Icon(Icons.Rounded.Lock, null) },
                    )
                }
                item {
                    SegmentedListItem(
                        onClick = onExportPdf,
                        enabled = preview != null,
                        headlineContent = { Text(stringResource(R.string.hp_id_card_export_pdf)) },
                        leadingContent = { Icon(Icons.Rounded.Image, null) },
                    )
                }
            }

            if (historyCount > 0) {
                SegmentedColumn(modifier = Modifier.fillMaxWidth()) {
                    item {
                        SegmentedListItem(
                            onClick = onOpenHistory,
                            headlineContent = { Text(stringResource(R.string.hp_cert_history)) },
                            supportingContent = {
                                Text(stringResource(R.string.hp_cert_history_hint, historyCount))
                            },
                            leadingContent = { Icon(Icons.Rounded.Folder, null) },
                        )
                    }
                }
            }

            Spacer(
                Modifier.height(
                    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() +
                        WindowInsets.captionBar.asPaddingValues().calculateBottomPadding(),
                ),
            )
        }
    }
}

private fun decodeBitmap(context: android.content.Context, uri: Uri): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    var w = bounds.outWidth
    var h = bounds.outHeight
    while (w > 0 && h > 0 && w / 2 >= 2048 && h / 2 >= 2048) {
        w /= 2; h /= 2; sample *= 2
    }
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
}.getOrNull()

private fun decodeBitmapBytes(bytes: ByteArray): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    var w = bounds.outWidth
    var h = bounds.outHeight
    while (w > 0 && h > 0 && w / 2 >= 4096 && h / 2 >= 4096) {
        w /= 2; h /= 2; sample *= 2
    }
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
}.getOrNull()

/** 扫描稿台整页图 → 自动定位证件并裁出；检测不到时保留原图，绝不破坏扫描结果。 */
private fun autoCropIdCard(src: Bitmap): Bitmap {
    val corners = DocumentRectify.detectCorners(src) ?: return src
    val rectified = DocumentRectify.rectify(src, corners, maxDim = 2400)
    if (rectified.width < 64 || rectified.height < 64) {
        if (rectified !== src) rectified.recycle()
        return src
    }
    return rectified
}

/** 按证件类型做矫正：身份证走完整卡片管线，其余证件做文档拉正 + 按尺寸倒圆角。 */
private fun rectifyFor(kind: CardKind, src: Bitmap, side: Int): Bitmap {
    if (kind == CardKind.ID_CARD) return rectifyCard(src, side)
    val cropped = autoCropIdCard(src)
    if (kind.cornerMm <= 0f) return cropped
    val rounded = NativeScanEngine.cardCorner(
        cropped,
        kind.cornerMm.toDouble(),
        maxOf(kind.widthMm, kind.heightMm).toDouble(),
    )
    return if (rounded != null && rounded !== cropped) {
        if (cropped !== src) cropped.recycle()
        rounded
    } else {
        cropped
    }
}

/** ScanLite 证件矫正管线：四角检测 → 横向归一 → 透视拉正 → 去背景暗边 → 按文字方向转正。 */
private fun rectifyCard(src: Bitmap, side: Int): Bitmap {
    return try {
        val detected = detectCardQuad(src) ?: return src
        var quad = CardOrientation.landscape(insetEdges(detected, CardTrimmer.Insets(0.002f, 0.002f, 0.002f, 0.002f)))
        val w = IdCardComposer.CARD_PX_W
        val h = IdCardComposer.cardPxH(w)
        var out = Perspective.warpTo(src, quad, w, h)
        if (out === src) return src
        var pass = 0
        while (pass < 2) {
            val ins = CardTrimmer.measure(out)
            if (!ins.any) break
            val next = insetEdges(quad, ins)
            val warped = Perspective.warpTo(src, next, w, h)
            if (warped === src) break
            out.recycle()
            out = warped
            quad = next
            pass++
        }
        val fixed = CardOrientation.orient(out, side)
        if (fixed !== out) out.recycle()
        val rounded = NativeScanEngine.cardCorner(fixed, ID_CARD_CORNER_MM, ID_CARD_WIDTH_MM)
        if (rounded != null && rounded !== fixed) {
            fixed.recycle()
            rounded
        } else {
            fixed
        }
    } catch (_: Throwable) {
        src
    }
}

/** 证件四角检测：原生扫描模型优先，不可用或未检出时回退现有 [CardDetector]。 */
private fun detectCardQuad(src: Bitmap): Quad? {
    NativeScanEngine.detectBitmap(src)?.let { c ->
        return Quad(c[0], c[1], c[2], c[3])
    }
    return CardDetector.detect(src)
}

private const val ID_CARD_CORNER_MM = 3.18
private const val ID_CARD_WIDTH_MM = 85.6

/** 按四条边各自的收缩比例内缩四边形（双线性插值，保持透视关系） */
private fun insetEdges(q: Quad, i: CardTrimmer.Insets): Quad {
    fun lerp(a: PointF, b: PointF, t: Float) =
        PointF(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)

    fun bil(u: Float, v: Float): PointF {
        val top = lerp(q.tl, q.tr, u)
        val bottom = lerp(q.bl, q.br, u)
        return lerp(top, bottom, v)
    }
    val l = i.left.coerceIn(0f, 0.2f)
    val r = 1f - i.right.coerceIn(0f, 0.2f)
    val t = i.top.coerceIn(0f, 0.2f)
    val b = 1f - i.bottom.coerceIn(0f, 0.2f)
    return Quad(bil(l, t), bil(r, t), bil(r, b), bil(l, b))
}
