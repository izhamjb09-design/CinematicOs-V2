# Cinematic OS 6.0 (Phase 1)
Status: not yet compiled or tested on a device.

## Apps inside GBox and GSpace, and the YouTube Kids tab (v61)
See [docs/VIRTUAL-APPS.md](docs/VIRTUAL-APPS.md): how it works, files, limits, build and tests.

## Build
Open this folder in Android Studio (JDK 17), let it sync, then Run, or Build > Build APK(s).
The Gradle wrapper scripts are not included; Android Studio uses the version in gradle-wrapper.properties.

## Launcher setup and recovery
Tap "Set as launcher" and choose Cinematic OS. To go back, open Settings > Apps > Default apps > Home
and choose the Huawei launcher, or uninstall Cinematic OS. Some HarmonyOS/EMUI versions block
third-party default launchers. HarmonyOS NEXT (5+) does not run Android APKs.

## Permissions
Music controls need Notification access, granted by you in Settings.
No runtime permissions. A <queries> entry lets the app see launchable apps only.

## Limits
Game detection uses the app's declared category, so correct it by long-pressing.
The AppGallery link and the Huawei package names need checking on the tablet.
Music controls work only with apps that publish a media session. Movies only launches apps.

## Added
Categories, favourites, sorting, hide/unhide, 20 colour themes, and a floating dock (drag it,
collapse it, or move it between bottom, left and right). The dock holds pinned apps and lives
inside the launcher, not over other apps.

## Weather and language
Weather comes from Open-Meteo (free for non-commercial use, see open-meteo.com) for a city you type.
Bahasa Melayu or English; some system messages stay in English.

## Remaining
Phase 2: icon packs, fonts, blur, custom themes and import/export, dock styles,
dock reordering, labels and size, profiles.
Phase 3-5: media integrations, game dashboard, control center, screensaver, multitasking, voice.
Phase 6: device testing, signed release APK.

## System Center (in v15)
Open it with the "System" button in the top row. Source built on the latest project; never compiled or run yet.

New files (app/src/main/java/com/cinematic/os): SystemCenter.kt, SystemInfo.kt, UsageMath.kt, UsageScreen.kt, StorageScreen.kt, NetworkScreen.kt
Modified: MainActivity.kt, AndroidManifest.xml, app/build.gradle.kts, README.md

### New permissions
| Permission | Used for | How it is granted |
|---|---|---|
| ACCESS_WIFI_STATE | Wi-Fi state, signal, link speed | automatic |
| PACKAGE_USAGE_STATS | usage time, app sizes | Settings > Usage access |
| READ_EXTERNAL_STORAGE (Android 12 and older), READ_MEDIA_* (13+) | media totals and large media | prompt inside Storage |

Folder scanning uses the system folder picker and needs no permission.

### Limits
- Whole-device CPU is normally blocked by Android and then shows Not Available; the launcher's own CPU is shown separately.
- Temperature is the battery's. Android exposes only a level for the device.
- Network has no speed test; it shows live traffic, link speed and Android's estimate.
- Large files: media library, plus folders you pick. Up to 20,000 files per folder scan.
- "Refresh all" reloads the open module.

### Build
Push the folder to a GitHub repository; the workflow in .github/workflows/build.yml uploads the CinematicOS-debug APK.
Or with Android SDK 34 and JDK 17: `gradle assembleDebug` (Gradle 8.7).

### Test on the tablet
1. Open System: rings and the clock update every 2 seconds.
2. App usage: allow access, use another app for 2 minutes, return: its time is about 2 minutes.
3. Storage: compare totals with Android Settings; allow media access; scan a folder with a file over 50 MB.
4. Network: turn Wi-Fi off and on; play a video and watch the download line.
5. Device: tap Copy and paste into a note.
6. Deny each permission once: an explanation must stay on screen without a crash.
7. Rotate to portrait and switch between Bahasa Melayu and English.

