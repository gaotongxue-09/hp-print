# Build the office2pdf JNI shared library and copy it into app/src/main/jniLibs.
# Requires: Rust (cargo + android targets), cargo-ndk, Android NDK, MinGW UCRT64 as host linker.
# NOTE: keep this file ASCII-only. Windows PowerShell 5 mis-decodes UTF-8 without BOM,
# which can silently break lines that follow non-ASCII text.
$ErrorActionPreference = "Stop"

$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$jniLibs = Join-Path $scriptDir "..\app\src\main\jniLibs"

# The project root is a junction, so the same physical folder has two path spellings.
# Cargo caches absolute paths and would mix them up, so use an explicit, unique target dir.
$targetDir = "C:\cargo-target\office2pdf-jni"
Write-Output "target dir: $targetDir"

$env:PATH = "C:\msys64\ucrt64\bin;$env:USERPROFILE\.cargo\bin;$env:PATH"

if (-not $env:ANDROID_NDK_HOME) {
    $sdkNdk = Join-Path $env:LOCALAPPDATA "Android\Sdk\ndk"
    $candidates = Get-ChildItem $sdkNdk -Directory -ErrorAction SilentlyContinue |
        Sort-Object Name -Descending
    if ($candidates.Count -gt 0) {
        $env:ANDROID_NDK_HOME = $candidates[0].FullName
    }
}
Write-Output "ANDROID_NDK_HOME=$env:ANDROID_NDK_HOME"

Push-Location $scriptDir
try {
    cargo ndk -t arm64-v8a -t x86_64 --platform 26 -o $jniLibs build --release --target-dir $targetDir
} finally {
    Pop-Location
}

Get-ChildItem (Join-Path $jniLibs "arm64-v8a\liboffice2pdf_jni.so"),
    (Join-Path $jniLibs "x86_64\liboffice2pdf_jni.so") -ErrorAction SilentlyContinue |
    Select-Object FullName, Length
