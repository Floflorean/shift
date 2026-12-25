# Shift

Offline Android media converter inspired by [Tichau/FileConverter](https://github.com/Tichau/FileConverter) — built in Kotlin + Jetpack Compose with **Florean Mobile v2** design (borderless Pure AMOLED `#000000` / Light `#F5F5F7`, Violet accent, `ThemeArtPill` radial reveal, concentric icon-only floating pill nav, and 120Hz R8 arm64 release builds).

## Highlights

- **Quick Share Sheet overlay (`ShareConvertActivity`)**: Share any photo, video, audio, or PDF from Gallery, WhatsApp, Telegram, Chrome, or Files — a sleek borderless bottom sheet opens right over that app with **one-tap pinned presets**, live conversion progress, auto-save to `Downloads/Shift`, and instant **Share back**.
- **Hybrid Conversion Engine (100% offline)**:
  - **Native Android Image & PDF engine**: Instant `JPG / PNG / WebP / HEIC / BMP / GIF` → `JPG / PNG / WebP / BMP / ICO (256px) / PDF` (including multi-image combine to single PDF) and `PDF` → `PNG / JPG / WebP` pages.
  - **FFmpeg (`dev.ffmpegkit-maintained:ffmpeg-kit-full-gpl:8.1.9`, SDK 35 + 16 KB page size)**: `MP4 (H.264 + AAC)`, `MKV`, `WebM (VP9 + Opus)`, `MOV`, palette-optimized `GIF`, `MP3`, `M4A`, `WAV`, `FLAC`, `OGG (Opus)`, video audio extraction, resolution scaling (`100% / 75% / 50% / 25%`), quality tiers, and exotic image fallback (`AVIF`, `TIFF`, `TGA`, `PSD`, `RAW`).
- **Custom Presets Manager**: Built-in FileConverter-style presets + create, edit, and pin custom presets to the Quick Share Sheet.
- **History & Space Saved**: Optical hero counter with tabular numerals (`tnum`), size savings delta, 1-tap open/share, and undoable removal.

## Build

GitHub Actions (`.github/workflows/build-apk.yml`) runs `gradle testDebugUnitTest assembleRelease --no-daemon` on JDK 17 + Gradle 8.9 and publishes `Shift-v<version>.apk` (arm64-v8a R8 release APK).
