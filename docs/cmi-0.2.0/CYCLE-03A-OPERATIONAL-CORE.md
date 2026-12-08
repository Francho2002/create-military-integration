# CMI 0.2.0 — Cycle 03.A: Operational Core

## Scope

Implemented the common, fresh-evidence operational classification and combat gate on baseline `9a451b027110d170667c739d9098d30019a5d7ea`. This cycle does not modify dependencies, diplomacy declarations, Better Targeting internals, weapon profiles, neutralization policy, or structural-damage policy. No Minecraft instance was started.

## Contracts

- `Relation` remains the directional diplomatic result. `OperationalState.ENEMY` is emitted only for current reciprocal war; a one-way hostility does not become war.
- `HOSTILE_INTRUDER` is contextual: the target must have a confirmed current identity, have directed hostility toward the defender, and be physically inside the defender's currently owned claim. Classification uses the freshly resolved target position in its current `ServerLevel`.
- A contact snapshot contributes only its `TargetId`. `CombatServices.operationalDecision` resolves that ID again before reading ownership, location, diplomacy, territory, or authorizing combat.
- Confirmed Sable Cleanup ownership is required for an actor attached to a Sable platform. Provisional ownership cannot authorize combat. Projectile `cmiOwner`, IFF, and launch-platform fields remain historical attribution; they are not replaced with a later Cleanup owner lookup.
- Pair diplomacy reads current effective FTB teams through direct ID lookups. It does not enumerate all teams for each combat decision; the diplomacy screen's bulk snapshot retains its single team-list read.

## Decision matrix

| Current evidence | Operational state | Combat result |
|---|---|---|
| Same owner/platform or accredited ally | `FRIENDLY` | Denied |
| Valid unrelated teams, no accredited relation | `NEUTRAL` | Denied |
| Observer declares one-way hostility | Normally `NEUTRAL` | Conditionally allowed only when the target is otherwise unprotected; no structural permission |
| Target declares one-way hostility and enters defender's claim, policy `OPEN` | `NEUTRAL` | Denied |
| Same incursion, policy `WARNING` | `HOSTILE_INTRUDER` | Denied; classification itself grants no combat permission |
| Same incursion, policy `DEFENSIVE` | `HOSTILE_INTRUDER` | Target-specific defensive combat only, after independent checks |
| Reciprocal hostility between current effective teams | `ENEMY` | Conditionally allowed, including outside claims, subject to current protections |
| Stale/deleted target, unresolved identity/diplomacy/territory, provisional Sable owner | `UNKNOWN` | Denied |
| Ownerless vanilla `Enemy` mob | `UNKNOWN` | Preserves the prior hostile-mob combat path only; not treated as an unknown vehicle/projectile authorization |

An exact territorial combat exception is limited to the currently resolved intruder in the defender's own current claim. It may bypass only the two territorial protection signals for that one combat decision. MineColonies, world-border/chunk/position validation, applicable FTB PvP settings, native identity friendship, and other independent protections remain in force. Leaving the claim, changing owner/team, ending hostility/war, or changing policy removes the exception on the next decision.

## Separation of permissions

- `OperationalCore.Decision.combatAuthorized` is combat-only.
- `transitAuthorized` retains the stricter pre-cycle enemy-and-unprotected corridor gate. `TrajectorySafety` uses it so a defensive incursion cannot make an enemy Sable hull traversable.
- Structural damage remains separately guarded by the existing explosion/impact checks. `SableFirstHit.territoryClear` still rejects every claimed chunk for structural fire; `RadarSpearStructural` still rechecks it before and after listeners. The Cycle 02.C FTB explosion exception still requires its own accredited bilateral-war context. Combat permission does not change these paths.
- Projectile neutralization still passes `NeutralizationPolicy` and existing one-use authorization/physical-hit checks. The operational decision never grants neutralization permission.
- Better Targeting target identification and its native hooks are unchanged. Its accredited FRIEND evidence still prevents engagement; native `ENEMY` alone is not treated as CMI war authority.

## Changed files

- Added `src/main/java/local/cmi/core/OperationalCore.java`.
- Updated `CombatServices` to re-resolve by `TargetId`, build fresh diplomacy/territory/protection evidence, reuse `FtbTerritoryAdapter.allowsDefensiveCombat`, and route `canEngage` through the common core.
- Updated `FtbDiplomacyAdapter` with a direct, read-only pair assessment and same-team handling for explicit territorial resolution. Full team enumeration remains confined to bulk diplomacy operations.
- Added a pre-resolved overload of `FtbTerritoryAdapter.allowsDefensiveCombat` so the same approved defensive rules are used without another full team traversal.
- Updated `TrajectorySafety` to use the stricter transit authorization.
- Registered `operationalCoreRegression` in Gradle `check`.
- Updated four existing regressions whose source assertions encoded the pre-03.A adapter/gate routing; their behavioral checks remain enabled.
- Added `src/test/java/local/cmi/core/OperationalCoreRegression.java`.

