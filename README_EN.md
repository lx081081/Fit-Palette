> [!IMPORTANT]
> **This repository has been archived and superseded by [FIT Elite Color Manager (`FIT-Elite-ColorManager`)](https://github.com/lx081081/FIT-Elite-ColorManager).**
> Built exclusively for the KONKR Pocket FIT Elite (Fit 8E), the new successor adds a built-in 6500K D65 QDCM hardware calibration manager, a 3-pane live preview studio (landscape, racing, test chart, true 10-bit HDR10, and album import), live hardware contrast, and 2×2 hardware color mode cards. All Fit 8E users are recommended to migrate to the new repository.

**This project was built by Gemini4 Neon.**

# Fit Palette (Fit 调色盘)

A minimalist, zero-bloat Android live hardware color tuning utility for the **KONKR Pocket FIT Elite (Fit 8E / SM8750P)**. It adjusts white-point color temperature, green/magenta tint, per-channel RGB gain, global saturation, and native Fit 8E color modes **in real time without rebooting** through SurfaceFlinger's hardware color matrix (`1015`, offloaded to the Qualcomm DPU PCC block while preserving `DEVICE` composition) and saturation (`1022`) transactions, with optional auto-apply on boot. Current version **1.0.0**. [简体中文](README.md) · [Changelog](CHANGELOG.md) · [Project](https://github.com/lx081081/Fit-Palette)

The application code is licensed under the GNU General Public License, version 3 only. [License](LICENSE) · [Third-party notices](THIRD_PARTY_NOTICES.md)

![Fit Palette Landscape UI](assets/docs/screenshot_landscape.png)

## Before you start

- **Permissions**: Fit 8E includes the required built-in system support out of the box—just install and run. Other Android devices require Root (`su`).
- **Recommended with [Fit8E-ColorCalib](https://github.com/lx081081/Fit8E-ColorCalib)**: Fit8E-ColorCalib installs native Qualcomm QDCM hardware calibration to fix factory oversaturation, white-point green tint, grayscale gamma, and HDR10 mapping; **Fit Palette** pairs with it to give instant, zero-reboot live white-point/RGB/saturation fine-tuning and one-tap switching across all four hardware color modes.
- This is an open-source community tool; use at your own risk.

## Getting started

1. Download and install `Fit-Palette-v1.0.0.apk` from the [releases page](https://github.com/lx081081/Fit-Palette/releases) (~50 KB, zero third-party dependencies, no internet permission).
2. Open **Fit Palette** and verify the green status pill shows the hardware channel is ready.
3. Pick a preset or drag any slider for instant live preview; double-tap any slider to return it to default, or tap **Reset All** to restore neutral identity.
4. **Apply automatically on boot is off by default.** If you want your tuning restored after a reboot, enable **Apply automatically on boot** and tap **Battery optimization** once to set it to Unrestricted.

## Features

- **CIE 2015 2° White Point & Tint**:
  - `5000–8500 K` continuous slider (50 K steps), four presets (`6000 / 6500 / 6800 / 7100 K`), and `-10..+10` green/magenta tint (`±0.0050 Duv` orthogonal to the daylight locus in CIE 1960 UCS), matching Fit8E-ColorCalib's observer math.
  - Live white-point swatch and estimated luminance retention indicator.
- **Per-Channel RGB Gain**:
  - Independent `50%–100%` Red, Green, and Blue inline gradient sliders combined multiplicatively with the white point and normalized against clipping, with a `0.15` safety floor to prevent blackouts.
- **Global Saturation & Hardware Color Modes**:
  - `0%–150%` live global saturation (`SurfaceFlinger 1022`, from grayscale to boosted vibrancy).
  - One-tap switching for Fit 8E's four native hardware color modes (`Natural 0`, `sRGB Boost 1`, `Vivid 2`, `Adaptive+ 3`), automatically re-applying the active matrix afterwards.
  - **Automatic Calibration Profile Detection**: Probes `dumpsys SurfaceFlinger` for `ColorMode::SRGB` and checks `/data/vendor/display` on startup—unlocking all four modes with a **Profile Active** pill when active, or showing **Reboot Required** / **Profile Required** and locking mode buttons when uncalibrated (while keeping live white point, tint, RGB, and saturation fully functional).
- **Master Toggle & Instant Apply**:
  - Top-right **Active / Disabled** toggle switches instantly between your tuned output and raw identity for quick visual A/B comparisons.
  - Every slider and button applies immediately (with 32 ms drag coalescing), and reopening the app automatically re-verifies and re-applies any active non-neutral settings.
- **Boot Auto-Apply**:
  - **Apply automatically on boot** is off by default; when enabled, it stores settings in Direct-Boot device-protected storage and listens for both `LOCKED_BOOT_COMPLETED` and `BOOT_COMPLETED`, waiting for `SurfaceFlinger` readiness and performing a follow-up confirmation pass 3 seconds later. Disabling the toggle disables `BootReceiver` via `PackageManager` for zero background wakeups.
  - Includes a one-tap **Battery optimization** shortcut to ensure reliable startup.
- **About Gamma**: SurfaceFlinger `1015` is a 4×4 linear/affine color matrix and cannot bend nonlinear gamma transfer curves. Pair with [Fit8E-ColorCalib](https://github.com/lx081081/Fit8E-ColorCalib) QDCM hardware profiles for full gamma and 3D LUT calibration.

## Build & test from source

No Gradle or Android Studio is required—only **JDK 17+**, **Python 3.9+**, and **Android SDK** (`platforms;android-35` and `build-tools;35.0.0`):

```bash
# Run JVM unit tests and build signed APK into release/Fit-Palette-v1.0.0.apk
python scripts/build_apk.py

# Run ColorMath regression tests only (no Android SDK needed)
python scripts/build_apk.py --test-only
```

The builder automatically detects local `.toolchain/`, `JAVA_HOME` / `ANDROID_HOME`, or tools in `PATH`, and supports CI release signing via `KEYSTORE_PATH`, `KEY_ALIAS`, `KEYSTORE_PASS`, and `KEY_PASS`.
