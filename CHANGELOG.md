# Fit 调色盘（Fit Palette）更新记录

## 1.0.0

### 首个开源版本

- 正式命名为 **Fit 调色盘**（英文：**Fit Palette**，包名 `com.fit8e.colortuner`），面向 **KONKR Pocket FIT Elite（Fit 8E / SM8750P）** 提供基于 `SurfaceFlinger` 硬件色彩矩阵（`1015`）与全局饱和度（`1022`）的零重启实时调色能力。
- **白点色温与红绿微调**：实现基于 CIE 2015 2° 观察者的 `5000–8500 K` 色温与 `-10..+10` 红绿色调求解，内置 `6000 / 6500 / 6800 / 7100 K` 预设、实时白点色块与亮度保留估算。
- **RGB 三通道与饱和度**：提供 `50%–100%` 独立 RGB 增益与 `0%–150%` 全局饱和度调节，实测保持 Qualcomm HWC `DEVICE` 硬件合成不掉回 GPU；集成 Fit 8E 原生硬件色彩模式（`自然` / `SRGB增强` / `鲜艳` / `自适应增强`）一键切换，并自动检测 QDCM 校色档是否已生效（未装校色档或待重启时自动提示并锁定模式按钮）。
- **实时生效与开机自启动**：所有参数拖动即生效，打开应用自动复核；顶部支持一键「已启用 / 已禁用」切换对比；提供 **「开机自动应用」** 开关（默认关闭，开启后基于 Direct Boot 设备加密存储监听开机广播，关闭时自动停用广播接收器）及电池优化白名单入口。
- **极简掌机界面与开源工程化**：自动适配浅/深色模式与横屏双栏一屏零滚动布局，支持双击滑块回正与手柄方向键微调；配套零 Gradle 构建脚本（`scripts/build_apk.py`）、纯 JVM 色彩回归测试（`tests/ColorMathTest.java`）与 GitHub Actions 发布流水线。

### English summary

Initial open-source release of **Fit Palette** (`com.fit8e.colortuner`) for the KONKR Pocket FIT Elite (Fit 8E / SM8750P). Delivers instant, zero-reboot hardware white-point (CIE 2015 2°, 5000–8500 K), UCS green/magenta tint, per-channel RGB gain, 0–150% global saturation via SurfaceFlinger (`1015` / `1022` with `DEVICE` hardware composition), live Fit 8E color mode switching (`Natural` / `sRGB Boost` / `Vivid` / `Adaptive+`) with automatic QDCM calibration profile detection, master Active/Disabled toggle, opt-in Direct-Boot auto-apply (off by default), zero-scroll 1080p landscape UI, zero-Gradle reproducible builds, JVM regression tests, and GitHub Actions release automation.
