package com.hpprint.app.ui.screen.print

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text as MaterialText
import androidx.compose.material3.TextButton as MaterialTextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.hpprint.app.R
import com.hpprint.app.ui.LocalUiMode
import com.hpprint.app.ui.UiMode
import com.hpprint.app.ui.component.dialog.rememberLoadingDialog
import com.hpprint.app.ui.component.glass.GlassDialogActionButton
import com.hpprint.app.ui.component.glass.GlassDialogHost
import com.hpprint.app.ui.component.glass.glassMotionNode
import com.hpprint.app.ui.component.material.ExpressiveDialog
import com.hpprint.app.ui.navigation3.LocalNavigator
import com.hpprint.app.ui.navigation3.PrintFile
import com.hpprint.app.ui.navigation3.Route
import com.hpprint.app.ui.util.rememberEdgeHaptic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.File

private fun normalizeUrl(url: String): String = when {
    url.isBlank() -> ""
    url.startsWith("http://") || url.startsWith("https://") -> url
    else -> "https://$url"
}

/**
 * 网页打印：原独立二级页改为玻璃弹窗，输入网址后直接进入打印设置。
 * Miuix / Material 两套界面风格共用同一弹窗。
 */
@Composable
fun WebPrintDialog(
    show: Boolean,
    onDismissRequest: () -> Unit,
) {
    if (!show) return
    val navigator = LocalNavigator.current
    var url by remember { mutableStateOf("") }

    when (LocalUiMode.current) {
        UiMode.Miuix -> GlassDialogHost(
            show = show,
            title = stringResource(R.string.hp_web_print_title),
            onDismissRequest = onDismissRequest,
        ) {
            // 在弹窗内容作用域内读取输入状态，保证按钮行为随输入实时刷新
            val normalized = normalizeUrl(url)
            val canPrint = normalized.isNotBlank()
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                TextField(
                    value = url,
                    onValueChange = { url = it },
                    label = stringResource(R.string.hp_url_hint),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    GlassDialogActionButton(
                        text = stringResource(R.string.hp_cancel),
                        onClick = onDismissRequest,
                        modifier = Modifier.weight(1f),
                    )
                    GlassDialogActionButton(
                        text = stringResource(R.string.hp_web_print_go),
                        onClick = {
                            if (!canPrint) return@GlassDialogActionButton
                            navigator.push(
                                Route.PrintSetup(
                                    files = listOf(PrintFile("WEB", "", normalized)),
                                    webUrl = normalized,
                                )
                            )
                            onDismissRequest()
                        },
                        modifier = Modifier.weight(1f),
                        role = GlassDialogButtonRole.Primary,
                    )
                }
            }
        }
        UiMode.Material -> {
            val haptic = rememberEdgeHaptic()
            val normalized = normalizeUrl(url)
            ExpressiveDialog(
                onDismissRequest = onDismissRequest,
                title = { MaterialText(stringResource(R.string.hp_web_print_title)) },
                text = {
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { MaterialText(stringResource(R.string.hp_url_hint)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier.fillMaxWidth(),
                    )
                },
                confirmButton = {
                    MaterialTextButton(
                        enabled = normalized.isNotBlank(),
                        onClick = {
                            haptic()
                            if (normalized.isBlank()) return@MaterialTextButton
                            navigator.push(
                                Route.PrintSetup(
                                    files = listOf(PrintFile("WEB", "", normalized)),
                                    webUrl = normalized,
                                )
                            )
                            onDismissRequest()
                        },
                    ) { MaterialText(stringResource(R.string.hp_web_print_go)) }
                },
                dismissButton = {
                    MaterialTextButton(onClick = { haptic(); onDismissRequest() }) {
                        MaterialText(stringResource(R.string.hp_cancel))
                    }
                },
            )
        }
    }
}

