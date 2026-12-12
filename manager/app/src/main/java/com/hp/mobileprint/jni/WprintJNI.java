package com.hp.mobileprint.jni;

import com.hp.mobileprint.common.statusmonitor.WPrintPrinterStatusMonitor;
import com.hp.mobileprint.printservice.WPrintService;

/**
 * libhpmp.so 的 JNI 绑定。
 *
 * <p><b>本类不可改名、不可改包名、不可改任何 native 方法的名称与签名。</b>
 * libhpmp.so 用静态注册（导出符号 Java_com_hp_mobileprint_jni_WprintJNI_xxx），
 * 方法名或签名一变就 UnsatisfiedLinkError。
 *
 * <p>参数语义（对照 HP 的 mm.i 连接描述符）：
 * <ul>
 *   <li>{@code protocol}: 0=FILE(本地文件) 1=IPP 2=IPPS 3=LEGACY(9100 原始端口)</li>
 *   <li>{@code host}: 打印机 IP / 主机名</li>
 *   <li>{@code port}: 端口（IPP 631 / IPPS 443 / 老式 9100；0 表示用默认）</li>
 *   <li>{@code resourcePath}: IPP 资源路径，如 {@code /ipp/print}、{@code /ipp/printer}</li>
 *   <li>{@code deviceId}: 设备/云 ID，局域网打印传 null</li>
 *   <li>{@code user}: IPP requesting-user-name</li>
 *   <li>{@code token}: HP 云 (WPP/HPC) token，局域网打印传 null</li>
 * </ul>
 */
public final class WprintJNI {

    public static final int PROTOCOL_FILE = 0;
    public static final int PROTOCOL_IPP = 1;
    public static final int PROTOCOL_IPPS = 2;
    public static final int PROTOCOL_LEGACY = 3;

    private static volatile boolean sLoaded = false;

    public WprintJNI() {
    }

    /**
     * 按 HP 原始顺序加载 native 库（WPrintService.s()）：cjson → bsnmp → expat → cups
     * → jpeg → modpdfium → hpmp。libhpmp.so 的 DT_NEEDED 还包含 png/ssl/crypto/decrepit，
     * 由动态链接器自动解析。
     */
    public static synchronized void loadLibraries() {
        if (sLoaded) {
            return;
        }
        System.loadLibrary("hpmpcjson");
        System.loadLibrary("hpmpbsnmp");
        System.loadLibrary("hpmpexpat");
        System.loadLibrary("hpmpcups");
        System.loadLibrary("hpmpjpeg");
        try {
            System.loadLibrary("modpdfium");
        } catch (UnsatisfiedLinkError e) {
            // 原 APK 里还有 mupdf 兜底分支；本包只带 pdfium
            throw new UnsatisfiedLinkError("libmodpdfium.so not found: " + e.getMessage());
        }
        System.loadLibrary("hpmp");
        sLoaded = true;
    }

    // ======================= native 声明（勿改） =======================

    public native int nativeInit(long totalMemory, WPrintService.JobHandler jobHandler);

    public native int nativeExit();

    public native void nativeCrash();

    public native void nativeSetLogLevel(int level);

    public native void nativeSetApplicationID(String appId);

    public native void nativeSetAttrNaturalLanguage(String language);

    public native void nativeSetMediaDefault(String mediaDefault);

    public native int nativeGetCapabilities(int protocol, String host, int port, String resourcePath,
                                            String deviceId, String token,
                                            wPrintPrinterCapabilities outCaps);

    public native int nativeGetCapabilitiesStatus(int protocol, String host, int port, String resourcePath,
                                                  String deviceId, String token,
                                                  wPrintPrinterCapabilities outCaps,
                                                  wPrintCallbackParams outCallback);

    public native int nativeGetDynamicCapabilities(int protocol, String host, int port, String resourcePath,
                                                   wPrintPrinterCapabilities caps,
                                                   wPrintCallbackParams outCallback,
                                                   String[] mediaSizes, String mediaDefault);

    public native int nativeGetDefaultJobParameters(int protocol, String host, int port, String resourcePath,
                                                    String token,
                                                    wPrintJobParams outParams,
                                                    wPrintPrinterCapabilities caps);

