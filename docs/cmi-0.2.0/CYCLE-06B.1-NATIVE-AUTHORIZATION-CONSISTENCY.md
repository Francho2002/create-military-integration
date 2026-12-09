# CMI 0.2.0 — Cycle 06.B.1: Native Authorization Consistency

**Branch:** `develop/cmi-0.2.0`
**Baseline:** `911ba14a735027035e2c58725a835ade008f4a1e`
**Scope:** Better Missiles Radar Toolkit and Radar Control Node authorization/lifecycle only.

## Findings and changes

### Radar Toolkit writes

Inspection of the pinned Better Missiles 1.1.0 `RadarToolkitItem.useOn()` showed that a `LINKABLE` target can receive a persistent `Channel` write in CONFIGURING mode, and a shift-click can write `ControlX/Y/Z` or `RadarX/Y/Z` while LINKING. The latter native branch was not confined to CMI's recognized component classes. A native `LINKER_POS` item component by itself also did not prove that a live, authorized first-endpoint selection still existed.

`BetterMissilesNativeControls.gateToolkitUse()` now classifies the original interaction before the native method executes:

- **Persistent channel write:** accepted only for a recognized endpoint after current server-side component identity and owner authorization.
- **Persistent link write:** requires a matching, unconsumed server session; current source and target block entities; exact dimension, source position, toolkit stack and hand; fresh authorization for both endpoints; compatible native endpoint pair; and the same confirmed owner. The session is consumed before the native method is allowed to write.
- **Source selection:** remains a temporary native toolkit selection, restricted to an authorized Radar or Radar Control Node. An unsupported source is rejected because its position could otherwise be used by a subsequent persistent write.
- **No-write branches:** absent block entities, non-linkable CONFIGURING targets, and shift-clicks without a selected position continue through the original no-op behavior. The original mode-cycle interaction is preserved while cancelling a pending link session.

Unknown linkable components cannot gain write permission through the absence of an adapter. CMI does not write arbitrary NBT or use `TargetShip`/`LauncherShip` as owner identity. Native Better Missiles data fields and the original link operation remain authoritative after the CMI gate.

### Session lifetime

Pending links remain server-only, one per player, with the existing maximum of 1,024 sessions and a 600-tick expiry. The source must stay loaded and remain the exact same block entity; no chunks are loaded by CMI. The server checks the source owner again while the session is pending and before the target write. A mode change, replacement source selection, wrong hand/tool, dimension change, lost ownership, unloaded/replaced source, expiry, completed link, disconnect or server stop invalidates the session. A consumed selection cannot be reused. Disconnect cleanup removes stale native selection data from the player's inventory, armor, offhand and carried stack.

### Radar Control Node menu

The original `RadarControlNodeMenu` and `RadarControlNodeScreen` remain in use. The existing gates revalidate access when opening the empty-hand menu, through `canPlayerUse`, at `clickMenuButton`, and at typed `saveData(RadarControlNodeBlockEntity)`. The Block mixin now fails closed for a null server-side player while preserving the original shift/status and held-item interactions. Menu guards also fail closed for a null server-side player.

Bytecode inspection of the pinned Better Missiles and Create 6.0.10 artifacts confirmed that the menu extends Create's `GhostItemMenu`, whose `MenuBase.removed(Player)` calls the `saveData(Object)` bridge; that bridge dispatches to Better Missiles' typed `saveData(Node)` implementation. This is why the authorization gate covers the inherited close-and-save path as well as the explicit button path. The menu's reset button only resets its ghost-menu values before save. No frequencies, redstone behavior, native actuation, menu layout or persistent data format were changed by this correction.

### Persistence and boundaries

The native `NeoForgeData` layout and legitimate Better Missiles fields are preserved. CMI checks authorization around existing write paths; it does not add an alternate persistence format, infer owners from coordinates, or grant Sable actuation. Better Missiles remains an external compile-only dependency and is not embedded in the CMI artifact.

## Regression and validation

`WariumCompatibilityRegression` now passes **74 assertions**, including recognized versus unsupported write endpoints, no live session despite a native stored position, interaction classification, stale/consumed/mode-changed sessions, current owner authorization, and the original inherited menu save contract. The suite exercises deterministic production predicates and API shape; it is not an in-game test.

