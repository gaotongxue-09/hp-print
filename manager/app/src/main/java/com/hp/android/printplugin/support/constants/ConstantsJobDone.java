package com.hp.android.printplugin.support.constants;

/** JNI 契约类：被 libhpmp.so FindClass 引用，勿改名。 */
public interface ConstantsJobDone {
    String JOB_DONE_CANCELLED = "job-cancelled";
    String JOB_DONE_CORRUPT = "job-corrupt";
    String JOB_DONE_ERROR = "job-failed";
    String JOB_DONE_FAILED_AUTH = "job-failed-auth";
    String JOB_DONE_OK = "job-success";
    String JOB_DONE_OTHER = "job-result-unknown";
}
