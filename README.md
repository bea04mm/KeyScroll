# KeyScroll

A lightweight, offline Android app built with **Kotlin** and **Jetpack Compose** that turns your phone's volume buttons or paired Bluetooth remotes into hands-free scroll gestures.

## Features

- **Three Scroll Presets**:
  - **Reels & TikTok**: Fast vertical swipe (`50%` distance, `220 ms`) for short-form video feeds.
  - **Reading & Feeds**: Gentler vertical scroll (`34%` distance, `420 ms`) for articles, feeds, and continuous reading.
  - **Books & Kindle**: Horizontal page-turn swipe (`52%` width, `280 ms`, keeping clear of Android edge-back zones) so both Bluetooth rings/remotes and volume buttons turn pages with Kindle's smooth page-turn animation (disable Kindle's built-in volume-button page turn when using KeyScroll).
- **Fine-Tuning Options**: Adjust scroll distance (`15%–74%`), swipe duration (`120–850 ms`), swap up/down direction, or enable hold-to-repeat.
- **Volume Buttons & Bluetooth Remotes**:
  - Works with your phone's volume keys (can be turned off when you only want an external Bluetooth remote to scroll).
  - Supports standard Bluetooth remote/media keys (`Volume Up/Down`, `Page Up/Down`, `Media Next/Previous`, and external `D-Pad`).
  - **Touch-Swipe Bluetooth Ring (Android 13+)**: Optional toggle to intercept 1-tap touch swipes from Bluetooth rings (such as `ATG-SJL`) across portrait and landscape orientations using your selected Scroll Style (**Reels & TikTok**, **Reading & Feeds**, or **Books & Kindle**) while preserving stationary clicks (such as double-tap). Pair with **Scroll Up Button** (hold the ring ~1s while learning) to map long holds to **Scroll Up / Previous Page** without affecting your phone's physical Volume buttons.
  - **Custom Button Mapper**: Tap **Set** for **Scroll Up Button** (or **Scroll Down Button** for button-only clickers/shutters) and press a button on your paired Bluetooth remote to bind it for external devices only.
