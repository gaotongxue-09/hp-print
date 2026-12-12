package com.hp.mobileprint.common;

/**
 * media-col-database 条目 —— JNI 契约类。
 *
 * <p>libhpmp.so 通过构造函数
 * {@code (Ljava/lang/String;Ljava/lang/String;IIIIII)V} 直接 NewObject 创建，
 * 构造器签名与 field 名必须保留。
 */
public class MediaColDatabaseItem {

    public final int bottom_margin;
    public final int left_margin;
    public final String media_tray_tag;
    public final String media_type_tag;
    public final int right_margin;
    public final int top_margin;
    public final int x_dimension;
    public final int y_dimension;

    public MediaColDatabaseItem(String mediaTrayTag, String mediaTypeTag,
                                int xDimension, int yDimension,
                                int leftMargin, int topMargin, int rightMargin, int bottomMargin) {
        this.media_tray_tag = mediaTrayTag;
        this.media_type_tag = mediaTypeTag;
        this.x_dimension = xDimension;
        this.y_dimension = yDimension;
        this.left_margin = leftMargin;
        this.top_margin = topMargin;
        this.right_margin = rightMargin;
        this.bottom_margin = bottomMargin;
    }

    @Override
    public String toString() {
        return "MediaCol{tray=" + media_tray_tag + ", type=" + media_type_tag
                + ", " + x_dimension + 'x' + y_dimension + '}';
    }
}
