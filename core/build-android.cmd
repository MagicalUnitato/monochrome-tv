@echo off
setlocal
cd /d "%~dp0"
set "OUT=%~1"
if not defined ANDROID_NDK_HOME set "ANDROID_NDK_HOME=%ANDROID_HOME%\ndk\30.0.16248370"

rem Prefer the optional checkout-local GNU toolchain without changing the system PATH.
for %%I in ("..\android\.gradle\rust") do set "LOCAL_RUST=%%~fI"
if exist "%LOCAL_RUST%\cargo\bin\cargo.exe" (
    set "CARGO_HOME=%LOCAL_RUST%\cargo"
    set "RUSTUP_HOME=%LOCAL_RUST%\rustup"
    set "RUSTUP_TOOLCHAIN=stable"
    set "PATH=%LOCAL_RUST%\cargo\bin;%PATH%"
)

cargo ndk --platform 26 -t x86_64 -t arm64-v8a -t armeabi-v7a -o "%OUT%\jniLibs" build --release --locked -p mono_core
if errorlevel 1 exit /b 1

rem The release .so is stripped. Read UniFFI metadata from its companion static archive.
cargo run --locked -q -p uniffi-bindgen -- generate --library "target\x86_64-linux-android\release\libmono_core.a" --language kotlin --no-format --out-dir "%OUT%\kotlin"
exit /b %ERRORLEVEL%
