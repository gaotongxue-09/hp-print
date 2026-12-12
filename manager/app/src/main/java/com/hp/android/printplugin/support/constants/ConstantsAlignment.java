package com.hp.android.printplugin.support.constants;

/**
 * 从 HP Print Service (com.hp.printercontrol 26.4.1.6916) libhpmp.so 的 JNI 契约中原样保留。
 * libhpmp.so 通过 FindClass("com/hp/android/printplugin/support/constants/ConstantsAlignment")
 * 读取这些常量，类名/字段名不可更改。
 */
public interface ConstantsAlignment {
    int ALIGN_CENTER = 17;
    int ALIGN_CENTER_HORIZONTAL = 1;
    int ALIGN_CENTER_HORIZONTAL_ON_ORIENTATION = 7;
    int ALIGN_CENTER_VERTICIAL = 16;
}
