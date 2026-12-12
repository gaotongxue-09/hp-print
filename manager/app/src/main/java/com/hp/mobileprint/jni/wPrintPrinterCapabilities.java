package com.hp.mobileprint.jni;

import com.hp.mobileprint.common.MediaColDatabaseItem;
import com.hp.mobileprint.common.MediaReadySet;

/**
 * 打印机能力集合 —— JNI 契约类。
 *
 * <p>由 libhpmp.so 在 nativeGetCapabilities / nativeGetCapabilitiesStatus /
 * nativeGetDynamicCapabilities 中通过 GetFieldID 逐字段回填，字段名与类型必须与
 * HP Print Service 26.4.1.6916 完全一致。数组字段由 native 侧创建并赋值。
 *
 * <p>原始类的 getPrinterCapabilities()（转 android.print.PrintService 的 Bundle）属于
 * HP 打印服务 UI 层，与 IPP 传输无关，已移除；需要展示能力请直接读字段或使用
 * {@code com.hp.ipp.PrinterCapabilities}。
 */
public final class wPrintPrinterCapabilities {

    public boolean can_cancel;
    public boolean can_print_bordered;
    public boolean can_print_borderless;
    public boolean can_print_secure;
    public int collation_default;
    public boolean color_supported;
    public String connection_trust_state;
    public float[] custom_max_size;
    public float[] custom_min_size;
    public boolean has_facedown_tray;
    public boolean has_photo_tray;
    public boolean identify_printer_supported;
    public String ipp_media_type_default;
    public boolean is_designjet;
    public boolean is_supported;
    public boolean is_user_auth_required;
    public String[] marker_colors;
    public int[] marker_high_levels;
    public int[] marker_levels;
    public int[] marker_low_levels;
    public String[] marker_names;
    public String[] marker_types;
    public int max_password_length;
    public MediaColDatabaseItem[] media_col_database;
    public int[] media_database;
    public MediaReadySet[] media_ready_set;
    public int media_size_default;
    public int media_tray_default;
    public int min_password_length;
    /** native 侧句柄，由 native 创建，Java 侧只持有引用。 */
    public byte[] nativeData;
    public String oauth_authorization_scope;
    public String oauth_authorization_server;
    public int orientation_requested_default;
    public boolean p3_support;
    public boolean password_required;
    public int print_color_mode_default;
    public int print_quality_default;
    public int printer_bottom_margin;
    public String printer_cloud_id;
    public String printer_hpc_token;
    public String[] printer_icon_urls;
    public String[] printer_input_tray;
    public int printer_left_margin;
    public String printer_make;
    public String printer_name;
    public int printer_right_margin;
    public String printer_strings_uri;
    public int printer_top_margin;
    public String printer_uuid;
    public float[] roll_max_size;
    public float[] roll_min_size;
    public int sides_default;
    public int supported_collation;
    public int supported_encryption_types;
    public String[] supported_ipp_media_types;
    public float[] supported_max_size;
    public int[] supported_media_sizes;
    public int[] supported_media_trays;
    public int[] supported_media_types;
    public String[] supported_mime_types;
    public float[] supported_min_size;
    public int supported_orientation_requested;
    public int supported_print_color_modes;
    public int supported_sides;
    public boolean supports_quality_best;
    public boolean supports_quality_draft;
    public boolean supports_quality_normal;
}
