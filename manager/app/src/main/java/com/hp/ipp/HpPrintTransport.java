package com.hp.ipp;

import android.app.ActivityManager;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.os.HandlerThread;
import android.text.TextUtils;
import android.util.Log;

import com.hp.mobileprint.jni.WprintJNI;
import com.hp.mobileprint.jni.wPrintCallbackParams;
import com.hp.mobileprint.jni.wPrintPrinterCapabilities;
import com.hp.mobileprint.printservice.WPrintService;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * HP 打印传输层入口。
 *
 * <p>负责三件事，全部与 HP 原版一致：
 * <ol>
 *   <li>按原版顺序加载 libhpmp 依赖链并调用 {@code nativeInit}（对应 WPrintService.r()）</li>
 *   <li>构建连接、取能力、取默认作业参数（对应 om.b.V() / om.b.O()，含 ipp→ipps→legacy 回退链）</li>
 *   <li>提交作业并把 native 的 {@code jobCallback} 分发给监听者（对应 WPrintService.JobHandler）</li>
 * </ol>
 *
 * 用法：
 * <pre>
 * HpPrintTransport t = HpPrintTransport.get();
 * t.init(context);                                  // 建议在 Application 或首个使用点调用
 * HpPrinter printer = t.open(PrinterAddress.ipp("192.168.1.20"));
 * printer.print(pdfUri, new PrintOptions().copies(2));
 * </pre>
 */
public final class HpPrintTransport implements WPrintService.JobCallback {

    private static final String TAG = "HpPrintTransport";

    /** 原版无自定义时使用的 application id（strings.xml: wprint_application_id）。 */
    public static final String DEFAULT_APPLICATION_ID = "wPrintAndroidLib";
    /** 原版默认纸张（strings.xml: default_media_size_name）。 */
    public static final String DEFAULT_MEDIA_SIZE = "iso_a4_210x297mm";

    public interface JobListener {
        /**
         * 作业状态更新。回调在内部 HandlerThread 上，不要做耗时操作。
         *
         * @param jobId native 返回的作业号
         * @param state 状态快照
         */
        void onJobUpdate(int jobId, JobState state);
    }

    private static final HpPrintTransport INSTANCE = new HpPrintTransport();

    private final WprintJNI jni = new WprintJNI();
    private final List<JobListener> listeners = new CopyOnWriteArrayList<>();

    private Context appContext;
    private HandlerThread workerThread;
    private WPrintService.JobHandler jobHandler;
    private volatile boolean ready;

    private HpPrintTransport() {
    }

    public static HpPrintTransport get() {
        return INSTANCE;
    }

    /** 幂等初始化：加载 so + nativeInit + application id + 默认纸张。 */
    public synchronized void init(Context context) {
        init(context, DEFAULT_APPLICATION_ID, DEFAULT_MEDIA_SIZE);
    }

    /**
     * 幂等初始化（可自定义 application id / 默认纸张）。
     *
     * @param applicationId 会写进 IPP 的 {@code requested-attributes} 与日志前缀，
     *                      保持默认即可；原版用的是 strings.xml 里的 {@code wPrint_application_id}
     * @param defaultMedia  nativeSetMediaDefault，例如 {@code iso_a4_210x297mm}、{@code na_letter_8.5x11in}
     */
    public synchronized void init(Context context, String applicationId, String defaultMedia) {
        if (ready) {
            return;
        }
        Context ctx = context.getApplicationContext();
        appContext = ctx == null ? context : ctx;

        WprintJNI.loadLibraries();

        workerThread = new HandlerThread("hpmp-worker");
        workerThread.start();
        jobHandler = new WPrintService.JobHandler(workerThread.getLooper(), this);

        ApplicationInfo ai = appContext.getApplicationInfo();
        // 原版：debuggable → 2，否则 7
        int logLevel = (ai.flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0 ? 2 : 7;
        jni.nativeSetLogLevel(logLevel);

        long totalMem = 0L;
        try {
            ActivityManager am = (ActivityManager) appContext.getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                totalMem = mi.totalMem;
            }
        } catch (Throwable t) {
            Log.w(TAG, "read total memory failed", t);
        }

        int rc = jni.nativeInit(totalMem, jobHandler);
        if (rc < 0) {
            throw new IllegalStateException("nativeInit failed, code=" + rc);
        }
        jni.nativeSetApplicationID(TextUtils.isEmpty(applicationId) ? DEFAULT_APPLICATION_ID : applicationId);
        jni.nativeSetMediaDefault(TextUtils.isEmpty(defaultMedia) ? DEFAULT_MEDIA_SIZE : defaultMedia);
        ready = true;
    }

    public boolean isReady() {
        return ready;
    }

    Context context() {
        return appContext;
    }

    WprintJNI jni() {
        return jni;
    }

