# Food Rescue Watcher (Android)

A modular, on-device Android Accessibility Service watcher that monitors Zomato (`com.application.zomato`) in the foreground and fires immediate local alarm notifications and optional remote webhook pushes (`ntfy.sh`, Telegram relay, etc.) when a **Food Rescue** deal appears.

## Scalable Architecture

The codebase is organized into clean, pluggable layers so you can expand it into a full multi-platform deal-monitoring app without rewriting the core service:

- **`model/`** — `DealAlert`: platform-agnostic representation of a detected deal.
- **`detector/`** — `DealDetector` interface + `ZomatoFoodRescueDetector`: add new apps (e.g., Swiggy) or custom price/restaurant filters by implementing `DealDetector`.
- **`alert/`** — `AlertChannel` interface + `LocalAlarmChannel` + `WebhookAlertChannel` + `AlertDispatcher`: add new notification targets (Telegram, Discord, FCM) as independent channels.
- **`data/`** — `PrefsManager` (settings) + `DealHistoryStore` (recent detections log).
- **`service/`** — `FoodRescueAccessibilityService`: thin Android service shell that coordinates detectors, deduplication, history logging, and optional pull-to-refresh.
- **`ui/`** — `MainActivity`: Jetpack Compose settings, permissions, and Recent Detections feed.

## Setup

1. Open this folder in **Android Studio** and let Gradle sync.
2. Install the app on your Android phone.
3. Open **Food Rescue Watcher**:
   - Tap **Open Accessibility Settings** and enable **Food Rescue Watcher**.
   - Grant **Notification Permission** (Android 13+).
   - *(Optional)* Add an `ntfy.sh` URL (e.g., `https://ntfy.sh/your-private-topic`) to receive alerts on your main phone or laptop.
   - Tap **Test Alert** to verify sound, history logging, and webhook delivery.
4. Disable battery optimization for **Food Rescue Watcher** in Android Settings so the service isn't paused in the background.
