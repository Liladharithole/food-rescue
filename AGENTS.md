# AGENTS.md — Food Rescue Watcher

Guidance for AI coding agents working in this repository.

## Project Overview

**Food Rescue Watcher** is a native **Android (Kotlin + Jetpack Compose)** app that monitors Zomato (`com.application.zomato`) in the foreground via Android's `AccessibilityService` and fires immediate local alarm notifications (plus optional webhook/ntfy.sh pushes) when a **Food Rescue** deal appears on screen.

- **No custom backend:** Everything runs on-device. Remote notifications are sent via simple HTTP webhooks (`ntfy.sh`, Telegram relay, etc.).
- **Why `AccessibilityService`:** Zomato does not provide a public Food Rescue API and does not send background push notifications for Food Rescue deals. On-device UI observation avoids private API scraping, credential extraction, and anti-bot blocks.

## Tech Stack & Build Config

- **Language:** Kotlin (`2.1.20`), JVM target `17`
- **UI:** Jetpack Compose (Material 3)
- **Networking:** OkHttp (`4.12.0`)
- **Android SDK:** `compileSdk = 36`, `minSdk = 26`, `targetSdk = 35`
- **Config files:**
  - Root Gradle: `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`
  - App module: `app/build.gradle.kts`, `app/proguard-rules.pro`
  - Local SDK path (gitignored): `local.properties`

## Architecture & Package Map

Source root: `app/src/main/java/com/foodrescue/watcher/`

- **`model/DealAlert.kt`** — Platform-agnostic data model for a detected deal (`sourcePackage`, `sourceName`, `title`, `snippet`, `matchedKeyword`, `timestampMs`, `signature`).
- **`detector/`** — Pluggable app/rule detectors:
  - `DealDetector.kt` — Interface (`targetPackage`, `sourceName`, `detect(...)`).
  - `ZomatoFoodRescueDetector.kt` — Matches configured keywords in Zomato's visible text nodes.
- **`alert/`** — Pluggable notification delivery channels:
  - `AlertChannel.kt` — Interface (`send(context, alert)`).
  - `LocalAlarmChannel.kt` — High-priority alarm notification channel + vibration + sound.
  - `WebhookAlertChannel.kt` — Async HTTP POST to user-configured webhook / `ntfy.sh` URL.
  - `AlertDispatcher.kt` — Fans out a `DealAlert` across all registered `AlertChannel`s.
- **`data/`** — Local persistence:
  - `PrefsManager.kt` — `SharedPreferences` wrapper for watcher toggle, keywords, cooldown, webhook URL, and auto-refresh settings.
  - `DealHistoryStore.kt` — Capped local JSON log (last 25 detections) shown in the UI.
- **`service/FoodRescueAccessibilityService.kt`** — Thin `AccessibilityService` shell that delegates UI matching to `DealDetector`s, deduplicates via `alert.signature` + cooldown, records to `DealHistoryStore`, dispatches via `AlertDispatcher`, and optionally runs pull-to-refresh gestures.
- **`ui/MainActivity.kt`** — Single-screen Jetpack Compose UI for Accessibility/Notification permissions, settings, **Test Alert**, and **Recent Detections**.
- **Manifest & XML:**
  - `app/src/main/AndroidManifest.xml`
  - `app/src/main/res/xml/accessibility_service_config.xml`

## Rules for Agents Working Here

1. **No private API scraping or bypassing:** Do **not** add code that reverse-engineers Zomato's private APIs, extracts session tokens, or bypasses anti-bot/integrity checks. Keep detection strictly on-device via `AccessibilityService`.
2. **Preserve the modular boundaries:**
   - Add new delivery apps or filtering rules by implementing `DealDetector` in `detector/`.
   - Add new notification targets (Telegram, Discord, FCM, etc.) by implementing `AlertChannel` in `alert/`.
   - Keep `FoodRescueAccessibilityService` thin—do not put app-specific parsing or HTTP logic directly inside the service.
3. **Keep `accessibility_service_config.xml` in sync:** Whenever you add a new `DealDetector` for another app package, add its package name (comma-separated) to `android:packageNames` in `app/src/main/res/xml/accessibility_service_config.xml`.
4. **Main-thread & lifecycle safety:**
   - Never run network requests on the main thread (use async `OkHttp` callbacks or coroutines).
   - Clean up any `Handler` callbacks in `onDestroy()` / `onInterrupt()`.
   - Guard Android 13+ (`TIRAMISU`) `POST_NOTIFICATIONS` permission before posting notifications.
5. **Do not commit secrets or local machine paths:** Keep `local.properties` and any personal webhook/token values out of git.

## Verification

- Open `/Users/liladhar/Projects/food-rescue` in **Android Studio** and run Gradle Sync + Build (`Assemble` / `Run` on a connected Android device), or run `./gradlew assembleDebug` once a Gradle wrapper is generated.
