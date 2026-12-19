# TickFlow

A lightweight, feature-rich native Android timer, interval workout, and stopwatch app built in pure **Kotlin** with **zero runtime third-party dependencies**.

## Features

- **Multi-Timer Countdown**
  - Run multiple independent countdown timers simultaneously
  - Quick 6-digit numpad creator (`HH:MM:SS`) with `+30s / +1m / +5m / +10m / +25m` chips and optional labels
  - Built-in & custom quick presets (long-press to remove)
  - Live end-time clock (`Ends at 16:45`), `+1m` extension, pause/resume/reset, and **overtime counter** (`+00:12`) after expiration
  - Full-screen ringing alert overlay with **Dismiss**, **Snooze +1m**, and **Snooze +5m**
- **Interval / HIIT & Pomodoro**
  - Ready-to-use routines: **Classic HIIT**, **Tabata Sprint**, **Pomodoro**, **Box Breathing**, and **Quick Stretch**
  - **Custom Routine Builder** with warm-up, work, rest, cool-down, and configurable rounds
  - Custom circular dial + segmented horizontal timeline + round counter + next-phase preview
  - 3-2-1 countdown beeps and distinct work/rest transition cues
- **Precision Stopwatch**
  - Monotonic `SystemClock.elapsedRealtime()` timing with centisecond readout and 60s sweeping dial
  - Lap recording with split time, lap delta, automatic **Fastest** / **Slowest** highlighting, and average lap calculation
  - One-tap **Share Laps** export and save-to-history
- **Stats, History & Customization**
  - Today's tracked time, all-time total, session count, and consecutive-day streak
  - Activity history feed with export (Android Share sheet) and clear option
  - **Theme Modes**: System, Dark, True AMOLED Black, and Light
  - **Accent Palettes**: Cyan, Coral, Mint, and Amber (live instant switching)
  - Controls for alarm sound, vibration, 3-2-1 interval beeps, keep-screen-on, and alarm chime preview
- **Background Reliability**
  - Foreground service with live chronometer notification & action buttons (`Pause`, `Lap`, `Dismiss`, `+1 min`)
  - `AlarmManager` exact-alarm scheduling with safe fallback when exact alarms are restricted

## Lightweight Architecture

- **Language:** Kotlin 2.2 (JVM 17)
- **Runtime dependencies:** **None** (pure Android SDK `minSdk 26` / `targetSdk 35` + `kotlin-stdlib`)
- **UI:** Programmatic Kotlin views, custom `Canvas` circular dials, vector drawables (no PNG bloat)
- **Persistence:** `SharedPreferences` + `org.json`
- **Shrinking:** R8 code minification + resource shrinking enabled on release builds

## GitHub Actions CI/CD

- **Build workflow** ([`.github/workflows/build.yml`](.github/workflows/build.yml)): runs JVM unit tests, builds both Debug and R8-shrunk Release APKs, logs APK sizes & SHA-256 checksums, and uploads installable APK artifacts on every push to `main`, PR, or manual dispatch.
- **Release workflow** ([`.github/workflows/release.yml`](.github/workflows/release.yml)): triggers on `v*` tags or manual dispatch to publish a GitHub Release with the APK and `SHA256SUMS.txt`.
  - Optionally configure repository secrets (`RELEASE_KEYSTORE_BASE64`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`) for consistent release signing. If omitted, CI falls back to debug-keystore signing so the APK is still directly installable.

## Local Build

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug assembleRelease
```

APK outputs:
- `app/build/outputs/apk/debug/app-debug.apk`
- `app/build/outputs/apk/release/app-release.apk`