## Touch Feedback Engine
Settings: the "Touch" button in the top row. New: TouchFx.kt, TouchFxSettings.kt.
Modified: MainActivity.kt, LauncherViewModel.kt, AppRepository.kt, Backup.kt. No new permissions. Not compiled or run yet.
Limits: effects do not appear over dialogs and drop-down menus (separate Android windows), they can appear on empty
areas, and they pause while the keyboard is open.

### Test on the tablet
1. Tap buttons and icons; open an app. Taps must behave as before.
2. Two or three fingers at once; then tap quickly and repeatedly.
3. Scroll: the effect must vanish as the finger moves.
4. Long-press an app for its menu; drag the sliders in Controls.
5. Turn each effect, size, speed and colour; restart the launcher and check they are kept.
6. Set system animations off: no effects.
7. Rotate to portrait. Check smoothness with all four effects on High.

## Visual & Productivity Center
Top row button "Visual & Productivity". Every module is off by default. Not compiled or run on Android yet.

New: VisualCenter.kt, VisualFx.kt, FloatingWindow.kt, Productivity.kt, MiniTools.kt, ToolsMath.kt, VpState.kt
Modified: MainActivity.kt, LauncherViewModel.kt, Weather.kt, Backup.kt, README.md
Permissions: nothing new. Live weather uses INTERNET, already declared.

Also fixed: the older rain and night sky was hidden behind the theme shade when no wallpaper was set.

### Limits
- Floating windows stay inside the launcher; they do not appear over other apps.
- Clipboard is read only when you press Paste. No background monitoring. History is not included in backups.
- Task switcher lists apps opened from this launcher (up to 8) and cannot close them.
- The timer beeps only while the launcher process is alive; it is not a system alarm, and running tools reset if the process is killed.
- Ambient light covers screen edges, app icons and floating windows.
- Window animation settings do not change Android's own dialogs, menus or app launches.
- Parallax follows touch, not the motion sensor.
- Colour extraction uses your wallpaper picture, or the depth scene's colours when there is none.

### Test on the tablet
Turn each module on and off. Notes: add, search, pin, restart. Tools: 12+3*4=24, 1 m = 3.280839895 ft, start a 1 minute timer and close the window.
Clipboard: copy in another app, return, press Paste. Pins: long-press and drag to reorder. Switcher: swipe, open, remove.
Weather: live with your city, then aeroplane mode. Rotate to portrait. Watch for lag with depth, weather and lighting all on.

### Testing report
Browser preview (automated, desktop Chromium): all ten modules toggle on; notes add/pin/search, calculator, converter, stopwatch,
timer, window drag and minimise, clipboard add and copy, pin drag reorder and launch, task switcher cards, persistence after
reload, portrait overflow and restore-defaults passed with no page errors. Live weather was not tested.
Android: not compiled. Only the calculator/converter math and the source syntax were checked.
Not tested anywhere: a real MatePad 11, frame rate, memory use.

Features: 1 depth wallpaper, 2 ambient lighting, 3 weather background, 4 window animation, 5 adaptive colour,
6 notes, 7 mini tools, 8 clipboard, 9 app pinning, 10 3D task switcher.

## V15 - Connectivity & Device Hub (app version 6.0-v16)

Open it with **Connect / Sambungan** in the top bar.

| Module | What works |
|---|---|
| QR Connect | Single-use QR code (120 s), approval on the tablet, disconnect/revoke, camera scanning of another tablet's code |
| Nearby Devices | Bluetooth discovery (with dBm when reported) and mDNS network services, search and filters |
| File Transfer | Browser on the other device <-> tablet over HTTPS. Multiple files, progress, speed, time left, pause/resume, cancel, history. Saved to Download/CinematicOS |
| Bluetooth Center | State, paired/connected devices, pair, rename, shortcuts, BLE battery where offered |
| Clipboard | Manual send both ways, per-device switch (off by default), history, clear |
| Home Theater | Outputs and channel counts Android reports, route name, media volume, saved shortcut, 5.1 test only on a multichannel output |

