# CMI 0.2.0 — Cycle 04.A: Native Configuration Foundation

## Scope and baseline

- Repository: `Francho2002/create-military-integration`
- Branch: `develop/cmi-0.2.0`
- Starting commit: `72296371fccb6c56872fe928f9adb5a46239194b`
- Java: 21.0.11
- Dependencies: unchanged and checked against `dependency-hashes.properties`
- Minecraft/client/server: not started; no runtime or visual UI claims are made
- Command registrations: retained for this foundation; removal remains Cycle 04.B

This cycle establishes a shared server authorization and ownership foundation and captures the authenticated placer for supported new land components. It does not add a central military screen, a new command, a dependency, a parallel owner store, or a new radar network. Commands are transitional development controls, not the intended player configuration interface.

## Implemented foundation

`NativeConfigurationService` is now called by the existing mutation routes for heat, interceptor, CIWS, Radar Spear profile/link/automatic mode, and managed state. Each block mutation resolves the current server-side `MountedBlockReference` again and checks:

- The call is on the server thread and the authenticated, connected, non-spectator player is the actual `ServerPlayer` for that level.
- The reference dimension matches the player's level and resolves to an already loaded component.
- The block entity is the exact current instance supplied by the server-side caller, is not removed, remains at its stored position, and has the expected runtime type.
- The player's current position is within eight blocks of the resolved physical component. Sable positions use the live transformed world center.
- The current owner is confirmed and matches the player. Sable ownership is resolved only through Sable Cleanup. Land ownership is checked against the native ballistic-computer owner or the existing CMI BE NBT; a position-only historical claim without matching BE ownership NBT is rejected as stale.
- Sable Cleanup/API failures, missing identities, inconsistent data, removed components, and invalid settings fail closed.

The service writes only the audited boolean fields and two existing Radar Spear profiles, preserving unrelated BE NBT. It does not expose an arbitrary key/value writer. Before changing a Radar Spear profile or managed flag, an active or malformed automatic-mode flag must be cleared by the authorized owner. The existing machine-specific readiness and link checks remain in `CiwsCoordinator` and `RadarSpearAutomation`.

### Placement-time land ownership

The server `BlockEvent.EntityPlaceEvent` handler captures ownership only when the placer is a live authenticated `ServerPlayer`, the placed block entity is still the exact loaded instance, it is outside a Sable plot, and its class is in the audited list: compact cannon mount, CBC cannon mount, infrared seeker, Warium Radar Spear hardpoint, Create: Radars Stationary Radar, or Radar Bearing. It writes through the existing `CmiData` SavedData and BE `cmiOwner` fields. It does not create a new registry.

The capture is one-time and does not replace an existing CMI claim, any owner NBT (including malformed NBT), or a native owner. It is not run on interaction or chunk load. Ballistic computers are excluded from this capture path because they already expose an original owner source. Sable plot components are never assigned through CMI.

`/cmi claim` remains as a permission-level-2 transitional administrative recovery/bootstrap path for loaded world block entities. It rejects a different or indeterminate existing owner and cannot reassign a known owner. Its presence does not make first interaction a source of ownership. Sable plots remain excluded.

### Typed settings and current write paths

- `cmiInterceptor`: only the existing seeker/CBC-mount/compact-mount types.
- `cmiManaged`: only a Warium Radar Spear hardpoint; the former broad arbitrary-BE setter is closed.
- `cmiRadarProfile`: only `direct_sable` or `explosive_sable`, with the existing automation disabled first.
- `cmiCIWS`, radar bindings and `cmiRadarAuto`: still use their existing coordinators, including their loadout, physical radar, owner, state and Sable non-executable checks.
- `hot`: still uses the existing `CmiData` state; it now requires a live, confirmed Sable owner and a loaded ship within the same eight-block interaction bound.

All current setters still have the legacy permission-level-2 command surface. The common service is reusable by a future native interaction/payload path without treating client NBT as authority. This cycle does not yet expose settings to non-operator players through a graphical control.

## Command inventory and migration plan

Both command roots require permission level 2. Write commands below also use server-side owner checks after this cycle; read-only diagnostics are distinguished from mutations. `CmiData` is the existing world `SavedData` (`create_military_integration`), while per-component configuration remains in existing block-entity NBT.

