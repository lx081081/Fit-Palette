> [!IMPORTANT]
> **本项目已归档停止更新，功能已全面升级并迁移至 Fit 8E 专属新仓库：[FIT Elite 色彩管家（FIT-Elite-ColorManager）](https://github.com/lx081081/FIT-Elite-ColorManager)**。
> 新版本专为 KONKR Pocket FIT Elite（Fit 8E）打造，新增内置 6500K D65 硬件校色档一键写入/卸载、三栏实时预览工作台（自然风光 / 写实赛车 / 专业色卡 / 真 10-bit HDR10 / 相册）、实时画面对比度与四档硬件模式大卡片切换。建议所有 Fit 8E 用户直接前往新仓库下载使用。

**本项目由 Gemini4 Neon 构建。**

# Fit 调色盘（Fit Palette）

专为 **KONKR Pocket FIT Elite（Fit 8E / SM8750P）** 打造的极简 Android 实时硬件调色应用。通过 SurfaceFlinger 底层硬件色彩矩阵（`1015`，经 HWC 下发至高通 DPU 硬件 PCC、保持 `DEVICE` 硬件合成）与全局饱和度（`1022`）实现**零重启实时调节**白点色温、红绿色调、RGB 三通道增益与全局饱和度，并支持按需开启开机自动恢复。当前版本为 **1.0.0**。[English](README_EN.md) · [更新记录](CHANGELOG.md) · [项目主页](https://github.com/lx081081/Fit-Palette)

应用代码采用 GNU 通用公共许可证第 3 版（仅此版本）。[许可证全文](LICENSE) · [第三方声明](THIRD_PARTY_NOTICES.md)

![Fit 调色盘横屏主界面](assets/docs/screenshot_landscape.png)

## 使用前请注意

- **权限要求**：Fit 8E 系统已自带所需权限，安装后即可直接使用；其他机型需具备 Root 权限。
- **推荐安装 [Fit8E-ColorCalib](https://github.com/lx081081/Fit8E-ColorCalib) 一同使用**：Fit8E-ColorCalib 负责底层 QDCM 硬件校色，可彻底解决原厂过饱和、白点偏绿、灰阶 Gamma 与 HDR10 映射问题；**Fit 调色盘**则在其基础上提供零重启的实时色温、RGB、饱和度微调与四档硬件色彩模式一键切换，两者搭配可获得完整体验。
- 本应用为社区开源工具，修改系统显示参数的风险由使用者承担。

## 安装与使用

1. 前往[发布页](https://github.com/lx081081/Fit-Palette/releases)下载并安装最新版 `Fit-Palette-v1.0.0.apk`（体积约 50 KB，无联网权限、无第三方依赖）。
2. 打开 **Fit 调色盘**，确认顶部绿色状态胶囊显示通道就绪。
3. 直接点击色温预设或拖动色温、红绿、RGB、饱和度滑块即可实时看到屏幕变化；双击任意滑块可快速恢复该项默认值，点右下角 **「全部重置」** 一键还原中性输出。
4. **开机自动应用默认关闭**；如需重启后自动保持当前调色效果，请手动开启 **「开机自动应用」**，并点击一次 **「后台电池优化」** 设为“不受限制”。

## 功能

- **白点色温与红绿微调（CIE 2015 2°）**：
  - 支持 `5000–8500 K`（步进 50 K）无级调节与 `6000 / 6500 / 6800 / 7100 K` 四个一键预设，沿用与 Fit8E-ColorCalib 一致的 CIE 2015 2° 日光基函数与 CIE 1960 UCS 垂直色调轨迹（`-10 ~ +10`，对应 `±0.0050 Duv`）。
  - 实时显示当前白点色块与预计亮度保留百分比。
- **RGB 三通道精细增益**：
  - 独立的红（R）/ 绿（G）/ 蓝（B）`50%–100%` 横向渐变滑轨，与色温/色调乘积合并并自动归一化，避免过曝截断；安全下限锁定在 `0.15`，防止误触黑屏。
- **全局饱和度与硬件模式切换**：
  - 支持 `0%–150%` 实时饱和度（`SurfaceFlinger 1022`，可从完全灰阶调至增强鲜艳）。
  - 一键切换 Fit 8E 原生硬件色彩模式（`自然 0` / `SRGB增强 1` / `鲜艳 2` / `自适应增强 3`），切换后自动补发当前调色矩阵，防止被系统重置。
  - **自动检测校色档状态**：启动时通过 `dumpsys SurfaceFlinger` 自动探测 `ColorMode::SRGB` 及 `/data/vendor/display` 校色档状态——已生效时显示绿色「校色档已生效」并解锁四档切换；已安装待重启时提示「重启后生效」；未安装校色档时提示「需安装校色档」并自动锁定模式按钮（不影响上方白点、红绿、RGB 与饱和度实时调节）。
- **总开关与自动生效**：
  - 顶部 **「已启用 / 已禁用」** 开关可一键暂停并切回单位矩阵，方便肉眼对比前后差异。
  - 所有拖动与点击均为实时生效（内置 32 ms 合并限流，滑块顺滑无积压）；每次打开应用时若处于启用状态且有自定义参数，会自动在后台复核补发。
- **开机自启动与后台管理**：
  - **「开机自动应用」** 开关默认关闭，开启后基于设备加密存储（Direct Boot Aware）监听 `LOCKED_BOOT_COMPLETED` 与 `BOOT_COMPLETED`，开机等待 `SurfaceFlinger` 就绪后自动恢复白点、RGB 与饱和度，并在 3 秒后复核补发一次以防被系统初始化覆盖；关闭时自动停用 `BootReceiver`，做到零开机唤醒。
  - 内置 **「后台电池优化」** 一键跳转入口，避免开机广播被系统省电策略拦截。
- **关于 Gamma**：SurfaceFlinger `1015` 为 4×4 线性仿射色彩矩阵，不支持弯曲非线性 Gamma 曲线；如需完整 Gamma 曲线与 3D LUT 校准，请搭配 [Fit8E-ColorCalib](https://github.com/lx081081/Fit8E-ColorCalib) 硬件校色档使用。

## 工作原理

- **色彩数学（[ColorMath.java](app/src/com/fit8e/colortuner/ColorMath.java)）**：以 1 nm 积分得到的 CIE 2015 2° 日光基函数（锚定标准 D65 坐标 `(0.313452, 0.330802)`）求解目标白点 XYZ，转换到线性 sRGB 相对增益后归一化（确保最大通道为 `1.0`、6500 K 色调 0 精确对应单位矩阵），再乘以手动 RGB 增益得到最终对角线系数 `(R, G, B)`。
- **硬件下发（[SurfaceFlingerEngine.java](app/src/com/fit8e/colortuner/SurfaceFlingerEngine.java)）**：
  - 色彩矩阵：`service call SurfaceFlinger 1015 i32 1 f <R> ... f <G> ... f <B> ... f 1.0`（中性或禁用时下发 `1015 i32 0` 彻底关闭矩阵）；在 Fit 8E 上经实测直接交由高通 DPU 硬件 PCC 执行，所有图层保持 `composition=DEVICE (2)`，无 GPU 回退开销。
  - 全局饱和度：`service call SurfaceFlinger 1022 f <sat>`。
  - 硬件色彩模式：`settings put system display_color_mode <0|1|2|3>`。

## 本地编译与测试

本项目无需 Gradle 或 Android Studio，仅依赖 **JDK 17+**、**Python 3.9+** 以及 **Android SDK**（`platforms;android-35` 与 `build-tools;35.0.0`），通常 2 秒即可完成编译签名：

```bash
# 运行单元测试并编译签名 APK（产物输出至 release/Fit-Palette-v1.0.0.apk）
python scripts/build_apk.py

# 仅运行纯 JVM 色彩数学单元测试（无需 Android SDK）
python scripts/build_apk.py --test-only
```

- 脚本会自动查找项目本地 `.toolchain/`（不提交至 Git）、`JAVA_HOME` / `ANDROID_HOME` 或系统 `PATH` 中的工具链。
- 签名默认在本地 `build/fit_palette.jks` 生成持久化密钥；CI 发布可通过环境变量 `KEYSTORE_PATH`、`KEY_ALIAS`、`KEYSTORE_PASS`、`KEY_PASS` 注入正式签名密钥。

## 工程目录结构

```text
├── .github/workflows/release.yml   # GitHub Actions 自动测试、打包与发布
├── app/
│   ├── AndroidManifest.xml         # 清单与 Direct Boot 广播声明
│   ├── res/                        # 自适应矢量图标、浅/深色配色、中英双语资源
│   └── src/com/fit8e/colortuner/   # 全部原生 Java 源码（零第三方依赖）
├── assets/docs/                    # 文档截图资源
├── scripts/
│   ├── build_apk.py                # 零 Gradle 快速构建与签名脚本
│   ├── extract_release_notes.py    # Release 说明提取脚本
│   └── version.py                  # 版本号单一数据源
├── tests/                          # 纯 JVM 色彩算法回归测试
├── CHANGELOG.md
├── LICENSE
├── README.md
├── README_EN.md
└── THIRD_PARTY_NOTICES.md
```