### New / modified files
New: `HubLogic.kt`, `HubServer.kt`, `HubState.kt`, `ConnectivityHub.kt`, `HubTransferUi.kt`, `HubBluetooth.kt`, `HubTheater.kt`, `assets/transfer.html`.
Modified: `MainActivity.kt` (button and overlay), `AndroidManifest.xml`, `app/build.gradle.kts` (ZXing libraries for QR; no Google Play services needed).

### Permissions
- `BLUETOOTH_CONNECT`, `BLUETOOTH_SCAN` (Android 12+), `BLUETOOTH`, `BLUETOOTH_ADMIN`, location (Android 10/11, needed by Android for discovery; Location must also be on)
- `CAMERA` (scanning only), `INTERNET`, `ACCESS_WIFI_STATE`, `ACCESS_NETWORK_STATE`

### Install
Push the project to GitHub, run the **Build APK** action, download the APK and install it on the tablet.

### Test on the tablet
1. Connect > QR Connect > Start secure server > New QR code. Scan with a phone on the same Wi-Fi.
2. The phone browser warns about the certificate. Compare the SHA-256 fingerprint, continue, then press Allow on the tablet.
3. Send a photo from the phone; check Download/CinematicOS. Share a file from the tablet and download it.
4. Turn Clipboard sync on for the phone and send text both ways.
5. Pair a speaker or home theater in Android settings, then open Bluetooth Center and Home Theater.

### Limitations
- Android offers apps no public way to switch Bluetooth on/off, connect/disconnect audio devices, unpair, or pick the audio output. These open system settings.
- Standard Bluetooth audio is stereo, not 5.1. A 5.1 test needs HDMI/USB output that Android reports as 6+ channels. Whether the MatePad 11 provides that through USB-C is not verified.
- Classic Bluetooth battery level is not available to apps; only the BLE Battery Service is read.
- The other device uses its browser. Two tablets work the same way (one scans, its browser opens). Some networks (guest Wi-Fi) block devices from seeing each other.
- The certificate is self-signed, so browsers warn once.
- The server runs only after Start, stops on closing the hub or after 10 minutes idle, and may be stopped by the system if the app is in the background. There is no background service.
- A phone's own download manager controls pause/resume for files it receives.

### Testing report
- Tested on a computer (JVM + Chromium, not a tablet): pairing expiry and single use, approval gate, blocked file types, path traversal, resume, ranged download, 9 MB browser upload and download byte-identical, clipboard both ways, revoke; pure rules for pairing links, audio verdict and channel tones.
- Not compiled or run: all Android screens, Bluetooth, discovery, camera scanning, the AndroidKeyStore TLS certificate, saving to Downloads and audio output.

## Performance Optimizer (app version 6.0-v17)

Open **Performance / Prestasi** in the top bar. The **Lite** chip beside it turns Lite Mode on or off with one tap. The default profile is Cinematic, which keeps the original look.

### Fixed in the existing code
- App icons were reloaded for every app on every return to the launcher. They are now cached until the app is updated.
- TV banners were always loaded; now only for the Android TV icon pack.
- Every touch redrew the whole home screen (screensaver idle timer). Fixed.
- Ambient pulse and depth drift recomposed the UI every frame. They are now read while drawing.
- Large wallpapers were often decoded at full size; now sized to the screen.
- Media, device status, weather, control center, clock, screensaver and poster timers kept running in the background; they now stop.
- Scenery stops moving while a full-screen panel covers it.

### Profiles
| | Cinematic | Balanced | Lite |
|---|---|---|---|
| Ambient pulse, endless drift, touch particles | on | off | off |
| Weather animation | full, 30 fps | half the particles, 15 fps | still picture |
| Touch ripple, window animation | on | on | ripple off, short fade |
| Shadows, app open flip, poster auto-advance | on | on | off |

Battery saver (Off / On / Automatic at 20% or Android Battery Saver) forces Lite effects and makes widgets update three times less often. "Remove animations" in Android is respected.

### Dashboard readings
Start to first frame, app list load time, icons loaded and reused, render time of real frames (Android FrameMetrics, median and share over budget), this app's memory (PSS), free device memory, temporary files. Anything not captured shows "Not available". No CPU or FPS figure is estimated.

