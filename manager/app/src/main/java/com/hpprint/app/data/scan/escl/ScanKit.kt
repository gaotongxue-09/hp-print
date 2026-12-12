package com.hpprint.app.data.scan.escl
import android.content.Context

/**
 * 对外唯一入口。移植时只需要下面几行，不需要关心 eSCL 细节。
 *
 * ```
 * // 1) 读能力（填 UI 下拉框）
 * val caps = ScanKit.scanCaps(host = "192.168.0.20")
 *
 * // 2) 扫描并存入相册
 * val pages = ScanKit.scan(
 *     context = this,
 *     host = "192.168.0.20",
 *     options = caps.toScanOptions(source = ScanSource.PLATEN, dpi = 300),
 * )
 * ```
 *
 * 不想落盘（要自己上传 / OCR）时传 `saveToGallery = false`，
 * 字节在 `onPage(index, bytes, null)` 里直接拿到，全程零重编码。
 */
object ScanKit {

    /**
     * 读取 ScannerCapabilities。
     *
     * @param host 打印机 IP，例如 "192.168.0.20"
     * @param port 打印机 IPP 端口；不知道就传 null，探测会自己找
     * @param secure 已知设备只开 HTTPS 时传 true，会优先试 https
     * @param onProbe 逐条探测日志，排查“找不到扫描仪”时打到 Logcat
     */
    suspend fun scanCaps(
        host: String,
        port: Int? = null,
        secure: Boolean = false,
        onProbe: ((String) -> Unit)? = null,
    ): ScanCaps = EsclClient(
        host = host,
        port = port,
        secure = secure,
        onProbe = onProbe,
    ).capabilities()

    /**
     * 执行一次扫描。
     *
     * 平板：一次只出一页，设备在第二次 NextDocument 时返回 404，循环自然结束。
     * 送稿器：连续返回多页，直到 404；中途某页传输断了会补 EOI 后继续。
     *
     * @param saveToGallery true 时每页存入系统相册（Pictures/<subFolder>）
     * @param onPage 每页回调，bytes 是设备原样返回的 JPEG（不重编码）
     * @param onEvent 进度文案，可直接丢给 UI
     * @return 落盘的页信息；saveToGallery=false 时是空列表
     */
    suspend fun scan(
        context: Context,
        host: String,
        options: ScanOptions,
        port: Int? = null,
        secure: Boolean = false,
        saveToGallery: Boolean = true,
        subFolder: String = ScanStore.DEFAULT_FOLDER,
        onPage: (index: Int, bytes: ByteArray, saved: SavedPage?) -> Unit = { _, _, _ -> },
        onEvent: (String) -> Unit = {},
        onProbe: ((String) -> Unit)? = null,
    ): List<SavedPage> {
        val client = EsclClient(host = host, port = port, secure = secure, onProbe = onProbe)
        val saved = mutableListOf<SavedPage>()
        onEvent("正在创建扫描作业…")
        client.scan(options) { page: ScanPage ->
            val stored = if (saveToGallery) ScanStore.save(context, page.bytes, page.index, subFolder) else null
            if (stored != null) saved += stored
            onPage(page.index, page.bytes, stored)
            onEvent("已取回第 ${page.index + 1} 页（${page.sizeKb} KB）")
        }
        return saved
    }

    /** 打印机换 IP / 换网段后清掉根路径缓存。 */
    fun clearCache() = EsclClient.clearCache()
}

/**
 * 按设备能力生成一组安全默认值：
 * 分辨率取最接近 300dpi 的、色彩取设备支持的第一个、格式优先 jpeg。
 * 直接把设备不支持的值发过去，设备会回 400/409，这一步就是为了避开它。
 */
fun ScanCaps.toScanOptions(
    source: ScanSource = ScanSource.PLATEN,
    dpi: Int = nearestResolution(300),
    colorMode: String = colorModes.firstOrNull { it.equals("RGB24", true) }
        ?: colorModes.firstOrNull() ?: "RGB24",
    format: String = formats.firstOrNull { it.contains("jpeg", true) }
        ?: formats.firstOrNull() ?: "image/jpeg",
    duplex: Boolean = false,
    autoCrop: Boolean = false,
    compression: Int = 25,
): ScanOptions = ScanOptions(
    source = source,
    dpi = dpi,
    colorMode = colorMode,
    format = format,
    compression = compression,
    duplex = duplex,
    autoCrop = autoCrop,
    width300 = maxWidth300,
    height300 = maxHeight300,
)