| Command | Function and persisted data | Current permission/consumer | Native replacement or disposition |
|---|---|---|---|
| `claim` | Assigns an initially unowned world block entity; existing `claims` SavedData and `cmiOwner` BE NBT. Sable is refused. | Permission 2 and authenticated player; combat reads through `CombatServices.actor`. It now refuses reassignment. | Placement-time capture covers supported new land components. Keep the explicit legacy recovery route until 04.B removes it after migration is adequate. |
| `ships` | Lists loaded sublevels and the live Cleanup owner/confidence; no writes. | Permission 2; diagnostics only. | No configuration replacement. Retire or move diagnostics in 04.B. |
| `relation` | Displays the current player's relation to one loaded Sable contact; no writes. | Permission 2 and player; reads `CombatServices.relation`/FTB Teams. | Diplomacy is already managed in FTB Teams. Retire or move this diagnostic in 04.B. |
| `heat` | Adds/removes a Sable UUID in `CmiData.hotShips`, SavedData list `hot`. | Permission 2, player, live confirmed Sable owner and reach; `CombatServices.ship()` sets `MilitaryContact.hot`, consumed by IR guidance/launcher selection. | No dependable native thermal source has been verified. Preserve the manual state; a future guidance/thermal cycle must establish a replacement before removal. |
| `interceptor` | Sets `cmiInterceptor` on IR seeker, CBC mount or compact mount. | Permission 2 plus current owner, exact component and reach; consumed by IR guidance/launcher coordination. | Seeker has no menu or Create behavior hook. Do not assume the mount hook applies to the seeker. Keep until a typed native interaction is implemented and validated; removal in 04.B only after replacement. |
| `ciws` | Sets the existing compact-mount `cmiCIWS` mode and resets temporary locks. | Permission 2 plus current owner, typed mount and existing readiness gates; consumed by compact coordinator/tick/fire guards. | Compact mount has an empty Create behavior extension hook. A native CMI behavior is feasible, but persistence across contraption assembly is unverified. Cycle 05 owns operational CIWS integration; command removal follows a verified native control. |
| `ciwsradar` | Links compact mount to a physical radar; persists the existing dimension/position/typed reference and clears lock state. Sable records are explicitly non-executable. | Permission 2 plus owner of both loaded components; coordinator checks supported running radar and state. | Use Create: Radars 5.1.3 data-link/network APIs; do not create a CMI network or require final-player coordinate input. Operational integration is Cycle 05. |
| `radarspearprofile` | Sets `cmiManaged`, `cmiOwner`, and `cmiRadarProfile` (`direct_sable` / `explosive_sable`). | Permission 2 plus confirmed owner, current hardpoint and valid profile; consumed by Radar Spear mode/bridge/structural paths. | Warium's `createMenu()` is not evidence of a functional config control. Use the existing Warium hardpoint flow only after a real server-validated control is established. World execution: Cycle 06; Sable execution: Cycle 09. |
| `radarspearradar` | Links hardpoint to a loaded/running same-owner physical radar; stores dimension/position/reference. Mounted Sable reference is inspection-only/non-executable. | Permission 2 plus owner and exact/reachable components; consumed by `RadarSpearAutomation`. | Integrate with the native Create: Radars 5.1.3 data link/network; Warium behavior Cycle 06, Sable execution Cycle 09. |
| `radarspearauto` | Toggles `cmiRadarAuto`; auto requires a valid profile and radar link. | Permission 2 plus current owner, exact loaded hardpoint/empty replacement and existing enable checks. | No verified native Warium config UI. A hardpoint interface is a candidate, not a proven control. Cycle 06/09. |
| `managed` | Sets `cmiManaged`; prior code accepted arbitrary block entities and overwrote `cmiOwner`. | Now restricted to an authorized Warium Radar Spear hardpoint; state is consumed by Radar Spear mode/bridge. | Fold into a typed native Radar Spear configuration control; removal with the associated commands in 04.B after replacement. |
| `mounted inspect` | Reports a resolved world/Sable block, owner and physical center; no writes. | Permission 2; read-only diagnostics. | No player setting to replace. Retire or move diagnostics out of the command surface in 04.B. |

`/cmi hostile` and `/cmi hostileuuid` remain absent. Historical `CmiData.enemies` is not an active authority. No commands were added in this cycle. The command regression compares the complete `Commands.literal(...)` set with the audited baseline.

## Native mechanisms verified from the pinned JARs

All results here are static inspection (`jar tf`, `javap`, class/resource inspection), not Minecraft execution.

