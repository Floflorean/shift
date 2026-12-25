<div align="center">

# Shift

**A fast, offline media converter for Android — built around the Share Sheet.**

[![Download APK](https://img.shields.io/badge/Download-Shift.apk-7C3AED?style=for-the-badge&logo=android&logoColor=white)](https://github.com/Floflorean/shift/releases/download/latest/Shift.apk)

[![Android](https://img.shields.io/badge/Android-8%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](https://github.com/Floflorean/shift/releases/latest)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://developer.android.com/compose)
[![Offline](https://img.shields.io/badge/Network-No%20Internet%20Permission-0F1215?style=flat-square)](#privacy--permissions)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-7C3AED?style=flat-square)](LICENSE)

*Or browse [all releases](https://github.com/Floflorean/shift/releases) · Inspired by [Tichau/FileConverter](https://github.com/Tichau/FileConverter) on Windows.*

<br />

<p align="center">
  <img src="screenshots/home-dark.png" alt="Shift AMOLED Dark Home" width="250" />
  &nbsp;&nbsp;
  <img src="screenshots/share-dark.png" alt="Shift Quick Share Sheet Overlay" width="250" />
  &nbsp;&nbsp;
  <img src="screenshots/home-light.png" alt="Shift Light Theme Batch Queue" width="250" />
</p>

</div>

---

## Why Shift?

Converting a `.heic` photo to `.jpg`, shrinking a screen recording for WhatsApp, turning a clip into a `.gif`, or extracting `.mp3` audio on Android shouldn't require uploading personal files to ad-riddled web converters. Shift brings the speed of Windows' right-click File Converter straight to Android's **Share Sheet**, running 100% locally on your device at 120Hz.

## Features

- **Quick Share Sheet overlay**: Share one or more files from Gallery, WhatsApp, Telegram, Chrome, or Files to **Convert with Shift**. A lightweight borderless sheet slides right over your current app with one-tap pinned presets, live progress, auto-save to `Downloads/Shift`, and instant **Share** back.
- **Hybrid offline conversion engine**:
  - **Images**: `JPG`, `PNG`, `WebP`, `HEIC/HEIF`, `AVIF`, `BMP`, `GIF`, `ICO`, `TIFF`, `TGA`, `PSD`, `RAW` → **`JPG`**, **`PNG`**, **`WebP`**, **`BMP`**, **`ICO` (256px)**, or **`PDF`** (with multi-image combine into a single PDF).
  - **PDF**: Render **`PDF`** pages cleanly to **`PNG`**, **`JPG`**, or **`WebP`**.
  - **Video**: `MP4`, `MKV`, `WebM`, `MOV`, `AVI`, `3GP`, `FLV`, `WMV`, `TS` → **`MP4` (H.264 + AAC)**, **`MKV`**, **`WebM` (VP9 + Opus)**, **`MOV`**, or palette-optimized **`GIF`** with resolution scaling (`100% / 75% / 50% / 25%`), quality tiers, and optional audio track removal.
  - **Audio**: Extract or transcode audio from video or audio files to **`MP3`**, **`M4A`**, **`WAV`**, **`FLAC`**, or **`OGG` (Opus)**.
- **Custom presets**: Create, edit, and pin your own presets (e.g., *MP4 Compact 50%*, *Extract MP3*, *Images to PDF*) so they appear first in the Quick Share Sheet.
- **Optional auto-delete original**: Toggle **Delete original after converting** in Options or the top menu to clean up source files automatically after a verified conversion (moves Gallery media safely to Android Trash via `MediaStore.createTrashRequest`, or deletes SAF documents directly).
- **History & space saved**: Keeps a local log of recent conversions with before/after size deltas, 1-tap open/share, and undoable removal.
- **AMOLED & Light themes**: Borderless pure-black AMOLED mode (`#000000`) and clean Light mode (`#F5F5F7`) with an illustrated radial theme toggle.

## Install

1. Download the latest [**Shift.apk**](https://github.com/Floflorean/shift/releases/download/latest/Shift.apk) (`arm64-v8a` R8 release build).
2. Open the downloaded `.apk` on your Android device (Android 8 / API 26 or newer).
3. Allow installing from your browser or file manager if prompted — no storage permissions required on Android 10+.

## Privacy & Permissions

- **Zero network access**: `android.permission.INTERNET` is not declared anywhere in `AndroidManifest.xml`. Every conversion runs locally on your phone using Android's native image/PDF APIs and bundled FFmpeg.
- **Scoped storage**: Converted files are saved to `Downloads/Shift` via Android `MediaStore` with zero broad storage permissions required on Android 10+.
- **Safe original cleanup**: When **Delete original after converting** is enabled, Gallery media deletion uses Android's built-in system Trash confirmation dialog and only runs after the output file is verified non-empty.

## Build from Source

Requires **JDK 17** and Android SDK 35 (Gradle 8.9):

```bash
git clone https://github.com/Floflorean/shift.git
cd shift
gradle testDebugUnitTest assembleRelease
```

The optimized R8 `arm64-v8a` APK will be written to `app/build/outputs/apk/release/app-release.apk`.

## Sister Apps

- [**Sift**](https://github.com/Floflorean/sift-gallery-cleaner) — Offline swipe cleaner for your Android photo & video gallery.
- [**Sift Files**](https://github.com/Floflorean/sift-files-cleaner) — Offline swipe cleaner with built-in previews for PDFs, spreadsheets, Word docs, and downloads.

## License

Licensed under the [GNU General Public License v3.0](LICENSE) (includes FFmpeg GPL encoders via `dev.ffmpegkit-maintained:ffmpeg-kit-full-gpl`).
