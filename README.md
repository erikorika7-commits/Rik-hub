# CloneGrid

Android multi-instance container manager built with Kotlin, Jetpack Compose, Material 3, Room, and Firebase AI Logic.

## Features
- **Multi-Instance Grid**: Live adaptive thumbnail grid (`Clone 0`, `Clone 1`, etc.) with status filters, Grid/List toggle, and batch start/pause controls.
- **Isolated Container View**: Per-clone WebView sessions with local storage isolation, cookie backup/restore, periodic frame snapshots, and real blank-screen luminance checks.
- **Auto-Recovery Watchdog**: Monitors heartbeats, white screens, and render crashes with configurable thresholds, exponential backoff, diagnostic fault testing, and a persisted recovery log.
- **Cloud Host Monitoring**: Real on-device hardware telemetry (RAM, CPU cores, battery, temperature) and configurable remote HTTPS host endpoints with live OkHttp latency pings.
- **Ops AI Copilot**: Powered by Gemini via Firebase AI Logic (App Check attested — no client API key required) for streaming Fleet Briefs, structured JSON watchdog rule Auto-Tuning, multimodal snapshot inspection, and multi-turn ops chat.

## Early Beta Release (GitHub Downloads)

This repository includes a GitHub Actions workflow (`.github/workflows/release-beta.yml`) that builds an installable beta APK (`CloneGrid-<tag>.apk`) along with its SHA-256 checksum and publishes it as a **GitHub Pre-release**.

### How to publish a beta build
1. Push this project to your GitHub repository.
2. Either:
   - Run **Actions → Beta Release APK → Run workflow** with tag `v0.1.0-beta.1`, or
   - Push a matching tag locally:
     ```bash
     git tag v0.1.0-beta.1
     git push origin v0.1.0-beta.1
     ```
3. Once the workflow finishes, download `CloneGrid-v0.1.0-beta.1.apk` from your repository's **Releases** page on Android (Android 7.0+ / API 24+).

> **Note on signing & App Check**: The beta workflow builds an unsigned-by-release / debug-signed test APK inside CI so you can sideload it right away without storing production keystores in GitHub. For Play Store or production distribution, configure your own upload keystore and reCAPTCHA Enterprise release setup.
