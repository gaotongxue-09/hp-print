package com.hp.mobileprint.common.statusmonitor;

import androidx.annotation.Keep;

import com.hp.mobileprint.jni.wPrintCallbackParams;
import com.hp.mobileprint.jni.wPrintPrinterCapabilities;

/**
 * 打印机状态监控回调载体 —— JNI 契约类。
 *
 * <p>libhpmp.so 通过 FindClass("com/hp/mobileprint/common/statusmonitor/WPrintPrinterStatusMonitor")
 * 找到本类，并在监控线程里调用两个私有方法：
 * {@code callbackReceiver(wPrintCallbackParams)} 与
 * {@code capabilitiesChangedReceiver(wPrintPrinterCapabilities)}。
 * 类名、方法名、签名均不可改。
 *
 * <p>原版把回调塞进 WPrintService 的 Messenger 队列再分发给各个客户端；这里直接交给监听者，
 * 传输层行为（IPP Get-Job-Attributes / Get-Printer-Attributes 轮询）完全由 native 决定。
 */
@Keep
public class WPrintPrinterStatusMonitor {

    public interface Listener {
        void onStatus(wPrintCallbackParams params);

        void onCapabilitiesChanged(wPrintPrinterCapabilities caps);
    }

    private final Listener mListener;
    private final String mAddress;
    private final String mBonjourName;
    private final String mDeviceId;
    private volatile long mHandle;

    public WPrintPrinterStatusMonitor(Listener listener, String address, String bonjourName, String deviceId) {
        this.mListener = listener;
        this.mAddress = address;
        this.mBonjourName = bonjourName;
        this.mDeviceId = deviceId;
    }

    @Keep
    private void callbackReceiver(wPrintCallbackParams params) {
        if (mListener != null && params != null) {
            mListener.onStatus(params);
        }
    }

    @Keep
    private void capabilitiesChangedReceiver(wPrintPrinterCapabilities caps) {
        if (mListener != null && caps != null) {
            mListener.onCapabilitiesChanged(caps);
        }
    }

    /** native 返回的监控句柄，供 nativeMonitorStatusStop 使用。 */
    public long getHandle() {
        return mHandle;
    }

    public void setHandle(long handle) {
        this.mHandle = handle;
    }

    public String getAddress() {
        return mAddress;
    }

    public String getBonjourName() {
        return mBonjourName;
    }

    public String getDeviceId() {
        return mDeviceId;
    }
}
