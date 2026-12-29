# Version 68: Home, climate control, widgets, Live Island, lock screen

## New files
- `ModLogic.kt` rules without Android code: aircond, module settings, lock screen, 31 widget designs, 13 styles (429 checks on a computer, none failed)
- `Modules.kt` fonts, icons, light or dark, the bedroom and its frosted glass
- `Climate.kt` the aircond control and its one shared state
- `OwnWidgets.kt`, `WidgetStudio.kt` widgets, their editor and the page with all designs
- `LiveIsland.kt`, `LockScreen.kt`, `ModPages.kt` the island, the lock screen and the settings pages
- `res/drawable-nodpi/room.jpg`, `room_soft.jpg`; `.github/fonts.sh` fetches the open fonts (SIL OFL) when the app is built

## Changed files
`MainActivity.kt`, `StreamHero.kt` (app row), `Widgets.kt`, `Weather.kt` (hours and days), `SettingsApp.kt`, `SettingsPages.kt`, `AppRepository.kt`, `LauncherViewModel.kt`, `Backup.kt`, `AndroidManifest.xml`, both workflows

## What is not real yet
- **The aircond is a Demo.** No signal is sent. The rules follow the manual of the Coway CAC09-ST01F and CAC12-ST01F, but its infrared codes are not published. The screen says so after every change.
- The manual gives no lowest and highest temperature; 16 to 31 is a starting value and can be changed in the settings.
- Battery levels of Bluetooth devices only show when Android passes them on (Android 12 and later, keyboards and mice).

## Lock screen
It lies in front of the tablet's lock through `setShowWhenLocked`; a swipe asks Android with `requestDismissKeyguard`. Android alone sees the PIN. It is off until it is switched on. Over other apps it needs the launcher's accessibility service, because Android stops other apps from opening a screen from behind.

## Permissions
`READ_CALENDAR` is new. It is only asked for by the Agenda widget.

## Widgets of older versions
They stay as they were. One of them takes a new design only when something is changed in the editor.

## Build and test
`bash .github/fonts.sh && gradle assembleRelease`. Emulator: workflow "Tablet screens" with focus `v68home`, `v68widget` or `v68isle`. All tests ran on an emulator with Android 10, none on a MatePad.

## Version 69
The aircond control takes the colour of its temperature, with ice below about a third of the range and warm air above two thirds (`ClimateAir.kt`; both can be switched off). The bedroom is a picture of our own, drawn by the small programs in `docs/room`. The app row in Movies is smaller.

## Aircond connection (v70)

| File | What it does |
|---|---|
| `backend/` | The person's own Cloudflare Worker. The only place with Tuya's Access ID and Secret. Guide: `backend/README.md` |
| `LinkLogic.kt` | Requests to SwitchBot, Home Assistant and the backend; `DpPlan` maps the datapoints a device describes to the control. No Android code |
| `ClimateLink.kt` | Chosen app, encrypted keys, connecting by itself, sending one command at a time, waiting for the aircond's own report, diagnostics |
| `AircondApps.kt` | App picker, key dialog, settings and diagnostics page |
| `StatusMarks.kt` | Clock, Wi-Fi and battery marks |
| `ClimateAir.kt`, `Climate.kt`, `Modules.kt`, `LockScreen.kt` | Snow and vapour on every control, bedroom in cold and warm light |

Not tried with a real Tuya account, SwitchBot account or Coway aircond. Tested against stand-ins (`backend/test`, `.github/test/ha.py`).
