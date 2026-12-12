package com.hp.ipp;

import android.content.Context;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.text.TextUtils;
import android.util.Log;

import com.hp.mobileprint.jni.WprintJNI;
import com.hp.mobileprint.jni.wPrintCallbackParams;
import com.hp.mobileprint.jni.wPrintJobParams;
import com.hp.mobileprint.jni.wPrintPrinterCapabilities;
import com.hp.mobileprint.common.statusmonitor.WPrintPrinterStatusMonitor;

import java.io.File;
import java.io.IOException;
import java.util.List;

/**
 * 一台已建立会话的打印机。
 *
 * <p>提交作业的调用顺序与 HP 原版 om/q.java 完全一致：
 * <pre>
 * new wPrintJobParams(defaults, is_designjet)   // 复制打印机默认参数
 * opts.applyTo(...)                             // 覆盖用户选择
 * nativeGetFinalJobParameters                   // 让 native 做最终校验/补齐
 * nativeValidateUser                            // 仅当打印机要求用户认证
 * nativeStartJob(fds, mime, ...)                // 传 fd，native 自己读文档
 * </pre>
 *
 * 文档格式的抉择（PDF 直传 / PDFium → PCLm / PWG-Raster / PCL3GUI）全部发生在
 * nativeStartJob 内部，依据是打印机的 document-format-supported 与
 * canPrintPDF / canPrintPCL / canPrintPWGRaster 三个判定；Java 侧只负责给对 MIME。
 */
public final class HpPrinter {

    private static final String TAG = "HpPrinter";

    public static final String MIME_PDF = "application/pdf";

    private final HpPrintTransport transport;
    private final PrinterAddress address;
    private final wPrintPrinterCapabilities caps;
    private final wPrintJobParams defaults;

    private WPrintPrinterStatusMonitor monitor;
    private long monitorHandle;

    HpPrinter(HpPrintTransport transport, PrinterAddress address,
              wPrintPrinterCapabilities caps, wPrintJobParams defaults) {
        this.transport = transport;
        this.address = address;
        this.caps = caps;
        this.defaults = defaults;
    }

    public PrinterAddress address() {
        return address;
    }

    public wPrintPrinterCapabilities capabilities() {
        return caps;
    }

    public wPrintJobParams defaults() {
        return defaults;
    }

    public String getName() {
        return caps.printer_name;
    }

    public String getMakeAndModel() {
        return caps.printer_make;
    }

    public String getUuid() {
        return caps.printer_uuid;
    }

    /** 打印机自报支持的 document-format 列表。 */
    public String[] getSupportedMimeTypes() {
        return caps.supported_mime_types;
    }

    /** 是否支持 PDF 原样直传（读的是 native 解析出的 document-format-supported）。 */
    public boolean supportsPdfPassthru() {
        String[] types = caps.supported_mime_types;
        if (types == null) {
            return false;
        }
        for (String t : types) {
            if (MIME_PDF.equalsIgnoreCase(t)) {
                return true;
            }
        }
        return false;
    }

    public wPrintCallbackParams getStatus() {
        return transport.jni().nativeGetPrinterStatus(address.protocol, address.host, address.port,
                address.resourcePath, address.token);
    }

    // ===================== 打印 =====================

    /** 按内容解析出的 MIME 打印单个文档。 */
    public PrintJobHandle print(Uri uri, PrintOptions options) throws HpPrintException {
        String mime = resolveMime(uri);
        return print(java.util.Collections.singletonList(uri), mime, options);
    }

    /** 打印 PDF（MIME 固定为 application/pdf，允许 native 直传）。 */
    public PrintJobHandle printPdf(Uri uri, PrintOptions options) throws HpPrintException {
        return print(java.util.Collections.singletonList(uri), MIME_PDF, options);
    }

    /**
     * 提交作业。
     *
     * @param uris    文档 URIs（可多个，native 按 docs 顺序处理成一份作业）
     * @param mime    文档 MIME；传 null 时按第一个 URI 推断，全部为 PDF 时用 application/pdf
     * @param options 选项，可为 null
     * @return 作业句柄
     */
    public PrintJobHandle print(List<Uri> uris, String mime, PrintOptions options)
            throws HpPrintException {
        if (uris == null || uris.isEmpty()) {
            throw new IllegalArgumentException("uris is empty");
        }
        Context ctx = transport.context();
        String useMime = mime;
        if (TextUtils.isEmpty(useMime)) {
            useMime = resolveMime(uris.get(0));
        }
        boolean allPdf = true;
        for (Uri u : uris) {
            if (!MIME_PDF.equalsIgnoreCase(resolveMime(u))) {
                allPdf = false;
                break;
            }
        }
        if (allPdf) {
            useMime = MIME_PDF;
        }

        int[] fds;
        try {
            fds = new int[uris.size()];
            for (int i = 0; i < uris.size(); i++) {
                ParcelFileDescriptor pfd = ctx.getContentResolver().openFileDescriptor(uris.get(i), "r");
                if (pfd == null) {
                    throw new IOException("open failed: " + uris.get(i));
                }
                // 与原版一致：detachFd() 把原始 fd 交给 native，随后关闭 PFD 包装
                fds[i] = pfd.detachFd();
                pfd.close();
            }
        } catch (IOException e) {
            throw new HpPrintException(-1, "无法读取待打印文件: " + e.getMessage(), e);
        }
        return submit(fds, useMime, options);
    }

