package com.hpprint.app.data.scan.escl
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

data class HttpResponse(
    val code: Int,
    val body: ByteArray,
    val headers: Map<String, List<String>>,
    /** 读流过程中断时为 true，此时 body 是已经收到的部分（不完整）。 */
    val truncated: Boolean = false,
) {
    fun header(name: String): String? =
        headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value?.firstOrNull()

    val text: String get() = String(body, Charsets.UTF_8)

    val isOk: Boolean get() = code in 200..299
}

/**
 * 极薄的一层 HTTP。刻意不引 OkHttp：打印机这种局域网端点只需要
 * POST/GET + 自签证书容忍，多一个依赖没有收益。
 */
object Http {
    private const val DEFAULT_TIMEOUT = 20_000

    /** 局域网打印机的 HTTPS 证书一律是自签的，因此默认容忍。 */
    private val insecureSsl: SSLContext by lazy {
        val ctx = SSLContext.getInstance("TLS")
        val trustAll = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        ctx.init(null, arrayOf<TrustManager>(trustAll), SecureRandom())
        ctx
    }

    fun get(
        url: String,
        insecureTls: Boolean = false,
        timeoutMs: Int = DEFAULT_TIMEOUT,
        headers: Map<String, String> = emptyMap(),
    ): HttpResponse = execute("GET", url, null, null, insecureTls, timeoutMs, headers)

    fun post(
        url: String,
        contentType: String,
        body: ByteArray,
        insecureTls: Boolean = false,
        timeoutMs: Int = DEFAULT_TIMEOUT,
        headers: Map<String, String> = emptyMap(),
    ): HttpResponse = execute("POST", url, contentType, body, insecureTls, timeoutMs, headers)

    private fun execute(
        method: String,
        url: String,
        contentType: String?,
        body: ByteArray?,
        insecureTls: Boolean,
        timeoutMs: Int,
        headers: Map<String, String>,
    ): HttpResponse {
        var conn: HttpURLConnection? = null
        try {
            conn = URL(url).openConnection() as HttpURLConnection
            if (conn is HttpsURLConnection && insecureTls) {
                conn.sslSocketFactory = insecureSsl.socketFactory
                conn.hostnameVerifier = javax.net.ssl.HostnameVerifier { _, _ -> true }
            }
            conn.requestMethod = method
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.instanceFollowRedirects = false
            conn.setRequestProperty("Connection", "close")
            headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }

            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", contentType ?: "application/octet-stream")
                conn.setFixedLengthStreamingMode(body.size)
                conn.outputStream.use { it.write(body) }
            }

            val code = conn.responseCode
            val stream = if (code >= 400) conn.errorStream else conn.inputStream
            var truncated = false
            val bytes = stream?.use {
                readFully(it, onTruncated = { truncated = true })
            } ?: ByteArray(0)
            val headerMap = LinkedHashMap<String, List<String>>()
            conn.headerFields?.forEach { (k, v) -> if (k != null && v != null) headerMap[k] = v }
            return HttpResponse(code, bytes, headerMap, truncated)
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * 注意：HttpURLConnection 在 Content-Length 未满足就遇到 EOF 时，会在 read() 里直接抛
     * IOException("unexpected end of stream")，此时已经收到的字节全部丢掉。
     * 打印机在 Wi-Fi 上被切一下就是这样 —— 所以这里把已收到的部分留下来，
     * 由调用方（eSCL 分页）决定能不能靠补 EOI 救回来。
     */
    private fun readFully(input: java.io.InputStream, onTruncated: () -> Unit): ByteArray {
        val out = ByteArrayOutputStream(8192)
        val buf = ByteArray(16 * 1024)
        while (true) {
            val n = try {
                input.read(buf)
            } catch (e: java.io.IOException) {
                onTruncated()
                break
            }
            if (n <= 0) break
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }
}