| Dependency | Exact file | Size | SHA-256 | Findings relevant to configuration |
|---|---|---:|---|---|
| CBC Modern Warfare 0.0.6v | `cbcmodernwarfare-0.0.6v+mc.1.21.1-neoforge.jar` | 2,119,734 B | `F8BBFCB4766F08A88C773A60AA154C4EB9704F974266E00F00569C765667A348` | Compact mount extends Create `KineticBlockEntity` and exposes `addBehaviours(List<BlockEntityBehaviour>)`; the pinned implementation is empty. It has no mount menu/screen. Create 6.0.10's `SmartBlockEntity` does serialize registered behaviors, but per-mode persistence through assembled/moved contraptions requires runtime proof. The existing redstone states concern assembly/fire, not CMI CIWS settings. |
| WariumCE 1.0.4 | `wariumce-1.0.4.jar` | 11,933,933 B | `AA0DD2FA8B5C8C2B4FFF40B4FE2189D94BC9D07240F43A5E6AF95D109B39E27E` | Loaded and empty Radar Spear hardpoints expose menu-provider/createMenu and save/load/update methods. Their `createMenu()` returns a three-row `ChestMenu` without passing the BE as its container, so this is not proof of a usable settings GUI. Native right-click is reload behavior. Replacement procedures attempt to transfer full BE metadata loaded↔empty; one call catches and ignores exceptions, so settings continuity remains runtime-pending. |
| Better Targeting 1.0.0.1 | `create-better-targeting-1.0.0.1.jar` | 417,729 B | `D31DCB676ADE66D47F8165001DE339DF195C9BB5B8E8A31877A246A91F70EF55` | Reuse `BallisticComputerScreen`, `ComputerSettingsPayload`, `applySettings()` and original `Allegiance`. Its settings handler checks authenticated `ServerPlayer`, loaded position, distance² ≤100, BE type and `mayEdit()` before mutation; the screen is the existing UI. Saved owner, friends, code and targeting options have BE save/load paths. For full friend evidence, `Iff.player()` supplements UUID/FTB checks from `Iff.playerId()`. CMI did not replace this screen or payload. |
| Create: Radars 5.1.3 | `create_radar-5.1.3-1.21.1.jar` | 5,736,688 B | `F06300FE8A5E663720F38944094B2F367D6912E15A4E1C6C0DAF4369CB6D2C25` | Use this pinned version only. `DataLinkBlockItem.useOn` is the native two-endpoint, same-dimension flow. The public `RadarDataLinkRegistry`, `RadarDataLinkInteractionRegistry`, `RadarDataLinkProvider`, `RadarNetworkApi` and `RadarDataLinkContext` are available; the context has authenticated player and selected/clicked endpoint data. CMI must integrate through that API and the original network, not add a second network. The current coordinate commands remain transitional only. |

### Infrared seeker

The pinned `InfraredSeekerGuidanceBlockEntity` extends `GuidanceBlockEntity`, which extends Create `SyncedBlockEntity`, not `SmartBlockEntity`; it has neither `addBehaviours` nor a settings menu. Its block's infrared getters read static CBC munition-property JSON. `trackFov`, `lockFov`, range and physical tuning in that JSON are global data-driven defaults, not a per-instance substitute for `cmiInterceptor`. The BE saves tracked entity/lock state; those are runtime guidance fields and must not be repurposed as settings. Keep the command until a dedicated server-validated native control is designed. No flight physics or guidance was changed.

### Historical projectile-owner fallback

`FtbTerritoryExplosionContext` already requires a CMI managed-shot marker and stored owner UUID. A complete supported historical launch tuple is preferred. A versionless complete legacy tuple remains readable for in-flight saves. If history is absent, malformed or has an unsupported version, a native fallback is accepted only for a native `Projectile` whose `getOwner()` resolves to a confirmed identity matching the stored `cmiOwner`. Non-`Projectile` munitions have no equivalent native accessor and remain uncredited without accepted CMI provenance. This cycle leaves that narrow fallback unchanged; it does not infer an owner from a nearby player, platform, or UUID alone.

## Command and data preservation

- `CmiData` and its historical NBT layout were not removed or migrated.
- Existing block configuration fields and Radar Spear loaded/empty transfer code were not rewritten.
- The authorized setter wrappers do not change projectile physics, fire/targeting algorithms, Sable ownership, diplomacy, territorial rules, neutralization, or structural-damage policy.
- Create: Radars uses only its pinned 5.1.3 API facts above; this cycle does not register a custom network/provider before the full interaction/endpoint contract is specified.
- No mixin, dependency metadata, original JAR, optional Mk 82/Mk 84 mixin, or main branch was modified.

