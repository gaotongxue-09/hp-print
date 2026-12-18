package com.hpprint.app.ui.screen.print

import android.widget.Toast
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.rounded.Article
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContactPage
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hpprint.app.R
import com.hpprint.app.data.model.hp.PrintJob
import com.hpprint.app.data.model.hp.PrintJobStatus
import com.hpprint.app.data.papertemplate.model.PaperType
import com.hpprint.app.ui.LocalUiMode
import com.hpprint.app.ui.UiMode
import com.hpprint.app.ui.component.dialog.RenameDialog
import com.hpprint.app.ui.component.icon
import com.hpprint.app.ui.component.glass.GlassPageTopAppBar
import com.hpprint.app.ui.component.material.ExpressiveScaffold
import com.hpprint.app.ui.component.material.SegmentedColumn
import com.hpprint.app.ui.component.material.SegmentedListItem
import com.hpprint.app.ui.component.material.expressiveTopAppBarColors
import com.hpprint.app.ui.component.statustag.StatusTag
import com.hpprint.app.ui.hp.describeFile
import com.hpprint.app.ui.hp.HP_PRINT_DOC_MIME_TYPES
import com.hpprint.app.ui.hp.HP_PRINT_INVOICE_MIME_TYPES
import com.hpprint.app.ui.hp.formatTimestamp
import com.hpprint.app.ui.hp.jobStatusColors
import com.hpprint.app.ui.theme.isInDarkTheme
import com.hpprint.app.ui.hp.jobStatusLabel
import com.hpprint.app.ui.navigation3.Navigator
import com.hpprint.app.ui.navigation3.PrintFile
import com.hpprint.app.ui.navigation3.Route
import com.hpprint.app.ui.viewmodel.PrintJobViewModel
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.utils.overScrollVertical
import com.hpprint.app.ui.util.scrollEndVibration
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.ui.graphics.Color
import com.hpprint.app.ui.theme.LocalEnableBlur
import com.hpprint.app.ui.util.BlurredBar
import com.hpprint.app.ui.util.rememberBlurBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import com.hpprint.app.ui.component.glass.pageNestedScroll
import com.hpprint.app.ui.component.glass.rememberPageScrollBehavior

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrintPager(
    navigator: Navigator,
    bottomInnerPadding: Dp,
    isCurrentPage: Boolean = true,
) {
    val viewModel = viewModel<PrintJobViewModel>()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val docPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val files = uris.mapNotNull { uri ->
            val (kind, title) = describeFile(context, uri)
            kind?.let { PrintFile(it.name, uri.toString(), title) }
        }
        if (files.size < uris.size) {
            Toast.makeText(context, R.string.hp_print_unsupported_file, Toast.LENGTH_SHORT).show()
        }
        if (files.isNotEmpty()) {
            navigator.push(Route.PrintSetup(files = files))
        }
    }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            val files = uris.map { uri ->
                val (_, title) = describeFile(context, uri)
                PrintFile("IMAGE", uri.toString(), title, fromPhotoEntry = true)
            }
            navigator.push(Route.PrintSetup(files = files))
        }
    }
    val invoicePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val files = uris.mapNotNull { uri ->
            val (kind, title) = describeFile(context, uri)
            kind?.let { PrintFile(it.name, uri.toString(), title) }
        }
        if (files.size < uris.size) {
            Toast.makeText(context, R.string.hp_print_unsupported_file, Toast.LENGTH_SHORT).show()
        }
        if (files.isNotEmpty()) {
            navigator.push(Route.PrintSetup(files = files))
        }
    }

    var renameTarget by remember { mutableStateOf<PrintJob?>(null) }
    var showWebPrint by remember { mutableStateOf(false) }
    var showWebArticle by remember { mutableStateOf(false) }
    val actions = PrintActions(
        onPrintDocuments = {
            docPicker.launch(HP_PRINT_DOC_MIME_TYPES)
        },
        onPrintPhotos = { photoPicker.launch(arrayOf("image/*")) },
        onWebPrint = { showWebPrint = true },
        onInvoicePrint = { invoicePicker.launch(HP_PRINT_INVOICE_MIME_TYPES) },
        onWebArticlePrint = { showWebArticle = true },
        onOpenTemplateGallery = { navigator.push(Route.PaperTemplateGallery) },
        onOpenTemplate = { navigator.push(Route.PaperTemplate(it.key)) },
        onOpenResources = { navigator.push(Route.PrintResources) },
        onOpenResource = { navigator.push(Route.PrintResourceTool(it)) },
        onOpenHistory = { navigator.push(Route.PrintHistory) },
        onCancel = viewModel::cancel,
        onRemove = viewModel::remove,
        onRename = { renameTarget = it },
        onRetry = viewModel::retry,
    )

    renameTarget?.let { job ->
        RenameDialog(
            show = true,
            initial = job.title,
            onConfirm = { name ->
                viewModel.rename(job, name)
                renameTarget = null
            },
            onDismiss = { renameTarget = null },
        )
    }

    when (LocalUiMode.current) {
        UiMode.Miuix -> PrintMiuix(state, viewModel::printerName, actions, bottomInnerPadding)
        UiMode.Material -> PrintMaterial(state, viewModel::printerName, actions, bottomInnerPadding)
    }

    WebPrintDialog(show = showWebPrint, onDismissRequest = { showWebPrint = false })
    WebArticleDialog(show = showWebArticle, onDismissRequest = { showWebArticle = false })
}

