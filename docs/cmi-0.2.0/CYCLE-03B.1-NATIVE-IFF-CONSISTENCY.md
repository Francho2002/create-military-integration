# CMI 0.2.0 — Cycle 03.B.1: Native IFF Consistency

**Branch:** `develop/cmi-0.2.0`
**Audited baseline:** `396e9fe50ea037418a7045fe41f61bbeb8107eda`
**Scope:** native Better Targeting IFF, computer/mount authority coherence, and direct-player final authorization.

## Changes

### Native IFF evidence

`CombatServices` now resolves an online target owner through Better Targeting's `Iff.player(ServerLevel, Allegiance, Player)`. If the UUID cannot be resolved to an online player, it uses `Iff.playerId(ServerLevel, Allegiance, UUID)`. Only the native `FRIEND` result contributes friendly evidence. Native `ENEMY` is not a CMI combat authorization; directed diplomacy and the current OperationalCore decision remain authoritative.

The pinned Better Targeting 1.0.0.1 bytecode was inspected. `Iff.player` evaluates player identity, friend UUID/name data, FTB friendship, and scoreboard-team evidence. `Iff.playerId` retains the UUID- and FTB-based checks for identities without a live player object. There is no global IFF mixin and no recursive call from IFF into CMI.

### Computer and weapon mount

The selection filter and final `resolveTarget` authorization now use the same ephemeral `FireControlIdentity` context. The context is accepted only when:

- the resolver's computer is the selected computer;
- `FireControlAccess.fc$state()` is the exact state passed through the active Better Targeting control call;
- the WFC, current cannon mount, computer, and mount block entity are present in the current server dimension and still current at their loaded positions;
- the mounted CBC contraption is alive and is an `AbstractMountedCannonContraption`;
- both the computer and weapon actors have confirmed current ownership;
- both current owners match the owner recorded in the computer's native `Allegiance`.

Computer and weapon platform UUIDs do not have to match. A remote control link remains usable when it links separately owned platforms for the same confirmed player. A stale computer owner, a transferred platform with stale native Allegiance, missing/stale components, dimension mismatch, or unconfirmed ownership fails closed. The weapon/mount actor is the observer used for target authorization, while the full native Allegiance remains available for native friend checks.

The final target-key path now resolves entity UUIDs in the current level, verifies liveness and identity, excludes creative and spectator players, and retains only the original player and hostile-mob entity categories. This applies even when a radar-designated target bypasses the filtered `allContacts()` lists.

## Regression results

`betterTargetingIntegrationRegression` passed **86 deterministic assertions**. Cases added or expanded for this cycle:

| Required case | Result |
|---|---|
| Friend found through native player-name evidence | PASS — online-player branch selected |
| Friend found through scoreboard evidence | PASS — online-player branch selected |
| Friend found by UUID when no live player exists | PASS — UUID fallback selected |
| Friend found through FTB evidence | PASS — online-player branch selected |
| Allied aircraft with enemy-owned computer | PASS — mismatched owners rejected |
| Former owner's computer/native data after transfer | PASS — stale actor and stale native Allegiance rejected |
| Computer and weapon with incompatible identities | PASS — rejected |
| Legitimate remote computer and mount on different platforms | PASS — allowed for the same confirmed owner |
| Creative player selected directly by radar | PASS — denied by final entity gate |
| Spectator player selected directly by radar | PASS — denied by final entity gate |
| Original selector and priorities | PASS — original `AutoTargeting.pick`, filters, predicate, assignment/distribution, and fallback candidate remain exercised |
| No neutralization expansion | PASS — selection authorization remains independent of `NeutralizationPolicy` |
| No IFF recursion | PASS — no global IFF mixin or IFF-to-CMI re-entry introduced |

The existing `ShipOwnershipRegression` assertion was updated to reflect the online `Iff.player` / offline `Iff.playerId` dispatch. Its ownership and diplomacy behavior remains tested. All **24 registered regression entry points** pass; no suite was removed or disabled.

These are deterministic policy and adapter tests. The online/offline routing seam is exercised with callbacks; it does not simulate a live server player's scoreboard or FTB state.

## Static compatibility evidence

The exact pinned Better Targeting JAR was inspected with `javap`:

- SHA-256: `D31DCB676ADE66D47F8165001DE339DF195C9BB5B8E8A31877A246A91F70EF55`.
- `ComputerFireControl.resolveTarget` descriptor remains `(WeaponFiringControl, FireControlAccess, ComputerFireControl.State, BallisticComputerBlockEntity, ServerLevel, SubLevelAccess, long, String, String) -> ComputerFireControl.Target`.
- The method contains exactly three `BallisticComputerBlockEntity.allContacts()` invocations. The existing redirect retains `require = 3` and `expect = 3`.
- The compiled selection redirect captures the receiver and all enclosing `resolveTarget` arguments. The final authorization injection uses the same target descriptor.
- `Iff.player` and `Iff.playerId` descriptors were checked against that JAR.

This verifies descriptors and injection points statically. It does **not** prove that NeoForge applies the mixins at runtime.

## Validation

Environment: Microsoft OpenJDK 21.0.11; Gradle wrapper; pinned dependencies, offline.

| Check | Result |
|---|---|
| `verifyDependencies --offline` | PASS — all pinned hashes match |
| `clean build --offline` | PASS — all registered regression entry points ran |
| `check --offline` | PASS — all 24 regression entry points passed |
| `git diff --check` | PASS — clean |
| Minecraft runtime / mixin application | NOT TESTED — no Minecraft instance was started, as instructed |

## Files changed

- `src/main/java/local/cmi/core/CombatServices.java`
- `src/main/java/local/cmi/core/BetterTargetingContactAdapter.java`
- `src/main/java/local/cmi/mixin/safety/BetterTargetingSelectionMixin.java`
- `src/main/java/local/cmi/mixin/safety/TargetAuthorizationMixin.java`
- `src/test/java/local/cmi/core/BetterTargetingIntegrationRegression.java`
- `src/test/java/local/cmi/core/ShipOwnershipRegression.java`
- `docs/cmi-0.2.0/CYCLE-03B.1-NATIVE-IFF-CONSISTENCY.md`

No dependencies, third-party JARs, mixin configuration, diplomacy rules, territory policy, ballistics, physics, GUI, KxCraft, Prism, or `main` were changed. The pre-existing untracked `logs/` directory was preserved and excluded from the change.

## Artifact

Built artifact: `build/libs/create-military-integration-0.1.0-dev.jar`
Size: **424,589 bytes**
SHA-256: `B7FDA749D853E174F2DC96E6B063EE5155F4A08FF9F0E382BDD8ABCBEA0C8F90`

## Runtime limitations

No Minecraft instance or server was started. Live FTB/Sable ownership, player scoreboard behavior, NeoForge mixin application, actual target selection, and firing behavior remain unverified. Do not treat this static/regression report as runtime certification.
