# CMI 0.2.0 — Cycle 01.1: ownership regressions

## Scope and base

- Branch: `develop/cmi-0.2.0`.
- Audited base commit: `8426e57735224dda1913f2efc1fe2a1e42ef4a11`.
- Build environment: Microsoft OpenJDK 21.0.11, offline Gradle build, previously verified Cycle 01 dependency staging.
- No Minecraft client/server was started. No world, Prism profile, server, or third-party JAR was changed.
- The existing 18 regression entry points were retained; no dependency investigation or dependency edits were made.

## Corrections

### Native projectile attribution

`CombatServices.actor(ServerLevel, Entity)` now resolves every `Projectile` through the native `getOwner()` path before applying the narrower CMI military classification. Historical CMI launch metadata still wins and is not rewritten when vehicle ownership later changes. A projectile with neither historical attribution nor a native owner remains unknown. No current vehicle context is used as a substitute owner.

`CombatServices.projectile(Entity)`, `NeutralizationPolicy`, the PE authorization flow, and the neutralization whitelist were not changed. Attribution now covers more projectile classes; this does not grant new interception or destruction permissions.

### Sable ballistic-computer IFF

`SableOwnershipAdapter.actorWithNativeIff` combines the current confirmed Sable Cleanup owner with a ballistic computer's native IFF only when the computer's own owner UUID matches that confirmed owner. Missing, provisional, or contradictory ownership yields an actor without authority or IFF. Both direct block resolution and `MountedBlockReference` use this guarded resolver. No legacy `legacyShips` entry participates.

### Preserved historical claims

When an old CMI claim references a Sable platform UUID but no current Sable sublevel contains that position, `CombatServices.activeLandClaim` removes its active owner and IFF while preserving the old record and platform identifier. A claim without a platform UUID remains unchanged, preserving terrestrial behavior. This check runs before block-entity NBT fallback, so a reused position cannot reactivate stale Sable authority.

## Regression evidence

The existing `sableOwnershipAdapterRegression` now runs 52 deterministic assertions against the production helpers used by projectile resolution, Sable IFF resolution, and stored-claim handling. Integration assertions verify that the production call sites route through those helpers and that destructive authorization remains separately routed.

New coverage includes:

- native owner resolution independent of the military whitelist;
- Project Explosive bomb-like attribution without CMI NBT;
- unknown owner when no native or historical attribution exists;
- precedence of the historical launch author without reading the current owner;
- IFF preservation only for a matching confirmed owner, with rejection of contradictory or provisional identities;
- stale Sable claim after sublevel removal/position reuse, while retaining valid terrestrial claims;
- unchanged PE/CBC/Warium neutralization policy outcomes.

## Validation results

| Check | Result |
| --- | --- |
| `verifyDependencies --offline` | PASS |
| `clean build --offline` | PASS |
| `check --offline` | PASS; all 18 regression entry points passed |
| `git diff --check` | PASS |
| Minecraft runtime / gameplay | NOT RUN, as required |

The 18 passing regression entry points were `ciwsCoordinationRegression`, `ciwsMotionRegression`, `ciwsPolicyRegression`, `geometryIntersectionRegression`, `guidanceModeRegression`, `managedGuidanceNbtRegression`, `mountedBlockReferenceRegression`, `projectExplosiveCompatibilityRegression`, `projectExplosiveInterceptionRegression`, `projectExplosivePermitRegression`, `radarSpearBlastGeometryRegression`, `radarSpearImpactRegression`, `radarSpearLockRegression`, `radarSpearModeRegression`, `radarSpearStructuralRegression`, `sableOwnershipAdapterRegression`, `shipOwnershipRegression`, and `shotContextRegression`.

## Changed files and artifact

- `src/main/java/local/cmi/core/CombatServices.java`
- `src/main/java/local/cmi/core/MountedBlockReference.java`
- `src/main/java/local/cmi/core/SableOwnershipAdapter.java`
- `src/test/java/local/cmi/core/SableOwnershipAdapterRegression.java`
- `docs/cmi-0.2.0/CYCLE-01.1-OWNERSHIP-REGRESSIONS.md`

Built artifact: `build/libs/create-military-integration-0.1.0-dev.jar`

Size: 294,475 bytes

SHA-256: `6F25C198E7F3551ECAAF9CE48C57E7F468B48DA7545B9992CC70E0C818A00BCB`

This validates deterministic logic and the published source configuration; it is not an in-game runtime certification.
