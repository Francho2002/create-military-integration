# CMI 0.2.0 — Cycle 03.C.1: Territorial Safety Consistency

## Scope and baseline

- Branch: `develop/cmi-0.2.0`
- Starting commit: `204f3a937195443344f9853e8081b5415c261c9a`
- Java: 21.0.11
- Dependencies and original mod JARs: unchanged
- Minecraft, client, server, and GameTests: not started

This change separates contextual transit, target authorization, physical collision, structural damage, and neutralization. It does not modify diplomacy, territorial policy, ballistic calculations, projectile profiles, or the neutralization whitelist.

## Decisions and implementation

### Contextual transit

`TrajectorySafety.clear(...)` retains its conservative behavior. `clearForAuthorizedTransit(...)` is a separate entry point for a concrete `TargetId` and action (`COMBAT`, `STRICT_COMBAT`, or `NEUTRALIZATION`). Before checking a corridor, it resolves the current target and rechecks the corresponding authorization on the server thread. A removed target, stale identity, wrong dimension, unknown position, or failed query blocks the path.

The only territorial exception permits passage through a loaded FTB Chunks claim when all of these facts hold:

- The actor identity and exact target action were confirmed immediately before the corridor check.
- The claim belongs to the actor's current effective FTB team.
- FTB Chunks identifies the actor as a member of that team.
- The position is valid, loaded, and within the world border.
- MineColonies does not independently protect the position.

Allied, neutral, third-party, unclaimed, unknown, unloaded, and invalid territories retain their previous restrictive behavior. The exception does not skip block ray-casts, protected Sable hull collision checks, or checks for other entities. Only the exact entity target whose current authorization was verified can be excluded from the entity-clearance scan; no class or territory is excluded wholesale. Transit never grants structural damage or neutralization permission.

Compact Coordinator, Launcher Coordinator, Infrared Guidance, CIWS, and the Better Targeting fire gate now use this target-scoped corridor contract. CIWS keeps its existing conservative claim scan and 12,000-unit bound. `SableFirstHit.territoryClear()`, `direct_sable`/`explosive_sable`, and Radar Spear's first-hit restrictions were not relaxed.

### Structural damage during reciprocal war

`FtbTerritoryAdapter.allowsStructuralWarDamage(...)` is the common, separate gate for the existing FTB Chunks explosion exception. It requires an accredited action, matching dimension, valid physical position, a current reciprocal-war decision, and a claimed territory eligible for the existing war exception. It does not accept combat or transit authorization as evidence.

The exception remains localized to FTB Chunks' per-chunk explosion handling. Each queried chunk resolves its current claim and current reciprocal-war state; an exception for one claim does not authorize neighboring neutral, allied, or unknown claims. The existing CMI explosion event continues to apply MineColonies and IFF protections and removes protected affected blocks. No FTB configuration is mutated and no bypass flag or global protection switch is used.

Explosion authorship rejects a lone UUID in entity NBT. It accepts a complete CMI launch-attribution tuple (including supported complete legacy tuples), or a fallback native owner whose current identity is confirmed and agrees with the stored CMI owner. A conflicting native owner or unsupported attribution version fails closed. Per-explosion scope is removed in `finally`.

This contract does not integrate custom Warium structural damage or other nonstandard damage routes. Warium's custom structural integration remains assigned to Cycle 06; other weapon routes must be integrated and verified in their own cycles.

### Better Targeting final authorization

The exact `create-better-targeting-1.0.0.1.jar` was inspected (SHA-256 `D31DCB676ADE66D47F8165001DE339DF195C9BB5B8E8A31877A246A91F70EF55`). Its `ComputerFireControl.run` descriptor is:

```text
(Lcom/happysg/radar/block/behavior/networks/WeaponFiringControl;
 Lcom/mrvew/firecontrol/control/FireControlAccess;
 Lcom/mrvew/firecontrol/control/ComputerFireControl$State;
 Lcom/mrvew/firecontrol/block/BallisticComputerBlockEntity;
 Lnet/minecraft/server/level/ServerLevel;J)V
```

The method has six `FireControlAccess.fc$fire(Z)V` invocations, at bytecode offsets 119, 187, 514, 924, 1094, and 1669 (ordinals 0–5). `resolveTarget` is called at offset 170 and its returned `Target` is stored in local slot 12 at offset 173. The last call is ordinal 5 at offset 1669. Ordinals 2 and 5 capture slot 12; the other four bytecode paths pass `false`.

