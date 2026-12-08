# CMI 0.2.0 — Cycle 04.B: Native Controls and Command Removal

## Scope and base

- Branch: `develop/cmi-0.2.0`
- Approved baseline: `fa0c52f8f26638ff55139a421c3aeca81aa44517`
- Validation uses the pinned dependency JARs listed below. No dependency or third-party JAR was changed.
- This report distinguishes deterministic policy/build checks from in-game behavior. Minecraft was not started.

| Dependency | Exact version / artifact | SHA-256 |
|---|---|---|
| Create | 6.0.10, `create-1.21.1-6.0.10.jar` | `EF87FE5709F1BA1F5B8BB20A2925B5AFB4669E178FD6D8BF10C167759EEFE37A` |
| Create Big Cannons Modern Warfare | 0.0.6v, `cbcmodernwarfare-0.0.6v+mc.1.21.1-neoforge.jar` | `F8BBFCB4766F08A88C773A60AA154C4EB9704F974266E00F00569C765667A348` |
| Warium CE | 1.0.4, `wariumce-1.0.4.jar` | `AA0DD2FA8B5C8C2B4FFF40B4FE2189D94BC9D07240F43A5E6AF95D109B39E27E` |
| CBC Warium CE bridge | 1.2.0, `cbcwariumce-1.2.0.jar` | `A1A6D1F972F61E2CD5BD1A78AA19A858964F9A26E97A238962552073921DE85B` |
| Create: Radars | 5.1.3, `create_radar-5.1.3-1.21.1.jar` | `F06300FE8A5E663720F38944094B2F367D6912E15A4E1C6C0DAF4369CB6D2C25` |

Create is 19,123,767 bytes, CBC Modern Warfare 2,119,734 bytes, Warium CE 11,933,933 bytes, its CBC bridge 1,218,022 bytes, and Create: Radars 5,736,688 bytes. These hashes were recomputed from the exact compile inputs.

## Native controls implemented

### Compact Neo Warfare mount: CIWS

`NativeBlockControls` attaches a Create `ScrollValueBehaviour` through `BlockEntityBehaviourEvent.forType` for the pinned compact-mount block entity. The 0/1 value box requires the Create Wrench and delegates enable readiness and state changes to `CiwsCoordinator`.

The handler rechecks the authenticated owner and exact current block entity on the server, validates `enableError` before activation, and sends the confirmed mode back to clients. Deactivation uses `CiwsCoordinator.setEnabled`, which clears its temporary locks, tracker, reservations, and timers. Existing readiness and safety gates remain active. No selector, tracking, rotation, or firing physics was changed.

### Infrared seeker: interceptor mode

The seeker block entity does not implement Create's behavior API. A localized sneak + empty-hand right-click toggles its existing `cmiInterceptor` flag through the typed `NativeConfigurationService` allowlist. The event is limited to this seeker and does not consume the Create Wrench, preserving the audited CBC wrench interaction. Ownership, reach, current block identity, server thread, and state type are checked again before persistence and synchronization.

The legacy `/cmi interceptor` route was also used to set the same flag on CBC cannon mounts and compact mounts. Those mount-side settings do not yet have an equivalent native control. The command is therefore retained only for those two mount types; it rejects seeker blocks and all other components. Native seeker configuration no longer uses the command.

### Warium Radar Spear

On loaded and empty Radar Spear hardpoints, the Create Wrench is used as a contextual control candidate: normal click toggles the existing automatic-mode flag; sneak-click cycles between native Warium mode, `direct_sable`, and `explosive_sable`. Mode changes are refused while auto is active; auto activation is allowed only for a loaded hardpoint after `RadarSpearAutomation.enableError` passes. Existing Warium reload uses empty hand and is left untouched. State is saved to the current block entity and synchronized; the empty hardpoint is supported so its existing NBT transition can retain the fields.

This interaction choice and the loaded-to-empty persistence path are source/API-level decisions only. Their actual event ordering and state continuity require a later in-game check.

### Create: Radars native Data Link

The implementation uses the 5.1.3 public `RadarDataLinkRegistry`, `RadarDataLinkInteractionRegistry`, `RadarNetworkApi`, `RadarDataLinkProvider`, `RadarDataLinkInteraction`, and `RadarDataLinkContext`. A player first selects a reachable, confirmed-owner `NetworkFiltererBlockEntity` with the original Data Link item; the selection is held server-side for 600 ticks. The player can then walk to the weapon endpoint and click it, so both endpoints need not be simultaneously within reach.

On completion, CMI revalidates the logged-in player, the same controller instance, dimension, owner, target reach and owner, and the current native network. Exactly one loaded physical Stationary Radar or Radar Bearing is required; its confirmed owner must match the controller and weapon owner. The existing CIWS/Radar Spear binding methods perform the persisted link. Unsupported, stale, multi-radar, unloaded, or cross-owner cases fail closed. No coordinates, UUIDs, client-supplied ownership, new radar network, or chunk loading are used. Sable endpoints remain unavailable and non-executable.

## Placement ownership and authorization

Placement capture remains authenticated and deferred until the placement event is committed. It captures only the eligible current component instance and does not claim older blocks on first interaction. New eligible Data Link filterers and empty Radar Spear hardpoints are included. Every native mutation re-resolves the player, reference, component instance, dimension, distance, and confirmed owner on the server immediately before writing. No OP permission is required for these native owner controls. Existing typed NBT writers preserve unrelated component data.

## Command inventory

Baseline command routes audited in `CreateMilitaryIntegration` and `MountedSystemCommands`:

