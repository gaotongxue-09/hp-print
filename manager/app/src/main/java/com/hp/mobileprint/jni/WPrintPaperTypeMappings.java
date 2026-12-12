package com.hp.mobileprint.jni;

import android.text.TextUtils;

import androidx.annotation.Keep;

import java.util.ArrayList;

/** 纸张类型 名称↔编号 映射 —— JNI 契约类，{@code addJNIMediaType} 由 libhpmp.so 回调。 */
public final class WPrintPaperTypeMappings {

    private static final ArrayList<Pair> mPaperTypePairs = new ArrayList<>();

    private WPrintPaperTypeMappings() {
    }

    @Keep
    private static void addJNIMediaType(String name, int value) {
        if (TextUtils.isEmpty(name) || value < 0) {
            return;
        }
        Pair p = new Pair(value, name);
        if (mPaperTypePairs.contains(p)) {
            return;
        }
        mPaperTypePairs.add(p);
    }

    public static ArrayList<String> getAllPaperTypeNames() {
        ArrayList<String> out = new ArrayList<>();
        for (Pair p : mPaperTypePairs) {
            out.add(p.name);
        }
        return out;
    }

    public static String getPaperTypeName(int value) {
        for (Pair p : mPaperTypePairs) {
            if (p.value == value) {
                return p.name;
            }
        }
        return null;
    }

    public static ArrayList<String> getPaperTypeNames(int[] values) {
        ArrayList<String> out = new ArrayList<>();
        for (int i = 0; values != null && i < values.length; i++) {
            String n = getPaperTypeName(values[i]);
            if (!TextUtils.isEmpty(n) && !out.contains(n)) {
                out.add(n);
            }
        }
        return out.isEmpty() ? null : out;
    }

    public static int getPaperTypeValue(String name) {
        for (Pair p : mPaperTypePairs) {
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