    public native int nativeGetFinalJobParameters(int protocol, String host, int port, String resourcePath,
                                                  String token, String authzToken,
                                                  wPrintJobParams outParams,
                                                  wPrintPrinterCapabilities caps);

    public native int nativeCanPassthru(int protocol, String host, int port, String resourcePath,
                                        wPrintJobParams params, wPrintPrinterCapabilities caps,
                                        String mimeType, int[] outResult, String extra);

    public native int nativeIdentifyPrinter(int protocol, String host, int port, String resourcePath,
                                            String token,
                                            wPrintPrinterCapabilities outCaps);

    public native int nativeValidateUser(int protocol, String deviceId, String host, int port,
                                         String username, String password, String resourcePath,
                                         String token, String authzToken);

    /**
     * 提交作业。
     *
     * @param fds        已 detach 的原始文件描述符数组（native 直接 read() 这些 fd）
     * @param mimeType   文档 MIME，决定 PDF 直传还是 PDFium 渲染成 PCLm/PWG/PCL3GUI
     * @param pdfPassword PDF 密码，可为 null
     * @param token      HP 云 token，可为 null
     * @param debugDir   调试输出目录，可为 null
     * @return jobId >= 0 成功；<0 失败（-5000..-5004 PDF 相关，-7000 认证失败）
     */
    public native int nativeStartJob(int protocol, String host, int port, String username, String password,
                                     String resourcePath, String mimeType, String token,
                                     wPrintJobParams params, wPrintPrinterCapabilities caps,
                                     int[] fds, String pdfPassword, String authzToken, String debugDir);

    public native int nativeCancelJob(int jobId);

    public native int nativeResumeJob(int jobId);

    public native wPrintCallbackParams nativeGetPrinterStatus(int protocol, String host, int port,
                                                              String resourcePath, String token);

    public native long nativeMonitorStatusSetup(int protocol, String host, int port,
                                                String resourcePath, String token);

    public native void nativeMonitorStatusStart(long handle, WPrintPrinterStatusMonitor monitor);

    public native void nativeMonitorStatusStop(long handle);

    public native String nativeExtractICCProfileMetadata(String path);

    // ======================= 便捷封装 =======================

    /** 等价于原版 mm.a.u() → nativeInit。 */
    public int init(long totalMemory, WPrintService.JobHandler jobHandler) {
        return nativeInit(totalMemory, jobHandler);
    }

    /** 等价于原版 mm.a.h() → nativeGetCapabilities（同步取 IPP Get-Printer-Attributes）。 */
    public int getCapabilities(int protocol, String host, int port, String resourcePath,
                               String deviceId, String token, wPrintPrinterCapabilities caps) {
        return nativeGetCapabilities(protocol, host, port, resourcePath, deviceId, token, caps);
    }

    /** 等价于原版 mm.a.w() → nativeGetDefaultJobParameters。 */
    public int getDefaultJobParameters(int protocol, String host, int port, String resourcePath,
                                       String token, wPrintJobParams params, wPrintPrinterCapabilities caps) {
        return nativeGetDefaultJobParameters(protocol, host, port, resourcePath, token, params, caps);
    }

    /** 等价于原版 mm.a.o() → nativeGetFinalJobParameters。 */
    public int getFinalJobParameters(int protocol, String host, int port, String resourcePath,
                                     String token, String authzToken, wPrintJobParams params,
                                     wPrintPrinterCapabilities caps) {
        return nativeGetFinalJobParameters(protocol, host, port, resourcePath, token, authzToken, params, caps);
    }

    /** 等价于原版 mm.a.k() → nativeStartJob。 */
    public int startJob(int protocol, String host, int port, String username, String password,
                        String resourcePath, String mimeType, String token,
                        wPrintJobParams params, wPrintPrinterCapabilities caps, int[] fds,
                        String pdfPassword, String authzToken, String debugDir) {
        return nativeStartJob(protocol, host, port, username, password, resourcePath, mimeType, token,
                params, caps, fds, pdfPassword, authzToken, debugDir);
    }

    /** 等价于原版 mm.a.p() → nativeCancelJob。 */
    public int cancelJob(int jobId) {
        return nativeCancelJob(jobId);
    }
}
