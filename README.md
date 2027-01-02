<div align="center">

<img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher_round.webp" alt="ChronoCCD App Icon" width="120" />

# ChronoCCD

**Authentic 2000s compact digicam camera & darkroom for Android**

*Hardware-ordered CCD + ASIC ISP emulation · Real-time GPU AGSL viewfinder · Xenon flash physics · 7-segment quartz timestamps · Material 3 Expressive*

<p>
  <a href="https://github.com/Pyrus01/ChronoCCD/releases/latest">
    <img src="https://img.shields.io/github/v/release/Pyrus01/ChronoCCD?style=for-the-badge&color=E5534B&label=Release" alt="Latest Release" />
  </a>
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Kotlin-2.3-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203%20Expressive-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose Material 3 Expressive" />
  <img src="https://img.shields.io/badge/Viewfinder-AGSL%20RuntimeShader-FF6F00?style=for-the-badge" alt="AGSL RuntimeShader" />
</p>

</div>

---

## Why ChronoCCD?

Most "retro camera" apps slap a static LUT and a grain PNG on top of modern HDR+ phone photos. **ChronoCCD** bypasses phone multi-frame sharpening/denoising via Camera2 interop and runs a **hardware-ordered 2000s CCD + ASIC signal pipeline** in linear light — complete with birefringent OLPF softness, lateral chromatic aberration, point-light bloom, vertical CCD charge smear, 3×3 manufacturer color matrices, post-crush read noise, 4:2:0 chroma subsampling, internal JPEG DCT crunch, and a 4-pass phosphor 7-segment quartz date imprint.

Everything you see in the live viewfinder is rendered in real time by a matching **GPU AGSL `RuntimeShader`** (Android 13+, with `ColorMatrix` fallback on Android 12), so what you frame is what gets saved.

---

## The 6 Digicam Profiles

Swipe left/right across the viewfinder or Editor — or tap the side peek strips — to switch cameras on the fly:

| Camera | Year | Native Grid | ISP / Color Science | Internal JPEG | Default Stamp | Signature Look |
| :--- | :---: | :---: | :--- | :---: | :--- | :--- |
| **Canon IXUS 70** | `'07` | `2 MP` (`1600×1200`) | DIGIC III | `Q79` | `'07 12 24` | Flattering warm-peach skin tones, balanced crispness, classic pocket digicam look |
| **Sony Cyber-shot** | `'03` | `VGA` (`640×480`) | Real Imaging Processor | `Q62` | `2003.12.24` | Cool cobalt-cyan Y2K contrast, punchy USM halos, crunchy `8×8` JPEG blocks |
| **Fujifilm FinePix F30** | `'06` | `4 MP` (`2048×1536`) | RP Processor II · Super CCD | `Q86` | `'06 12 24` | Lush Fujichrome emerald greens, low noise, smooth halo-free micro-contrast |
| **Nikon Coolpix 4300** | `'03` | `1.3 MP` (`1280×960`) | Early Nikon ASIC | `Q73` | `DEC 24 2003` | Warm ochre-olive color science, watercolor NR smearing, soft outer corners |
| **Kodak EasyShare** | `'04` | `0.8 MP` (`960×720`) | Kodak Color Science | `Q66` | `24.12.2004 17:49` | Golden-amber warmth, pushed reds & yellows, gritty consumer sharpening |
| **Ricoh GR Digital** | `'05` | `1.5 MP` (`1440×1080`) | GR Engine · Hi-Contrast B&W | `Q76` | `'05 12 24` | Gritty street monochrome, yellow-orange contrast filter, crushed blacks & ISO 400 grain |

> **Dual Resolution Toggle (`Retro` ↔ `FULL`):** Tap the top-bar badge anytime to toggle between each camera's authentic period pixel grid (`VGA`–`4 MP` with internal JPEG crunch + Lanczos-3 1080p upscale) and **Full Sensor Resolution** (up to `3840 px`, skipping OLPF/chroma blur/low-Q round-trip while preserving full CCD color, grain, flash, and quartz stamp). Your preference persists across restarts.

---

## Hardware-Ordered Signal Pipeline

