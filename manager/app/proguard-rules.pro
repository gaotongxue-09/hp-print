# Protobuf
-shrinkunusedprotofields

# Commons-compress
-dontwarn com.github.luben.zstd.**

# ===== HP libhpmp.so JNI 契约：类名/字段名/方法名不可混淆 =====
-keep class com.hp.mobileprint.jni.** { *; }
-keep class com.hp.mobileprint.common.** { *; }
-keep class com.hp.mobileprint.printservice.WPrintService$JobHandler { *; }
-keep class com.hp.android.printplugin.support.constants.** { *; }
-keepclassmembers class com.hp.mobileprint.jni.** { public *; }
-keepclassmembers class com.hp.mobileprint.common.** { public *; }

# ===== libdoc_sdk_v1.6.2.1.so JNI 契约：native 侧按硬编码类名反射 DocPoint =====
# 原生 runDocRectify/runDocDetect 内部用 FindClass("com.wibo.doc.jni.DocPoint") 取类，
# 一旦被 R8 改名就会 java_class == null → GetMethodID abort（SIGABRT 闪退）。
-keep class com.wibo.doc.jni.** { *; }

# ===== liboffice2pdf_jni.so JNI 契约：类名与 native 方法名必须保持不变 =====
-keep class com.hpprint.app.office.Office2Pdf { *; }
-keepclasseswithmembernames class com.hpprint.app.office.Office2Pdf { native <methods>; }

# ===== material-kolor 5.0.1 与 material-color-utilities 6.0.0 混用 =====
# 应用已直接使用 6.0.0 的 scheme API（见 DynamicColorScheme.kt），
# 库内残留的 5.0.1 旧路径不可达，仅需抑制 R8 缺失类告警。
-dontwarn com.materialkolor.palettes.CorePalette
-dontwarn com.materialkolor.palettes.CorePalette$Companion
-dontwarn com.materialkolor.scheme.DynamicScheme
-dontwarn com.materialkolor.scheme.DynamicScheme$Platform
-dontwarn com.materialkolor.scheme.DynamicScheme$Platform$Companion
-dontwarn com.materialkolor.scheme.Variant
