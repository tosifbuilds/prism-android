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

- **MP4 Video Extraction** — Save clean video streams directly to device storage with selectable quality.
- **MP3 Audio Extraction** — Extract crisp audio tracks for offline listening and podcasts.
- **HD Thumbnails** — Grab full-resolution cover art and thumbnails in one tap.
- **2-Layer Free Transcripts** — Fetch native captions/subtitles first, with an on-device fallback pipeline—no paid API keys required.

### Privacy & FOSS Guarantees

- **100% On-Device Processing** — All extraction and processing happen locally on your Android device.
- **Zero Trackers & Zero Telemetry** — No analytics, no crash reporters, no ad SDKs, and no background data collection.
- **Strict F-Droid Compliance** — Zero Google Mobile Services (GMS), Firebase, or proprietary closed-source blobs.
- **GPL-3.0 Licensed** — Free and open-source software built for transparency and reproducibility.

---

## Screenshots

> _Screenshots coming soon as Phase 2 extraction workflows land._

| Launch & Link Input | Format Split Sheet | Downloads & Transcripts |
| :---: | :---: | :---: |
| _Coming soon_ | _Coming soon_ | _Coming soon_ |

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