`BallisticSafetyMixin` uses descriptor-scoped redirects with `require = 1` and `expect = 1`. The selected key is checked against current computer/mount identity, control state, ownership, dimension, target existence, current diplomacy and territory, and independent protections. The corridor is rechecked, then `authorizeResolvedTarget(...)` is called again immediately before entering `FireAuthorization`. No stale contact snapshot grants the final permission.

The Better Targeting descriptor, six call offsets, target local, and source local-capture indices were checked against the pinned JAR with `javap`. This is static bytecode evidence only; it does not demonstrate that NeoForge applies the mixin in a running game.

### Query limits and WARNING storage

- Existing `SafetyQueryBudget` limits remain 12,000 units for geometry, entity traversal, and Sable candidates; `TrajectorySafety` still limits paths to 6,001 points. CIWS's existing 12,000-point cap is unchanged.
- `ScopedSafetyQueries` remains per-operation and nonpersistent. The transit path now memoizes the complete territorial-protection result by physical `ChunkPos` within one synchronous corridor evaluation. Position validity, border, and loaded-chunk checks still occur for every sampled position. A new operation performs fresh reads.
- Direct FTB Chunks calls through `FtbTerritoryAdapter.resolve` are distinct from the additional `Iff.claim` signal. The latter reaches the FTB compatibility path indirectly and remains for established native IFF protection on claims that are not the actor's own member claim. The corridor regression measured one underlying protection evaluation for repeated reads of the same chunk within one operation, then a fresh evaluation in a later operation. No TPS improvement is claimed.
- WARNING notifications use a hard-cap limiter: at most 1,024 keys, one notification per key per 60 seconds, with entries eligible for cleanup after 120 seconds. At capacity, a new key is rejected; the map cannot grow beyond the cap. Existing keys remain rate-limited, and server stop clears the limiter.

## Regression coverage

All 25 registered Java regression suites passed. New deterministic coverage was added to `SafetyPerformanceRegression` and `FtbTerritoryRegression`; existing CIWS regressions were updated to assert the target-scoped path. The tests exercise production decision helpers and scoped query logic. They do not simulate a running Minecraft world.

| Required area | Deterministic evidence |
|---|---|
| Own-claim passage only with confirmed identity, current target authorization, matching effective team, and no independent protection | `FtbTerritoryAdapter.allowsOwnClaimTransit` cases in `SafetyPerformanceRegression` and `FtbTerritoryRegression` |
| Policy, territory, target, and war revocation | `OperationalCoreRegression`, `FtbOperationalPolicyRegression`, `FtbTerritoryRegression`, and `SafetyPerformanceRegression` |
| Own/allied hull collision and unknown geometry | `PlotGeometryBounds.blocks`, `GeometryIntersectionRegression`, and corridor input validation |
| Third-party, MineColonies, and independent protections | Existing territorial and operational regressions plus own-claim rejection when independent protection is set |
| Transit is not structural permission or neutralization | Structural gate assertions in `FtbTerritoryRegression` and `SafetyPerformanceRegression`; neutralization suites remain enabled |
| Reciprocal-war structure authorization and revocation | `FtbTerritoryAdapter.allowsStructuralWarDamage` and `FtbTerritoryExplosionContext.permitsChunk` decision cases |
| Radar Spear remains restricted pending its custom integration | `radarSpearStructuralRegression`; `SableFirstHit` and profiles unchanged |
| Better Targeting final-target revalidation | Production `finalAuthorization` regression plus pinned bytecode descriptor/order inspection; runtime mixin application remains untested |
| Temporary context cleanup | Existing `FireAuthorization` and explosion-scope regression cases |
| Budgets and scoped query reduction | 12,000-unit budget cases and counters in `scopedQueryCounts` / transit query-scope cases |
| Independent neutralization policy | Existing CIWS, PE interception, and neutralization regressions; no whitelist changes |
| Warning limiter hard capacity | 1,024 accepted keys, rejection of key 1,025, rate limit, expiry, and shutdown cleanup in `SafetyPerformanceRegression` |

The updated `SafetyPerformanceRegression` passed **1,088 deterministic assertions**. `FtbTerritoryRegression` passed **86 deterministic assertions**. Assertion totals are reported per suite where the suite prints them; totals are not inferred for suites that report scenarios without an assertion counter.