/** 网络文章打印：抓取正文后进入打印设置，失败就地提示。 */
@Composable
fun WebArticleDialog(
    show: Boolean,
    onDismissRequest: () -> Unit,
) {
    if (!show) return
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val loadingDialog = rememberLoadingDialog()
    var url by remember { mutableStateOf("") }
    var fetching by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }

    fun startFetch(target: String) {
        if (target.isBlank() || fetching) return
        error = false
        fetching = true
        scope.launch {
            val result = loadingDialog.withLoading {
                withContext(Dispatchers.IO) {
                    runCatching { fetchArticle(target) }.getOrNull()
                }
            }
            fetching = false
            val file = result?.let { (_, html) ->
                withContext(Dispatchers.IO) { writeHtml(context, html) }
            }
            if (result == null || file == null) {
                error = true
            } else {
                val (title, html) = result
                navigator.push(
                    Route.PrintSetup(
                        files = listOf(
                            PrintFile(
                                "HTML",
                                Uri.fromFile(file).toString(),
                                if (title.isBlank()) "Article" else title,
                            ),
                        ),
                    )
                )
                onDismissRequest()
            }
        }
    }

    when (LocalUiMode.current) {
        UiMode.Miuix -> GlassDialogHost(
            show = show,
            title = stringResource(R.string.hp_web_article_print),
            onDismissRequest = onDismissRequest,
        ) {
            // 在弹窗内容作用域内读取状态，保证错误提示与按钮随状态实时刷新
            val normalized = normalizeUrl(url)
            val canFetch = normalized.isNotBlank() && !fetching
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextField(
                    value = url,
                    onValueChange = {
                        url = it
                        error = false
                    },
                    label = stringResource(R.string.hp_article_enter_url),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (error) {
                    Text(
                        text = stringResource(R.string.hp_article_empty),
                        color = MiuixTheme.colorScheme.error,
                        fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                        modifier = Modifier.glassMotionNode(key = "dialog_error", pressEffect = true),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    GlassDialogActionButton(
                        text = stringResource(R.string.hp_cancel),
                        onClick = onDismissRequest,
                        modifier = Modifier.weight(1f),
                    )
                    GlassDialogActionButton(
                        text = stringResource(
                            if (fetching) R.string.hp_article_fetching else R.string.hp_article_fetch,
                        ),
                        onClick = {
                            if (!canFetch) return@GlassDialogActionButton
                            startFetch(normalized)
                        },
                        modifier = Modifier.weight(1f),
                        role = GlassDialogButtonRole.Primary,
                    )
                }
            }
        }
        UiMode.Material -> {
            val haptic = rememberEdgeHaptic()
            val normalized = normalizeUrl(url)
            val canFetch = normalized.isNotBlank() && !fetching
            ExpressiveDialog(
                onDismissRequest = onDismissRequest,
                title = { MaterialText(stringResource(R.string.hp_web_article_print)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = url,
                            onValueChange = {
                                url = it
                                error = false
                            },
                            label = { MaterialText(stringResource(R.string.hp_article_enter_url)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (error) {
                            MaterialText(
                                text = stringResource(R.string.hp_article_empty),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                },
                confirmButton = {
                    MaterialTextButton(
                        enabled = canFetch,
                        onClick = {
                            haptic()
                            if (!canFetch) return@MaterialTextButton
                            startFetch(normalized)
                        },
                    ) {
                        MaterialText(
                            stringResource(
                                if (fetching) R.string.hp_article_fetching else R.string.hp_article_fetch,
                            )
                        )
                    }
                },
                dismissButton = {
                    MaterialTextButton(onClick = { haptic(); onDismissRequest() }) {
                        MaterialText(stringResource(R.string.hp_cancel))
                    }
                },
            )
        }
    }
}

/** 抓取网页正文并返回 (标题, 完整 HTML)，失败返回 null。 */
private fun fetchArticle(url: String): Pair<String, String>? {
    val doc = Jsoup.connect(url)
        .userAgent("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36")
        .timeout(15000)
        .followRedirects(true)
        .get()
    val title = doc.title()?.trim().orEmpty()
    val paragraphs = doc.select("article p, .content p, .article p, main p, p")
        .map { it.text().trim() }
        .filter { it.isNotBlank() }
        .toMutableList()
    if (paragraphs.isEmpty()) {
        doc.body()?.text()?.trim()?.takeIf { it.isNotBlank() }?.let { paragraphs.add(it) }
    }
    if (paragraphs.isEmpty()) return null
    return title to buildHtml(title, paragraphs)
}

private fun buildHtml(title: String, paragraphs: List<String>): String {
    val h = escapeHtml(title)
    val body = paragraphs.joinToString("\n") { "<p>${escapeHtml(it)}</p>" }
    return """
        <!DOCTYPE html>
        <html lang="zh-CN"><head><meta charset="utf-8">
        <style>
            body { font-family: -apple-system, 'Noto Sans CJK SC', 'PingFang SC', sans-serif; font-size: 15px; line-height: 1.7; color: #222; padding: 24px; }
            h1 { font-size: 22px; line-height: 1.35; margin: 0 0 16px 0; }
            p { margin: 0 0 12px 0; }
        </style>
        </head><body>
        <h1>$h</h1>
        $body
        </body></html>
    """.trimIndent()
}

private fun escapeHtml(s: String): String = s
    .replace("&", "&amp;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")
    .replace("\"", "&quot;")
    .replace("'", "&#39;")

private fun writeHtml(context: Context, html: String): File? = runCatching {
    val f = File(context.cacheDir, "article_${System.currentTimeMillis()}.html")
    f.writeText(html, Charsets.UTF_8)
    f
}.getOrNull()
