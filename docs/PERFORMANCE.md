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