- **1-Tap Quick Settings Toggle & Background Stability**:
  - Includes a Quick Settings tile (`KeyScroll`) to pause or resume scrolling in one tap, or **long-press the tile** to open a floating **Scroll Style** pop-up right over your current app (switch between **Reels & TikTok**, **Reading & Feeds**, and **Books & Kindle** and toggle **Phone Volume Buttons** without leaving what you're reading or watching; **Add Tile** hides automatically once pinned).
  - Isolates `MainActivity` in `:ui` with `excludeFromRecents="true"`, syncs via `KeyScrollStateProvider`, and runs a silent keep-alive foreground service (`KeepAliveForegroundService`) while Accessibility is connected so clearing Recent Apps does not stop the service or Quick Settings tile.
  - Automatically passes volume presses through normally when paused, on the lock screen, or while the screen is off.

## Privacy & Permissions

KeyScroll is designed to be auditable and safe to run as an Accessibility service:

- **No network or screen-reading permissions**: Declares only `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_SPECIAL_USE` so the silent keep-alive service protects Accessibility against OEM memory cleaners. Declares **no** `INTERNET` or notification permissions.
- **No screen reading**: `accessibility_service_config.xml` sets `android:canRetrieveWindowContent="false"`, so KeyScroll cannot read screen text, views, or window content. It filters hardware/Bluetooth key events, only enables `TouchInteractionController` touch interception on Android 13+ when **Touch-Swipe Bluetooth Ring** and scrolling are both **ON**, and dispatches synthetic scroll/click gestures (`dispatchGesture`).
- **Local storage only**: Preferences are saved privately on-device via `SharedPreferences`.

## Requirements

- Android 8.0+ (`minSdk = 26`, `targetSdk = 36`)
- JDK 21 and Android SDK (API 36) to build from source

## Building & Installing (USB Debugging)

Enable **Developer options → USB debugging** on your phone and connect it via USB:

- **Android Studio**: Select your phone in the device dropdown and click **Run** to build and install directly over USB debugging.
- **Command line (Gradle / ADB)**:

```bash
# Run unit tests
./gradlew testDebugUnitTest

# Build and install directly onto your connected phone over USB debugging
./gradlew installDebug
./gradlew installRelease

# Or build debug & release APKs without installing
./gradlew assembleDebug assembleRelease
```

On Windows PowerShell:

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug assembleRelease
# Or install directly over USB debugging:
.\gradlew.bat installRelease
```

> Release builds are signed with the debug key in `app/build.gradle.kts` so `installRelease` (and `adb install -r app/build/outputs/apk/release/app-release.apk`) works directly over USB debugging without extra keystore setup.

## Setup on Your Phone

1. **Enable Accessibility**: Open **KeyScroll** and tap **Open Accessibility** → **Downloaded apps** → **KeyScroll Button Scroller** → turn it **ON**.
   - *Manual APK sideload fallback*: Installing over USB debugging / Android Studio avoids Android 13+'s **Restricted setting** block; if you ever install an APK directly on-device and Android blocks the toggle, open **App Info** → **⋮** menu → **Allow restricted settings** first.
2. **Allow Unrestricted Battery**: If KeyScroll prompts that battery is restricted, tap **Fix** (or open **App Info** → **Battery**) and choose **Unrestricted** / **No restrictions** so Android does not stop the service in the background.
3. **Xiaomi / Redmi / POCO (MIUI & HyperOS)**: During setup, tap **Autostart** (or enable **Background autostart** in system app permissions) so Recent Apps cleanup keeps Accessibility alive. The setup prompt disappears automatically once Accessibility is enabled.
4. **Pin the Quick Settings Tile**: Tap **Add Tile** (Android 13+, hidden automatically once added) or drag **KeyScroll** into your Quick Settings shade for one-tap ON/OFF control. Long-press the tile anytime to open the floating **Scroll Style** pop-up (with a shortcut to open the full app).
5. **Touch-Swipe Bluetooth Ring (Optional, Android 13+)**: Turn on **Touch-Swipe Bluetooth Ring** under **Buttons & Bluetooth** for 1-tap swipe rings like `ATG-SJL`. If KeyScroll shows a **Fix** banner, tap it to re-toggle **KeyScroll Button Scroller** once in Accessibility Settings. To scroll **Up** on a long hold (~1s), tap **Set** on **Scroll Up Button** and hold the ring.

## Project Structure

```text
app/src/main/
├── AndroidManifest.xml
├── java/dev/local/keyscroll/
│   ├── MainActivity.kt                        # UI entry point (:ui), settings shortcuts & key learning
│   ├── QuickStylePickerActivity.kt            # Floating Quick Settings long-press Scroll Style pop-up
│   ├── data/
│   │   ├── KeyScrollStateProvider.kt          # Cross-process IPC bridge keeping UI isolated
│   │   └── ScrollerPreferences.kt             # SharedPreferences + StateFlow repository
│   ├── domain/
│   │   ├── GestureCalculator.kt               # Safe vertical & horizontal swipe coordinate math
│   │   ├── KeyActionResolver.kt               # Key, external touch-ring, inversion, and lock/screen guards
│   │   └── KeyEventMapper.kt                  # Maps Android KeyEvent to domain snapshot
│   ├── model/ScrollModels.kt                  # Presets, config, decisions, and key codes
│   ├── service/
│   │   ├── KeepAliveForegroundService.kt      # Silent FGS keeping Accessibility alive across cleaners
│   │   ├── KeyScrollAccessibilityService.kt   # Intercepts keys/ring motions and dispatches gestures
│   │   └── ScrollTileService.kt               # Quick Settings 1-tap toggle tile
│   └── ui/
│       ├── MainScreen.kt                      # Jetpack Compose UI and @Preview definitions
│       ├── MainViewModel.kt                   # Screen state and system service status sync
│       └── theme/Theme.kt                     # Lavender & violet Material 3 color schemes
└── res/
    ├── drawable/                              # Adaptive launcher icons & Quick Settings tile icon
    ├── mipmap-anydpi-v26/                     # Adaptive & monochrome launcher icon definitions
    ├── values/                                # App strings and base theme
    └── xml/accessibility_service_config.xml   # Minimal key-filter and optional touch-bridge config
```

## License

This project is licensed under the [MIT License](LICENSE).
