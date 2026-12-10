# CMI 0.2.0 — Cycle 08.B.1: Air War Native Control Consistency

## Scope and decision

This focused correction is based on audited baseline `f1e9b0179a2a47c39ddd210949563051e6f45305`. It preserves the 08.B integration and changes only the Air War native control, link lifecycle, placement finalization, and anti-aircraft launch revalidation issues identified for this subcycle.

**Development decision: GO.** Production code compiles, the deterministic regression and required static verifiers pass. This is not a playable-runtime certification: Minecraft was not started; the original menu, redstone, placement-event ordering, and mixin weaving still require Cycle 10 QA. Cycle 08.C was not started.

## Corrections

### Safe stop with partially invalid links

`startAllEngines()` and positive redstone power still require a complete current native link set. `stopAllEngines()` still requires a valid owner-bound controller session, but no longer fails as a whole because one engine link is stale. Its native `Level.getBlockEntity(BlockPos)` lookup is filtered per position; only loaded, exact engine instances with matching current component identity, dimension, controller identity, and stored owner reach Air War's original stop logic. Missing, replaced, unknown, or foreign endpoints are skipped. No chunk is loaded to locate an endpoint.

For `updateAllEnginesPower(int)`, positive power remains all-links strict. Power zero may proceed only through the individually validated endpoints. Its native engine lookup and state lookup are gated; an unauthorized endpoint is not passed to the original engine update. This preserves Air War's power calculation and per-engine behavior without granting an owner of the controller authority over an unrelated engine.

### Link ownership and capacity

Each `LinkIdentity.owner` must equal both the controller's and engine's current accredited owners. A historical link is rejected even if the two live components are later transferred together to a new, matching owner. A legitimate new link records a new contract; positions alone never restore authority.

The 64-engine ceiling and metadata recordability are checked before Air War mutates `LinkedEngines`. Refreshing an already registered position remains possible at capacity. If recording fails after a new native add, a narrowly scoped rollback removes only that just-added position. Stale-link removal remains available to the current controller owner. Malformed records fail closed and are cleared when the native list is emptied.

### Controller session lifecycle

The in-memory controller session now expires after 6,000 server ticks (five minutes) of inactivity. Each accepted operation revalidates the authenticated player, dimension, distance, controller instance, and current owner, then renews the bounded idle expiry. The session is transient, is not a new persistent permission, and does not authorize an endpoint by itself. Existing logout, dimension, unload, stop, and component invalidation cleanup remains in force. The original Air War menu is client-side only, so menu presentation and packet behavior still need runtime QA.

### Placement finalization

Ownership and selected-link metadata are committed only after the native item placement reports success and the exact, non-cancelled NeoForge `EntityPlaceEvent` for the authenticated player, expected position, and expected block has been observed. A failed ownership capture or rejected/cancelled placement does not leave CMI authority or links behind. This guards the distinction between an initial block write and final placement acceptance. It does not change Air War's native placement operation.

### Anti-aircraft final filter

Immediately before Air War launches, CMI calls the original `isTargetAllowed(Entity)` filter again and passes that fresh result to the existing CMI launch gate. A target rejected by the native list is never restored by CMI; the current target identity and CMI combat/neutralization policy remain independently reevaluated. Selection, guidance, and actuation are unchanged. The unresolved Sable target route remains closed.

## Verified Air War contracts

The isolated `create_the_air_wars-5.00.jar` SHA-256 is `09F87736350CC23EB578B9868D7767268EF748B1EDE8A995C51EE788282E6C1C`.

`javap -p -s -c` against this exact JAR confirms:

