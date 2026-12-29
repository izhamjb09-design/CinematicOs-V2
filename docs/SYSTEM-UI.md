# Control Center, notification panel, settings, Movies, Kids, Music and Games tabs (v64 to v67)

v64 to v66 were working builds. Everything in them is part of v67. Performance has its own page: `PERFORMANCE.md`.

## What is where

| File | Task |
|---|---|
| `SysLogic.kt` | Choices behind the look, panels and gestures; one rule for swipes from the top edge; grouping and hiding of notifications. No Android code |
| `LiquidSystem.kt` | Animation levels, vibration, the dimmed sheet both panels lie on |
| `ControlCenter.kt`, `CcLayout.kt` | Control Center: media card, sliders, tile grid, compact panel, customising |
| `NotificationShade.kt`, `Notifications.kt` | Notification panel, groups, history (in memory only) |
| `MediaState.kt` | The playing song, read from Android's media sessions |
| `SettingsApp.kt`, `SettingsPages.kt`, `SettingsPanel.kt` | Settings: 13 categories, two panes, search, plain rows |
| `TabStrip.kt` | The tabs in four styles: icons, glass, large words, neon |
| `SideBack.kt`, `SystemBars.kt` | Back by a swipe from the left or right edge when the tablet leaves it to the launcher; the tablet's bar with gestures and with buttons |
| `MusicStage.kt`, `SongLengths.kt`, `Players.kt` | Music tab: cover and words, eight control bars, next songs of the playing app |
| `PosterReel.kt` | Posters that follow the finger, with their titles |
| `Shops.kt` | Games tab: Play Store or AppGallery, whichever the tablet has |
| `KidsDoor.kt`, `KidsSeen.kt`, `KidsGuard.kt`, `Kids.kt` | Kids tab: moving posters, the real YouTube Kids app, what was watched, the parent's PIN |
| `Trailers.kt`, `StreamHero.kt`, `Browse.kt`, `FilmHero.kt` | Movies tab: one preview per added app, "New this week" from four services |

Also changed: `AndroidManifest.xml` (night mode no longer restarts the launcher), `AppRepository.kt`, `Backup.kt`, `Design.kt`, `EdgeGuard.kt`, `Feeds.kt`,
`Glass.kt`, `Home.kt`, `LauncherViewModel.kt`, `MainActivity.kt`, `Perf.kt`, `VirtualAppBridge.kt`, `VirtualPages.kt`, `.github/test/*`.

Removed on request: the ordinary YouTube player and list in the Kids tab (`KidsPlayer.kt`), and the row of apps with "Overview" above the Movies tab together
with the services' websites it opened inside the launcher.

## Kids tab

- Android gives no launcher the picture or video stream of another app. YouTube Kids can therefore not play inside the tab.
- Posters fill the screen and are slid with the finger, as in the Movies tab. Posters are the newest pictures of well-known programmes from their makers' official YouTube channels (public feeds). They are not suggestions by YouTube Kids
  and carry none of its filtering, and the page says so. A press opens the YouTube Kids app, on that programme when the app
  takes the link. Inside GBox and GSpace no link gets through: the app opens and the programme's name is copied. Never a website.
- "Watched in YouTube Kids" holds title, channel and picture that the app itself shares through a media session or media notification. It is followed only from
  the moment the app is opened here until the launcher is back, stays on the tablet and can be cleared or switched off. If the app shares nothing, the row is absent.

## Movies tab

- Posters only, no video. An added app gets the pictures of its own official channel: Viu, iQIYI, Netflix, bilibili, Disney+, Prime Video, WeTV, Apple TV, Crunchyroll,
  YouTube. Another app gets its store pictures when the names match, otherwise only a page to open it. Nothing is shown from an app that was not added.
- The row of apps stands right below the tabs. Settings > Apps > Posters in the Movies tab holds the choices that used to be over the poster.
- "New this week": shows that TVmaze lists for Netflix, Viu, iQIYI and bilibili, filled up with official trailers. TVmaze lists series, not films, and no free
  source gives the whole Malaysian catalogue of these apps.

## Music tab

- Words come from the playing app when it shares them, then from an LRC file of the person, then from lrclib.net.
- Next songs are the queue the playing app shares; some apps share none, and then there is only the "next" key. Minutes marked "≈" come from Apple's public catalogue.

## Back and Home

- Home from another app, the settings or a panel leads back to the tab used before. With nothing open it leads to the Home tab. The tab is also kept when the tablet closes the
  launcher behind another app.
- Back: the tablet's own gesture is left alone. Only when it passes the touch on to the launcher does `SideBack` turn it into Back.

## What Android allows

| Function | Here |
|---|---|
| Auto-rotate, brightness, automatic brightness, sleep time | changed directly, needs "modify system settings" once |
| Do Not Disturb | changed directly, needs its own permission once |
| Media, ringtone, notification and alarm volume | changed directly |
| Flashlight | changed directly when the tablet has one, otherwise the tile says so |
| Wi-Fi, mobile data, airplane mode, hotspot, location, battery saver, screen cast | Android lets only the system switch them: the tile shows the state and opens Android's panel or page |
| Screenshot | the launcher's own window only |
| Screen recording | through Android's own question every time |
| Notifications, songs | need notification access |
| The tablet's own bar and gestures | not replaced. An accessibility service, when allowed, keeps the bar from sliding over the launcher |

## Build

Push to GitHub: `.github/workflows/build.yml` runs `gradle assembleRelease` (JDK 17, Gradle 8.7) and uploads the artifact **CinematicOS**.
With Android SDK 34 on a computer: `gradle assembleRelease`, then `app/build/outputs/apk/release/app-release.apk`.

