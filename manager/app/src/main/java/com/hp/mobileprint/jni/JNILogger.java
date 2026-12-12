package com.hp.mobileprint.jni;

import android.util.Log;

import androidx.annotation.Keep;

/**
 * libhpmp.so 的日志出口 —— JNI 契约类。
 *
 * <p>native 侧通过 FindClass("com/hp/mobileprint/jni/JNILogger") +
 * GetStaticMethodID("log", "(ILjava/lang/String;)V") 输出日志，类名/方法名/签名不可改。
 *
 * <p>原始实现走 HP 自己的 timber 封装，这里换成 android.util.Log，行为等价。
 */
@Keep
public class JNILogger {

    private static final String TAG = "WPRINTJNI";

    private JNILogger() {
    }

    @Keep
    public static void log(int level, String message) {
        switch (level) {
            case 2: // VERBOSE
                Log.v(TAG, message);
                break;
            case 4: // INFO
                Log.i(TAG, message);
                break;
            case 5: // WARN
                Log.w(TAG, message);
                break;
            case 6: // ERROR
                Log.e(TAG, message);
                break;
            case 7: // ASSERT
                Log.wtf(TAG, message);
                break;
            default:
                Log.d(TAG, message);
                break;
        }
    }
}
