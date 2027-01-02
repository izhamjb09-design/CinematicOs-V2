# JARVIS Tablet Control — Implementation Specification

Status: design contract for the Android client. This document does not claim that JARVIS is implemented.

## Product intent

JARVIS is a voice-first assistant embedded in CinematicOS for the Huawei MatePad 11 (2021). It is an action assistant, not merely a chat screen. It must execute supported commands, report the observed result, and clearly explain when Android or HarmonyOS blocks an action.

## Interaction

- Two-way spoken interaction: speech input and spoken responses.
- Understand Bahasa Melayu and English, including common Terengganu phrasing and mixed-language commands.
- Calm, professional, concise voice; do not interrupt media or speak loudly by default.
- Provide a visible push-to-talk control and a readable transcript/action result.
- Keep the microphone off except during an explicitly started listening session.
- A continuous wake phrase is a later, optional feature only after a transparent foreground-service design, visible listening state, battery testing, and a clear off switch. Never silently record or listen in the background.
- Use Android speech services when available; do not promise offline speech recognition unless the selected engine actually supports it. Local command parsing should work without a cloud AI service.

## Command domains

### 1. Apps and launcher
- Open installed apps by spoken name and common aliases.
- Navigate CinematicOS tabs and built-in pages.
- Search installed apps.
- Report when an app is missing, disabled, or cannot be launched.

### 2. Files and storage
- Search, list, preview, and open only files/folders the user has granted access to.
- Use Android Storage Access Framework (SAF) document/tree grants; retain only the permissions Android grants.
- Never silently browse private app data, bypass scoped storage, or claim access to protected folders.
- Copy, move, rename, or delete only within granted locations and only after describing the target. Require explicit confirmation before destructive or overwrite actions.

### 3. Tablet settings and controls
- Read only system values that Android exposes to an ordinary app.
- For controls that Android exposes through public APIs and grants, perform the change and read back the resulting state.
- For restricted controls (for example Wi-Fi/Bluetooth toggles on newer Android versions, protected system settings, refresh-rate controls, power-off/restart, or privileged system operations), open the relevant Android settings page/panel and guide the user. Do not use root, hidden APIs, accessibility abuse, or device-admin escalation to bypass platform restrictions.
- Supported launcher-owned settings may be changed directly: theme, wallpaper selection flow, widgets, dock, layout, animation profile, and CinematicOS preferences.
- Media volume may be adjusted only through supported AudioManager APIs and with a clear user command.

### 4. Smart automation
- Build user-defined routines from supported actions (for example, open an app and navigate to a launcher page).
- Show the routine steps before saving. Ask before any step that changes a device setting or affects files.
- No background automation that bypasses Android permission or battery rules.

## Confirmation and safety model

- Low-risk, reversible actions: may execute immediately after a clear command (open app, switch CinematicOS tab).
- Device setting changes: confirm when ambiguous or when the change has a meaningful side effect; verify the final state.
- File delete, overwrite, move, share, or bulk operations: always show exact target and request explicit confirmation.
- Purchases, payments, account/security changes, sending messages, or other external side effects: never execute without a separate explicit confirmation step.
- Never infer confirmation from silence or an unrelated utterance.

## Architecture

1. VoiceSession: owns explicit start/stop state, speech recognizer lifecycle, partial/final transcript and errors.
2. IntentParser: deterministic local parser for supported commands, aliases, Malay/English and common colloquial phrasing. Unknown commands are not executed.
3. ActionRouter: allow-listed action registry. Every action returns structured success, blocked, needs_confirmation, or failed status with a human-readable explanation.
4. AppActions: uses the existing installed-app list and launcher open path.
5. LauncherActions: changes existing CinematicOS navigation and preferences through existing state/view-model pathways.
6. FileActions: SAF-only operations, with persisted URI permissions and explicit target previews.
7. DeviceActions: public Android APIs only; settings intents/panels for restricted operations.
8. SpeechOutput: Android TextToSpeech with language/voice availability checks and a mute/volume setting.
9. PermissionStatus: explains missing permissions and opens the relevant system page; never requests broad permissions without a specific feature need.

## Performance and privacy

- Balanced AI Performance Profile: local parsing for common commands; optional cloud AI only for complex requests when configured and explicitly enabled.
- No paid services by default. No API keys in source, APK, logs, or chat.
- Load voice components only while needed; release recognizer/TTS resources when the session ends; pause during battery saver or when the app is backgrounded.
- Do not store raw audio. Keep transcripts/action history local and user-clearable; store only what is necessary.
- Do not send device inventory, file names, or private content to cloud AI unless the user explicitly requests that action and sees what will be shared.

## Delivery phases and acceptance criteria

### Phase A — reliable push-to-talk foundation
- Visible mic button, start/stop, transcript, Malay/English recognition availability, spoken response.
- Deterministic commands: open app, open CinematicOS tab/page, help, cancel/stop.
- Unknown/ambiguous requests never trigger an action.
- Tests cover aliases, mixed-language phrases, cancellation and unknown commands.

### Phase B — launcher and settings actions
- Add allow-listed actions for launcher preferences and supported system settings.
- For every setting change, read back state and report success/failure accurately.
- Restricted actions route to the correct Android settings page/panel.

### Phase C — permissioned file assistant
- SAF folder/file selection, listing, search and opening.
- Confirmation UI and tests for destructive/overwrite operations.
- No broad storage access or private app-data access.

### Phase D — routines and optional advanced voice
- User-authored routines, explicit review and permission checks.
- Evaluate optional wake phrase only with visible foreground-service notification, microphone privacy indicator, user-controlled enable/disable, and battery tests on the actual MatePad.

## Current implementation gap

The current Android code contains a basic one-shot RecognizerIntent command that can open an app or tab. It is not a full JARVIS assistant: there is no continuous voice session, speech output, general action router, permission-aware file command system, or verified system-control layer yet. Build these in phases without replacing existing launcher navigation or tabs.