All **31 regression suites** passed in both `check --offline` and `clean build --offline`:

| Suite | Result |
| --- | --- |
| automaticWeaponIntegrationRegression | PASS |
| betterTargetingIntegrationRegression | PASS |
| cbcCompatibilityRegression | PASS |
| ciwsCoordinationRegression | PASS |
| ciwsMotionRegression | PASS |
| ciwsPolicyRegression | PASS |
| ftbDiplomacyIntegrationRegression | PASS |
| ftbDiplomacyRegression | PASS |
| ftbOperationalPolicyRegression | PASS |
| ftbTerritoryRegression | PASS |
| geometryIntersectionRegression | PASS |
| guidanceModeRegression | PASS |
| guidedMunitionsIntegrationRegression | PASS |
| managedGuidanceNbtRegression | PASS |
| mountedBlockReferenceRegression | PASS |
| nativeConfigurationRegression | PASS |
| nativeControlsIntegrationRegression | PASS |
| operationalCoreRegression | PASS |
| projectExplosiveCompatibilityRegression | PASS |
| projectExplosiveInterceptionRegression | PASS |
| projectExplosivePermitRegression | PASS |
| radarSpearBlastGeometryRegression | PASS |
| radarSpearImpactRegression | PASS |
| radarSpearLockRegression | PASS |
| radarSpearModeRegression | PASS |
| radarSpearStructuralRegression | PASS |
| sableOwnershipAdapterRegression | PASS |
| safetyPerformanceRegression | PASS |
| shipOwnershipRegression | PASS |
| shotContextRegression | PASS |
| wariumCompatibilityRegression | PASS — 74 assertions |

Validation ran with Microsoft OpenJDK 21.0.11. The exact dependency fixture was `C:\Users\panch\AppData\Local\Temp\cmi-cycle01-dependencies-b6bccc40f6c8455db06c918fd67f3810` (`modpack-mods` and `candidate-jars`). Results:

- `verifyDependencies --offline`: PASS.
- `clean build --offline`: PASS; 41 actionable tasks, 38 executed and 3 from cache.
- `check --offline`: PASS; 39 actionable tasks, 32 executed and 7 up to date.
- `git diff --check`: PASS after this report was added.
- Direct `javap -p -s` verification against the pinned JARs: PASS for the modified toolkit `use`/`useOn`, block `useWithoutItem`, menu `clickMenuButton` and typed `saveData` descriptors. The `RadarControlNodeMenu` bridge and inherited Create save route were also inspected.

Pinned Better Missiles JAR: `more_missiles-1.1.0-NEOFORGE.jar`, SHA-256 `F4D8F60C09F7F51910F024B33A25A71BBBAA35B3EDBCCF5D4B81E45C7A987FE9`.

Built artifact: `create-military-integration-0.1.0-dev.jar`, **502,567 bytes**, SHA-256 `783ECAD89BD42A4D38533FBE15566681DCE534D1B49618AB1C2F18B61DE081D7`. The artifact contains no `dev/lumareth/moremissiles/` classes.

## Runtime limitations

Minecraft was not started. These results establish compilation, dependency hashes, deterministic regressions and target descriptors, not live menu synchronization, toolkit linking across distance, packet timing, disconnect behavior in a running server, or client-side UI behavior. Those remain runtime QA items. The modified mixin targets were verified individually against the exact pinned JARs; the historical broad mixin verifier remains incomplete when its optional Project: Explosive class is absent from the local fixture.

## Files changed

- `src/main/java/local/cmi/CreateMilitaryIntegration.java`
- `src/main/java/local/cmi/core/BetterMissilesNativeControls.java`
- `src/main/java/local/cmi/mixin/warium/RadarControlNodeBlockAuthorizationMixin.java`
- `src/main/java/local/cmi/mixin/warium/RadarControlNodeMenuAuthorizationMixin.java`
- `src/main/java/local/cmi/mixin/warium/RadarToolkitAuthorizationMixin.java`
- `src/test/java/local/cmi/core/WariumCompatibilityRegression.java`
- `docs/cmi-0.2.0/CYCLE-06B.1-NATIVE-AUTHORIZATION-CONSISTENCY.md`

No dependency declarations, third-party JARs, or unrelated local `logs/` files are part of this cycle.