private data class PrintActions(
    val onPrintDocuments: () -> Unit,
    val onPrintPhotos: () -> Unit,
    val onWebPrint: () -> Unit,
    val onInvoicePrint: () -> Unit,
    val onWebArticlePrint: () -> Unit,
    val onOpenTemplateGallery: () -> Unit,
    val onOpenTemplate: (PaperType) -> Unit,
    val onOpenResources: () -> Unit,
    val onOpenResource: (String) -> Unit,
    val onOpenHistory: () -> Unit,
    val onCancel: (PrintJob) -> Unit,
    val onRemove: (PrintJob) -> Unit,
    val onRename: (PrintJob) -> Unit,
    val onRetry: (PrintJob) -> Unit,
)

@Composable
private fun PrintMiuix(
    state: com.hpprint.app.ui.viewmodel.PrintJobUiState,
    printerName: (String) -> String,
    actions: PrintActions,
    bottomInnerPadding: Dp,
) {
    val scrollBehavior = rememberPageScrollBehavior()
    val enableBlur = LocalEnableBlur.current
    val backdrop = rememberBlurBackdrop(enableBlur)
    Scaffold(
        topBar = {
            GlassPageTopAppBar(
                title = stringResource(R.string.hp_print_jobs),
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
            )
        },
        popupHost = { },
        contentWindowInsets = WindowInsets.systemBars.add(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        Box(modifier = if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .scrollEndVibration()
                    .overScrollVertical()
                    .pageNestedScroll(scrollBehavior)
                    .padding(horizontal = 12.dp),
                contentPadding = innerPadding,
                overscrollEffect = null,
            ) {
                item {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(top = 12.dp),
                    ) {
                        NewPrintCardMiuix(actions)
                        JobSectionMiuix(
                            title = stringResource(R.string.hp_active_jobs),
                            jobs = state.active,
                            printerName = printerName,
                            showCancel = true,
                            onAction = actions.onCancel,
                            onRetry = actions.onRetry,
                        )
                        Card(modifier = Modifier.fillMaxWidth()) {
                            ArrowPreference(
                                title = stringResource(R.string.hp_print_history),
                                onClick = actions.onOpenHistory,
                                startAction = {
                                    Icon(
                                        Icons.Rounded.History,
                                        stringResource(R.string.hp_print_history),
                                        modifier = Modifier.padding(end = 12.dp),
                                    )
                                },
                            )
                        }
                        if (state.active.isEmpty() && state.history.isEmpty()) {
                            Card {
                                BasicComponent(
                                    title = stringResource(R.string.hp_no_jobs),
                                    summary = stringResource(R.string.hp_new_print),
                                    startAction = {
                                        Icon(Icons.Rounded.Image, stringResource(R.string.hp_no_jobs), modifier = Modifier.padding(end = 12.dp))
                                    },
                                )
                            }
                        }
                        PrintResourceEntryCardMiuix(
                            onOpenGallery = actions.onOpenResources,
                            onOpenResource = actions.onOpenResource,
                        )
                        PrintTemplateCardMiuix(
                            onOpenGallery = actions.onOpenTemplateGallery,
                            onOpenTemplate = actions.onOpenTemplate,
                        )
                        Spacer(Modifier.height(bottomInnerPadding))
                    }
                }
            }
        }
    }
}