| Baseline route | Cycle 04.B outcome |
|---|---|
| `/cmi claim` | Removed. New supported components acquire owner only from authenticated placement. Legacy unowned components are not assigned by interaction. |
| `/cmi ships`, `/cmi relation`, `/cmi mounted inspect world|sable` | Removed as diagnostics. |
| `/cmi ciws`, `/cmi ciwsradar` | Removed for supported world compact mounts; replaced by the contextual Create behavior and native Data Link. Sable execution remains blocked. |
| `/cmi interceptor` on an infrared seeker | Removed; replaced by the seeker interaction. |
| `/cmi interceptor` on CBC cannon/compact mounts | Retained temporarily because these two existing `cmiInterceptor` settings lack a native mount control. The route is restricted to those types and keeps server-side owner and freshness checks. |
| `/cmi radarspearprofile`, `/cmi radarspearradar`, `/cmi radarspearauto`, `/cmi managed` | Removed for world/empty hardpoints; replaced by the hardpoint controls and native Data Link. Sable execution remains blocked. |
| `/cmi heat` | Retained temporarily. It persists the historic Sable thermal signature after two fresh owner checks. No dependable native thermal source has been verified. |
| Mounted Sable CIWS/Radar Spear configuration variants | Removed with `MountedSystemCommands`; no Sable execution path was opened. |

There is no remaining `/cmi shipowner` route in this baseline; Sable ownership was delegated to Sable Cleanup earlier. `MountedSystemCommands.java` was deleted. The only registered command children are `heat` and `interceptor` (with `interceptor` restricted as above). Consequently, command removal is **not complete**.

### Pending cycle assignments for SOL

- `/cmi heat`: the approved 04.A report says a future guidance/thermal cycle must replace manual thermal marking, but does not name a numbered cycle. SOL must assign the owning cycle and approve retirement after a real source is established.
- `/cmi interceptor` for CBC mounts: candidate owner is the next launcher/mount-controls cycle (Cycle 05), but no approved cycle specification assigns this exact control. SOL must confirm the owner and approve removal after native mount control is available.

Do not remove either remaining route until SOL assigns/approves its replacement cycle. Neither is a permanent player-facing mechanism.

## Files changed

- `src/main/java/local/cmi/core/NativeBlockControls.java` — Create behavior and contextual block interactions.
- `src/main/java/local/cmi/core/NativeControlsPolicy.java` — deterministic mode, value, command-scope, and link-session policy.
- `src/main/java/local/cmi/core/NativeRadarDataLinkControls.java` — server-side adapter for the original Data Link selection flow.
- `src/main/java/local/cmi/core/NativeConfigurationService.java` — typed persistence, sync, and freshness support for the new endpoints.
- `src/main/java/local/cmi/CreateMilitaryIntegration.java` — event registration and retirement of replaced command routes.
- `src/main/java/local/cmi/MountedSystemCommands.java` — deleted.
- `src/main/java/local/cmi/missiles/RadarSpearAutomation.java`, `src/main/java/local/cmi/weapons/CiwsCoordinator.java` — hardpoint support and removal of obsolete command guidance.
- `src/main/resources/assets/create_military_integration/lang/{en_us,es_es,es_ar}.json` — translated contextual messages and temporary-command messages.
- `src/test/java/local/cmi/core/NativeControlsIntegrationRegression.java` — new deterministic regression suite.
- Existing `NativeConfigurationRegression`, `SableOwnershipAdapterRegression`, and `ShipOwnershipRegression` — expectations updated for retired commands.
- `build.gradle` — registers the new suite in `check`.

No mixin or descriptor was added or changed; therefore no mixin injection point changed in this cycle. No payload was added: the controls use Create's behavior/Data Link paths and server-side event handling.

## Regressions and evidence

The new deterministic suite has 22 assertions. They combine calls to production policy/service functions (owner authorization without OP inputs, stale owner/component rejection, typed persistence, mode transitions, and Data Link session checks) with structural wiring checks for the external behavior and callbacks. The existing 26 regression suites remain registered; `check` runs them together with the new suite. These checks do not prove GUI visibility, actual interaction ordering, packet/client synchronization, or world persistence inside Minecraft.

Translation resources parse as JSON and have matching key sets across `en_us`, `es_es`, and `es_ar`.

## Validation status

Executed on the final source candidate with Java 21 and the exact dependency directories used for this cycle:

- `verifyDependencies --offline` — PASS.
- `clean build --offline` — PASS.
- `check --offline` — PASS; all 26 existing JavaExec regression suites and the new 27th suite ran. `NativeControlsIntegrationRegression` passed 22 deterministic assertions. Existing suite outputs included 53 assertions for native configuration, 86 for Better Targeting integration, 63 for OperationalCore, and 1,088 for safety/performance.
- `git diff --check` — PASS.
- Locale JSON parsing and key parity — PASS; 105 matching keys in `en_us`, `es_es`, and `es_ar`.

No mixin source or descriptor changed in this cycle.

Static source/API and deterministic checks are not runtime validation. Still untested: dedicated-server/client class loading, visual placement and usability of the Create value box, CBC assembly persistence of the compact behavior, seeker click conflicts and launch persistence, Warium wrench event order and loaded/empty transition persistence, actual two-step Data Link UX, and player-visible state synchronization. Minecraft was not started as required.

## Artifact

- JAR: `create-military-integration-0.1.0-dev.jar`
- JAR size: 468,681 bytes.
- JAR SHA-256: `64680A662E9573C537547310CADEB1EF35CC37B8F19DB5C7014F41BB17A266FC`.