```mermaid
flowchart LR
    A["Camera2 Raw Still<br/>(NR/Edge/Distortion Off)"] --> B["Linear Light<br/>+ CCD OLPF"]
    B --> C["Barrel Warp, Lateral CA<br/>& Xenon Flash Falloff"]
    C --> D["Point-Light Bloom,<br/>Vertical Smear & Fringe"]
    D --> E["3×3 Brand Matrix, WB<br/>& C¹ Flash Shoulder"]
    E --> F["Tone LUT, Shot/Read Noise<br/>& Luma USM"]
    F --> G["4:2:0 Subsampling<br/>& 7-Seg Quartz Stamp"]
    G --> H["Internal JPEG Crunch<br/>→ Lanczos-3 Export"]
    H --> I["MediaStore Gallery<br/>+ EXIF 2.31 & GPS"]
```

- **Strict 6-Plane Heap Budget:** Reuses 6 `FloatArray` planes end-to-end (`rLin, gLin, bLin, rLens, gLens, bLens`), streams rows on input and 2-row chunks on output, caps working pixels to 45% of `Runtime.maxMemory()`, guards panoramic Lanczos-3 aspect ratios, and supports cooperative mid-stage cancellation in the Editor.

---

## Highlights & Features

- **Hands-On Digicam Controls**
  - **Tap-to-Focus & AE metering** with a classic 2000s **green AF box reticle** and haptic lock confirmation.
  - **Pinch-to-Zoom** spanning the full logical multi-camera range (`0.5×` ultrawide → `1×` main → `5×` optical telephoto and beyond) with a live zoom readout pill.
  - **Hardware Volume Up/Down shutter** when shooting in Camera mode.
- **Xenon Direct Flash & Front Screen Flash**
  - Authentic cool-center / warm-edge radial flash falloff paired with `-0.6 EV` hardware AE headroom, adaptive bright-scene trim, and a **C¹-smooth hyperbolic highlight shoulder** so flash-lit faces and white fabric stay textured instead of blowing out.
  - Built-in **380 ms LED/3A cooldown** + `< 1 ms` raw black-frame detection + automatic **continuous Torch-as-Flash fallback** eliminates intermittent Camera2 strobe-desync black frames.
  - **Front-camera Screen Flash:** boosts screen brightness with a full-window warm-ivory strobe for direct-flash selfies, restoring brightness unconditionally after capture.
  - Remembers your selected flash state across app restarts.
- **4-Pass Phosphor Quartz Date Stamp**
  - Hexagonal 7/9-segment LED geometry with authentic `6°` rightward quartz slant and 4-pass phosphor halation (outer CCD bleed → inner glow → core → hot spine), cached to avoid per-frame allocations.
  - Supports 4 classic formats (`'YY MM DD`, `YYYY.MM.DD`, `MMM DD YYYY`, `DD.MM.YYYY HH:mm`), nostalgic camera release-year override with leap-year day clamping, and live minute-boundary ticks.
- **Continuous Background Capture Queue**
  - Shoot up to 4 shots back-to-back without waiting on CPU ISP export — a sequential `Channel` worker snapshots each shot's camera/tuning/location, processes and saves to `Pictures/ChronoCCD`, and shows live queue progress on the thumbnail tile.
- **Darkroom Editor & Share-In**
  - Supports `ACTION_SEND` image sharing straight from your Gallery or other apps (`singleTop`), swipe-to-change camera looks, hold/toggle **Original comparison** (with linear-to-sRGB correction for linear-tonemap captures), full-res Gallery save, and high-quality Share.
- **Zero-Bloat GPS EXIF Geotagging**
  - Pure Android `LocationManager` (`FUSED_PROVIDER` on Android 12+ with `NETWORK`/`GPS` fallback and API 30+ cold-start `getCurrentLocation` warm-up) — **zero Play Services dependency**.
  - Lifecycle-bound to `ON_RESUME` / `ON_PAUSE` (zero background battery drain) with a 60 s cache fast-path on shutter press.
  - Writes full EXIF 2.31 `DateTime`, `OffsetTime`, `Make`, `Model`, and GPS coordinates in a single-pass MediaStore export, and preserves source EXIF GPS when editing imported photos.
