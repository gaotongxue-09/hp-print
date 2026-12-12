package com.hp.ipp;

import android.text.TextUtils;

import com.hp.mobileprint.jni.wPrintJobParams;
import com.hp.mobileprint.jni.wPrintPrinterCapabilities;

/**
 * 打印选项，字段编码与 HP 原版 <b>逐位对齐</b>（来自 mm.b / mm.e / mm.f / mm.h）：
 *
 * <ul>
 *   <li>colorSpace：1=monochrome 2=color 4=auto 8=auto-monochrome 16=process-monochrome</li>
 *   <li>duplex：1=one-sided 2=two-sided-long-edge 4=two-sided-short-edge</li>
 *   <li>orientation：3=portrait 4=landscape 7=auto</li>
 *   <li>quality：0=draft 1=normal 2=best 4=auto</li>
 * </ul>
 *
 * 未设置的项保持打印机自报的默认值（来自 nativeGetDefaultJobParameters）。
 */
public final class PrintOptions {

    public static final int COLOR_MONOCHROME = 1;
    public static final int COLOR_COLOR = 2;
    public static final int COLOR_AUTO = 4;

    public static final int DUPLEX_SIMPLEX = 1;
    public static final int DUPLEX_LONG_EDGE = 2;
    public static final int DUPLEX_SHORT_EDGE = 4;

    public static final int ORIENT_PORTRAIT = 3;
    public static final int ORIENT_LANDSCAPE = 4;
    public static final int ORIENT_AUTO = 7;

    public static final int QUALITY_DRAFT = 0;
    public static final int QUALITY_NORMAL = 1;
    public static final int QUALITY_BEST = 2;
    public static final int QUALITY_AUTO = 4;

    int copies = -1;
    int colorSpace = -1;
    int duplex = -1;
    int orientation = -1;
    int quality = -1;
    int mediaSize = -1;
    int mediaTray = -1;
    int mediaType = -1;
    boolean borderless;
    int borderlessSet = -1;
    boolean fitToPage;
    int fitSet = -1;
    boolean fillPage;
    int fillSet = -1;
    String pageRange;
    String pdfPassword;
    String jobName;
    String userName;
    String pinCode;
    boolean disablePassthru;
    int disablePassthruSet = -1;

    public PrintOptions copies(int n) {
        this.copies = n;
        return this;
    }

    public PrintOptions colorSpace(int v) {
        this.colorSpace = v;
        return this;
    }

    public PrintOptions duplex(int v) {
        this.duplex = v;
        return this;
    }

    public PrintOptions orientation(int v) {
        this.orientation = v;
        return this;
    }

    public PrintOptions quality(int v) {
        this.quality = v;
        return this;
    }

    /** media 编号由 native 在能力解析时注册（见 WPrintPaperSizeMappings），可先用名字查值。 */
    public PrintOptions mediaSize(int v) {
        this.mediaSize = v;
        return this;
    }

    public PrintOptions mediaSize(String name) {
        this.mediaSize = com.hp.mobileprint.jni.WPrintPaperSizeMappings.getPaperSizeValue(name);
        return this;
    }

    public PrintOptions mediaTray(String name) {
        this.mediaTray = com.hp.mobileprint.jni.WPrintPaperTrayMappings.getPaperTrayValue(name);
        return this;
    }

    public PrintOptions mediaType(String name) {
        this.mediaType = com.hp.mobileprint.jni.WPrintPaperTypeMappings.getPaperTypeValue(name);
        return this;
    }

    public PrintOptions borderless(boolean v) {
        this.borderless = v;
        this.borderlessSet = 1;
        return this;
    }

    public PrintOptions fitToPage(boolean v) {
        this.fitToPage = v;
        this.fitSet = 1;
        return this;
    }

    public PrintOptions fillPage(boolean v) {
        this.fillPage = v;
        this.fillSet = 1;
        return this;
    }

    /** IPP 页码，如 "1-3,5"。 */
    public PrintOptions pageRange(String range) {
        this.pageRange = range;
        return this;
    }

    public PrintOptions pdfPassword(String pwd) {
        this.pdfPassword = pwd;
        return this;
    }

    public PrintOptions jobName(String name) {
        this.jobName = name;
        return this;
    }

    public PrintOptions userName(String name) {
        this.userName = name;
        return this;
    }

    /** PIN 打印（安全打印）密码。 */
    public PrintOptions pinCode(String pin) {
        this.pinCode = pin;
        return this;
    }

    /** 禁止直传：强制走 PDFium 渲染 → PCLm/PWG/PCL3GUI。 */
    public PrintOptions disablePassthru(boolean v) {
        this.disablePassthru = v;
        this.disablePassthruSet = 1;
        return this;
    }

    /**
     * 把选项写回 native 参数对象。只覆盖调用方显式设置过的字段，
     * 其余保持 nativeGetDefaultJobParameters 给出的默认值。
     */
    void applyTo(wPrintJobParams p, wPrintPrinterCapabilities caps) {
        if (copies > 0) {
            p.num_copies = copies;
            p.job_impressions = copies;
        }
        if (colorSpace > 0) {
            p.color_space = colorSpace;
        }
        if (duplex > 0) {
            p.duplex = duplex;
        }
        if (orientation > 0) {
            p.orientation_requested = orientation;
            p.rotate_content = orientation;
        }
        if (quality >= 0) {
            p.quality = quality;
        }
        if (mediaSize > 0) {
            p.media_size = mediaSize;
        }
        if (mediaTray > 0) {
            p.media_tray = mediaTray;
        }
        if (mediaType >= 0) {
            p.media_type = mediaType;
        }
        if (borderlessSet == 1) {
            p.borderless = borderless ? 1 : 0;
        }
        if (fitSet == 1) {
            p.fit_to_page = fitToPage;
            p.document_scaling = fitToPage;
        }
        if (fillSet == 1) {
            p.fill_page = fillPage;
        }
        if (!TextUtils.isEmpty(pageRange)) {
            p.page_range = pageRange;
        }
        if (!TextUtils.isEmpty(pdfPassword)) {
            p.pdfPassword = pdfPassword;
        }
        if (!TextUtils.isEmpty(jobName)) {
            p.job_name = jobName;
            p.document_name = jobName;
        }
        if (!TextUtils.isEmpty(userName)) {
            p.userName = userName;
        }
        if (!TextUtils.isEmpty(pinCode)) {
            p.enable_pin_printing = true;
            p.pin_printing_job_password = pinCode;
            p.pin_printing_supported = caps != null && caps.password_required;
        }
        if (disablePassthruSet == 1) {
            p.disable_passthru = disablePassthru;
        }
    }
}
