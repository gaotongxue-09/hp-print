package com.hp.android.printplugin.support.constants;

/** JNI 契约类：被 libhpmp.so FindClass 引用，勿改名。 */
public interface ConstantsPrinterState {
    String PRINTER_STATE_BLOCKED = "print-state-blocked";
    String PRINTER_STATE_IDLE = "print-state-idle";
    String PRINTER_STATE_RUNNING = "print-state-running";
    String PRINTER_STATE_UNKNOWN = "print-state-unknown";
}
