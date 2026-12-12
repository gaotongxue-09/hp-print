package com.hp.mobileprint.jni;

import android.text.TextUtils;

import androidx.annotation.Keep;

import java.util.ArrayList;

/** 纸盒 名称↔编号 映射 —— JNI 契约类，{@code addJNIMediaTray} 由 libhpmp.so 回调。 */
public final class WPrintPaperTrayMappings {

    private static final ArrayList<Pair> mPaperTrayPairs = new ArrayList<>();

    private WPrintPaperTrayMappings() {
    }

    @Keep
    private static void addJNIMediaTray(String name, int value) {
        if (TextUtils.isEmpty(name) || value <= 0) {
            return;
        }
        Pair p = new Pair(value, name);
        if (mPaperTrayPairs.contains(p)) {
            return;
        }
        mPaperTrayPairs.add(p);
    }

    public static ArrayList<String> getAllPaperTrayNames() {
        ArrayList<String> out = new ArrayList<>();
        for (Pair p : mPaperTrayPairs) {
            out.add(p.name);
        }
        return out;
    }

    public static String getPaperTrayName(int value) {
        for (Pair p : mPaperTrayPairs) {
            if (p.value == value) {
                return p.name;
            }
        }
        return null;
    }

    public static ArrayList<String> getPaperTrayNames(int[] values, int defaultTray) {
        ArrayList<String> out = new ArrayList<>();
        for (int i = 0; values != null && i < values.length; i++) {
            String n = getPaperTrayName(values[i]);
            if (!TextUtils.isEmpty(n) && !out.contains(n)) {
                out.add(n);
            }
        }
        return out.isEmpty() ? null : out;
    }

    public static int getPaperTrayValue(String name) {
        for (Pair p : mPaperTrayPairs) {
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
