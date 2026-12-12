package com.hp.mobileprint.jni;

import android.text.TextUtils;

import androidx.annotation.Keep;

import java.util.ArrayList;

/**
 * 纸张尺寸 名称↔编号 映射 —— JNI 契约类。
 *
 * <p>libhpmp.so 在解析 IPP media-supported 时回调 {@code addJNIMediaSize(String, int)}
 * 把打印机自报的尺寸名注册进来，随后 Java 侧用名称/编号互查。类名与方法名不可改。
 */
public final class WPrintPaperSizeMappings {

    private static final ArrayList<Pair> mPaperSizePairs = new ArrayList<>();

    private WPrintPaperSizeMappings() {
    }

    @Keep
    private static void addJNIMediaSize(String name, int value) {
        if (TextUtils.isEmpty(name) || value <= 0) {
            return;
        }
        Pair p = new Pair(value, name);
        if (mPaperSizePairs.contains(p)) {
            return;
        }
        mPaperSizePairs.add(p);
    }

    public static ArrayList<String> getAllPaperSizeNames() {
        ArrayList<String> out = new ArrayList<>();
        for (Pair p : mPaperSizePairs) {
            out.add(p.name);
        }
        return out;
    }

    public static String getPaperSizeName(int value) {
        for (Pair p : mPaperSizePairs) {
            if (p.value == value) {
                return p.name;
            }
        }
        return null;
    }

    public static ArrayList<String> getPaperSizeNames(int[] values) {
        ArrayList<String> out = new ArrayList<>();
        for (int i = 0; values != null && i < values.length; i++) {
            String n = getPaperSizeName(values[i]);
            if (!TextUtils.isEmpty(n) && !out.contains(n)) {
                out.add(n);
            }
        }
        return out.isEmpty() ? null : out;
    }

    public static int getPaperSizeValue(String name) {
        for (Pair p : mPaperSizePairs) {
            if (p.name.equals(name)) {
                return p.value;
            }
        }
        return -1;
    }

    private static final class Pair {
        final int value;
        final String name;

        Pair(int value, String name) {
            this.value = value;
            this.name = name;
        }

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof Pair)) {
                return false;
            }
            Pair other = (Pair) o;
            return other.value == value && other.name.equals(name);
        }

        @Override
        public int hashCode() {
            return value ^ name.hashCode();
        }
    }
}
