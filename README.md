<div align="center">

<img src="design-assets/prism_launcher_icon.png" alt="Prism Logo" width="120" />

# Prism

**Split any video link into MP4, MP3, HD Thumbnails, and Transcripts — 100% on-device.**

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-3B4BFF?style=for-the-badge&logo=gnu&logoColor=white)](LICENSE)
[![F-Droid Ready](https://img.shields.io/badge/F--Droid-Ready-10E89B?style=for-the-badge&logo=f-droid&logoColor=0D1117)](fastlane/metadata/android/en-US/full_description.txt)
[![Build APK](https://img.shields.io/github/actions/workflow/status/tosifbuilds/prism-android/build-apk.yml?branch=main&style=for-the-badge&label=Build%20APK&logo=githubactions&logoColor=white)](https://github.com/tosifbuilds/prism-android/actions/workflows/build-apk.yml)
[![Latest Release APK](https://img.shields.io/badge/Download-Latest%20APK-00D4FF?style=for-the-badge&logo=android&logoColor=0D1117)](https://github.com/tosifbuilds/prism-android/releases/latest)

</div>

---

## Overview

**Prism** is a free, open-source, zero-tracker Android application built with Kotlin, Jetpack Compose, and Material 3. Paste a video link and split it cleanly into the exact format you need—without ads, accounts, cloud relays, or telemetry.

### Features

- **MP4 Video Extraction** — Selectable resolutions (up to 4K/2160p with live size estimates), FFmpeg audio muxing, and a muted video-only toggle for editors.
- **MP3 Audio Extraction** — Extract `320 kbps`, `192 kbps`, or `128 kbps` MP3s with embedded cover art and track metadata.
- **HD Covers** — Save full-resolution cover images directly into `Pictures/Prism`.
- **2-Layer Free Transcripts** — Instant caption extraction with live word search, timestamp toggle (`00:00`), language switcher, 1-tap **Copy**, **`.TXT`**, and **`.SRT`** exports, plus an optional local BYOK AI fallback for clips without captions.
- **Worldwide 1,000+ Site Auto-Detection** — Platform-adaptive glassmorphic UI and 60fps liquid wave backdrop that morphs automatically to YouTube, Instagram, Stories, Facebook, X, TikTok, Reddit, and thumbnail palettes across 1,000+ sites.
- **Android System Share Sheet** — Share any link directly from YouTube, Instagram, Chrome, or any app to start fetching immediately.

### Privacy & FOSS Guarantees

- **100% On-Device Processing** — All extraction, muxing, and local cookie storage stay strictly on your Android device.
- **Zero Trackers & Zero Telemetry** — No analytics, no crash reporters, no ad SDKs, and no background data collection.
- **Strict F-Droid Compliance** — Zero Google Mobile Services (GMS), Firebase, or proprietary closed-source blobs.
- **GPL-3.0 Licensed** — Free and open-source software built for transparency and reproducibility.

---

## Screenshots

| Prism Workspace | Video / Audio / Text / Cover | Saved & More |
| :---: | :---: | :---: |
| _Preview via APK_ | _Preview via APK_ | _Preview via APK_ |

---

## Building from Source

Prism is built with standard Gradle and requires JDK 17+ and Android SDK 35:

```bash
./gradlew assembleDebug
```

Debug APKs are also automatically built on every push to `main` via [GitHub Actions](https://github.com/tosifbuilds/prism-android/actions/workflows/build-apk.yml), and tagged releases (`v*`) are published to [GitHub Releases](https://github.com/tosifbuilds/prism-android/releases/latest).

---

## Contributing

Contributions are welcome! Please read [CONTRIBUTING.md](CONTRIBUTING.md) before opening a pull request.

## License

This project is licensed under the **GNU General Public License v3.0** — see [LICENSE](LICENSE) for details.
