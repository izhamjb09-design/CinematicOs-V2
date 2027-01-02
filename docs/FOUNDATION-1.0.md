# CinematicOS — Foundation 1.0

Status: planning baseline; documentation only.
Date: 2027-01-03
Primary repository: `izhamjb09-design/CinematicOs-V2`
Baseline branch: `main`, app version `6.0-v67`

## 1. Product direction

CinematicOS is an Android tablet launcher and system-style experience. Foundation 1.0 keeps the existing app as the base and improves it in controlled steps.

Design direction: **Native System** — a calm, polished interface inspired by the clarity and consistency of modern tablet system UI. The aim is to feel like a coherent native product, not a collection of unrelated visual effects.

Core principles:
- Keep the existing Home, Movies, Kids, Music, Games, Apps, Settings and system panels unless a change is reviewed and approved.
- Prefer clear hierarchy, readable typography, consistent spacing and predictable navigation.
- Use motion to explain state changes, not as decoration.
- Respect system animation settings and reduce motion when requested.
- Avoid excessive blur, glow, particles, always-running motion and unnecessary background polling.
- Make the interface responsive to tablet landscape and portrait layouts.
- Be honest when Android does not expose a system capability to ordinary apps.

## 2. Device and platform baseline

Primary target: Huawei MatePad 11 (2021).
Current project baseline: minSdk 29, compileSdk 34, targetSdk 34, Java 17, Gradle 8.7, Android Gradle Plugin 8.5.2, Kotlin 2.0.20, Jetpack Compose.

The exact HarmonyOS/EMUI version on the tablet must be confirmed during device testing. Vendor behaviour can differ from standard Android emulators.

## 3. Existing capability preservation

The current documented modules remain in scope:
- Launcher Home, including the Climate Control module within the Home tab, app catalogue, favourites, categories, sorting, hide/unhide and dock.
- Movies and Kids discovery/launcher surfaces.
- Music and Android media-session integration.
- Settings, Control Center and notification shade.
- System Center and device information/usage/storage/network views.
- Weather support, Visual & Productivity tools and widgets. Climate Control remains part of the Home tab; it is not a separate top-level tab.
- Connectivity Hub, QR-based transfer, nearby-device discovery, Bluetooth information and home-theatre status.
- Smart Performance Engine and performance profiles.
- GBox/GSpace shortcut bridge.

A module is not considered verified merely because its source file or UI exists. Verification requires a successful build and a documented test of the relevant behaviour.

## 4. Architecture rules

1. Keep platform access behind small Android-facing components; keep decision logic testable without Android where practical.
2. Keep UI state explicit and lifecycle-aware.
3. Stop or reduce polling, animation and media work when the launcher is not visible.
4. Load expensive images and modules only when needed; release caches under memory pressure.
5. Keep settings and backup formats backward-compatible where possible.
6. Keep permission requests contextual, explain why they are needed, and handle denial without crashing.
7. Never pretend that an app can perform system-only actions. Open the relevant Android panel/settings page when the platform requires it.
8. Do not put credentials, signing keys, tokens or private configuration in source control.

## 5. Performance profile

Use a balanced approach:
- Normal use should prioritize responsiveness and visual consistency.
- Reduce ambient motion and refresh work when idle.
- Suspend nonessential work while backgrounded or screen-off.
- Use lower-cost effects under battery saver or memory pressure.
- Avoid repeating work when data has not changed.
- Measure real frame timing and memory; do not invent FPS, CPU, battery or RAM improvements.

The existing Smart Performance Engine is the baseline. Any future optimization must be measured against the same scenario and device/emulator conditions.

## 6. AI and voice direction — future phase

The long-term concept is a free-first hybrid assistant:
- Local/device-side handling for simple commands where supported.
- Optional cloud processing for more complex requests.
- No paid service or subscription without explicit approval.
- Load AI features on demand and release resources when idle.
- Keep keys and tokens out of the app repository and client-side source.
- Explain Android permission limits before claiming control of apps, files, settings or connected devices.

JARVIS is planned as a voice-first action assistant, not a chatbot. Its command scope, permission model, phased implementation and acceptance criteria are defined in [JARVIS-TABLET-CONTROL.md](JARVIS-TABLET-CONTROL.md). The current one-shot voice command is only a starting point; it is not full JARVIS.

AI integration is not a Foundation 1.0 completion requirement. First stabilize the launcher, permissions, lifecycle, performance and device compatibility.

## 7. Quality gates

A change is ready to merge only when:
- The project builds on the current supported toolchain.
- Relevant automated tests pass.
- No existing tab or navigation route is unintentionally removed.
- Permission denial and unavailable-device cases are handled.
- Portrait and landscape layouts remain usable.
- Background/foreground and screen-off behaviour are checked where relevant.
- Performance is compared using repeatable measurements.
- The change is documented, reversible and limited in scope.

Physical-device testing is required for Huawei-specific behaviour, Bluetooth/audio routing, launcher selection, system panels and vendor permissions.

## 8. Delivery phases

### Phase 0 — Baseline (current)
- Record repository and toolchain baseline.
- Review release signing and secret hygiene.
- Run a clean build of the current main branch.
- Identify existing test tasks and their scope.

### Phase 1 — Stability
- Resolve build/test failures without changing product behaviour unnecessarily.
- Audit manifest permissions and exported components.
- Verify launcher setup and recovery.
- Verify app lifecycle and orientation behaviour.

### Phase 2 — Native System consistency
- Review shared typography, spacing, shapes, surfaces and colour tokens.
- Align Home, tabs, Settings and panels.
- Keep effects restrained and configurable.
- Preserve existing user settings and navigation.

### Phase 3 — Performance and accessibility
- Measure frame timing and memory on repeatable workloads.
- Verify Lite/Balanced/Cinematic profiles.
- Check reduced-motion, text scaling, contrast and touch targets.
- Fix confirmed bottlenecks only.

### Phase 4 — Tablet integration
- Test media, notification access, storage/usage access, Bluetooth, Wi-Fi and system settings hand-offs.
- Validate all main tabs on the MatePad.
- Record unsupported platform behaviours clearly.

### Phase 5 — Future capabilities
- Improve Climate/Weather presentation only after confirming the intended module boundary.
- Plan voice/AI integration with permission, privacy, battery and cost controls.
- Add features incrementally without destabilizing the launcher.

### Phase 6 — Release readiness
- Set up dedicated protected release signing.
- Build and test a release candidate.
- Complete the device matrix and known-issues list.
- Publish only after approval.

## 9. Change-management rules

- Do not rewrite the app from scratch.
- Do not remove existing tabs to simplify the architecture.
- Work on a separate branch for each meaningful change.
- Keep commits small and descriptive.
- Before a broad refactor, document affected files, behaviour risks and rollback steps.
- Do not claim success until the relevant build/test/device evidence exists.
