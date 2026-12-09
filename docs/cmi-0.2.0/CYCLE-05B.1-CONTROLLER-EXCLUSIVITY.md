# CMI 0.2.0 — Cycle 05.B.1: Controller Exclusivity

## Result

Implemented on develop/cmi-0.2.0 from audited baseline b283b8d400a7bc476b4440bf5cee56054e6bd9e7. Better Targeting now yields its per-mount control tick only when its mount context is the exact current compact mount and that mount's explicit CIWS state owns control. This is scoped arbitration; Better Targeting's selector, solver, native behavior outside that case, and dependency remain unchanged.

No new persistent state, dependency, command, or weapon family was introduced. Minecraft was not started.

## Verified integration point

The pinned Better Targeting 1.0.0.1 bytecode shows:

| Method/call | Descriptor or offset | Role |
| --- | --- | --- |
| ComputerFireControl.tick | (WeaponFiringControl, FireControlAccess)Z | Better Targeting's per-controller tick and handoff result. |
| ComputerFireControl.run → resolveTarget | offset 170 | Selection occurs inside the run path. |
| ComputerFireControl.run → fc$setAimPoint(Vec3) | offset 1232 | Writes Better Targeting's next aim point. |
| ComputerFireControl.run → fc$fire(boolean) | offset 1669 | Requests firing at the end of the run path. |

The Better Targeting WeaponFiringControlMixin.fc$tick is injected at HEAD, calls ComputerFireControl.tick, and cancels the underlying WFC tick when it returns true. The new common-side mixin injects at HEAD of ComputerFireControl.tick and returns true only when CIWS owns the exact live mount. This prevents selection/run from writing a competing aim point or fire request, and the Better Targeting mixin then skips its WFC tick, including consumption of any older aim point. The existing CIWS fire guard remains a separate last-line firing restriction.

The resolver uses the current CannonMountContext: its level must be the WFC's level, it must be compact, and it must be current; the referenced block entity must be the live CompactCannonMountBlockEntity. The pinned CannonMountContext.isCurrent() bytecode checks hasChunkAt before getBlockEntity, so this check does not force-load chunks.

## Mode and lifecycle behavior

- Missing cmiCIWS: Better Targeting/native control remains active. The existing CMI guided-launcher path remains available only for a recognized launcher when the flag is absent.
- Explicit valid cmiCIWS=false: Better Targeting/native control resumes. The current policy also suppresses CMI guided-launcher automation in this state; resolving guided modes remains assigned to 05.C.
- Explicit valid cmiCIWS=true: Better Targeting yields for that exact current compact mount. CIWS continues to perform its existing owner, readiness, radar, and authorization checks.
- Malformed explicit cmiCIWS: treated as controlled/fail-closed, so Better Targeting does not take over a potentially CIWS-owned mount.
- Replaced, removed, wrong-dimension, or non-current mount context: does not suppress another WFC. No coordinate-only lookup or chunk loading is used by the arbitration check.
- Turning CIWS off uses the existing transient-state cleanup. The next Better Targeting tick follows the live disabled state; no arbitration flag persists across sessions.

The arbitration does not itself grant combat authority. The existing CIWS current-owner checks, exact fire permits, one-use permit consumption, Better Targeting final authorization outside CIWS mode, FireAuthorization, and native fire guards remain in place. No diplomatic/territorial policy or neutralization rule changed.

## Documentation corrections from 05.B

The 05.B report now states precisely that a missing CIWS flag permits the assigned guided-launcher path, while a present valid false flag returns the mount to native/Better Targeting and suppresses CMI launcher automation. The remaining guided-mode resolution belongs to 05.C.

It also corrects the attribution distinction: a complete version-1 launch tuple allows a vanilla Projectile to be recognized by CombatServices.projectileClassification as a CMI projectile contact. Recognition does not grant combat, structural-damage, or neutralization permission. Neutralization continues to use its separate existing allowlist and policy.

## Regression results

