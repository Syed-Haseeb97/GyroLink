# GyroLink

**GyroLink** is an Android utility that turns your phone’s gyroscope into smooth camera-look controls for mobile games (especially Free Fire and similar titles).

It reads gyroscope samples, applies calibration + smoothing + deadzone, then injects continuous touch-drag gestures inside a configurable on-screen “look region” via the Accessibility Service. A floating bubble lets you toggle aiming or hold-to-aim without leaving the game.

## Features

- **Gyroscope → touch bridge** – continuous, low-latency camera movement
- **Floating ON/OFF bubble** (or hold-to-aim mode)
- **Configurable look region** – draw the area where the game expects look swipes
- **Multiple profiles** – per-game sensitivity, invert Y, deadzone, smoothing
- **Drift calibration** – remove sensor bias by placing the device flat
- **Foreground service** with notification controls + optional auto-restart on boot
- Modern Material 3 dark UI built with Jetpack Compose

## Requirements

- Android 8.0 (API 26) or higher
- Device with a hardware gyroscope
- Accessibility Service permission (required for gesture injection)
- “Display over other apps” permission (required for the floating bubble and region picker)

## Build

```bash
# Debug APK
./gradlew assembleDebug

# or with the CI-style command used in GitHub Actions
gradle assembleDebug --no-daemon
```

The APK appears at `app/build/outputs/apk/debug/app-debug.apk`.

A GitHub Actions workflow (`.github/workflows/build.yml`) builds the debug APK on every push.

## How it works (high level)

1. `GyroForegroundService` registers the gyroscope at `SENSOR_DELAY_GAME`.
2. `GyroEngine` remaps axes for the current display rotation, applies bias, deadzone, exponential smoothing and sensitivity, then accumulates pixel deltas.
3. `GyroAccessibilityService` consumes those deltas and dispatches continued `GestureDescription` strokes that stay inside the user-defined look region. When the virtual finger reaches the edge it lifts and recenters so turns stay unlimited.
4. The floating bubble (or hold-to-aim) controls whether aiming is active via `GyroRuntimeState`.

## Permissions explained

| Permission | Why |
|------------|-----|
| Accessibility | Injects the synthetic look swipes inside games |
| SYSTEM_ALERT_WINDOW | Floating toggle bubble + full-screen region picker |
| FOREGROUND_SERVICE / SPECIAL_USE | Keeps the gyro + overlay alive while gaming |
| POST_NOTIFICATIONS | Service controls in the shade |
| RECEIVE_BOOT_COMPLETED | Optional auto-restart |
| REQUEST_IGNORE_BATTERY_OPTIMIZATIONS | Prevents the OS from killing the service mid-match |

## Privacy

GyroLink never leaves the device. No network calls, no analytics, no ads. All settings stay in local DataStore.

## License

This project is provided as-is for personal and educational use. Use responsibly and in accordance with the terms of any game you play.

---

Made for smooth gyro aiming on Android.