| Target | Descriptor | Verified callsite used by the correction |
| --- | --- | --- |
| `RocketDataLinkBlockEntity.startAllEngines` | `()V` | One `Level.getBlockEntity(BlockPos)` lookup |
| `RocketDataLinkBlockEntity.stopAllEngines` | `()V` | One `Level.getBlockEntity(BlockPos)` lookup |
| `RocketDataLinkBlockEntity.updateAllEnginesPower` | `(I)V` | One `Level.getBlockEntity(BlockPos)`, one `Level.getBlockState(BlockPos)`, then native state mutation |
| `RocketDataLinkBlockEntity.addEngine` / `removeEngine` | `(BlockPos)V` | Native list mutations remain in the original methods and are guarded before/after through localized wrappers |
| `AntiAircraftLauncherBlockEntity.isTargetAllowed` | `(Entity)Z` | Private native filter; used by the final launch revalidation |
| `AntiAircraftLauncherBlockEntity.launchRocket` | `(Level, BlockPos, BlockState, Entity)V` | Final launch boundary |
| `RocketDataLinkItem.placeBlock` | `(BlockPlaceContext, BlockState)Z` | Original placement result is combined with the exact final placement event before ownership capture |

The modified `@WrapMethod` handlers forward the target arguments (`position`, `power`) and no-argument methods use `original.call()`. The `@WrapOperation` handlers for the two native Level methods receive the `Level` receiver and `BlockPos` and forward exactly those arguments to `Operation.call`. Target descriptors and callsite owners were checked with `javap` against the Air War JAR and the pinned generated NeoForge artifact. `Verify-MixinTargets.ps1` checks target classes and declared method names, but explicitly does not prove runtime weaving; no runtime-weaving claim is made.

## Regression results

`AirWarNativeIntegrationRegression` now passes **33 deterministic assertions**, exercising production policy seams for:

- Owner-authorized stop with a partial link set; strict start and positive-power behavior; safe zero-power reduction.
- Per-endpoint rejection of missing, replaced, or owner-incompatible engines, and avoidance of lookup for unloaded chunks.
- Stored-owner mismatch after a coincident transfer of both live endpoints.
- New-link capacity at 64, existing-link refresh, pre-mutation rejection, and stale-link removal. The post-add rollback branch is structurally reviewed; the deterministic suite does not instantiate Air War's native BlockEntity mutation flow.
- Five-minute idle expiry, renewal after a valid operation, and revocation on identity or dimension changes.
- Placement success, cancellation, missing final event, wrong identity, and replacement handling.
- Reapplication of the native anti-aircraft filter at the final launch boundary.

`check --offline` passed the 34 existing regression suites, including the expanded Air War suite. These tests exercise deterministic policy functions and inspect production wiring; they do not execute the original UI, packet, redstone, rollback, or placement flow inside Minecraft.

## Validation

All Gradle commands used Java 21 and the isolated pinned fixture paths (`-PmodpackDir` and `-PcandidatesDir`):

- `verifyDependencies --offline`: **PASS**.
- `clean build --offline`: **PASS**, 44 tasks.
- `check --offline`: **PASS**, 42 tasks (35 executed, 7 up-to-date).
- `git diff --check`: **PASS**.
- `Verify-MixinTargets.ps1`: **PASS**, 294 target classes and declared injection method names checked. The script itself disclaims runtime weaving and full descriptor validation; new Air War descriptors and argument contracts were separately inspected with `javap`.
- `Verify-ProjectExplosiveCompatibility.ps1`: **PASS**, 55 passed, 0 failed.
- `Verify-ProjectExplosiveInterception.ps1`: **PASS**, 66 passed, 0 failed; static validation only.

The optional Air War JAR remains in the isolated candidate fixture only. The CMI output packages **zero** `hi/` Air War classes and the 13 required production dependency pins are unchanged.

## Remaining limits and QA

- No Minecraft runtime validation was performed, as required. Cycle 10 QA must verify menu interaction, redstone start/stop, NeoForge cancellation ordering, re-linking at capacity, partial shutdown, and optional-mod loading with Air War both present and absent.
- The original client-only controller menu has no CMI-created server screen or additional packet. Each server operation remains bounded by current identity/session checks.
- Air War Sable targeting remains blocked; no additional Sable action is enabled.
- This subcycle does not add explosion, direct block mutation, entity effect, acquisition, or neutralization coverage.

## Artifact

Built artifact: `build/libs/create-military-integration-0.1.0-dev.jar`, **665,224 bytes**, SHA-256 `9E841A503C51EE138C217D1CB2FBC18091F440D8234A3D0E40022FCD5360DE21`. The artifact contains no Air War classes and no third-party dependency JARs.
