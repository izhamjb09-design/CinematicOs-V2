# Smart Performance Engine (v67)

One engine, `SmartPerformanceEngine`, decides how much CinematicOS does. It works on what Android reports. It has no service and no timer that keeps running,
and it only ever changes CinematicOS itself: no other app is closed, stopped or scanned.

## What is where

| File | Task |
|---|---|
| `PerfLogic.kt` (rewritten) | All rules, without Android code: settings and their storage, battery steps, memory steps, wanted refresh rate, resulting state |
| `Perf.kt` (rewritten) | `SmartPerformanceEngine`: start, lifecycle, battery, memory, refresh rate; history (`PerfLog`); frame timing; measured refresh rate |
| `PerfPages.kt` (new) | Performance Center in the settings: Overview, Memory, Battery, Refresh rate, Profiles, History |
| `Players.kt` (new) | Music players report changes; one copy of each album picture; a fade without a blink |
| `Motion.kt` | Rest after 40 seconds, standstill after 3 minutes, one common beat for all moving scenery |

Changed for it: `MainActivity.kt`, `SettingsApp.kt`, `SettingsPages.kt`, `LauncherViewModel.kt`, `Home.kt`, `LiquidSystem.kt`, `ControlCenter.kt`, `Widgets.kt`,
`MusicStage.kt`, `MediaState.kt`, `SongWall.kt`, `Browse.kt`, `StreamHero.kt`, `FilmHero.kt`, `VisualFx.kt`, `Weather.kt`, `Kids.kt`, `Screensaver.kt`, `Feeds.kt`,
`ConnectivityHub.kt`, `HubTransferUi.kt`. Removed: the older one-page "Performance Optimizer"; all it measured is in the new pages.

## What it reacts to

| Event | How it is noticed | What happens |
|---|---|---|
| Start, restart | first screen | saved settings are read, one set of listeners |
| Launcher comes to the front / leaves | activity start and stop | listeners on / off, history saved |
| Screen off / on | the same, with Android's "interactive" flag | nothing runs while off; the profile is back at once |
| Battery level, charging, Android's saver | system broadcast, only while in sight | saver at 30 %, strong saver at 15 %, own profile while charging (all adjustable). A step ends 2 % above its limit plus one, so it does not flicker |
| Memory pressure | `onTrimMemory`, `onLowMemory`, `ActivityManager.MemoryInfo` | picture cache, lists, icons and glass pictures are given up; scenery stops when it is critical |
| Rotation, refresh rate change | display listener | rates read again |
| No touch | 40 s / 3 min | fewer pictures and the screen's rate is left to the tablet / scenery stands still |

WorkManager is not used, because nothing here is a deferred job. There is no foreground service.

## Refresh rate: three different things

1. The choice: Auto, 60, 90 or 120 Hz.
2. The request for the launcher's own window (`preferredDisplayModeId`, `preferredRefreshRate`). Auto asks for the highest rate the screen has while it is touched and
   for none after 40 seconds. A rate the screen lacks becomes the next lower one, and the page says so.
3. What really runs, measured from the screen's own beat (`Choreographer`) while the page is open. Only this is called active.

An ordinary app cannot force the rate of the whole tablet. `Surface.setFrameRate` is not used: the launcher draws through its window, and the window request covers it.

## Resource audit

| Found | Changed |
|---|---|
| The Music tab, the Control Center, the shade and the music widget asked the player every 0.7 to 1.5 s; each time Android copied the whole album picture. This also made the cover blink | players report changes; one listener for all; copies of the same picture are recognised |
| Every moving part had its own timer (33, 50, 100 ms), so the screen was drawn once for each | one beat of 33 ms and its multiples |
| The banner on Home zoomed at the screen's full rate all the time | the common beat; stops under panels and at rest |
| Clocks on Home and in widgets were redrawn every 5 and 10 s | once a minute, on the minute |
| Volume was read every 0.9 s in the Music tab | Android reports the change |
| The programme lists for the Movies tab were read into memory again and again (several MB each) | read once, two at a time, kept in short form |
| Two battery listeners | one |
| Frame timing was noted for every picture, always | only while "Measure drawing time" is on |
| Picture cache could take a quarter of the app's memory | 16 %, and 160 MB on disk |
| Two timers of the connection hub went on in the background | only while in sight |

