package com.hp.ipp;

import com.hp.mobileprint.jni.wPrintCallbackParams;

/** IPP 作业状态快照（由 native 填充的 wPrintCallbackParams 转成面向使用者的形式）。 */
public final class JobState {

    public final int jobId;
    /** 如 print-job-queued / print-job-running / print-job-blocked / print-job-complete */
    public final String state;
    /** 如 job-success / job-cancelled / job-failed ...，未结束为 null */
    public final String doneResult;
    public final int currentPage;
    public final int totalPages;
    public final int copyNumber;
    public final String printerState;
    public final String[] blockedReasons;

    JobState(wPrintCallbackParams p) {
        this.jobId = p.job_id;
        this.state = p.job_state_str;
        this.doneResult = p.job_done_result_str;
        this.currentPage = p.current_page;
        this.totalPages = p.total_pages;
        this.copyNumber = p.copy_num;
        this.printerState = p.printer_state_str;
        this.blockedReasons = p.getBlockedReasons();
    }

    public boolean isDone() {
        return doneResult != null && doneResult.length() > 0;
    }

    public boolean isSuccess() {
        return "job-success".equals(doneResult);
    }

    /** 打印中（排队或正在出纸）。 */
    public boolean isActive() {
        return "print-job-queued".equals(state) || "print-job-running".equals(state);
    }

    /** 被卡住（缺纸、卡纸、门开…），原因见 {@link #blockedReasons}。 */
    public boolean isBlocked() {
        return "print-job-blocked".equals(state);
    }

    /** 0~100；总页数未知时返回 -1。 */
    public int getProgressPercent() {
        if (totalPages <= 0) {
            return -1;
        }
        int p = currentPage * 100 / totalPages;
        return p > 100 ? 100 : p;
    }

    @Override
    public String toString() {
        return "JobState{id=" + jobId + ", state=" + state + ", done=" + doneResult
                + ", page=" + currentPage + "/" + totalPages + '}';
    }
}
