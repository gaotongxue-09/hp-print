package com.hp.mobileprint.common;

/**
 * 单个"就绪纸盒"条目 —— JNI 契约类。
 *
 * <p>libhpmp.so 通过构造函数
 * {@code (Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;IIIIII)V}
 * 直接 NewObject 创建数组元素，因此该 9 参构造器与字段名必须保留。
 *
 * <p>原版继承 gm.d（只提供 media_size_tag / x_dimension / y_dimension 三个字段），
 * 这里把三个字段内联到本类，JNI 的 GetFieldID 会沿继承链查找，行为一致。
 */
public final class MediaReadySet {

    public String media_size_tag;
    public int x_dimension;
    public int y_dimension;

    public float actual_x_dimension;
    public float actual_y_dimension;
    public int bottom_margin;
    public boolean is_continuous_feed;
    public int left_margin;
    public String media_tray_tag;
    public String media_type_tag;
    public int right_margin;
    public boolean supportsBorderless;
    public int top_margin;

    public MediaReadySet(String trayTag, String mediaTypeTag, String mediaSizeTag,
                         int xDimension, int yDimension,
                         int leftMargin, int topMargin, int rightMargin, int bottomMargin) {
        this.media_size_tag = mediaSizeTag;
        this.x_dimension = xDimension;
        this.y_dimension = yDimension;
        this.supportsBorderless = false;
        this.media_tray_tag = trayTag;
        this.media_type_tag = mediaTypeTag;
        this.left_margin = leftMargin;
        this.top_margin = topMargin;
        this.right_margin = rightMargin;
        this.bottom_margin = bottomMargin;
        this.actual_x_dimension = -1.0f;
        this.actual_y_dimension = -1.0f;
        this.is_continuous_feed = mediaSizeTag != null && mediaSizeTag.startsWith("roll-current");
    }

    public MediaReadySet(String trayTag, String mediaTypeTag, String mediaSizeTag,
                         int xDimension, int yDimension, float actualWidth, float actualHeight,
                         int leftMargin, int topMargin, int rightMargin, int bottomMargin) {
        this(trayTag, mediaTypeTag, mediaSizeTag, xDimension, yDimension,
                leftMargin, topMargin, rightMargin, bottomMargin);
        this.actual_x_dimension = actualWidth;
        this.actual_y_dimension = actualHeight;
    }

    public MediaReadySet(MediaReadySet src) {
        this(src.media_tray_tag, src.media_type_tag, src.media_size_tag,
                src.x_dimension, src.y_dimension,
                src.left_margin, src.top_margin, src.right_margin, src.bottom_margin);
        this.actual_x_dimension = src.actual_x_dimension;
        this.actual_y_dimension = src.actual_y_dimension;
        this.is_continuous_feed = src.is_continuous_feed;
        this.supportsBorderless = src.supportsBorderless;
    }

    @Override
    public String toString() {
        return "MediaReadySet{tray=" + media_tray_tag + ", type=" + media_type_tag
                + ", size=" + media_size_tag + ", " + x_dimension + 'x' + y_dimension + '}';
    }
}