## Measured

Android 10 emulator (GitHub runner, 2 GB, 60 Hz, picture drawn by the processor), stand-in apps, version before the engine against v67. Processor time in hundredths of a second.
The emulator is always busy drawing, so these are good for comparing, not as figures for a tablet.

| Situation, 30 s | before: processor / pictures | v67: processor / pictures |
|---|---|---|
| Home, not touched for 45 s | 2398 / 479 | 1057 / 329 |
| Home, not touched for 3 min | 2430 / 502 | 1 / 0 |
| Movies tab | 2463 / 407 | 2363 / 437 |
| Music tab with a song | 2345 / 415 | 2256 / 530 |
| Control Center open | 2555 / 338 | 2533 / 396 |
| Behind another app, 60 s | 1 / 0 | 2 / 0 |

- Screen off, 30 s: 0. The engine itself adds no measurable work while the launcher is out of sight.
- Album cover in the Music tab, filmed for 12 s while the player repeats the same song: before, 78 of 141 pictures jumped in brightness (61 to 136); v67, none of 157 (136 all the time).
- `RUNNING_CRITICAL` sent to the launcher: 115 to 101 MB, 112 to 104 MB and 166 to 89 MB in three runs.
- Memory in ordinary use is about the same as before. No gain is claimed there, nor for battery life: that can only be measured on the tablet.

## Test report

| Test | Rules (55 checks on a computer) | Emulator | MatePad 11, HarmonyOS 3 |
|---|---|---|---|
| RAM monitoring | - | passed | Not tested |
| Memory pressure | passed | passed, before and after measured | Not tested |
| Battery monitoring | - | passed with set levels | Not tested |
| 30 % and 15 %, own threshold | passed | passed | Not tested |
| Charging gives the profile back | passed | passed | Not tested |
| 60 Hz | passed | passed, 60 Hz measured | Not tested |
| 90 and 120 Hz | passed | the emulator's screen has only 60 Hz: shown as missing, 60 asked for | Not tested |
| Auto: high in use, left alone at rest | passed | request seen in the window, on and off | Not tested |
| Screen off and on | - | passed | Not tested |
| Foreground and background | - | passed | Not tested |
| Profiles kept after a restart | passed | passed | Not tested |
| Main switch off | passed | passed | Not tested |
| Cost of the engine itself | - | see above | Not tested |
| Frame stability | - | only comparable, see above | Not tested |

## Compatibility

| Function | State |
|---|---|
| RAM, available memory, memory of the launcher | Implemented, tested on the emulator |
| Battery level, charging, temperature, voltage | Implemented, tested on the emulator |
| Current | Partially supported: makers use different units and signs |
| Screen-on time | Partially supported: needs usage access, counted from Android's own events |
| Battery use per app | Not supported for ordinary apps. The page opens Android's own list |
| Refresh rate of the launcher's window | Implemented. HarmonyOS decides; the page shows what is really running. Not tested on Huawei hardware |
| Refresh rate of the whole tablet | Not supported for ordinary apps |
| Start after a reboot | Works when CinematicOS is the default launcher, because the tablet starts it then. Huawei: Settings > Battery > App launch, set to manual and allow all three |
| Clearing other apps' memory or cache | Not done on purpose |

## Build

Push to GitHub: `.github/workflows/build.yml` builds the APK (artifact **CinematicOS**). With Android SDK 34: `gradle assembleRelease`, then `app/build/outputs/apk/release/app-release.apk`.
Emulator tests: workflow "Tablet screens" with focus `v66perf`, `v66cost`, `v66nav`, `v66music`, `v66films` or `v66kids`.
