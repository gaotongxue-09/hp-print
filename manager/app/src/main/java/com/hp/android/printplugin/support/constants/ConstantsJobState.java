package com.hp.android.printplugin.support.constants;

/** JNI 契约类：被 libhpmp.so FindClass 引用，勿改名。 */
public interface ConstantsJobState {
    String JOB_STATE_BLOCKED = "print-job-blocked";
    String JOB_STATE_DONE = "print-job-complete";
    String JOB_STATE_OTHER = "print-job-unknown";
    String JOB_STATE_QUEUED = "print-job-queued";
    String JOB_STATE_RUNNING = "print-job-running";
}