automaticWeaponIntegrationRegression was expanded to 32 deterministic assertions for exclusive CIWS ownership, restoration of Better Targeting/native control outside CIWS, malformed-state fail-closed behavior, one-use firing permits, cleanup, mount-family limits, radar constraints, and registration of the scoped arbitration mixin. Its policy helpers are exercised directly; source/registration checks are identified as structural evidence, not runtime behavior.

All 29 suites passed in clean build --offline and standalone check --offline:

| Suite | Result |
| --- | --- |
| automaticWeaponIntegrationRegression | PASS — 32 assertions |
| betterTargetingIntegrationRegression | PASS — 86 assertions |
| cbcCompatibilityRegression | PASS — 31 assertions |
| ciwsCoordinationRegression | PASS — 12 scenarios |
| ciwsMotionRegression | PASS |
| ciwsPolicyRegression | PASS |
| ftbDiplomacyIntegrationRegression | PASS — 61 assertions |
| ftbDiplomacyRegression | PASS — 44 assertions |
| ftbOperationalPolicyRegression | PASS — 42 assertions |
| ftbTerritoryRegression | PASS — 86 assertions |
| geometryIntersectionRegression | PASS |
| guidanceModeRegression | PASS |
| managedGuidanceNbtRegression | PASS |
| mountedBlockReferenceRegression | PASS |
| nativeConfigurationRegression | PASS — 53 assertions |
| nativeControlsIntegrationRegression | PASS — 31 assertions |
| operationalCoreRegression | PASS — 63 assertions |
| projectExplosiveCompatibilityRegression | PASS |
| projectExplosiveInterceptionRegression | PASS |
| projectExplosivePermitRegression | PASS |
| radarSpearBlastGeometryRegression | PASS |
| radarSpearImpactRegression | PASS |
| radarSpearLockRegression | PASS |
| radarSpearModeRegression | PASS |
| radarSpearStructuralRegression | PASS |
| sableOwnershipAdapterRegression | PASS — 53 assertions |
| safetyPerformanceRegression | PASS — 1,088 assertions |
| shipOwnershipRegression | PASS |
| shotContextRegression | PASS |

## Validation evidence and limits

- Java: Microsoft OpenJDK 21.0.11.
- verifyDependencies --offline: PASS.
- clean build --offline: PASS; runs all registered regression suites.
- check --offline: PASS as a separate invocation.
- git diff --check: PASS.
- ComputerFireControl.tick descriptor verified against the pinned Better Targeting JAR.
- Better Targeting's WeaponFiringControlMixin.fc$tick HEAD injection and true-return cancellation verified from bytecode annotations and instructions.
- CannonMountContext.isCurrent() verified against Create: Radars 5.1.3 to check a loaded chunk before reading the current block entity.
- cmi.mixins.json parses; the new common mixin is not listed under client-only mixins.
- Runtime mixin application, orientation handoff, CIWS mode transitions in play, and remote controller interactions remain **PENDING** because Minecraft was not started.

## Changed files

- docs/cmi-0.2.0/CYCLE-05B-AUTOMATIC-WEAPON-INTEGRATION.md — corrected launcher-mode and attribution descriptions.
- src/main/java/local/cmi/weapons/CompactControlPolicy.java — shared ownership predicates for fail-closed CIWS and scoped BT yielding.
- src/main/java/local/cmi/weapons/CiwsCoordinator.java — reads the live WFC mount context and applies the scoped yield decision.
- src/main/java/local/cmi/mixin/safety/BetterTargetingControllerExclusivityMixin.java — early, per-controller handoff to CIWS.
- src/main/resources/cmi.mixins.json — registers the common-side arbitration mixin.
- src/test/java/local/cmi/weapons/AutomaticWeaponIntegrationRegression.java — adds exclusivity and transition regression coverage.

## Artifact

- JAR: build/libs/create-military-integration-0.1.0-dev.jar
- Size: 477,930 bytes
- SHA-256: 0665B632A374315F564C06AB6D832F62ED99BA061F001BB11DB1F061F4295D68
