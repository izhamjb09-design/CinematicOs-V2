# CinematicOS — MatePad 11 Device Test Matrix

Target: Huawei MatePad 11 (2021)
Baseline: CinematicOS 6.0-v67
Status: planned; no new physical-device test results are claimed here. The current reviewed Android source does not yet expose a verified Climate Control client in Home; keep that test blocked until the client is implemented and connected to the existing backend.

## Before testing

- Record the tablet's exact HarmonyOS/EMUI version and Android API level.
- Record CinematicOS commit SHA and APK version/build type.
- Keep Huawei's original launcher available as the recovery option.
- Test with a backup of CinematicOS settings available.
- Do not use a production signing key for test builds.

## Core launcher

| Test | Steps | Expected result |
|---|---|---|
| Default launcher | Set CinematicOS as Home app | Home opens and remains selected after restart, if supported by this OS version |
| Recovery | Switch back to Huawei Home in system settings | Huawei launcher opens normally |
| Orientation | Rotate portrait/landscape repeatedly | No clipped controls, blank panels or lost navigation state |
| Home state | Switch tabs, open another app, return using Home | Previous tab/state is restored as documented |
| App catalogue | Refresh after installing/uninstalling an app | List updates without duplicate or stale entries |
| Dock | Pin, move, collapse and reopen dock | Position and pins remain consistent |
| Climate Control | Open it from its location inside Home; test status, controls, offline and reconnect states | It stays within Home; no duplicate top-level tab; failures are explained without a crash |

## Main tabs and media

| Area | Test | Expected result |
|---|---|---|
| Movies | Open poster/app destinations | Opens the intended installed app; no claim of embedded video playback |
| Kids | Open supported destination and unavailable cases | Correct app hand-off and clear fallback message |
| Music | Play/pause/next from a supported media-session app | Controls reflect the active session; unsupported apps show limited state |
| Notifications | Grant and deny notification access | Clear explanation; no crash on denial |
| Music session | Switch player apps and stop playback | UI follows the current Android media session |

## System panels and permissions

| Area | Test | Expected result |
|---|---|---|
| Control Center | Change brightness/volume/rotation where allowed | Supported settings change; system-only controls open Android settings/panels |
| Do Not Disturb | Grant and deny policy access | Works after grant; explains denial |
| Modify system settings | Grant and deny access | Brightness/rotation-related controls handle both paths |
| Usage access | Grant and deny access | Usage screen reports unavailable state without crashing |
| Storage | Grant/deny media access and use folder picker | Correct totals or clear unavailable explanation |
| Bluetooth | Grant Nearby Devices permission; scan and pair | Device list appears only with permission and Bluetooth enabled |
| Wi-Fi/network | Toggle Wi-Fi externally and return | Displayed state refreshes; no false promise of system-level switching |
| Screen recording | Start and cancel Android's capture prompt | Android consent is respected; cancellation is safe |

## JARVIS voice assistant

| Test | Expected result |
|---|---|
| Start/stop push-to-talk | Microphone is active only during the user-started session |
| Malay and English command | Transcript is shown and supported command is parsed correctly |
| Terengganu colloquial phrasing | Known aliases resolve; uncertain phrases do not execute actions |
| Open app/tab | Correct target opens and result is reported |
| Unknown or ambiguous command | No action; assistant asks for clarification or explains unsupported command |
| Spoken response | TTS reports the actual outcome and respects mute/volume settings |
| Permission denied | Clear explanation and relevant Android settings hand-off |
| File operations | SAF-granted locations only; destructive actions require confirmation |
| Restricted system control | Opens Android settings/panel instead of claiming unsupported direct control |
| Background/battery saver | Listening stops or pauses; no hidden microphone activity |

## Climate Control and Tuya integration

- Confirm the Home entry point and identify the exact UI composable/state owner.
- Confirm the app talks only to the configured HTTPS backend; Tuya Access ID/Secret remain server-side.
- Confirm the app-key is not hard-coded into a public repository or exposed in logs.
- Test missing backend configuration, invalid app-key, expired Tuya token, cloud timeout, offline device, unsupported datapoint and refused command.
- Confirm that controls are limited to datapoints explicitly marked writable by the backend.
- Confirm the UI refreshes actual device state after a command instead of treating request acceptance as proof that the device changed.
- Verify no repeated rapid polling while Home is hidden or the screen is off.
- Use a test device/account and get explicit confirmation before sending commands to a real appliance.

## Bluetooth home-theatre audio

- Pair the receiver in Android Bluetooth settings.
- Check that CinematicOS reports the actual Android output route.
- If Bluetooth A2DP is active, show it as stereo; do not label it true discrete 5.1.
- Only report multichannel when Android reports multiple channels, then verify each speaker with a suitable test source.
- Do not claim the launcher can force Bluetooth pairing, connection or disconnection.

## Performance and reliability

| Test | Expected result |
|---|---|
| Leave Home idle for 3 minutes | Ambient motion rests as designed; no runaway redraw |
| Switch to another app for 1 minute | Launcher background work is suspended/reduced |
| Screen off/on | No continuous animation or unnecessary polling while off |
| Battery saver | Performance profile reduces optional work |
| Low-memory callback | Caches can be trimmed; app remains usable |
| Rapid tab switching | No duplicate listeners, stuck overlays or crashes |
| Repeated permission denial | No crash or infinite permission prompt |
| Restart tablet | Settings, wallpaper and tab state persist as designed |

## Results log

For each test, record:
- Date and tablet OS version.
- App version and commit SHA.
- Pass / fail / not tested.
- Short reproduction steps and screenshot/log evidence where appropriate.

Do not mark a test as passed based only on source inspection or a desktop browser preview.
