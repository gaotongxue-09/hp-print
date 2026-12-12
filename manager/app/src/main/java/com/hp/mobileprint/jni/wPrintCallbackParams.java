package com.hp.mobileprint.jni;

import android.text.TextUtils;

import java.util.ArrayList;

/**
 * 作业/打印机状态回调载体 —— JNI 契约类。
 *
 * <p>libhpmp.so 在 nativeStartJob / nativeGetPrinterStatus / 状态监控线程中创建该对象
 * 并逐字段回填（GetFieldID），随后通过 jobCallback / callbackReceiver 回调给 Java。
 * 字段名与类型必须与 HP Print Service 26.4.1.6916 完全一致。
 *
 * <p>*_str 系列字段由 native 用 ConstantsJobState / ConstantsJobDone /
 * ConstantsPrinterState / ConstantsBlockedReasons 里的字符串填充。
 */
public final class wPrintCallbackParams {

    public int blocked_reasons;
    public int callback_id;
    public int copy_num;
    public int corrupted_file;
    public int current_media_sheet;
    public int current_page;
    public String device_identifier;
    public int job_done_result;
    public int job_id;
    public int job_state;
    public int page_end_offset;
    public int page_num;
    public boolean page_start_info;
    public int page_total_update;
    public String printer_make_model;
    public int total_pages;
    public float total_printed_area;
    public String printer_state_str = null;
    public String printer_state_raw_str = null;
    public String job_state_str = null;
    public String job_done_result_str = null;
    public String[] blocked_reasons_strings = null;
    public String[] blocked_reasons_raw_strings = null;

    public String getJobID() {
        return Integer.toString(this.job_id);
    }

    public String getJobState() {
        return this.job_state_str;
    }

    public String getPrinterState() {
        return this.printer_state_str;
    }

    public boolean isJobDone() {
        return !TextUtils.isEmpty(this.job_done_result_str);
    }

    /** 便捷访问：被打印机挡住的全部原因（去重、去空）。 */
    public String[] getBlockedReasons() {
        String[] src = this.blocked_reasons_strings;
        if (src == null || src.length == 0) {
            return new String[0];
        }
        ArrayList<String> out = new ArrayList<>();
        for (String s : src) {
            if (!TextUtils.isEmpty(s) && !out.contains(s)) {
                out.add(s);
            }
        }
        return out.toArray(new String[0]);
    }

    @Override
    public String toString() {
        return "wPrintCallbackParams{job=" + job_id
                + ", job_state=" + job_state_str
                + ", job_done=" + job_done_result_str
                + ", printer_state=" + printer_state_str
                + ", page=" + current_page + "/" + total_pages
                + ", copy=" + copy_num + '}';
    }
}
