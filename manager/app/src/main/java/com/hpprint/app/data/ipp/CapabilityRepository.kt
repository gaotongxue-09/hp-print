package com.hpprint.app.data.ipp

import android.content.Context
import com.hpprint.app.data.model.hp.PrinterCaps
import java.util.concurrent.ConcurrentHashMap

/**
 * 打印能力仓库：优先用 HP native（PrintCapabilities 同源）读取纸盒/无边距/安全打印等能力，
 * 失败时回退 IPP 探测结果。UI 只关心合并后的 [PrinterCaps]，不感知来源。
 */
object CapabilityRepository {

    private val nativeCache = ConcurrentHashMap<String, PrinterCaps>()
    private val lastAttempt = ConcurrentHashMap<String, Long>()

    /** 已缓存的 native 能力（未探测过返回 null）。 */
    fun cached(ip: String): PrinterCaps? = nativeCache[ip]

    /** 探测并缓存 native 能力；失败返回 null（失败后 60 秒内不重复探测，避免拖慢状态轮询）。 */
    suspend fun nativeCaps(context: Context, ip: String, port: Int): PrinterCaps? {
        if (ip.isBlank()) return null
        nativeCache[ip]?.let { return it }
        val now = System.currentTimeMillis()
        val last = lastAttempt[ip]
        if (last != null && now - last < 60_000) return null
        lastAttempt[ip] = now
        val caps = HpNativeEngine.probeCapabilities(context, ip, port) ?: return null
        nativeCache[ip] = caps
        return caps
    }

    /** 合并：native 有值时覆盖 IPP 的对应字段，其余保持 IPP。 */
    fun merge(ipp: PrinterCaps?, native: PrinterCaps?): PrinterCaps? {
        if (native == null) return ipp
        if (ipp == null) return native
        return ipp.copy(
            known = true,
            color = native.color,
            duplex = native.duplex,
            media = native.media.ifEmpty { ipp.media },
            defaultMedia = native.defaultMedia.ifBlank { ipp.defaultMedia },
            mediaTypes = native.mediaTypes.ifEmpty { ipp.mediaTypes },
            defaultMediaType = native.defaultMediaType.ifBlank { ipp.defaultMediaType },
            trays = native.trays.ifEmpty { ipp.trays },
            defaultTray = native.defaultTray.ifBlank { ipp.defaultTray },
            borderlessSupported = native.borderlessSupported || ipp.borderlessSupported,
            securePrintSupported = native.securePrintSupported || ipp.securePrintSupported,
            pinRequired = native.pinRequired || ipp.pinRequired,
            minPinLength = native.minPinLength.takeIf { it > 0 } ?: ipp.minPinLength,
            maxPinLength = native.maxPinLength.takeIf { it > 0 } ?: ipp.maxPinLength,
            colorModes = native.colorModes.ifEmpty { ipp.colorModes },
            nativeMediaSizes = native.nativeMediaSizes.ifEmpty { ipp.nativeMediaSizes },
            maxCopies = native.maxCopies,
            qualities = native.qualities.ifEmpty { ipp.qualities },
            orientations = native.orientations.ifEmpty { ipp.orientations },
            formats = (ipp.formats + native.formats).distinct(),
            capsSource = "native",
        )
    }

    fun invalidate(ip: String) {
        nativeCache.remove(ip)
    }
}