@Composable
private fun NewPrintCardMiuix(actions: PrintActions) {
    Card(modifier = Modifier.fillMaxWidth()) {
        ArrowPreference(
            title = stringResource(R.string.hp_print_documents),
            summary = stringResource(R.string.hp_documents_hint),
            startAction = { Icon(Icons.Filled.Description, stringResource(R.string.hp_print_documents), modifier = Modifier.padding(end = 12.dp)) },
            onClick = actions.onPrintDocuments,
        )
        ArrowPreference(
            title = stringResource(R.string.hp_print_photos),
            summary = stringResource(R.string.hp_photos_hint),
            startAction = { Icon(Icons.Rounded.Image, stringResource(R.string.hp_print_photos), modifier = Modifier.padding(end = 12.dp)) },
            onClick = actions.onPrintPhotos,
        )
        ArrowPreference(
            title = stringResource(R.string.hp_web_print),
            summary = stringResource(R.string.hp_web_print_hint),
            startAction = { Icon(Icons.Filled.Language, stringResource(R.string.hp_web_print), modifier = Modifier.padding(end = 12.dp)) },
            onClick = actions.onWebPrint,
        )
        ArrowPreference(
            title = stringResource(R.string.hp_invoice_print),
            summary = stringResource(R.string.hp_invoice_hint),
            startAction = { Icon(Icons.Rounded.ReceiptLong, stringResource(R.string.hp_invoice_print), modifier = Modifier.padding(end = 12.dp)) },
            onClick = actions.onInvoicePrint,
        )
        ArrowPreference(
            title = stringResource(R.string.hp_web_article_print),
            summary = stringResource(R.string.hp_web_article_hint),
            startAction = { Icon(Icons.Rounded.Article, stringResource(R.string.hp_web_article_print), modifier = Modifier.padding(end = 12.dp)) },
            onClick = actions.onWebArticlePrint,
        )
    }
}

@Composable
private fun JobSectionMiuix(
    title: String,
    jobs: List<PrintJob>,
    printerName: (String) -> String,
    showCancel: Boolean,
    onAction: (PrintJob) -> Unit,
    onRename: (PrintJob) -> Unit = {},
    onRetry: (PrintJob) -> Unit = {},
) {
    if (jobs.isEmpty()) return
    Card(modifier = Modifier.fillMaxWidth()) {
        jobs.forEach { job ->
            val (bg, fg) = jobStatusColors(job.status, isInDarkTheme())
            BasicComponent(
                title = job.title,
                summary = jobSummaryText(job, printerName(job.printerId)),
                startAction = {
                    Icon(
                        job.kind.icon(),
                        job.title,
                        modifier = Modifier.padding(end = 12.dp),
                        tint = MiuixTheme.colorScheme.onBackground,
                    )
                },
                endActions = {
                    if (job.status == PrintJobStatus.FAILED) {
                        RetryActionMiuix(onClick = { onRetry(job) })
                    }
                    StatusTag(label = jobStatusLabel(job.status), backgroundColor = bg, contentColor = fg)
                    if (!showCancel) {
                        top.yukonga.miuix.kmp.basic.IconButton(onClick = { onRename(job) }) {
                            top.yukonga.miuix.kmp.basic.Icon(
                                Icons.Rounded.Edit,
                                stringResource(R.string.hp_rename),
                                modifier = Modifier.size(20.dp),
                                tint = MiuixTheme.colorScheme.onBackground,
                            )
                        }
                    }
                    top.yukonga.miuix.kmp.basic.IconButton(onClick = { onAction(job) }) {
                        top.yukonga.miuix.kmp.basic.Icon(
                            if (showCancel) Icons.Rounded.Close else Icons.Rounded.Delete,
                            title,
                            modifier = Modifier.size(20.dp),
                            tint = MiuixTheme.colorScheme.onBackground,
                        )
                    }
                },
            )
        }
    }
}

