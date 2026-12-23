# Monochrome TV

![Monochrome TV](android/app/src/main/res/drawable-nodpi/monochrome_tv.png)

Monochrome TV is an independent fork of [Monochrome Mobile](https://github.com/monochrome-music/mobile) for Android TV and Google TV. Use the remote's directional pad to move between items, OK to select and Back to return.

## Screenshots

| Home | Search |
| --- | --- |
| ![Home screen with rows of album covers](fastlane/metadata/android/en-US/images/tvScreenshots/1.png) | ![Search with an on-screen keypad and results for Queen](fastlane/metadata/android/en-US/images/tvScreenshots/2.png) |
| **Album** | **Artist** |
| ![Album page with its track list](fastlane/metadata/android/en-US/images/tvScreenshots/3.png) | ![Artist page with a row of albums](fastlane/metadata/android/en-US/images/tvScreenshots/4.png) |

## Install

Download the APK from [TV releases](https://github.com/MagicalUnitato/monochrome-tv/releases/latest) or [add this repository to Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/MagicalUnitato/monochrome-tv). The universal APK supports Android 8.0 or newer on ARM, ARM64 and x86_64.

If you already have the signed TV release 0.2.20, install the next signed TV APK over it to keep your settings. Debug builds use a different signing key. Use a separate emulator for development.

## Build and test

Open `android/` in Android Studio. Use JDK 21, Android SDK 37.1 and NDK 30.0.16248370. Set `ANDROID_HOME` to your SDK directory for command-line builds. The Gradle build compiles the shared Rust core and generates Kotlin bindings.

Install Rust with rustup. The core pins Rust 1.100.1 and lists its targets in [rust-toolchain.toml](core/rust-toolchain.toml). Install cargo-ndk with `cargo install cargo-ndk --version 4.1.2 --locked`.

Run these commands from `android/`. On Windows, use `.\gradlew.bat` in place of `./gradlew`.

| Task | Command |
| --- | --- |
| Build a debug APK | `./gradlew :app:assembleDebug` |
| Run remote navigation tests on a connected TV emulator | `./gradlew :app:connectedDebugAndroidTest` |
| Build an optimized APK | `./gradlew :app:assembleRelease` |

APKs land in `android/app/build/outputs/apk/`. Debug builds end in `-debug.apk`. Release builds without a signing key end in `-unsigned.apk`. Run `cargo test` from `core/` for the shared core tests. The inherited iOS project remains available with a manual workflow.

## Version and publish a TV release

TV releases have their own version sequence starting at 1.0.0. Keep the application ID `st.monochrome.tv` and the existing signing key for in-place updates.

1. Edit [android/tv-version.txt](android/tv-version.txt) to a higher `MAJOR.MINOR.PATCH` and commit it. Each part ranges from 0 to 999 with no leading zeros. Gradle calculates the Android version code as `major * 1000000 + minor * 1000 + patch`. For example, 1.0.0 is 1000000 and 1.0.1 is 1000001.
2. After Android TV CI passes, run **Release Android TV** on that commit in GitHub Actions, or push the matching tag (for example, `v1.0.1`). Use one method per release.
3. The workflow signs and verifies the APK, then publishes `Monochrome-TV-<version>.apk` on GitHub. Keep the numeric `vX.Y.Z` tag format so existing installations can detect updates.
