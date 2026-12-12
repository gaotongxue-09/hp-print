package com.hpprint.app.data.scan.escl
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.util.concurrent.ConcurrentHashMap

class EsclException(message: String) : Exception(message)

/**
 * eSCL / AirScan 客户端。
 *
 * 根路径不写死：先问 /DevMgmt/DiscoveryTree.xml 的 eSCLRootFromCDM，
 * 同时并行探测常见位置（http/https × 80/443/8080/8443 × /eSCL、/Scan），
 * 谁先给出 200 的 ScannerCapabilities 就用谁。
 *
 * @param host 打印机 IP 或主机名（不要带 scheme 和端口）。
 * @param port 打印机 IPP 端口，仅作兜底线索；631 只跑 IPP，不会提供 eSCL。
 * @param secure 已知该设备走 HTTPS 时置 true，会让 https 候选排在前面。
 * @param onProbe 探测过程逐条回调（端点 + 状态码），可直接贴到 UI 日志排查“扫不到设备”。
 */
class EsclClient(
    private val host: String,
    private val port: Int? = null,
    private val secure: Boolean = false,
    private val trustSelfSigned: Boolean = true,
    private val onProbe: ((String) -> Unit)? = null,
) {
    private var root: String = ""
    /** 设备自报的 eSCL 版本，取到后回填到 ScanSettings/Version。 */
    private var detectedVersion: String? = null
    /** 探测阶段顺手拿到的 ScannerCapabilities，省掉 capabilities() 的第二次请求。 */
    private var capsBody: ByteArray? = null

    private val cacheKey: String get() = "$host|${port ?: 0}|$secure"

    private fun hostPart(): String = if (host.contains(":") && !host.startsWith("[")) "[$host]" else host

    private fun origin(scheme: String, p: Int?): String =
        if (p == null) "$scheme://${hostPart()}" else "$scheme://${hostPart()}:$p"

    /**
     * eSCL 候选根，与 IPP 端口解耦。
     *
     * 老实现把 printer.port(631) 当第一候选 —— 631 永远返回不了 ScannerCapabilities，
     * 每次都白等满超时；而且只试 http，只在 HTTPS 443 上开 /eSCL 的机型（近几年 HP 固件
     * 基本都是）就完全找不到。这里 http/https 两条腿都试，HTTPS 一律容忍自签证书：
     * 局域网打印机证书本来就是自签的，不信任必然握手失败。
     */
    private fun candidateBases(): List<String> {
        val list = LinkedHashSet<String>()
        if (secure) {
            port?.let { list += origin("https", it) }
            list += origin("https", 443)
            list += origin("http", 80)
            list += origin("http", 8080)
        } else {
            list += origin("http", 80)
            list += origin("https", 443)
            list += origin("http", 8080)
            list += origin("https", 8443)
        }
        port?.takeIf { it !in COMMON_PORTS }?.let { list += origin(if (secure) "https" else "http", it) }
        return list.toList()
    }

    private fun rootsOf(bases: List<String>): List<String> =
        bases.flatMap { base -> listOf("$base/eSCL", "$base/Scan") }.distinct()

    private class Probe(val root: String, val code: Int, val body: ByteArray)

    /** 所有的探测都并发跑，整体耗时 = 最慢的那条，而不是候选数 × 超时。 */
    private suspend fun probeAll(): List<Probe> = coroutineScope {
        val direct = rootsOf(candidateBases()).map { root ->
            async(Dispatchers.IO) { probe("$root/ScannerCapabilities", root) }
        }
        val discovery = async(Dispatchers.IO) { probeDiscovery() }
        listOfNotNull(discovery.await()) + direct.awaitAll()
    }

    private fun probe(url: String, root: String, depth: Int = 0): Probe {
        val resp = runCatching { Http.get(url, trustSelfSigned, PROBE_TIMEOUT_MS) }.getOrNull()
        if (resp == null) {
            onProbe?.invoke("$url → 连接失败（无响应/端口关闭）")
            return Probe(root, -1, ByteArray(0))
        }
        if (resp.code in 200..299 && resp.body.isNotEmpty()) {
            onProbe?.invoke("$url → ${resp.code} ✓")
            return Probe(root, resp.code, resp.body)
        }
        // http→https 的升级跳转很常见，跟一次
        if (resp.code in 300..399 && depth == 0) {
            val location = resp.header("Location")
            onProbe?.invoke("$url → ${resp.code} JMP ${location ?: "-"}")
            absolute(url, location)?.let { target ->
                return probe(target, target.removeSuffix("/ScannerCapabilities"), depth + 1)
            }
        }
        onProbe?.invoke("$url → ${resp.code}")
        return Probe(root, resp.code, ByteArray(0))
    }

    private fun absolute(base: String, location: String?): String? {
        if (location.isNullOrBlank()) return null
        if (location.startsWith("http://") || location.startsWith("https://")) return location
        return runCatching { java.net.URI(base).resolve(location).toString() }.getOrNull()
    }

    /** LEDM 发现树：HP 把真正的 eSCL 根写在这里，能覆盖路径不标准的机型。 */
    private suspend fun probeDiscovery(): Probe? = withContext(Dispatchers.IO) {
        val bases = if (secure) {
            listOf(origin("https", port ?: 443), origin("https", 443), origin("http", 80))
        } else {
            listOf(origin("https", 443), origin("http", 80), origin("http", 8080))
        }
        for (base in bases.distinct()) {
            val url = "$base/DevMgmt/DiscoveryTree.xml"
            val resp = runCatching { Http.get(url, trustSelfSigned, PROBE_TIMEOUT_MS) }.getOrNull() ?: continue
            if (!resp.isOk) continue
            val path = parseEsclRoot(String(resp.body, Charsets.UTF_8)) ?: continue
            val root = base + (if (path.startsWith("/")) path else "/$path")
            onProbe?.invoke("$url → eSCLRootFromCDM=$path")
            val hit = probe("$root/ScannerCapabilities", root)
            if (hit.code in 200..299 && hit.body.isNotEmpty()) return@withContext hit
        }
        null
    }

    /**
     * DiscoveryTree 里 eSCLRootFromCDM 有两种写法，两种都要认：
     *  1) `<eSCLRootFromCDM>/eSCL</eSCLRootFromCDM>`
     *  2) `<dd:ResourceType>pseudoledm:eSCLRootFromCDM</dd:ResourceType>` 与
     *     `<dd:ResourceURI>/eSCL</dd:ResourceURI>` 同处一个 entry（顺序不固定）
     * 老实现只认第 1 种，真机/模拟器两者都是第 2 种，于是永不走发现树。
     */
    private fun parseEsclRoot(xml: String): String? {
        val uri = """<dd:ResourceURI>\s*([^<]+?)\s*</dd:ResourceURI>"""
        val type = """<dd:ResourceType>\s*([^<]*eSCLRootFromCDM[^<]*)</dd:ResourceType>"""
        val patterns = listOf(
            Regex("""<[^>]*eSCLRootFromCDM[^>]*>\s*([^<]+?)\s*<""", RegexOption.IGNORE_CASE) to 1,
            Regex("$uri\\s*$type", RegexOption.IGNORE_CASE) to 1,
            Regex("$type\\s*$uri", RegexOption.IGNORE_CASE) to 2,
        )
        for ((regex, group) in patterns) {
            val value = regex.find(xml)?.groupValues?.getOrNull(group)?.trim()
            if (!value.isNullOrEmpty()) return value
        }
        return null
    }

    private suspend fun ensureRoot(): String {
        if (root.isNotEmpty()) return root
        cachedRoot(cacheKey)?.let {
            root = it
            onProbe?.invoke("复用已探测到的根：$it")
            return it
        }

        val started = System.currentTimeMillis()
        val probes = probeAll()
        val hit = probes.firstOrNull { it.code in 200..299 && it.body.isNotEmpty() }
            ?: throw EsclException(notFoundMessage(System.currentTimeMillis() - started))

        val elapsed = System.currentTimeMillis() - started
        root = hit.root
        capsBody = hit.body
        detectedVersion = detectedVersion ?: Regex("""<[^>]*:?Version>\s*([0-9][^<]*?)\s*<""")
            .find(String(hit.body, Charsets.UTF_8))?.groupValues?.getOrNull(1)
        putCachedRoot(cacheKey, root)
        onProbe?.invoke("eSCL 根：$root（${elapsed}ms）")
        return root
    }

    private fun notFoundMessage(elapsed: Long): String {
        val tried = rootsOf(candidateBases()).map { "$it/ScannerCapabilities" }
        return buildString {
            append("未找到 eSCL 扫描服务（${elapsed}ms 内试了 ${tried.size} 个端点）。")
            append("请确认：① 打印机已开启扫描功能；② 手机与打印机在同一网段；")
            append("③ 打印机未开启「仅允许已授权设备」之类的访问限制。")
            append("\n已尝试：")
            append(tried.joinToString("、"))
        }
    }

    suspend fun capabilities(): ScanCaps {
        val base = ensureRoot()
        val body = capsBody ?: withContext(Dispatchers.IO) {
            val response = Http.get("$base/ScannerCapabilities", trustSelfSigned, 12_000)
            if (!response.isOk) throw EsclException("读取扫描能力失败：HTTP ${response.code}")
            response.body
        }
        val caps = EsclParser.parseCapabilities(body)
        detectedVersion = caps.version ?: detectedVersion
        return caps
    }

    /**
     * 执行一次扫描。每取到一页回调一次，全部结束返回页数。
     * NextDocument 的语义是"取下一张"：单页平板第二次调用返回 404，
     * 送稿器则连续返回多页 —— 因此不能按页数预判，只能靠状态码收敛。
     */
    suspend fun scan(
        options: ScanOptions,
        onPage: suspend (ScanPage) -> Unit,
    ): Int = withContext(Dispatchers.IO) {
        val base = ensureRoot()
        val settings = EsclParser.buildScanSettings(options, detectedVersion)
        val create = Http.post(
            url = "$base/ScanJobs",
            contentType = "text/xml",
            body = settings.toByteArray(Charsets.UTF_8),
            insecureTls = trustSelfSigned,
            timeoutMs = 20_000,
        )
        if (create.code != 201 && create.code != 200) {
            val detail = create.text.take(200)
            throw EsclException("创建扫描任务失败：HTTP ${create.code}（$base/ScanJobs）$detail")
        }
        val location = create.header("Location")
            ?: throw EsclException("设备未返回 Location，无法定位扫描任务")
        val jobUri = resolve(base, location)

        var pages = 0
        var idleRetries = 0
        val deadline = System.currentTimeMillis() + 240_000

        while (System.currentTimeMillis() < deadline) {
            val response = try {
                Http.get("$jobUri/NextDocument", trustSelfSigned, 90_000)
            } catch (e: Exception) {
                throw EsclException("拉取扫描图像失败：${e.message}")
            }
            when {
                response.code == 200 && response.body.isNotEmpty() -> {
                    val declared = response.header("Content-Length")?.toIntOrNull()
                    if (response.truncated) {
                        // 只丢了尾部 EOI 的（≥95%）补两字节就能救；真被切掉大截的直接报错，
                        // 否则会静默存下一张残缺的扫描件。
                        if (declared != null && response.body.size * 100 < declared * 95) {
                            throw EsclException(
                                "扫描图传输中断：收到 ${response.body.size}/$declared 字节，请重试",
                            )
                        }
                        onProbe?.invoke(
                            "第 ${pages + 1} 页传输不完整：${response.body.size}/${declared ?: "?"} 字节，补 EOI 后继续",
                        )
                    }
                    val bytes = EsclParser.repairJpeg(response.body)
                    val mime = response.header("Content-Type")?.substringBefore(';')?.trim()
                        ?: options.format
                    onPage(ScanPage(pages, bytes, mime))
                    pages++
                    idleRetries = 0
                }
                response.code == 404 || response.code == 410 -> break
                response.code == 503 || response.code == 409 -> {
                    idleRetries++
                    if (idleRetries > 90) throw EsclException("设备长时间未产出扫描页，请检查扫描仪状态")
                    delay(1000)
                }
                response.code == 500 -> {
                    idleRetries++
                    if (idleRetries > 10) throw EsclException("设备扫描出错：${response.text.take(120)}")
                    delay(1000)
                }
                else -> throw EsclException("拉取扫描图像失败：HTTP ${response.code}")
            }
        }

        runCatching { Http.get(jobUri, trustSelfSigned, 4000) }
        if (pages == 0) throw EsclException("扫描任务没有产出图像，可能是原稿缺失或送稿器为空")
        pages
    }

    private fun resolve(base: String, location: String): String = when {
        location.startsWith("http://") || location.startsWith("https://") -> location
        location.startsWith("/") -> {
            val prefix = base.substringBefore("/eSCL").substringBefore("/Scan")
            prefix + location
        }
        else -> "$base/${location.removePrefix("./")}"
    }

    companion object {
        /** 探测用的短超时：真机上不响应的端口会一直等到超时，长超时就是"点了没反应"。 */
        private const val PROBE_TIMEOUT_MS = 1500
        private const val CACHE_TTL_MS = 10 * 60 * 1000L
        private val COMMON_PORTS = setOf(80, 443, 631, 8080, 8443)

        /**
         * scanCaps() 与 scan() 是两个 EsclClient 实例，不共享探测结果的话
         * 一次扫描要白跑两遍探测。这里按 host 缓存，带 TTL，避免换网段后一直用旧根。
         */
        private val rootCache = ConcurrentHashMap<String, Pair<String, Long>>()

        private fun cachedRoot(key: String): String? {
            val entry = rootCache[key] ?: return null
            if (System.currentTimeMillis() - entry.second > CACHE_TTL_MS) {
                rootCache.remove(key)
                return null
            }
            return entry.first
        }

        private fun putCachedRoot(key: String, root: String) {
            rootCache[key] = root to System.currentTimeMillis()
        }

        /** 打印机换了地址/换了网络时调用。 */
        fun clearCache() = rootCache.clear()
    }
}

