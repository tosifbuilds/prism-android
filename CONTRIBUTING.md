# Contributing to Prism

Thank you for your interest in contributing to **Prism**!

## Core Principles

Prism is designed to be **100% Free and Open-Source Software (FOSS)** and strictly **F-Droid compliant**:

1. **No Proprietary Dependencies** — Never add Google Mobile Services (GMS), Firebase, Crashlytics, AdMob, or closed-source SDKs.
2. **Zero Trackers** — No telemetry, analytics, or hidden network calls.
3. **GPL-3.0 Compatibility** — All contributions are licensed under the GNU General Public License v3.0.
4. **No Secrets in Git** — Never commit signing keystores, passwords, or API keys.

## Development Workflow

1. Fork the repository and create a feature branch from `main`.
2. Ensure the project compiles cleanly:
   ```bash
   ./gradlew assembleDebug assembleRelease
   ```
3. Keep commits focused and descriptive.
4. Open a Pull Request against `main` and verify that the GitHub Actions APK build passes.