## New operational-core regression cases

All 33 deterministic assertions passed through `OperationalCore.evaluate` and the production projectile-attribution helper:

1. Same owner is friendly.
2. Same Sable platform is friendly.
3. Diplomatic ally is not attackable.
4. Native IFF friendship outranks inconsistent hostility.
5. Mutual neutrality grants no automatic engagement.
6. Outgoing one-way hostility permits only conditioned combat, not structure damage.
7. Incoming one-way hostility under `WARNING` is identified but not authorized.
8. Reciprocal war in a claim allows combat against the exact current opponent.
9. Reciprocal war is recognized in unclaimed territory.
10. `OPEN` does not grant defensive combat.
11. `WARNING` identifies but does not authorize an incursion.
12. `DEFENSIVE` permits target-scoped combat against the current intruder.
13. An allied intruder remains protected.
14. Leaving the claim revokes defense authorization.
15. A changed territorial owner revokes the exception.
16. A changed effective faction invalidates prior hostility.
17. Ending war removes authorization before the next decision.
18. Changing policy to `WARNING` removes defensive authorization.
19. Provisional Sable identity cannot authorize combat.
20. Unknown owner fails closed.
21. Unavailable territory manager fails closed.
22. Removed target after detection is denied.
23. Indeterminate other-dimension evidence fails closed.
24. Third-party protected territory cannot use the defender's exception.
25. Applicable PvP restriction remains authoritative.
26. MineColonies/independent protection remains authoritative.
27. Defensive combat does not authorize structural damage in the defender's claim.
28. One-way hostility does not authorize structural retaliation against a base.
29. Historical projectile owner/platform/IFF remain unchanged.
30. A historical launch platform cannot override projectile authorship for same-platform classification.
31. Combat authorization does not expand the PE neutralization whitelist.
32. Ownerless hostile mobs retain the legacy combat path while classifying `UNKNOWN`.
33. Stale snapshots cannot authorize combat or corridor transit.

## Validation

Run with Microsoft OpenJDK 21.0.11 and the pinned dependency set, offline:

- `verifyDependencies`: PASS.
- `clean build`: PASS after the final changes.
- `check`: PASS; all 22 existing regression executables and the new operational-core suite passed.
- `operationalCoreRegression`: PASS, 33 assertions.
- `git diff --check`: recorded in the final handoff after documentation/hash update.
- Minecraft/runtime/GUI validation: NOT TESTED, as required.

The existing 22 regression executables were: `guidanceModeRegression`, `managedGuidanceNbtRegression`, `geometryIntersectionRegression`, `radarSpearModeRegression`, `radarSpearImpactRegression`, `radarSpearStructuralRegression`, `radarSpearBlastGeometryRegression`, `shotContextRegression`, `shipOwnershipRegression`, `sableOwnershipAdapterRegression`, `ftbDiplomacyRegression`, `ftbDiplomacyIntegrationRegression`, `ftbTerritoryRegression`, `ftbOperationalPolicyRegression`, `radarSpearLockRegression`, `ciwsPolicyRegression`, `mountedBlockReferenceRegression`, `ciwsMotionRegression`, `ciwsCoordinationRegression`, `projectExplosiveCompatibilityRegression`, `projectExplosiveInterceptionRegression`, and `projectExplosivePermitRegression`.

## Remaining integration boundaries

- Better Targeting's native contact/pick/fire-control paths remain for Cycle 03.B.
- Full corridor and consumer revalidation remains for Cycle 03.C. This cycle only prevents the new defensive exception from relaxing existing transit checks.
- Structural and non-standard damage routes are not claimed as comprehensively integrated; their existing separate guards remain in place and require their own cycle-specific validation.
- No in-game behavior, dedicated-server startup, GUI, or weapon execution is certified by these deterministic tests.

## Artifact

Dependency versions and hashes are unchanged. Final JAR size and SHA-256 are recorded after the final clean build below:

- File: `build/libs/create-military-integration-0.1.0-dev.jar`
- Size: `405,783` bytes.
- SHA-256: `1c47beba36e6a9c977acb0b74dde0aff0a833a0742019fa2fea3fa62df43f9ae`.