object EsclParser {

    fun parseCapabilities(xml: ByteArray): ScanCaps {
        val parser = Xml.newPullParser()
        parser.setInput(xml.inputStream(), null)

        var makeAndModel: String? = null
        var hasPlaten = false
        var hasAdf = false
        var hasAdfDuplex = false
        var maxWidth = 2550
        var maxHeight = 3300
        var version: String? = null
        val resolutions = linkedSetOf<Int>()
        val colorModes = linkedSetOf<String>()
        val formats = linkedSetOf<String>()

        val stack = ArrayDeque<String>()
        var insidePlaten = 0
        var versionDepth = -1

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val tag = parser.name.substringAfter(':')
                    stack.addLast(tag)
                    when (tag) {
                        "Platen" -> {
                            hasPlaten = true
                            insidePlaten++
                        }
                        "Adf" -> hasAdf = true
                        "AdfDuplexInputCaps" -> {
                            hasAdf = true
                            hasAdfDuplex = true
                        }
                        "AdfSimplexInputCaps" -> hasAdf = true
                        "MakeAndModel" -> makeAndModel = readText(parser)
                        // 顶层 Version（ScannerCapabilities/Version），不是 ScanSettings 里的那个
                        "Version" -> if (version == null && versionDepth < 0) {
                            val value = readText(parser)
                            if (!value.isNullOrBlank()) {
                                version = value
                                versionDepth = parser.depth
                            }
                        }
                        "MaxWidth" -> {
                            val value = readText(parser)?.toIntOrNull()
                            if (value != null && insidePlaten > 0) maxWidth = value
                        }
                        "MaxHeight" -> {
                            val value = readText(parser)?.toIntOrNull()
                            if (value != null && insidePlaten > 0) maxHeight = value
                        }
                        "XResolution" -> readText(parser)?.toIntOrNull()?.let { resolutions += it }
                        "ColorMode" -> readText(parser)?.takeIf { it.isNotBlank() }?.let { colorModes += it }
                        "DocumentFormatExt" -> readText(parser)?.takeIf { it.isNotBlank() }?.let { formats += it }
                        "DocumentFormat" -> readText(parser)?.takeIf { it.isNotBlank() }?.let { formats += it }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tag = parser.name.substringAfter(':')
                    if (tag == "Platen" && insidePlaten > 0) insidePlaten--
                    if (stack.isNotEmpty()) stack.removeLast()
                }
            }
            event = parser.next()
        }

        return ScanCaps(
            makeAndModel = makeAndModel,
            hasPlaten = hasPlaten,
            hasAdf = hasAdf,
            hasAdfDuplex = hasAdfDuplex,
            maxWidth300 = maxWidth,
            maxHeight300 = maxHeight,
            resolutions = resolutions.sorted(),
            colorModes = colorModes.toList().ifEmpty { listOf("RGB24") },
            formats = formats.toList().ifEmpty { listOf("image/jpeg") },
            version = version,
        )
    }

    private fun readText(parser: XmlPullParser): String? {
        val depth = parser.depth
        var value: String? = null
        while (true) {
            val event = parser.next()
            if (event == XmlPullParser.END_TAG && parser.depth == depth) break
            if (event == XmlPullParser.END_DOCUMENT) break
            if (event == XmlPullParser.TEXT) value = (value ?: "") + parser.text
        }
        return value?.trim()
    }

    /**
     * 按 HP `devcom2/v.java` 的 `makePayload` 逐字段复刻。
     *
     * 元素顺序与 HP 一致（这个顺序是设备端 XML 解析实际被验证过的）：
     * Version → Intent → ScanRegions → InputSource → X/YResolution →
     * DocumentFormat → DocumentFormatExt → ColorMode → CompressionFactor →
     * AutoCrop → AutoDeskew → BackgroundNoiseRemoval
     *
     * 三个容易写错的点，都按 HP 的做法：
     * 1. `ScanRegion` 子元素顺序是 Height、Width、XOffset、YOffset（不是 Width 在前）；
     * 2. 双面不是传 `Feeder_Duplex`，而是 `InputSource=Feeder` + `<scan:Duplex>true`；
     * 3. `ScanRegions` 带 `pwg:MustHonor` 属性，自动裁剪时置 false 让设备可以覆盖区域。
     */
    fun buildScanSettings(options: ScanOptions, version: String? = null): String {
        val width = options.width300 ?: 2550
        val height = options.height300 ?: 3300
        val isPlaten = options.source == ScanSource.PLATEN
        val isColor = options.colorMode.equals("RGB24", true) || options.colorMode.equals("Color", true)

        // HP：自动裁剪/送稿器自动识别纸张/perfectScan 时，区域约束可被设备忽略
        val mustHonor = !(options.autoCrop || (options.source == ScanSource.ADF && options.autoCrop))

        val sb = StringBuilder(768)
        sb.append("""<?xml version="1.0" encoding="UTF-8"?>""")
        sb.append(
            """<scan:ScanSettings xmlns:scan="http://schemas.hp.com/imaging/escl/2011/05/03" """,
        )
        sb.append("""xmlns:escl="http://schemas.hp.com/imaging/escl/2011/05/03" """)
        sb.append("""xmlns:pwg="http://www.pwg.org/schemas/2010/12/sm">""")

        // 版本优先用设备在 ScannerCapabilities 里自报的值，取不到才退回 HP 的硬编码兜底 "2.0"
        sb.append("<pwg:Version>").append(version?.takeIf { it.isNotBlank() } ?: "2.0")
            .append("</pwg:Version>")

        // HP 只在"平板 + 彩色 + 预览"时发 Intent=Preview，其余情况不发
        if (isPlaten && isColor && options.preview) {
            sb.append("<scan:Intent>Preview</scan:Intent>")
        }

        sb.append("<pwg:ScanRegions pwg:MustHonor=")
            .append(if (mustHonor) "\"true\"" else "\"false\"").append(">")
        sb.append("<pwg:ScanRegion>")
        sb.append("<pwg:Height>").append(height).append("</pwg:Height>")
        sb.append("<pwg:Width>").append(width).append("</pwg:Width>")
        sb.append("<pwg:XOffset>0</pwg:XOffset>")
        sb.append("<pwg:YOffset>0</pwg:YOffset>")
        sb.append("<pwg:ContentRegionUnits>escl:ThreeHundredthsOfInches</pwg:ContentRegionUnits>")
        sb.append("</pwg:ScanRegion></pwg:ScanRegions>")

        if (options.duplex) {
            // HP 的写法：声明单面进纸器，再单独标 Duplex
            sb.append("<pwg:InputSource>Feeder</pwg:InputSource>")
            sb.append("<scan:Duplex>true</scan:Duplex>")
        } else {
            sb.append("<pwg:InputSource>").append(options.source.wire).append("</pwg:InputSource>")
        }

        sb.append("<scan:XResolution>").append(options.dpi).append("</scan:XResolution>")
        sb.append("<scan:YResolution>").append(options.dpi).append("</scan:YResolution>")
        sb.append("<pwg:DocumentFormat>").append(options.format).append("</pwg:DocumentFormat>")
        sb.append("<scan:DocumentFormatExt>").append(options.format)
            .append("</scan:DocumentFormatExt>")
        sb.append("<scan:ColorMode>").append(options.colorMode).append("</scan:ColorMode>")
        sb.append("<scan:CompressionFactor>").append(options.compression.coerceIn(1, 100))
            .append("</scan:CompressionFactor>")

        if (options.autoCrop) {
            sb.append("<scan:AutoCrop>true</scan:AutoCrop>")
            if (options.autoDeskew) {
                // HP：设备支持 AutoDeskew 时，开了 AutoCrop 就自动带上
                sb.append("<scan:AutoDeskew>true</scan:AutoDeskew>")
            }
        }
        if (options.backgroundColorRemoval) {
            sb.append("<scan:BackgroundNoiseRemoval>true</scan:BackgroundNoiseRemoval>")
        }

        sb.append("</scan:ScanSettings>")
        return sb.toString()
    }

    /**
     * 分块传输被打断时，设备可能少发 JPEG 的 EOI(FFD9)，
     * 落盘后解码会失败。这里补写两字节，成本极低但能救回整页。
     */
    fun repairJpeg(data: ByteArray): ByteArray {
        if (data.size < 4) return data
        val isJpeg = (data[0].toInt() and 0xFF) == 0xFF && (data[1].toInt() and 0xFF) == 0xD8
        if (!isJpeg) return data
        val last = data[data.size - 1].toInt() and 0xFF
        val prev = data[data.size - 2].toInt() and 0xFF
        if (prev == 0xFF && last == 0xD9) return data
        return data + byteArrayOf(0xFF.toByte(), 0xD9.toByte())
    }
}
