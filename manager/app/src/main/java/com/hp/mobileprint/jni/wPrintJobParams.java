package com.hp.mobileprint.jni;

import android.os.Build;

/**
 * 打印作业参数载体 —— JNI 契约类。
 *
 * <p>libhpmp.so 用 GetFieldID(obj, "字段名", "签名") 直接读写下列 <b>public</b> 字段，
 * 因此字段名、字段类型、字段集合必须与 HP Print Service 26.4.1.6916 完全一致，不可增删改名。
 * 原始类中的 Bundle 转换方法（getJobParams/updateJobParams）属于 HP 打印服务的 UI 层，
 * 与 IPP 传输无关，已被移除；构建参数请使用 {@code com.hp.ipp.PrintJobParams}。
 */
public final class wPrintJobParams {

    public float actual_size_height;
    public int actual_size_unit;
    public float actual_size_width;
    public int alignment;
    public int borderless;
    public int color_space;
    public boolean disable_passthru;
    public String doc_format_url;
    public String document_category;
    public String document_name;
    public boolean document_scaling;
    public int duplex;
    public boolean enable_pin_printing;
    public String file_url;
    public boolean fill_page;
    public boolean fit_to_page;
    public boolean is_designjet;
    public int job_impressions;
    public float job_margin_bottom;
    public float job_margin_left;
    public float job_margin_right;
    public float job_margin_top;
    public String job_name;
    public int job_password_encryption;
    public boolean media_ready_used;
    public int media_size;
    public int media_tray;
    public int media_type;
    public String media_type_name;
    public int multi_doc_handling;
    /**
     * 原生结构体句柄。由 native 侧创建（NewByteArray + 存放 native 指针），
     * Java 侧只持有引用，禁止自行赋值或修改内容。
     */
    public byte[] nativeData;
    public int num_copies;
    public int orientation_requested;
    public float page_height;
    public float page_margin_bottom;
    public float page_margin_left;
    public float page_margin_right;
    public float page_margin_top;
    public String page_range;
    public float page_width;
    public int paper_length_used;
    public int paper_width_used;
    public int pcl_override;
    public int pcl_type;
    public int pclm_compression;
    public String pdfPassword;
    public String pin_printing_job_password;
    public boolean pin_printing_required;
    public boolean pin_printing_supported;
    public String print_format;
    public int print_resolution;
    public int printable_height;
    public int printable_width;
    public boolean private_pickup_setting;
    public boolean private_pickup_supported;
    public int quality;
    public int render_flags;
    public String requesting_user_name;
    public int rotate_content;
    public int selected_protocol;
    public boolean use_job_page_size_for_blank_page;
    public String userName;
    public int x_dimension;
    public int y_dimension;

    public wPrintJobParams() {
        this.alignment = 0;
        this.page_range = null;
        this.document_category = null;
        this.job_name = null;
        this.document_name = null;
        this.userName = null;
        this.pdfPassword = null;
        this.nativeData = null;
        this.pcl_type = 0;
        this.media_ready_used = false;
        this.enable_pin_printing = false;
        this.pin_printing_supported = false;
        this.pin_printing_required = false;
        this.pin_printing_job_password = null;
        this.requesting_user_name = null;
        this.actual_size_width = 0.0f;
        this.actual_size_height = 0.0f;
        this.actual_size_unit = 0;
        this.job_impressions = 0;
        this.private_pickup_setting = false;
        this.private_pickup_supported = false;
        this.print_format = null;
        this.selected_protocol = -1;
        this.userName = UserName.build();
    }

