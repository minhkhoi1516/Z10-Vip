<div align="center">

# Z10 Vip

**All-in-One LSPosed Suite for iQOO Z10 Turbo Pro (`PD2453` / OriginOS 6)**

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![Android 16](https://img.shields.io/badge/Android-16%20(SDK%2036)-3DDC84.svg)](https://developer.android.com)
[![OriginOS 6](https://img.shields.io/badge/ROM-CN%20OriginOS%206-415FFF.svg)](#compatibility)
[![LSPosed API 102](https://img.shields.io/badge/LSPosed-API%20102%20(Static%20Scope)-FF6B6B.svg)](#installation)
[![Languages](https://img.shields.io/badge/Languages-EN%20%7C%20VI%20%7C%20%E4%B8%AD%E6%96%87%20%7C%20%E6%97%A5%E6%9C%AC%E8%AA%9E-8B5CF6.svg)](#highlights)

[English](#highlights) · [Tiếng Việt](#giới-thiệu-tiếng-việt) · [Report Bug](https://github.com/minhkhoi1516/Z10-Vip/issues/new) · [Telegram @minhkhoi_1516](https://t.me/minhkhoi_1516)

</div>

---

## Highlights

**Z10 Vip** (`com.arya.z10suite`) is a native, runtime-only LSPosed module tailored specifically for the **iQOO Z10 Turbo Pro (`PD2453` / `V2453A`)** running **CN OriginOS 6 (Android 16, SDK 36)**. Every hook is verified directly against real device system bytecode and runs in `ExceptionMode.PROTECTIVE` with **zero `/system` or `/vendor` modifications** — fully safe for locked-bootloader TempRoot (e.g. SukiSU / KernelSU).

### 1. Live Hardware Telemetry (Home Screen)
- **2×2 Bento Dashboard** displaying real-time **CPU** (8-core live frequencies + SoC temperature), **Adreno GPU** (load & clock), **RAM & ZRAM**, and **Battery Power (±W, mA, V)**.
- Tap any tile to expand detailed telemetry without clutter.
- **Root + No-Root Dual Engine:** Uses a single persistent `su` pipe with pure POSIX `read` builtins (0 process forks per tick) for full kernel metrics, and cleanly falls back to No-Root mode when root is unavailable.
- **Zero Background Drain & Read-Only:** Strictly bound to `Lifecycle.State.RESUMED` — immediately closes the telemetry shell on `ON_PAUSE` / app switch / exit and never writes logs or modifies system files.

### 2. OriginOS 6, Origin Island & Real OS App Transitions
- **Direct 9-Axis App Open/Close Animation Port:** Hooks OriginOS 6's native SurfaceFlinger async (`sfanim` `SpringModelData` + `RectAnimData`) and interactive 6-axis `RectFSpringAnim` pipelines with separate Open/Close physics profiles:
  - **iOS 26 / 27 (Liquid Glass):** `0.24s` snappy open (`k=685`), `0.336s` `88%` elastic return + native `deform` axis.
  - **ColorOS 17 (Parallel Silk):** Critically damped (`ζ=1.0`) zero-overshoot glide (`k=580` open / `k=240` close).
  - **HyperOS 4 (Alive Spring):** Y-position adaptive spring curve (`valFromPer(centerY / height)`) with silky curved close trajectory.
- **120Hz Thermal Animation Guard:** Bypasses Launcher & SystemUI thermal cutoffs (`VivoUpdateMonitor`, `QuickstepFeatureManager`, `VivoBlurView`) to retain 120Hz blur, rounded corners, and springs when warm.
- **Origin Island Suite:** Liquid Glass material skins with native SurfaceFlinger hardware blur, Edge/Spot Glow, Live Lyrics / Track Title next to album art, X-axis Taptic-style haptics, custom spring physics, 3D cover flip, AOD album art, universal music/download/SuperX app manager.
- **Lockscreen & CN ROM Essentials:** MilkyWave audio visualizer, Perspective 3D gyro clock, PowerMenu++ Soft Reboot (TempRoot-safe), CN FCM Push Fix, Universal App Notification Badge Unlock, Multi-Floating Windows (up to 10), Circle to Search & Live Translate, AboutPhone Banner++ & Spec Customizer.

### 3. GameCube Q1 & Thermal Suite
- Per-app Q1 MEMC **144FPS Frame Interpolation**, **1.5K Super Resolution**, and Custom FPS profiles.
- **Option 3 High-Refresh Guard (120–144Hz)** so GameCube does not revert system display mode to 60Hz/Smart.
- 12-tier PEM/GameWatch thermal controls and custom Glass / Video GameCube Sidebar.

### 4. Camera, Album AI & Dual UI Engine
- Camera H.265/JPEG quality boosts, Zeiss/Leica/3D LUT color profiles, Watermark Studio, Album AI unlocks, and DexKit Lab.
- Switch seamlessly between **COUI (ColorOS-style)** and **Miuix (HyperOS-style)** Jetpack Compose UI engines, with Studio backdrop themes, real-physics interactive previews, JSON backup/restore, and full **4-language support (`EN`, `VI`, `简体中文`, `日本語`)**.

---

## Compatibility

| Requirement | Supported Target |
| :--- | :--- |
| **Device** | iQOO Z10 Turbo Pro (`PD2453` / `V2453A`) |
| **ROM / OS** | CN OriginOS 6 — Android 16 (SDK 36) |
| **Framework** | LSPosed (API 102 Static Scope) |
| **Root** | SukiSU / KernelSU / Magisk (TempRoot & Permanent Root supported) |

---

## Installation

1. Download the latest `Z10Vip-v*.apk` from [GitHub Releases](https://github.com/minhkhoi1516/Z10-Vip/releases).
2. Install the APK on your device.
3. Open **LSPosed Manager** → **Modules** → enable **Z10 Vip** (recommended scope packages are pre-configured via Static Scope).
4. Perform a **Soft Reboot** (or restart target system apps directly from Z10 Vip's Smart Restart FAB).
5. Open **Z10 Vip**, grant Root when prompted for one-tap restarts & full hardware telemetry, and customize freely!

---

## Build from Source

Requires **JDK 17+**, **Android SDK (Compile SDK 37 / Target SDK 36)**, and **Gradle**.

```bash
git clone https://github.com/minhkhoi1516/Z10-Vip.git
cd Z10-Vip
# Create local.properties pointing to your Android SDK: sdk.dir=/path/to/Android/Sdk
./gradlew :app:assembleRelease
```

The built APK will be located at `app/build/outputs/apk/release/app-release.apk`.

---

## Giới thiệu (Tiếng Việt)

**Z10 Vip** là module LSPosed đa năng thiết kế riêng cho **iQOO Z10 Turbo Pro (`PD2453` / CN OriginOS 6 — Android 16)**, chạy hoàn toàn ở tầng runtime với chế độ bảo vệ `PROTECTIVE`, **không chỉnh sửa phân vùng `/system` hay `/vendor`** (an toàn tuyệt đối cho máy Lock Bootloader dùng SukiSU TempRoot).

- **Theo dõi phần cứng thời gian thực (màn hình chính):** CPU 8 nhân + nhiệt độ SoC, GPU Adreno, RAM/ZRAM, công suất pin (±W) — hỗ trợ cả Root (0 fork/giây) lẫn No-Root, chỉ đọc khi đang mở app, tự ngắt hoàn toàn khi thoát/đa nhiệm để tối ưu pin.
- **Động cơ hoạt ảnh đóng/mở app 9 trục:** Port trực tiếp xuống `sfanim` SurfaceFlinger & `RectFSpringAnim` của OriginOS 6 cho **iOS 26/27**, **ColorOS 17**, **HyperOS 4**, kèm **Chống cắt animation 120Hz khi máy nóng**.
- **Đảo Origin (Origin Island), GameCube Q1 144FPS, Camera & Album AI, Fix chậm thông báo FCM bản nội địa, Mở khóa huy hiệu ứng dụng, 2 giao diện COUI / Miuix** và hỗ trợ đủ **4 ngôn ngữ (Tiếng Việt, English, 简体中文, 日本語)**.

---

## Contact & Bug Reports

- **GitHub Issues:** [Submit a bug report or feature request](https://github.com/minhkhoi1516/Z10-Vip/issues/new)
- **Telegram:** [@minhkhoi_1516](https://t.me/minhkhoi_1516)

---

## Disclaimer & License

This project is intended strictly for personal device customization and educational research. Use at your own risk; the author is not responsible for any bootloops or misconfigurations.

Licensed under the **GNU General Public License v3.0 (GPL-3.0)** — see [LICENSE](LICENSE) for details.