@Composable
private fun PrintMaterial(
    state: com.hpprint.app.ui.viewmodel.PrintJobUiState,
    printerName: (String) -> String,
    actions: PrintActions,
    bottomInnerPadding: Dp,
) {
    val scrollBehavior = rememberPageScrollBehavior()
    val backdrop = rememberLayerBackdrop()
    ExpressiveScaffold(
        topBar = {
            GlassPageTopAppBar(
                title = stringResource(R.string.hp_print_jobs),
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
            )
        },
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .layerBackdrop(backdrop)
                .padding(innerPadding)
                .pageNestedScroll(scrollBehavior)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            SegmentedColumn(modifier = Modifier.fillMaxWidth()) {
                item {
                    SegmentedListItem(
                        onClick = actions.onPrintDocuments,
                        headlineContent = { Text(stringResource(R.string.hp_print_documents)) },
                        supportingContent = { Text(stringResource(R.string.hp_documents_hint)) },
                        leadingContent = { Icon(Icons.Filled.Description, stringResource(R.string.hp_print_documents)) },
                    )
                }
                item {
                    SegmentedListItem(
                        onClick = actions.onPrintPhotos,
                        headlineContent = { Text(stringResource(R.string.hp_print_photos)) },
                        supportingContent = { Text(stringResource(R.string.hp_photos_hint)) },
                        leadingContent = { Icon(Icons.Rounded.Image, stringResource(R.string.hp_print_photos)) },
                    )
                }
                item {
                    SegmentedListItem(
                        onClick = actions.onWebPrint,
                        headlineContent = { Text(stringResource(R.string.hp_web_print)) },
                        supportingContent = { Text(stringResource(R.string.hp_web_print_hint)) },
                        leadingContent = { Icon(Icons.Filled.Language, stringResource(R.string.hp_web_print)) },
                    )
                }
                item {
                    SegmentedListItem(
                        onClick = actions.onInvoicePrint,
                        headlineContent = { Text(stringResource(R.string.hp_invoice_print)) },
                        supportingContent = { Text(stringResource(R.string.hp_invoice_hint)) },
                        leadingContent = { Icon(Icons.Rounded.ReceiptLong, stringResource(R.string.hp_invoice_print)) },
                    )
                }
                item {
                    SegmentedListItem(
                        onClick = actions.onWebArticlePrint,
                        headlineContent = { Text(stringResource(R.string.hp_web_article_print)) },
                        supportingContent = { Text(stringResource(R.string.hp_web_article_hint)) },
                        leadingContent = { Icon(Icons.Rounded.Article, stringResource(R.string.hp_web_article_print)) },
                    )
                }
            }

            JobSectionMaterial(
                title = stringResource(R.string.hp_active_jobs),
                jobs = state.active,
                printerName = printerName,
                showCancel = true,
                onAction = actions.onCancel,
                onRetry = actions.onRetry,
            )
            SegmentedColumn(modifier = Modifier.fillMaxWidth()) {
                item {
                    SegmentedListItem(
                        onClick = actions.onOpenHistory,
                        headlineContent = { Text(stringResource(R.string.hp_print_history)) },
                        leadingContent = {
                            Icon(Icons.Rounded.History, stringResource(R.string.hp_print_history))
                        },
                    )
                }
            }

            if (state.active.isEmpty() && state.history.isEmpty()) {
                SegmentedColumn(modifier = Modifier.fillMaxWidth(), title = stringResource(R.string.hp_print_jobs)) {
                    item {
                        SegmentedListItem(
                            headlineContent = { Text(stringResource(R.string.hp_no_jobs)) },
                            leadingContent = { Icon(Icons.Rounded.Image, stringResource(R.string.hp_no_jobs)) },
                        )
                    }
                }
            }

            PrintResourceEntryCardMaterial(
                onOpenGallery = actions.onOpenResources,
                onOpenResource = actions.onOpenResource,
            )
            PrintTemplateCardMaterial(
                onOpenGallery = actions.onOpenTemplateGallery,
                onOpenTemplate = actions.onOpenTemplate,
            )

            Spacer(
                Modifier.height(
                    bottomInnerPadding + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
                ),
            )
        }
    }
}

@Composable
private fun JobSectionMaterial(
    title: String,
    jobs: List<PrintJob>,
    printerName: (String) -> String,
    showCancel: Boolean,
    onAction: (PrintJob) -> Unit,
    onRename: (PrintJob) -> Unit = {},
    onRetry: (PrintJob) -> Unit = {},
) {
    if (jobs.isEmpty()) return
    SegmentedColumn(modifier = Modifier.fillMaxWidth(), title = title) {
        jobs.forEach { job ->
            item {
                val (bg, fg) = jobStatusColors(job.status, isInDarkTheme())
                SegmentedListItem(
                    headlineContent = { Text(job.title) },
                    supportingContent = { Text(jobSummaryText(job, printerName(job.printerId))) },
                    leadingContent = { Icon(job.kind.icon(), job.title) },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (job.status == PrintJobStatus.FAILED) {
                                RetryActionMaterial(onClick = { onRetry(job) })
                            }
                            StatusTag(label = jobStatusLabel(job.status), backgroundColor = bg, contentColor = fg)
                            if (!showCancel) {
                                IconButton(onClick = { onRename(job) }) {
                                    Icon(
                                        Icons.Rounded.Edit,
                                        stringResource(R.string.hp_rename),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            IconButton(onClick = { onAction(job) }) {
                                Icon(
                                    if (showCancel) Icons.Rounded.Close else Icons.Rounded.Delete,
                                    title,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                )
            }
        }
    }
}

/** 任务副标题：打印中的任务在「打印机 · 时间」后追加真实页数进度。 */
private fun jobSummaryText(job: PrintJob, printer: String): String {
    val base = "$printer · ${formatTimestamp(job.createdAt)}"
    return if (job.status == PrintJobStatus.PRINTING && job.progress in 1..99) "$base · ${job.progress}%" else base
}

/** 失败任务的行内「重试」按钮（Miuix）：小尺寸文字胶囊，不挤压右侧状态标签。 */
@Composable
internal fun RetryActionMiuix(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        top.yukonga.miuix.kmp.basic.Text(
            text = stringResource(R.string.hp_retry),
            color = MiuixTheme.colorScheme.primary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

/** 失败任务的行内「重试」按钮（Material）。 */
@Composable
internal fun RetryActionMaterial(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(
            text = stringResource(R.string.hp_retry),
            color = MaterialTheme.colorScheme.primary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}
