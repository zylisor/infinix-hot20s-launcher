# Hot20S Launcher

A lightweight, native Kotlin Android home launcher crafted for the **Infinix Hot 20S** (Android 12 / XOS 10.6, 6.78" FHD+ 120Hz display).

## Download

Grab the latest signed APK from [**Releases**](https://github.com/zylisor/infinix-hot20s-launcher/releases/latest).

1. Download `Hot20SLauncher-v1.0.7.apk` on your phone.
2. Tap the downloaded APK and allow **Install unknown apps** if prompted.
3. Open **Hot20S Launcher**, tap the settings gear in the search bar, and select **Set as Default Home App** (or via XOS: *Settings → Apps & notifications → Default apps → Home app*).

## Features

- **Classic Modern Grid & Dock**: Pixel-inspired multi-page home grid, translucent glass dock, continuous page indicator pills, wallpaper parallax, and drag-and-drop reordering across pages and dock (with edge auto-paging up to 6 pages).
- **Wallpaper-Tinted Glass Theme**: Dynamically extracts wallpaper colors via `WallpaperManager.getWallpaperColors`, supports **Auto**, **Glass Dark**, **Glass Light**, and **AMOLED** modes, plus optional Android 12+ real-time cross-window backdrop blur.
- **Live System Stats Widget**: Circular ring gauges showing **Battery % / temperature / charging**, **RAM usage**, and **free storage**, refreshing only while visible.
- **4 Clock Styles**: Stacked, Hero, Analog Glass (with second hand), and Compact bar — tap the clock for Alarms and the date for Calendar.
- **Swipe-Up App Drawer**: 1:1 vertical drag gesture, sticky search bar, recent apps strip, sorted A–Z grid, and a right-edge fast-scroll alphabet scrubber with floating letter bubble.
- **App & Wallpaper Menus**: Long-press any icon for dynamic shortcuts, Add/Remove Home, App Info, Hide, or Uninstall. Long-press empty wallpaper for Settings, Wallpaper picker, Refresh, or Reset Layout.
- **In-Launcher Settings**: Live mini preview card, theme/blur toggles, clock style, stats widget toggle, grid columns (`4`/`5`), home rows (`4`/`5`/`6`), icon scale (`80%`–`120%`), label & search pill toggles, and hidden apps manager.
- **120Hz Aware & Edge-to-Edge**: Requests the display's highest refresh rate matching the current resolution and handles punch-hole cutouts and gesture navigation insets cleanly.
- **Game Smoothness Helper**: Settings → Game Smoothness has one-tap buttons that open XOS Game Mode, the 120Hz display setting, and the Free Fire battery setting. The Free Fire battery button opens Free Fire's app info page, where you set Battery to Unrestricted. A short note explains that Android does not let a normal app lock the screen refresh rate, so the 120Hz display setting is the way to keep the screen smooth. The fourth button, Free Fire In-Game Settings, shows the steps to set FPS to High and graphics to Smooth, with a button to open Free Fire.
- **Free Fire Priority Boost**: Free Fire (and Free Fire MAX) gets top priority. Before the game starts, the launcher clears its cached files and background apps to free RAM and CPU, and skips the open animation. A second light boost runs a moment later while the game loads. While Free Fire is open, the launcher lowers its own priority and stops all background work (widgets, package refresh, wallpaper listener). Right before launch, the launcher requests the display's highest refresh rate, and while Free Fire is open it keeps the screen on at full brightness (no dimming, with a 3-hour safety limit). The boost toast shows the freed RAM. Toggle it in Settings → Game Boost, or use **Boost now**.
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

Requires Android Studio / JDK 17+ (or JBR), Android SDK `android-36`, and Gradle 9.5+.

```powershell
# Debug APK
gradle assembleDebug

# Release APK (uses keystore.properties when present)
gradle assembleRelease
```

## License

MIT
