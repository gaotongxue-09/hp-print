package com.hp.ipp;

/**
 * 打印链路异常。
 *
 * <p><b>关于 {@link #getCode()} 的准确性</b>：libhpmp.so 的 JNI 入口失败时返回
 * <b>负整数</b>，但 HP <b>没有公开错误码表</b>（已在整个 APK 的 dex 与 libhpmp 的 .rodata
 * 里确认：既无 {@code -5000} 一类常量，也没有 {@code WPRINT_ERR_*} 之类的字符串表）。
 * 因此这里 <b>不做数值到原因的猜测</b>，只把原始 code 原样带出，便于对照 native 日志
 * ({@code adb logcat -s hpmp}) 定位。业务侧判成功/失败一律用 {@code code < 0}。
 *
 * <p>早期版本里 {@code -5000/-7000} 那几个常量是错的（凭印象写的），已删除；
 * 如果你的代码引用过它们，请改为判断 {@code getCode() < 0} 并读 {@code getMessage()}。
 */
public class HpPrintException extends Exception {

    private final int code;

    public HpPrintException(int code, String message) {
        super(message + " (native code=" + code + ")");
        this.code = code;
    }

    public HpPrintException(int code, String message, Throwable cause) {
        super(message + " (native code=" + code + ")", cause);
        this.code = code;
    }

    /** native 返回的原始错误码；本地错误（如文件打不开）为 -1。 */
    public int getCode() {
        return code;
    }

    /**
     * 错误码 → 可读原因。
     *
     * <p>HP 未公开映射表，这里恒返回 {@code null}；保留该方法是给上层一个稳定的
     * 扩展点（若你从 native 日志里总结出某些 code 的固定含义，可以在此补充）。
     */
    public static String describe(int code) {
        return null;
    }

    /** {@code code < 0} 时抛异常。 */
    public static void check(int code, String what) throws HpPrintException {
        if (code < 0) {
            String d = describe(code);
            throw new HpPrintException(code, d == null ? (what + " 失败") : (what + " 失败: " + d));
        }
    }
}
