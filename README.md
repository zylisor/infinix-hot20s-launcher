# Hot20S Launcher

A lightweight, native Kotlin Android home launcher (no AppCompat, tiny APK) built only for the **Infinix Hot 20S** (model X6827) on **Android 12** (XOS 10.6, 6.78" FHD+ 120Hz display). It needs Android 12 (API 31), and it stops with a message on other phones.

## Download

Grab the latest signed APK from [**Releases**](https://github.com/zylisor/infinix-hot20s-launcher/releases/latest).

1. Download `Hot20SLauncher-v1.2.4.apk` on your phone.
2. Tap the downloaded APK and allow **Install unknown apps** if prompted.
3. Open **Hot20S Launcher**, tap the settings gear in the search bar, and select **Set as Default Home App** (or via XOS: *Settings → Apps & notifications → Default apps → Home app*).

## Features

- **Classic Modern Grid & Dock**: Pixel-inspired multi-page home grid, translucent glass dock, continuous page indicator pills, wallpaper parallax, and drag-and-drop reordering across pages and dock (with edge auto-paging up to 6 pages).
- **Mint Glass Theme**: A mint glass palette built around **#00FFF6**, with a separate color combination for each mode. **Mint Glass Dark** uses deep teal glass with a bright #00FFF6 accent and rim. **Mint Glass Light** uses frosty mint-white glass with a deeper mint accent (#00A9A0) for contrast. **Mint AMOLED** uses true black panels with a thin mint rim. **Auto** follows the phone's dark mode and picks the dark or light mint set. Optional Android 12+ real-time cross-window backdrop blur.
- **Live System Stats Widget**: Circular ring gauges showing **Battery % / temperature / charging**, **RAM usage**, and **free storage**, refreshing only while visible.
- **4 Clock Styles**: Stacked, Hero, Analog Glass (with second hand), and Compact bar — tap the clock for Alarms and the date for Calendar.
- **Swipe-Up App Drawer**: 1:1 vertical drag gesture, sticky search bar, recent apps strip, sorted A–Z grid, and a right-edge fast-scroll alphabet scrubber with floating letter bubble.
- **Home Gestures**: Settings → Home Gestures lets you pick an action for six home gestures: swipe up, swipe down, double tap, two-finger swipe up, two-finger swipe down, and long-press on empty home. Each gesture can open the App Drawer, Search, Notifications, Settings, the Home Menu, or do nothing. Defaults keep the classic behavior: swipe up opens the drawer, swipe down opens notifications, long-press opens the Home Menu.
- **Fast 120Hz Touch Feel**: The drawer uses a hardware layer while it moves and blurs in one step instead of every frame. Swipes and page flings open with a shorter threshold. The drawer skips a rebind when its data has not changed. Settings and menus use full-screen bottom sheets that avoid the navigation bar.
- **App & Wallpaper Menus**: Long-press any icon for dynamic shortcuts, Add/Remove Home, App Info, Hide, or Uninstall. Long-press empty wallpaper for Settings, Wallpaper picker, Refresh, or Reset Layout.
- **In-Launcher Settings**: Live mini preview card, theme/blur toggles, clock style, stats widget toggle, grid columns (`4`/`5`), home rows (`4`/`5`/`6`), icon scale (`80%`–`120%`), label & search pill toggles, and hidden apps manager.
- **Android 12 Only, Hot 20S Only**: Built only for Android 12 (min and target SDK 31). Old-version code paths are removed. On a phone that is not an Infinix Hot 20S (X6827), the app shows a short message and closes.
- **120Hz Aware & Edge-to-Edge**: Requests the display's highest refresh rate matching the current resolution and handles punch-hole cutouts and gesture navigation insets cleanly. XOS still drops to 60Hz when the screen is idle; a normal app cannot hold the minimum at 120Hz because Android blocks writing that system setting. The Settings footer shows the display's max rate (120 Hz) so it stays consistent.
- **Free Fire MAX Helper**: Settings → Game Smoothness has two buttons, made for Free Fire MAX. **Free Fire MAX Battery Setting** opens Free Fire MAX's app info page, where you set Battery to Unrestricted. **Free Fire MAX In-Game Settings** shows one balanced setup for **fast touch and steady aim**: Smooth graphics with High FPS, then a balanced sensitivity set (General 185, Red Dot 175, 2x Scope 165, 4x Scope 155, AWM Scope 100, Free Look 140), Gyroscope 0, and Aim Precision set to Precise on Scope (or Full Control if close-range aim shakes). It tells you not to lower every slider or use Normal FPS, because that makes touch feel heavy.
- **Free Fire MAX Priority Boost**: Free Fire MAX (`com.dts.freefiremax`) gets top priority. Before the game starts, the launcher clears its cached files and background apps once to free RAM and CPU, and skips the open animation. While Free Fire MAX is open, the launcher lowers its own priority and stops all background work (widgets, package refresh, wallpaper listener). It does not run a second boost, does not force the refresh rate at launch, and does not hold the screen at maximum brightness while you play. The phone stays cooler and the game keeps steady frames, so the aim does not shake. The boost toast shows the freed RAM. Toggle it in Settings → Game Boost, or use **Boost now**. Inside the same card, turn on **Guide Only: Aim & Touch Sliders** to show two sliders: **Aim Shake** and **Touch Response** (0–10 each). Moving them saves at once and updates the sensitivity numbers and Aim Precision advice in the Free Fire MAX guide. These sliders only set the guide numbers. They do not change Free Fire MAX or control touch and aim in the game; you enter the guide numbers in Free Fire MAX yourself. Classic Free Fire is still recognized if Free Fire MAX is not installed.
- **Built-in GitHub Releases Updater**: Checks `zylisor/infinix-hot20s-launcher` Releases (manually or once every 24h), shows a subtle dot on the Settings gear when a new version is out, downloads the APK with live progress, and hands it straight to Android's package installer via `FileProvider`.

## Publishing Future Updates

1. Bump `versionCode` and `versionName` in `app/build.gradle.kts` (for example `2` and `"1.1.0"`).
2. Build the signed release APK using the **same** `keystore/hot20s-release.jks` so Android allows in-place upgrades over installed versions:
   ```powershell
   gradle assembleRelease
   ```
3. Create a GitHub Release tagged `v1.1.0` and attach `app/build/outputs/apk/release/app-release.apk` (renamed e.g. `Hot20SLauncher-v1.1.0.apk`).
4. Installed launchers will detect `v1.1.0` automatically and let you download and install it directly inside Settings → Updates.

> **Important:** Keep `keystore/hot20s-release.jks` and `keystore.properties` backed up privately. They are excluded via `.gitignore` and must never be committed to this public repository.

## Building from Source

Requires Android Studio / JDK 17+ (or JBR), Android SDK `android-36` for compiling (the app itself is Android 12 only: min and target SDK 31), and Gradle 9.5+.

```powershell
# Debug APK
gradle assembleDebug

# Release APK (uses keystore.properties when present)
gradle assembleRelease
```

## License

MIT
