//! Office(DOCX/XLSX/PPTX) → PDF 的 JNI 薄层。
//!
//! 真正的转换由 `office2pdf`（Apache-2.0，纯 Rust + Typst）完成，
//! 这里只做 Java/Kotlin 与 Rust 之间的参数搬运与异常兜底。

use std::panic::{catch_unwind, AssertUnwindSafe};
use std::path::PathBuf;

use jni::objects::{JClass, JObjectArray, JString};
use jni::sys::jint;
use jni::JNIEnv;

/// 供 Kotlin 侧调用的唯一入口。
///
/// * `input`      源文件绝对路径
/// * `output`     目标 PDF 绝对路径
/// * `font_dirs`  额外字体目录（通常为 `/system/fonts`）
/// * `last_resort` 兜底字体家族名，可为空字符串
///
/// 返回 0 表示成功；非 0 表示失败（同时会抛 RuntimeException 携带原因）。
#[no_mangle]
pub extern "system" fn Java_com_hpprint_app_office_Office2Pdf_nativeConvert(
    mut env: JNIEnv<'_>,
    _class: JClass<'_>,
    input: JString<'_>,
    output: JString<'_>,
    font_dirs: JObjectArray<'_>,
    last_resort: JString<'_>,
) -> jint {
    let result = catch_unwind(AssertUnwindSafe(|| -> Result<(), String> {
        let input: String = env
            .get_string(&input)
            .map_err(|e| format!("读取输入路径失败: {e}"))?
            .into();
        let output: String = env
            .get_string(&output)
            .map_err(|e| format!("读取输出路径失败: {e}"))?
            .into();

        let mut options = office2pdf::config::ConvertOptions::default();

        if !font_dirs.is_null() {
            let len = env
                .get_array_length(&font_dirs)
                .map_err(|e| format!("读取字体目录数量失败: {e}"))?;
            let mut paths: Vec<PathBuf> = Vec::new();
            for i in 0..len {
                let element = env
                    .get_object_array_element(&font_dirs, i)
                    .map_err(|e| format!("读取字体目录失败: {e}"))?;
                if element.is_null() {
                    continue;
                }
                let dir: String = env
                    .get_string(&JString::from(element))
                    .map_err(|e| format!("读取字体目录字符串失败: {e}"))?
                    .into();
                if !dir.is_empty() {
                    paths.push(PathBuf::from(dir));
                }
            }
            if !paths.is_empty() {
                options.font_paths = paths;
            }
        }

        if !last_resort.is_null() {
            let family: String = env
                .get_string(&last_resort)
                .map_err(|e| format!("读取兜底字体名失败: {e}"))?
                .into();
            if !family.trim().is_empty() {
                options.last_resort_font_family = Some(family);
            }
        }

        let converted = office2pdf::convert_with_options(&input, &options)
            .map_err(|e| format!("转换失败: {e}"))?;

        std::fs::write(&output, &converted.pdf).map_err(|e| format!("写入 PDF 失败: {e}"))?;
        Ok(())
    }));

    match result {
        Ok(Ok(())) => 0,
        Ok(Err(message)) => {
            let _ = env.throw_new("java/lang/RuntimeException", message);
            1
        }
        Err(_) => {
            let _ = env.throw_new("java/lang/RuntimeException", "office2pdf 内部 panic");
            2
        }
    }
}
