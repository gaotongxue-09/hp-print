package com.hp.android.printplugin.support.constants;

/** JNI 契约类：被 libhpmp.so FindClass 引用，勿改名。 */
public interface ConstantsBlockedReasons {
    String BLOCKED_REASON__AUTH_REQUIRED = "authentication-required";
    String BLOCKED_REASON__BUSY = "device-busy";
    String BLOCKED_REASON__CANCELLED = "print-job-cancelled";
    String BLOCKED_REASON__CARTRIDGE_MISSING = "cartridge-missing";
    String BLOCKED_REASON__DOOR_OPEN = "cover-open";
    String BLOCKED_REASON__JAMMED = "jam";
    String BLOCKED_REASON__LOW_ON_INK = "marker-ink-almost-empty";
    String BLOCKED_REASON__LOW_ON_TONER = "marker-toner-almost-empty";
    String BLOCKED_REASON__OFFLINE = "device-offline";
    String BLOCKED_REASON__OTHER_ERROR = "other-error";
    String BLOCKED_REASON__OUT_OF_INK = "marker-ink-empty";
    String BLOCKED_REASON__OUT_OF_PAPER = "input-media-supply-empty";
    String BLOCKED_REASON__OUT_OF_TONER = "marker-toner-empty";
    String BLOCKED_REASON__REALLY_LOW_ON_INK = "marker-ink-almost-empty-probably-empty-but-not-really";
    String BLOCKED_REASON__SERVICE_REQUEST = "service-request";
    String BLOCKED_REASON__SPOOL_AREA_FULL = "spool-area-full";
    String BLOCKED_REASON__UNKNOWN = "unknown";
}