### Registered suites (all PASS)

`guidanceModeRegression`, `managedGuidanceNbtRegression`, `geometryIntersectionRegression`, `radarSpearModeRegression`, `radarSpearImpactRegression`, `radarSpearStructuralRegression`, `radarSpearBlastGeometryRegression`, `shotContextRegression`, `shipOwnershipRegression`, `sableOwnershipAdapterRegression`, `ftbDiplomacyRegression`, `ftbDiplomacyIntegrationRegression`, `ftbTerritoryRegression`, `ftbOperationalPolicyRegression`, `radarSpearLockRegression`, `ciwsPolicyRegression`, `mountedBlockReferenceRegression`, `ciwsMotionRegression`, `ciwsCoordinationRegression`, `projectExplosiveCompatibilityRegression`, `projectExplosiveInterceptionRegression`, `projectExplosivePermitRegression`, `operationalCoreRegression`, `betterTargetingIntegrationRegression`, and `safetyPerformanceRegression`.

## Validation results

| Check | Result | Evidence |
|---|---|---|
| `verifyDependencies --offline` | PASS | Fixed modpack and candidate JAR paths; hashes matched `dependency-hashes.properties`. Also ran as part of the clean build. |
| `clean build --offline` | PASS | Java 21.0.11; `BUILD SUCCESSFUL`; ran all 25 Java regression suites. |
| `check --offline` | PASS | Standalone run on the same source and fixed dependency paths; `BUILD SUCCESSFUL`; all 25 suites passed. |
| `git diff --check` | PASS | No whitespace errors. |
| `Verify-Artifact.ps1` | PASS | 200 Java 21 classes, 32 registered mixins, no bundled third-party JARs/classes. |
| Targeted Better Targeting descriptor check | PASS | Exact method descriptor, six fire call offsets, `resolveTarget` local slot 12, and CMI capture indices verified with `javap`. |
| Broad `Verify-MixinTargets.ps1` | PARTIAL | It reached an optional Project: Explosive mixin target (`lil1llilol11...`) absent from the fixed compile JAR set. The modified Better Targeting target was independently checked as above; this broad script result is not a claim that every optional target exists in the supplied dependency set. |

## Modified files

- `src/main/java/local/cmi/core/BoundedWarningLimiter.java` (new)
- `src/main/java/local/cmi/core/CombatServices.java`
- `src/main/java/local/cmi/core/ScopedSafetyQueries.java`
- `src/main/java/local/cmi/core/TrajectorySafety.java`
- `src/main/java/local/cmi/diplomacy/FtbDiplomacyAdapter.java`
- `src/main/java/local/cmi/diplomacy/FtbTerritoryAdapter.java`
- `src/main/java/local/cmi/diplomacy/FtbTerritoryExplosionContext.java`
- `src/main/java/local/cmi/mixin/missiles/InfraredGuidanceMixin.java`
- `src/main/java/local/cmi/mixin/safety/BallisticSafetyMixin.java`
- `src/main/java/local/cmi/weapons/CiwsCoordinator.java`
- `src/main/java/local/cmi/weapons/CompactCoordinator.java`
- `src/main/java/local/cmi/weapons/LauncherCoordinator.java`
- `src/test/java/local/cmi/core/SafetyPerformanceRegression.java`
- `src/test/java/local/cmi/diplomacy/FtbTerritoryRegression.java`
- `src/test/java/local/cmi/weapons/CiwsMotionRegression.java`
- `src/test/java/local/cmi/weapons/CiwsPolicyRegression.java`

## Artifact and limits

- JAR: `build/libs/create-military-integration-0.1.0-dev.jar`
- Size: 438,844 bytes
- SHA-256: `E311F26E75207C986C380BCF6F09B50595F80B7D7D91283FFC824739C57F6479`
- Minecraft runtime, live mixin application, weapon firing, explosion behavior, and actual TPS: **NOT TESTED**.
- The FTB Chunks exception covers only the existing standard explosion route. Warium custom structural damage and other nonstandard routes remain out of scope pending their assigned cycles.
- No dependency or original mod JAR changed. No command, interface, profile, or destructive capability was added.
- Pre-existing untracked files under `logs/` were preserved and excluded from the change.