    /** 在原参数基础上做一份副本，语义与 HP 的复制构造一致。 */
    public wPrintJobParams(wPrintJobParams src, boolean isDesignJet) {
        this();
        this.is_designjet = isDesignJet;
        this.borderless = src.borderless;
        this.duplex = src.duplex;
        this.media_size = src.media_size;
        this.media_type = src.media_type;
        this.media_tray = src.media_tray;
        this.x_dimension = src.x_dimension;
        this.y_dimension = src.y_dimension;
        this.media_type_name = src.media_type_name;
        this.quality = src.quality;
        this.render_flags = src.render_flags;
        this.num_copies = src.num_copies;
        this.color_space = src.color_space;
        this.print_resolution = src.print_resolution;
        this.printable_width = src.printable_width;
        this.printable_height = src.printable_height;
        this.job_margin_top = src.job_margin_top;
        this.job_margin_bottom = src.job_margin_bottom;
        this.job_margin_left = src.job_margin_left;
        this.job_margin_right = src.job_margin_right;
        this.page_width = src.page_width;
        this.page_height = src.page_height;
        this.page_margin_top = src.page_margin_top;
        this.page_margin_bottom = src.page_margin_bottom;
        this.page_margin_left = src.page_margin_left;
        this.page_margin_right = src.page_margin_right;
        this.fit_to_page = src.fit_to_page;
        this.fill_page = src.fill_page;
        this.rotate_content = src.rotate_content;
        this.orientation_requested = src.orientation_requested;
        this.document_scaling = src.document_scaling;
        this.alignment = src.alignment;
        this.page_range = src.page_range;
        this.document_category = src.document_category;
        this.job_name = src.job_name;
        this.document_name = src.document_name;
        this.pclm_compression = src.pclm_compression;
        this.disable_passthru = src.disable_passthru;
        this.pcl_override = src.pcl_override;
        this.pcl_type = src.pcl_type;
        this.multi_doc_handling = src.multi_doc_handling;
        this.userName = src.userName;
        this.pdfPassword = src.pdfPassword;
        this.requesting_user_name = src.requesting_user_name;
        this.pin_printing_job_password = src.pin_printing_job_password;
        this.pin_printing_supported = src.pin_printing_supported;
        this.pin_printing_required = src.pin_printing_required;
        if (src.nativeData != null) {
            this.nativeData = new byte[src.nativeData.length];
            System.arraycopy(src.nativeData, 0, this.nativeData, 0, this.nativeData.length);
        }
        this.enable_pin_printing = src.enable_pin_printing;
        this.file_url = src.file_url;
        this.actual_size_unit = src.actual_size_unit;
        this.actual_size_height = src.actual_size_height;
        this.actual_size_width = src.actual_size_width;
        this.job_impressions = src.job_impressions;
        this.private_pickup_setting = src.private_pickup_setting;
        this.private_pickup_supported = src.private_pickup_supported;
        this.print_format = src.print_format;
        this.selected_protocol = src.selected_protocol;
        this.use_job_page_size_for_blank_page = src.use_job_page_size_for_blank_page;
    }

    /**
     * 复刻 HP 的 mm.d.b()：机型名（首字母大写、截断 20 字符）+ " - " + 3 位数字。
     * 原实现取自 InstanceIID 的哈希，这里用安装期随即常量，作用只是 IPP 的
     * requesting-user-name / job-originating-user-name，不影响传输协议本身。
     */
    static final class UserName {
        private static final String SUFFIX = buildSuffix();

        private static String buildSuffix() {
            int v = Math.abs((Build.FINGERPRINT + Build.SERIAL).hashCode()) % 1000;
            return String.format(java.util.Locale.US, "%03d", v);
        }

        static String build() {
            String man = Build.MANUFACTURER == null ? "" : Build.MANUFACTURER;
            String model = Build.MODEL == null ? "" : Build.MODEL;
            String full;
            if (model.toLowerCase(java.util.Locale.US).startsWith(man.toLowerCase(java.util.Locale.US))) {
                full = capitalizeFirst(model);
            } else {
                full = capitalizeFirst(man) + " " + model;
            }
            if (full.length() > 20) {
                full = full.substring(0, 20);
            }
            return full + " - " + SUFFIX;
        }

        private static String capitalizeFirst(String s) {
            if (s == null || s.isEmpty()) {
                return s;
            }
            StringBuilder sb = new StringBuilder();
            boolean atBoundary = true;
            for (char c : s.toCharArray()) {
                if (atBoundary && Character.isLetter(c)) {
                    sb.append(Character.toUpperCase(c));
                    atBoundary = false;
                } else {
                    if (Character.isWhitespace(c)) {
                        atBoundary = true;
                    }
                    sb.append(c);
                }
            }
            return sb.toString();
        }
    }
}
