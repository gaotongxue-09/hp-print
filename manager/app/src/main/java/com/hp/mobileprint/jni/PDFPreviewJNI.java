package com.hp.mobileprint.jni;

import android.graphics.Bitmap;
import android.text.TextUtils;

import androidx.annotation.Keep;

/**
 * PDFium 预览渲染 JNI 绑定 —— 与 libhpmp.so 的 JNI 契约类。
 *
 * <p>类名、内部枚举 {@code RotationAlgorithmOptions} 的常量名与顺序都不可改：
 * libhpmp.so 会 FindClass("com/hp/mobileprint/jni/PDFPreviewJNI$RotationAlgorithmOptions")
 * 并按下标/名称取枚举值。
 *
 * <p>原版通过 Application 上的对象容器做单例；本包改为直接 new（构造器里调用 nativeInitialize）。
 */
public class PDFPreviewJNI {

    @Keep
    public static final String LANDSCAPE = "Landscape";

    @Keep
    public static final String PORTRAIT = "Portrait";

    @Keep
    private long mNativeHandle = 0;

    public enum RotationAlgorithmOptions {
        DO_NOTHING,
        SAVE__ROTATE,
        SAVE__SCALE,
        SAVE__ROTATE_SCALE,
        CLIP,
        CLIP__ROTATE,
        FIT__ROTATE,
        MAXIMIZE_SCALING__SCALE,
        MAXIMIZE_SCALING__ROTATE_SCALE
    }

    public PDFPreviewJNI() {
        nativeInitialize();
    }

    private native float nativeCalculatePrintableHeightInInches(float a, float b, float c, float d, float e);

    private native RotationAlgorithmOptions nativeCheckRotation(float width, float height);

    private native void nativeCloseFile();

    private native void nativeDestroy();

    private native void nativeDrawPage(Bitmap bitmap, int x, int y);

    private native int nativeGetCurrentPage();

    private native int nativeGetOrientation();

    private native int nativeGetPageCount();

    private native float nativeGetPageHeight();

    private native float nativeGetPageTolerance();

    private native float nativeGetPageWidth();

    private native int nativeGetPreviewQuality();

    private native void nativeInitialize();

    private native long nativeOpenFile(int fd, String password);

    private native void nativeRegisterErrorHandlerCallback(IPdfPreviewError callback);

    private native void nativeSetCurrentPage(int page);

    private native void nativeSetOrientation(int orientation);

    private native void nativeSetPreviewQuality(int quality);

    public float calculatePrintableHeight(float w, float h, float x, float y, float z) {
        return nativeCalculatePrintableHeightInInches(w, h, x, y, z);
    }

    public boolean checkClipping(float width, float height) {
        int o = nativeCheckRotation(width, height).ordinal();
        return o == 4 || o == 5;
    }

    public boolean checkRotation(float width, float height) {
        int o = nativeCheckRotation(width, height).ordinal();
        return o == 1 || o == 3 || o == 8 || o == 5 || o == 6;
    }

    public void closeFile() {
        nativeCloseFile();
    }

    public void destroy() {
        nativeDestroy();
    }

    public void drawPage(Bitmap bitmap, int x, int y) {
        nativeDrawPage(bitmap, x, y);
    }

    public int getCountPages() {
        return nativeGetPageCount();
    }

    public int getCurrentPage() {
        return nativeGetCurrentPage();
    }

    public String getOrientation() {
        return nativeGetOrientation() > 0 ? LANDSCAPE : PORTRAIT;
    }

    public float getPageHeight() {
        return nativeGetPageHeight();
    }

    public float getPageTolerance() {
        return nativeGetPageTolerance();
    }

    public float getPageWidth() {
        return nativeGetPageWidth();
    }

    public int getPreviewQuality() {
        return nativeGetPreviewQuality();
    }

    /** @param fd 已打开的 PDF fd（由调用方持有并负责关闭） */
    public long openFile(int fd, String password) {
        if (fd < 0) {
            return -1L;
        }
        return nativeOpenFile(fd, password);
    }

    public void registerErrorHandlerCallback(IPdfPreviewError callback) {
        nativeRegisterErrorHandlerCallback(callback);
    }

    public void setCurrentPage(int page) {
        nativeSetCurrentPage(page);
    }

    public void setOrientation(String orientation) {
        nativeSetOrientation(TextUtils.equals(orientation, LANDSCAPE) ? 1 : 0);
    }

    public void setPreviewQuality(int quality) {
        nativeSetPreviewQuality(quality);
    }
}
