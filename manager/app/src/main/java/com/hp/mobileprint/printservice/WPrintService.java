package com.hp.mobileprint.printservice;

import android.os.Handler;
import android.os.Looper;
import android.os.Message;

import androidx.annotation.Keep;

import com.hp.mobileprint.jni.wPrintCallbackParams;

/**
 * 只保留 JNI 依赖部分的 WPrintService 兼容壳。
 *
 * <p>原始 {@code com.hp.mobileprint.printservice.WPrintService} 是 HP 的
 * {@link android.app.Service}，负责 Messenger 协议、发现、任务调度、打印服务注册等。
 * 其中的静态内部类 {@code JobHandler} 是 libhpmp.so 唯一需要的东西：
 * nativeInit 时把 JobHandler 实例交给 native，native 之后通过
 * {@code jobCallback(int, wPrintCallbackParams)} 回调作业状态。
 *
 * <p>为了让 {@code nativeInit(long, WPrintService.JobHandler)} 的签名与原始 APK
 * 完全一致，这里保留同名类与同名内部类；JobHandler 只做"收到回调 → 抛到 Looper 线程 →
 * 交给监听者"这一件事（与原版 sendMessage(obtainMessage(7, ...)) 的处理方式相同）。
 */
public final class WPrintService {

    private WPrintService() {
    }

    /** 作业回调监听。 */
    public interface JobCallback {
        /**
         * @param type   回调类型（原版 message.what 的 arg1，与 wPrintCallbackParams.callback_id 对应）
         * @param params 状态参数
         */
        void onJobCallback(int type, wPrintCallbackParams params);
    }

    /**
     * 作业回调 Handler。名称/包路径必须与 HP 原版一致（JNI 侧按对象取方法，
     * 但保留原样可避免任何兼容性风险）。
     */
    public static final class JobHandler extends Handler {

        private static final int MSG_JOB_CALLBACK = 7;

        private final JobCallback mCallback;

        public JobHandler(Looper looper, JobCallback callback) {
            super(looper);
            this.mCallback = callback;
        }

        /**
         * native 直接调用（任意 native 线程）。方法名与签名必须保持：
         * {@code (ILcom/hp/mobileprint/jni/wPrintCallbackParams;)V}
         */
        @Keep
        private void jobCallback(int type, wPrintCallbackParams params) {
            sendMessage(obtainMessage(MSG_JOB_CALLBACK, type, 0, params));
        }

        @Override
        public void handleMessage(Message msg) {
            if (msg.what == MSG_JOB_CALLBACK) {
                if (mCallback != null && msg.obj instanceof wPrintCallbackParams) {
                    mCallback.onJobCallback(msg.arg1, (wPrintCallbackParams) msg.obj);
                }
                return;
            }
            super.handleMessage(msg);
        }
    }
}