### Files
New: `Perf.kt`, `PerfLogic.kt`. Changed: `MainActivity.kt`, `AppRepository.kt`, `LauncherViewModel.kt`, `Wallpaper.kt`, `VisualFx.kt`, `Weather.kt`, `Screensaver.kt`, `GamePosters.kt`, `Media.kt`, `Panels.kt`, `ControlCenter.kt`, `FloatingWindow.kt`, `Backup.kt`. No new permissions.

### Not done
- No RAM cleaner and no force-stopping other apps.
- Images are not converted to WebP/AVIF: the app never rewrites your files. It only decodes them smaller.
- Android has no background blur in this app, so Lite has none to switch off there.

### Test on the tablet
1. Open Performance after scrolling the home screen for a while; note median frame time and memory.
2. Switch to Lite, press "Restart frame measurement", scroll again and compare.
3. Leave the launcher and return: "icons reused" should be close to the number of apps.

### Testing report
- Tested on a computer: profile and battery rules, frame summary, syntax check of all sources. Browser preview in headless Chromium: with Settings open, 13 -> 61 frames per second; home screen about unchanged (30-35).
- Not compiled or run on Android or on a MatePad 11. No speed or memory gain on the tablet has been measured.

## Liquid Glass Control Center (app version 6.0-v18)

Open with **Controls / Kawalan** in the top bar or swipe down from the top edge of the launcher. Swipe up on its title, press Back or tap outside to close.

### What each control does on Android
| Control | Behaviour |
|---|---|
| Wi-Fi, Bluetooth, Airplane | Shows the real state; opens the Android panel or setting (apps may not switch them) |
| Network, media, artwork, progress | Read from Android; media needs Notification access |
| Brightness, auto brightness, rotation | Changed directly with "Modify system settings"; without it brightness affects only this window |
| Volume, mute | Changed directly |
| Dark mode, output, equalizer, cast, battery saver | Opens the matching system screen |
| Focus | Toggles Do Not Disturb with policy access |
| Flashlight | Real torch; "Not available" without a flash |
| Screenshot | Saves the launcher window only to Pictures/CinematicOS |
| Screen recording | Not implemented; explains to use the system recorder |

Glass quality High / Medium / Lite; Lite Mode or battery saving forces Lite. The blur is a softened copy of your wallpaper (works on Android 10), not a live blur of what is behind the panel.

Files: new `CcLayout.kt`; rewritten `ControlCenter.kt`; changed `MainActivity.kt`, `ConnectivityHub.kt`, `AppRepository.kt`, `LauncherViewModel.kt`, `Backup.kt`. No new permissions.

### Build
1. Create a GitHub repository and upload the unzipped project, including the `.github` folder.
2. Actions tab > Build APK > Run workflow.
3. Download the APK from the finished run's Artifacts and install it on the tablet (allow installs from that source).
If the build fails, copy the first lines containing `error:` from the log so they can be fixed.

### Test
Turn each switch on in Android and check the panel follows; move both sliders; play a song and use seek; hold a tile and drag it; hide a tile; reopen the launcher and check the arrangement stayed; try each glass quality.

### Testing report
- Tested on a computer: layout save/move/drag rules; syntax check of all sources; browser preview (swipe open/close, toggles, sliders, media buttons, drag reorder, hide, quality, persistence, narrow screen).
- Not compiled or run on Android or the MatePad 11. Preview switches are simulated.

## Design refinement (6.0-v19)
Visual pass only. No feature, screen or setting was removed, and the layout, wallpaper and dock are unchanged.

- `Design.kt`: corner sizes (12 / 18 / 26 dp), type weights, neutral theme-tinted surfaces, one line-icon set.
- Toolbar actions are neutral; the accent marks the selected tab.
- Ambient and edge light reduced; Control Center glass is flatter with a hairline rim; no bouncy springs there or on menu entry.
- Text symbols in Control Center and Connectivity Hub replaced with drawn icons.

Check on the tablet after building: tab and toolbar colours, icon sharpness, readability with your own wallpaper, and Arctic White.