    public void addJobListener(JobListener l) {
        if (l != null && !listeners.contains(l)) {
            listeners.add(l);
        }
    }

    public void removeJobListener(JobListener l) {
        listeners.remove(l);
    }

    @Override
    public void onJobCallback(int type, wPrintCallbackParams params) {
        if (params == null) {
            return;
        }
        JobState state = new JobState(params);
        for (JobListener l : listeners) {
            try {
                l.onJobUpdate(params.job_id, state);
            } catch (Throwable t) {
                Log.w(TAG, "listener threw", t);
            }
        }
    }

    /**
     * 建立到打印机的会话：取能力 + 取默认作业参数。
     * 协议回退顺序与 HP 的 om.b.O() 相同：失败时 ipp→ipps→ipps:443 / ipps→ipp:631 → 最后退到 9100。
     *
     * @throws HpPrintException 所有协议都连不上
     */
    public HpPrinter open(PrinterAddress address) throws HpPrintException {
        ensureReady();
        // 原版 om.b.V() 在取能力前先设一次自然语言，影响 printer_strings_uri 的本地化
        try {
            jni.nativeSetAttrNaturalLanguage(java.util.Locale.getDefault().getLanguage());
        } catch (Throwable t) {
            Log.w(TAG, "nativeSetAttrNaturalLanguage failed", t);
        }

        wPrintPrinterCapabilities caps = new wPrintPrinterCapabilities();
        PrinterAddress working = address;

        int rc = jni.nativeGetCapabilities(working.protocol, working.host, working.port,
                working.resourcePath, working.deviceId, working.token, caps);

        if (rc < 0) {
            if (working.protocol == PrinterAddress.PROTOCOL_IPP) {
                working = working.withProtocol(PrinterAddress.PROTOCOL_IPPS);
                rc = jni.nativeGetCapabilities(working.protocol, working.host, working.port,
                        working.resourcePath, working.deviceId, working.token, caps);
                if (rc < 0) {
                    working = working.withPort(PrinterAddress.PORT_IPPS);
                    rc = jni.nativeGetCapabilities(working.protocol, working.host, working.port,
                            working.resourcePath, working.deviceId, working.token, caps);
                }
            } else if (working.protocol == PrinterAddress.PROTOCOL_IPPS) {
                working = working.withProtocol(PrinterAddress.PROTOCOL_IPP)
                        .withPort(PrinterAddress.PORT_IPP);
                rc = jni.nativeGetCapabilities(working.protocol, working.host, working.port,
                        working.resourcePath, working.deviceId, working.token, caps);
            }
            if (rc < 0) {
                working = PrinterAddress.legacy(address.host);
                rc = jni.nativeGetCapabilities(working.protocol, working.host, working.port,
                        working.resourcePath, working.deviceId, working.token, caps);
            }
        }
        if (rc < 0) {
            String reason = HpPrintException.describe(rc);
            throw new HpPrintException(rc, reason == null
                    ? ("无法与打印机 " + address.host + " 建立 IPP 会话") : reason);
        }

        com.hp.mobileprint.jni.wPrintJobParams defaults = new com.hp.mobileprint.jni.wPrintJobParams();
        rc = jni.nativeGetDefaultJobParameters(working.protocol, working.host, working.port,
                working.resourcePath, working.token, defaults, caps);
        if (rc < 0) {
            throw new HpPrintException(rc, "读取打印机默认作业参数失败");
        }
        return new HpPrinter(this, working, caps, defaults);
    }

    /**
     * 询问 printer 是否接受某 MIME 直传（不转换）。返回值语义同 nativeCanPassthru：
     * {@code >0} 可直传，{@code 0}/{@code <0} 需要本地渲染。
     */
    public int canPassthru(HpPrinter printer, String mimeType) {
        ensureReady();
        com.hp.mobileprint.jni.wPrintJobParams probe =
                new com.hp.mobileprint.jni.wPrintJobParams(printer.defaults(), printer.capabilities().is_designjet);
        PrinterAddress a = printer.address();
        return jni.nativeCanPassthru(a.protocol, a.host, a.port, a.resourcePath,
                probe, printer.capabilities(), mimeType, null, probe.pdfPassword);
    }

    /** 释放 native 资源（一般不必调用，除非进程内确定不再打印）。 */
    public synchronized void shutdown() {
        if (!ready) {
            return;
        }
        try {
            jni.nativeExit();
        } catch (Throwable t) {
            Log.w(TAG, "nativeExit failed", t);
        }
        ready = false;
        if (workerThread != null) {
            workerThread.quitSafely();
            workerThread = null;
        }
    }

    private void ensureReady() {
        if (!ready) {
            throw new IllegalStateException("HpPrintTransport.init(context) 必须先调用");
        }
    }
}