## Initial limitations carried into this cycle

- Cycle 03 still requires runtime validation.
- The broad mixin verifier is incomplete because the optional Project: Explosive 0.7.2-beta JAR is absent locally. SOL independently checked the optional Mk 82/Mk 84 mixin members; this cycle did not change them.
- Collision against Sable targets during territorial defense awaits its specific integration.
- Custom Warium structural damage is assigned to Cycle 06.
- No client rendering, interaction, menu, data-link, mounting-transfer, or world save/reload behavior was tested. The static findings above are not runtime acceptance.

## Regression and validation results

Java: `21.0.11`. Dependencies are the unchanged pinned set.

| Check | Result | Evidence and limits |
|---|---|---|
| `verifyDependencies --offline` | PASS | Gradle `:verifyDependencies` verified all listed hashes against the exact external dependency files. |
| `clean build --offline` | PASS | Exact final source compiled, produced the jar and ran all 25 baseline regression tasks plus `nativeConfigurationRegression`. No Minecraft instance was launched. |
| `check --offline` | PASS | Same 26 regression suites individually executed: 25 prior suites plus `nativeConfigurationRegression`. This is the suite count, not an assertion count. |
| `git diff --check` | PASS | No whitespace errors in the publishable diff. |
| New native configuration unit regression | PASS | At the 04.A baseline commit, `NativeConfigurationRegression` passed 30 deterministic assertions for current owner, unauthorized/unknown identity, owner change, removed/replaced component, dimension, reach, stale data, Sable Cleanup authority, allowed values, one-time placer capture conditions, NBT preservation and unchanged command set. This exercises the production gate/value helpers, not Minecraft behavior. |
| Native interface/behavior runtime tests | NOT TESTED | No Minecraft started; compact mount behavior persistence, IR seeker control, Warium menu use, DataLink operation and BE save/reload are pending. |
| CMI runtime installation or world test | NOT TESTED | Explicitly out of scope. |

The 25 retained baseline suites are: `guidanceModeRegression`, `managedGuidanceNbtRegression`, `geometryIntersectionRegression`, `radarSpearModeRegression`, `radarSpearImpactRegression`, `radarSpearStructuralRegression`, `radarSpearBlastGeometryRegression`, `shotContextRegression`, `shipOwnershipRegression`, `sableOwnershipAdapterRegression`, `ftbDiplomacyRegression`, `ftbDiplomacyIntegrationRegression`, `ftbTerritoryRegression`, `ftbOperationalPolicyRegression`, `radarSpearLockRegression`, `ciwsPolicyRegression`, `mountedBlockReferenceRegression`, `ciwsMotionRegression`, `ciwsCoordinationRegression`, `projectExplosiveCompatibilityRegression`, `projectExplosiveInterceptionRegression`, `projectExplosivePermitRegression`, `operationalCoreRegression`, `betterTargetingIntegrationRegression`, and `safetyPerformanceRegression`.

## Changed files

- `src/main/java/local/cmi/core/NativeConfigurationService.java` — common live authorization, placement capture, and typed persistence.
- `src/main/java/local/cmi/CreateMilitaryIntegration.java` — placement event and command delegation/owner checks.
- `src/main/java/local/cmi/MountedSystemCommands.java` — Sable mount writes use the same Cleanup-backed authorization.
- `src/test/java/local/cmi/core/NativeConfigurationRegression.java` — deterministic production-policy regression.
- `build.gradle` — register the new suite; retain all 25 prior suites.
- `README.md` — correct the command-surface summary and link this inventory.
- `docs/cmi-0.2.0/CYCLE-04A-NATIVE-CONFIGURATION-FOUNDATION.md` — this report.

## Artifact and delivery

- Generated artifact: `build/libs/create-military-integration-0.1.0-dev.jar`
- Size: **453,909 bytes**
- SHA-256: `68890C3C1E1E77AE2E63BC4FBEB5B9F6FB8F537389614B829ED2993077B02467`
- Commit and remote branch equality are recorded in the cycle handoff after publication to `develop/cmi-0.2.0`.

No runtime GO is implied. This cycle's result is a static/build-and-regression PASS for the configuration foundation, with native graphical controls and all in-game behavior explicitly pending their assigned cycles and runtime validation.

### 04.A.1 count clarification

The earlier table wording accidentally labeled the number `26` as assertions in one place. `26` was the total number of regression suites; the new 04.A suite itself passed `30` assertions at the 04.A baseline. Cycle 04.A.1 extends that suite and records its new assertion count separately.
