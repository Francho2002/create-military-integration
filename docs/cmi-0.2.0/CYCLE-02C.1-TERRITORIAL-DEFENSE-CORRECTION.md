# CMI 0.2.0 — Cycle 02.C.1: Territorial Defense Correction

## Scope

Corrected only the contextual territorial self-defense decision on the existing `develop/cmi-0.2.0` branch, based on audited commit `42973a8c26d35748c9fa469da57a5a32443a9a8d`. No dependencies, diplomacy properties, territorial policies, war rules, FTB explosion integration, or military consumers were changed.

## Root cause and correction

FTB Chunks 2101.1.22 reports `ChunkTeamData.isAlly(player) == true` for a player whose FTB Teams rank is Member-or-better. The previous defense predicate required the defender to be a team member and not an ally at the same time. That rejected the ordinary case where a defender is a member of their own claimed team.

The production path now resolves two actor-specific FTB views at the **intruder's physical position**. It checks the defender's claim membership and current effective FTB team separately from the intruder's claim membership/native-ally status. The defender's `ally` flag no longer denies defense. The intruder is still rejected when they are a member or ally of the territory owner, when their current directed relation is not `ENEMY`, when hostility is absent or contradictory, when either Sable identity is unconfirmed, when the owner/team has changed, or when the policy is not `DEFENSIVE`. Runtime API errors fail closed.

This is a temporary contextual combat decision only. It does not change `Relation`, persist diplomacy, authorize structural damage, permit retaliation against enemy bases, bypass MineColonies/IFF protections, or connect radar, interceptor, or weapon consumers. Territorial resolution follows the intruder, so leaving the claim revokes the decision even while the defender remains inside their base.

The regression API proxy models the inspected FTB behavior directly: `isAlly(uuid)` is true for `isTeamMember(uuid)` or an explicitly allied player. This verifies both an owner and an ordinary member with `teamMember=true` and `ally=true`.

## Regression results

| Regression | Result | Evidence |
|---|---|---|
| `ftbOperationalPolicyRegression` | PASS | 42 deterministic assertions; includes own-team owner/member, ordinary member, other faction, native-ally intruder, unknown identity/territory, contradiction, intruder outside the claim, WARNING/OPEN, revoked hostility, changed territorial owner, structural-damage separation, and independent protection checks. |
| `ftbTerritoryRegression` | PASS | 71 deterministic assertions; updated positive self-defense case uses `teamMember=true`, `ally=true`, plus denials for missing hostility, non-member defender, unknown identity, and native-ally intruder. |
| `ciwsCoordinationRegression` | PASS | Gradle regression task completed successfully. |
| `ciwsMotionRegression` | PASS | Gradle regression task completed successfully. |
| `ciwsPolicyRegression` | PASS | Gradle regression task completed successfully. |
| `ftbDiplomacyIntegrationRegression` | PASS | 60 deterministic assertions. |
| `ftbDiplomacyRegression` | PASS | 44 deterministic assertions. |
| `geometryIntersectionRegression` | PASS | Gradle regression task completed successfully. |
| `guidanceModeRegression` | PASS | Gradle regression task completed successfully. |
| `managedGuidanceNbtRegression` | PASS | Gradle regression task completed successfully. |
| `mountedBlockReferenceRegression` | PASS | Gradle regression task completed successfully. |
| `projectExplosiveCompatibilityRegression` | PASS | Gradle regression task completed successfully. |
| `projectExplosiveInterceptionRegression` | PASS | Gradle regression task completed successfully. |
| `projectExplosivePermitRegression` | PASS | Gradle regression task completed successfully. |
| `radarSpearBlastGeometryRegression` | PASS | Gradle regression task completed successfully. |
| `radarSpearImpactRegression` | PASS | Gradle regression task completed successfully. |
| `radarSpearLockRegression` | PASS | Gradle regression task completed successfully. |
| `radarSpearModeRegression` | PASS | Gradle regression task completed successfully. |
| `radarSpearStructuralRegression` | PASS | Gradle regression task completed successfully. |
| `sableOwnershipAdapterRegression` | PASS | 52 deterministic assertions. |
| `shipOwnershipRegression` | PASS | Gradle regression task completed successfully. |
| `shotContextRegression` | PASS | Gradle regression task completed successfully. |

All 22 Gradle regression tasks ran under `check`; no Minecraft instance was started. Thus these are automated code-level regressions, not runtime or gameplay validation.

## Build and artifact

- Java: Microsoft OpenJDK 21.0.11.
- `verifyDependencies --offline`: PASS.
- `clean build --offline`: PASS.
- `check --offline`: PASS; all 22 regression tasks passed.
- `git diff --check`: PASS.
- Artifact: `build/libs/create-military-integration-0.1.0-dev.jar`.
- Artifact size: 390,602 bytes.
- SHA-256: `B342BBB042DBCFD7A12F2ADA1DE042F77C52DA5135275C779049E8213C70F227`.

## Validation limits

The GUI, server runtime, physical combat behavior, and integration with individual military systems were not tested in Minecraft, per scope. The next cycle must connect operational/defense decisions to its authorized consumers and validate those specific routes. No claim is made that all weapon or damage systems currently consume this context.