    /**
     * 作业提交的实际实现（fd 已就绪）。{@link #print} / {@link #printFile} 都走这里，
     * 顺序与 HP 原版 om/q.java 一致，不要调整。
     */
    private PrintJobHandle submit(int[] fds, String useMime, PrintOptions options)
            throws HpPrintException {
        WprintJNI jni = transport.jni();
        wPrintJobParams params = new wPrintJobParams(defaults, caps.is_designjet);
        params.pcl_override = 0;
        if (options != null) {
            options.applyTo(params, caps);
        }
        if (!params.enable_pin_printing) {
            params.enable_pin_printing = caps.password_required;
        }
        if (TextUtils.isEmpty(params.job_name)) {
            params.job_name = params.document_name;
        }

        int rc = jni.nativeGetFinalJobParameters(address.protocol, address.host, address.port,
                address.resourcePath, address.token, address.authzToken, params, caps);
        HpPrintException.check(rc, "nativeGetFinalJobParameters");

        if (caps.is_user_auth_required && TextUtils.isEmpty(params.file_url)) {
            rc = jni.nativeValidateUser(address.protocol, address.deviceId, address.host, address.port,
                    params.userName, options == null ? null : options.pinCode,
                    address.resourcePath, address.token, address.authzToken);
            HpPrintException.check(rc, "nativeValidateUser");
        }

        int jobId = jni.nativeStartJob(address.protocol, address.host, address.port,
                params.userName, null, address.resourcePath, useMime, address.token,
                params, caps, fds, params.pdfPassword, address.authzToken, null);

        if (jobId < 0) {
            String d = HpPrintException.describe(jobId);
            throw new HpPrintException(jobId, d == null ? "提交作业失败" : d);
        }
        Log.d(TAG, "job submitted: id=" + jobId + ", mime=" + useMime + ", docs=" + fds.length);
        return new PrintJobHandle(transport, this, jobId);
    }

    /**
     * 直接打印应用私有目录里的文件（自己生成 PDF 时最常用，不需要 ContentProvider）。
     *
     * @param file    已存在的文件
     * @param mime    {@code application/pdf} / {@code image/jpeg} / {@code application/octet-stream}
     * @param options 可为 null
     */
    public PrintJobHandle printFile(File file, String mime, PrintOptions options)
            throws HpPrintException {
        if (file == null || !file.isFile()) {
            throw new HpPrintException(-1, "文件不存在: " + file);
        }
        int fd;
        try {
            ParcelFileDescriptor pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
            fd = pfd.detachFd();
            pfd.close();
        } catch (IOException e) {
            throw new HpPrintException(-1, "打开文件失败: " + e.getMessage(), e);
        }
        return submit(new int[]{fd}, TextUtils.isEmpty(mime) ? MIME_PDF : mime, options);
    }

    /** 让 native 判断某 MIME 能否直传。>0 可直传，0/<0 需要本地渲染。 */
    public int canPassthru(String mime) {
        return transport.canPassthru(this, mime);
    }

    public boolean cancel(int jobId) {
        return transport.jni().nativeCancelJob(jobId) >= 0;
    }

    /** 恢复被暂停（blocked 且可恢复）的作业。 */
    public boolean resume(int jobId) {
        return transport.jni().nativeResumeJob(jobId) >= 0;
    }

    // ===================== 状态监控 =====================

    /**
     * 开始轮询打印机状态（native 内部按 IPP Get-Printer-Attributes / Get-Job-Attributes 周期查询）。
     */
    public synchronized void startStatusMonitor(WPrintPrinterStatusMonitor.Listener listener) {
        stopStatusMonitor();
        monitor = new WPrintPrinterStatusMonitor(listener, address.toUri(), null, address.deviceId);
        monitorHandle = transport.jni().nativeMonitorStatusSetup(address.protocol, address.host,
                address.port, address.resourcePath, address.token);
        monitor.setHandle(monitorHandle);
        transport.jni().nativeMonitorStatusStart(monitorHandle, monitor);
    }

    public synchronized void stopStatusMonitor() {
        if (monitor != null) {
            transport.jni().nativeMonitorStatusStop(monitorHandle);
            monitor = null;
            monitorHandle = 0L;
        }
    }

    private String resolveMime(Uri uri) {
        Context ctx = transport.context();
        String type = null;
        try {
            type = ctx.getContentResolver().getType(uri);
        } catch (Throwable ignored) {
        }
        if (TextUtils.isEmpty(type)) {
            String path = uri.getLastPathSegment();
            if (path != null && path.toLowerCase(java.util.Locale.US).endsWith(".pdf")) {
                type = MIME_PDF;
            } else {
                type = "application/octet-stream";
            }
        }
        return type;
    }

    @Override
    public String toString() {
        return "HpPrinter{" + (caps.printer_name == null ? address.host : caps.printer_name)
                + ", " + address.protocolName() + "}";
    }
}