- **Material 3 Expressive UI**
  - Pitch-black camera-first AMOLED dark UI with dynamic MaterialKolor `SPEC_2025` theming synced to each camera's accent color, live Android 14+ system contrast listener, `HorizontalFloatingToolbar` navigation, spring-animated squircle shutter/action controls, dynamic CameraX zoom stops, and a flat-lay-gated accelerometer horizon level.

---

## Tech Stack

| Layer | Technology |
| :--- | :--- |
| **Language & Build** | Kotlin 2.3 · Gradle 9.3 · AGP 9.1 · JDK 17 · R8 minification & resource shrinking |
| **UI & Design** | Jetpack Compose · Material 3 Expressive (`1.5.0-beta02`) · MaterialKolor `5.0.1` · Google Sans Flex |
| **Camera & Shaders** | CameraX `1.4.2` · Camera2 Interop · Android AGSL `RuntimeShader` (API 33+) |
| **Imaging & Metadata** | Custom 6-plane linear-light CPU ISP · Separable Lanczos-3 · `AndroidX ExifInterface` · Android `LocationManager` |
| **Requirements** | Android 8.0+ (`minSdk = 26`, `targetSdk = 36`, `compileSdk = 37`) · Android 13+ recommended for real-time AGSL viewfinder |

---

## Project Structure

```text
app/src/main/kotlin/com/chronoccd/studio/
├── MainActivity.kt                      # Edge-to-edge singleTop host & ACTION_SEND share-in
├── data/
│   ├── DigicamModels.kt                 # 5-camera catalog, ISP specs, TimestampConfig
│   └── LocationCaptureHelper.kt         # Lifecycle-bound pure-Android LocationManager helper
├── isp/
│   ├── DigicamIspPipeline.kt            # 6-plane linear-light CCD ISP, soft flash shoulder, Lanczos-3
│   ├── DigicamAgslShader.kt             # Real-time GPU AGSL RuntimeShader (+ API 31-32 fallback)
│   ├── QuartzTimestampRenderer.kt       # Cached 7/9-segment 4-pass phosphor LED date stamp renderer
│   └── DemoSceneGenerator.kt            # Synthetic test scene generator
└── ui/
    ├── ChronoCCDAppRoot.kt              # Material 3 Expressive HorizontalFloatingToolbar navigation
    ├── ChronoCCDViewModel.kt            # Capture queue worker, MediaStore/EXIF/GPS export, prefs
    ├── components/
    │   └── ExpressiveComponents.kt      # M3 Expressive shutter, peek strips, look/timestamp/res pills
    ├── screens/
    │   ├── CameraScreen.kt              # CameraX viewfinder, flash cooldown & Torch-as-Flash fallback
    │   └── EditorScreen.kt              # Darkroom preview, Original compare, full-res Save & Share
    └── theme/                           # MaterialKolor SPEC_2025, live contrast & Google Sans Flex
```

---

## Building from Source

```bash
# Clone the repository
git clone https://github.com/Pyrus01/ChronoCCD.git
cd ChronoCCD

# Run JVM unit tests (12 tests covering ISP math, heap caps, flash shoulder, OLPF, GPS & EXIF)
./gradlew testDebugUnitTest

# Build minified release APK
./gradlew assembleRelease
```

The release APK is written to `app/build/outputs/apk/release/app-release.apk`.

### Optional Release Keystore Signing

Release builds automatically sign with your persistent release keystore when configured via either a local git-ignored `keystore.properties` file in the project root:

```properties
storeFile=chronoccd-release.jks
storePassword=YOUR_STORE_PASSWORD
keyAlias=chronoccd
keyPassword=YOUR_KEY_PASSWORD
```

or environment variables (`CHRONOCCD_KEYSTORE_PATH`, `CHRONOCCD_KEYSTORE_PASSWORD`, `CHRONOCCD_KEY_ALIAS`, `CHRONOCCD_KEY_PASSWORD`). If unconfigured, release builds fall back to the local debug keystore.
