# Virtual App Bridge (v61 to v67)

One list and one way to open for apps of Android and for apps inside GBox and GSpace, plus the Kids tab that opens the real YouTube Kids app.

## What GBox and GSpace really expose

| Question | Answer | Source |
|---|---|---|
| Are apps inside them visible to PackageManager? | No. Android sees one package per container. | how both products describe themselves |
| Is there a list, a content provider or an intent for the apps inside? | None is documented. None is used here. | nothing found in their public guides |
| What is supported? | "Create shortcut" / "Add to Home Screen" on an app's icon, which is Android's pinned shortcut. | Huawei Community topics 172732 and 262230 (GBox), 198912 (GSpace) |
| Who receives it? | The default launcher, through `android.content.pm.action.CONFIRM_PIN_SHORTCUT` and `LauncherApps`. | developer.android.com, `LauncherApps` |
| Can the launcher read which app is behind a shortcut? | No, Android hides the intent. Only its id, name and picture are visible. | developer.android.com, `ShortcutInfo` |

Before v61 CinematicOS had no activity for that request, so Android told GBox and GSpace that the launcher takes no shortcuts.

## v63: why a shortcut can be missing, and every way one can arrive

| Way | What it is | In CinematicOS |
|---|---|---|
| Pinned shortcut | GBox or GSpace asks Android, Android asks the default launcher | since v61. v63 keeps an accepted shortcut also when Android lists it late |
| Second icon | the container switches on another launcher icon of its own package | new: listed apart when its name differs from the container's name |
| Shortcut picker | an app that makes shortcuts on request (`CREATE_SHORTCUT`), such as a shortcut maker | new: "Tambah shortcut sendiri" |
| Shortcuts already in use | known to Android as pinned for this launcher | read again on every return and with "Cari semula" |
| Old broadcast `INSTALL_SHORTCUT` | how apps did it before Android 8 | **cannot work**: Android 8 and later drop it before any launcher sees it (seen on the emulator too) |
| Kept inside the container only | no request ever reaches Android | cannot be seen. The page then says that nothing arrived |

Reasons outside the launcher: another launcher is the default one; the tablet's own permission "Create home screen shortcuts" is off for the
container; the shortcut was made earlier on Huawei Home, which keeps its shortcuts to itself.

Settings > App GBox dan GSpace now has the steps to find the cause: default launcher, a test that sends a real shortcut request through Android
to CinematicOS, the permission page of each container, and the time of the last request that arrived. "Ujian keserasian" lists for every shortcut
its source, whether its target is there and whether it opened, and "Salin laporan" copies all of it.

Changed in v63: `BridgeLogic.kt`, `VirtualAppBridge.kt`, `PinActivity.kt`, `VirtualPages.kt`, `KidsDoor.kt`, `LauncherViewModel.kt`, `AndroidManifest.xml`
(two entries under `<queries>`), `app/build.gradle.kts`, `.github/test/*`.

## Modules

| File | Task |
|---|---|
| `BridgeLogic.kt` | Decisions without Android code: which container, which app a shortcut stands for, duplicates, grades of the test page |
| `VirtualAppBridge.kt` | Reads shortcuts, keeps the catalogue and pictures, adds and removes, opens apps, explains failures, stores what this tablet has shown |
| `PinActivity.kt` | The question "Add ... to CinematicOS?" when GBox or GSpace sends a shortcut |
| `KidsDoor.kt` | Kids tab: full-screen posters, opens YouTube Kids on the chosen programme or, in GBox and GSpace, copies its name; steps and buttons when it was not found |
| `KidsSeen.kt` (v65) | What was watched in YouTube Kids, as far as the app shares it with Android's media controls |
| `MediaBridge.kt` | Songs from inside a container: session, session named in a notification, then the notification itself |
| `VirtualPages.kt` | Settings page "GBox and GSpace apps" and the compatibility test |

Changed: `AndroidManifest.xml`, `AppRepository.kt`, `LauncherViewModel.kt`, `MainActivity.kt`, `Kids.kt`, `KidsGuard.kt`, `Media.kt`,
`MusicSource.kt`, `ControlCenter.kt`, `Lyrics.kt`, `Browse.kt`, `FilmHero.kt`, `StreamHero.kt`, `Trailers.kt`, `Backup.kt`, `app/build.gradle.kts`.

## Rules it follows

- A shortcut counts as YouTube Kids only when it comes from GBox or GSpace. A browser can make one with the same name, and that is a website.
- The Kids tab never opens a website, a browser, a web view or an embedded player. The older Kids Zone list with its built-in player was removed in v65.
- `KidsSeen` follows media sessions only from the moment YouTube Kids is opened from the launcher until the launcher is back, and leaves out what already played.
- A media session from a container carries the container's name. When more than one media app was added from it, no app name is guessed.
- "Supported" on the test page needs proof from the same tablet and the same app version.
- Nothing runs in the background. `LauncherApps.Callback` reports changes; while the launcher is out of sight they wait for the next return.

## Limits

- An app without a shortcut cannot be seen.
- CinematicOS must be the default launcher to receive or change shortcuts. Those already added still open without it.
- Songs, links and searches cannot be sent into an app inside a container; only its media buttons work.
- If GBox or GSpace shares no media session and no media notification, Android offers no other permitted way to read the song.

## Build

Push to GitHub: `.github/workflows/build.yml` runs `gradle assembleRelease` (JDK 17, Gradle 8.7) and uploads the artifact **CinematicOS**.
With Android SDK 34 on a computer: `gradle assembleRelease`, then `app/build/outputs/apk/release/app-release.apk`.

## Compatibility report

Checked on the Android 10 emulator with pretend apps. **Nothing below was checked on a MatePad 11, on HarmonyOS, or with the real GBox, GSpace, YouTube Kids or YouTube Music.**

| Case | Code | Emulator with pretend apps | Real tablet |
|---|---|---|---|
| YouTube Kids on Android | done | opens | Not tested |
| YouTube Kids in GBox | done | shortcut accepted, opens, also after a restart | Not tested |
| YouTube Kids in GSpace | done | shortcut accepted, opens | Not tested |
| YouTube Kids missing | done | message and "Open GBox"; no website was started | Not tested |
| Shortcut switched off, container removed | done | entry leaves the Kids tab and the app list | Not tested |
| YouTube Music in GBox | done | title, artist, picture, time, lyrics, play, pause, next; Control Center too | Not tested |
| YouTube Music in GSpace | done, same path as GBox | not run | Not tested |
| Media session missing | done | the notification's title, text, picture and buttons are used | Not tested |
| Own LRC file | done | added through the file picker, follows the song | Not tested |

## Tests

- Logic: `.github/test/logic/BridgeCheck.kt` together with `BridgeLogic.kt`, any Kotlin compiler.
- Emulator: workflow "Tablet screens" with focus `bridge` or `bridgeways` (this module) and `v66kids` (Kids tab). `.github/test/stub` builds pretend
  GBox, GSpace, YouTube Kids and music apps. They use the same Android calls, but they are not the real products.

### On the tablet
1. Settings > GBox and GSpace apps: make CinematicOS the default launcher if the page asks for it.
2. In GBox or GSpace hold YouTube Kids, choose "Create shortcut", then "Add" in CinematicOS.
3. Press the Kids tab: YouTube Kids itself must open.
4. Do the same with YouTube Music, play a song, open the Music tab and swipe down on the top right.
5. Settings > GBox and GSpace apps > Compatibility test, then "Copy the report".
