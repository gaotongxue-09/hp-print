package com.hpprint.app.data.ipp

/**
 * HP 原生引擎（libhpmp）。
 *
 * 自本版本起固定启用：拍照/文档统一走原生通道，`UNAVAILABLE` 时才回退 IPP，
 * 不再向用户暴露开关。保留该对象是为了将来需要临时降级时少改一处。
 */
object HpEngineSettings {

    /** 恒为 true：软件默认走 HP 通道。 */
    @Suppress("UNUSED_PARAMETER")
    fun setEnabled(enabled: Boolean) = Unit

    fun isEnabled(): Boolean = true
}
