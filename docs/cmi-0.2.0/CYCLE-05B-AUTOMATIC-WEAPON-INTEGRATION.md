# CMI 0.2.0 — Cycle 05.B: Automatic Weapon Integration

## Result

Implemented on `develop/cmi-0.2.0`, based on `dd393921d54793b6b0e0a8d077df216664928c5d`. The compact mount now has one explicit controller mode at a time. Ordinary compact guns remain under native controls or Better Targeting; the former parallel CMI contact scan, ballistic solve, aim, and fire loop was removed. CIWS remains opt-in and fail-closed.

No dependency or third-party JAR was changed. Minecraft was not started. The working tree's pre-existing untracked `logs/` directory was preserved and excluded from the change set.

## Pinned artifacts inspected

The dependency verifier passed against the pinned local fixtures. Relevant hashes from `dependency-hashes.properties`:

| Artifact | SHA-256 |
| --- | --- |
| Create Big Cannons 5.11.7 | `EA017AB94637032D039899D88404838D173FA0E6286657CAE6A6C3AF459E87CA` |
| CBC Neo Warfare 0.0.6v | `F8BBFCB4766F08A88C773A60AA154C4EB9704F974266E00F00569C765667A348` |
| CBC Warium CE 1.2.0 | `A1A6D1F972F61E2CD5BD1A78AA19A858964F9A26E97A238962552073921DE85B` |
| Warium CE 1.0.4 | `AA0DD2FA8B5C8C2B4FFF40B4FE2189D94BC9D07240F43A5E6AF95D109B39E27E` |
| Create: Radars 5.1.3 | `F06300FE8A5E663720F38944094B2F367D6912E15A4E1C6C0DAF4369CB6D2C25` |
| Better Targeting 1.0.0.1 | `D31DCB676ADE66D47F8165001DE339DF195C9BB5B8E8A31877A246A91F70EF55` |
| Sable Cleanup 0.4.0 | `3FDA7E5BC60FD6123025AEBBAD342A82A57789373073F5C848D7649BA4A56964` |

`verifyDependencies --offline` confirmed the checked dependency set. No Project: Explosive JAR is present in the local dependency fixture; its optional paths were not runtime-tested in this cycle.

## Controller ownership and transitions

`CompactControlPolicy` selects one mode from the actual persisted compact-mount state:

| Mode | Behavior |
| --- | --- |
| No CIWS flag | Preserve the existing managed-guided-launcher path only for a recognized launcher; ordinary guns remain native/Better Targeting controlled. |
| CIWS enabled | Run the existing CIWS coordinator, with its owner, readiness, radar, track, and safety checks. |
| CIWS explicitly disabled | Return ordinary components to native/Better Targeting control; retain the existing launcher path only for a recognized launcher. |
| Malformed explicit CIWS value | Fail closed; do not fall back to another CMI fire controller. |

For clarity, a missing `cmiCIWS` flag permits the existing managed-guided-launcher path when the mounted component is a recognized launcher. A present, valid `false` flag selects `NATIVE_OR_BETTER_TARGETING` and suppresses that CMI launcher path as well; guided-launcher mode arbitration remains assigned to 05.C.

`CiwsFireGuardMixin` blocks other pinned `fireShot` routes while a compact mount is explicitly in CIWS mode. It permits a shot only when the server has issued an exact, one-use permit bound to the same level and contraption. With CIWS off, this guard leaves native firing alone. Better Targeting selection, priorities, and final `FireAuthorization` were not replaced.

CIWS remains limited to the exact rotary and CBC autocannon families whose supported loadout and finite projectile lifetime are established. Big cannon, compact medium cannon, launcher, Shupapium autocannon, and unknown families are not CIWS-enabled. Disabling the mode clears transient target locks, reservations, motion/preparation state, deferred updates, and fire holds while preserving the persistent mode and unrelated component data.

## Compatibility findings

### Compact medium cannon lifetime

The pinned Neo Warfare medium projectile inherits CBC's cannon projectile class, but its native projectile and ballistic-property APIs do not expose a verified finite lifetime. The adapter's zero lifetime therefore remains invalid, and compact medium cannon is excluded from CIWS. No guessed lifetime or projectile behavior was introduced.

### Radar networks

Create: Radars exposes aggregate contacts for a network, while the current CIWS sampling path relies on a physical radar's own track data and cadence. `NativeRadarNetworkBinding` continues to require exactly one radar in the selected native network and rechecks the current controller, radar/emitter, consumer, owners, and binding identity when used. A network containing multiple radars remains rejected; CMI does not select an arbitrary emitter or create another radar network. No chunk is loaded for these checks.

### Exact fire mixin targets

`javap -p -s` was run against the pinned Create Big Cannons, CBC Neo Warfare, and CBC Warium CE JARs. Each of these six classes has the exact `fireShot(ServerLevel, PitchOrientedContraptionEntity): void` descriptor used by the scoped guard/attribution targets:

- `MountedBigCannonContraption`
- `MountedAutocannonContraption`
- `MountedMediumcannonContraption`
- `MountedRotarycannonContraption`
- `MountedMunitionsLauncherContraption`
- `MountedShupapiumACContraption`

The mixin JSON parses successfully and registers `safety.CiwsFireGuardMixin`. This verifies JSON and target signatures, not actual mixin application in a running game.

### Shupapium attribution and thermal tag correction

CBC Warium CE's pinned `MountedShupapiumACContraption.fireShot` invokes `ShupapiumAmmoItem.createProjectile`, prepares and shoots an `AbstractArrow`, tracks it, and adds it to the level. Its item casing is a separate `ItemEntity` path. The existing scoped attribution writer is intentionally broader than a Shupapium type classifier: a vanilla `Projectile` spawned synchronously during one of the six authenticated native `fireShot` contexts may receive a complete, versioned attribution tuple. Entities outside that context do not receive this attribution; the projectile type check excludes item-casing side effects. Runtime ordering of the spawn event and writer was not tested. A complete version-1 tuple makes a vanilla `Projectile` eligible for recognition by `CombatServices.projectileClassification` as a CMI projectile contact; recognition remains distinct from combat authorization and neutralization. The independent neutralization policy and allowlist remain unchanged.

This cycle also corrects the Cycle 05.A report: CBC Warium CE 1.2.0 contains `data/shupapium/tags/entity_type/warm.json`, referenced as `net.ato.shupapium.ShupapiumTags.WARM_OBJECTIVES` by `IRSeekerBCProjectile`. It is a static entity-type tag, not a measured temperature API and not evidence of heat for Sable sublevels. Its IDs and the Cycle 09 Sable limitation are recorded in the corrected 05.A report.

## Regression results

`clean build --offline` and standalone `check --offline` passed all 29 registered regression suites (28 existing plus `automaticWeaponIntegrationRegression`):

| Suite | Result |
| --- | --- |
| `automaticWeaponIntegrationRegression` | PASS — 24 assertions |
| `betterTargetingIntegrationRegression` | PASS |
| `cbcCompatibilityRegression` | PASS — 31 assertions |
| `ciwsCoordinationRegression` | PASS — 12 scenarios |
| `ciwsMotionRegression` | PASS |
| `ciwsPolicyRegression` | PASS |
| `ftbDiplomacyIntegrationRegression` | PASS — 61 assertions |
| `ftbDiplomacyRegression` | PASS — 44 assertions |
| `ftbOperationalPolicyRegression` | PASS — 42 assertions |
| `ftbTerritoryRegression` | PASS — 86 assertions |
| `geometryIntersectionRegression` | PASS |
| `guidanceModeRegression` | PASS |
| `managedGuidanceNbtRegression` | PASS |
| `mountedBlockReferenceRegression` | PASS |
| `nativeConfigurationRegression` | PASS — 53 assertions |
| `nativeControlsIntegrationRegression` | PASS — 31 assertions |
| `operationalCoreRegression` | PASS — 63 assertions |
| `projectExplosiveCompatibilityRegression` | PASS |
| `projectExplosiveInterceptionRegression` | PASS |
| `projectExplosivePermitRegression` | PASS |
| `radarSpearBlastGeometryRegression` | PASS |
| `radarSpearImpactRegression` | PASS |
| `radarSpearLockRegression` | PASS |
| `radarSpearModeRegression` | PASS |
| `radarSpearStructuralRegression` | PASS |
| `sableOwnershipAdapterRegression` | PASS — 53 assertions |
| `safetyPerformanceRegression` | PASS — 1,088 assertions |
| `shipOwnershipRegression` | PASS |
| `shotContextRegression` | PASS |

The new suite exercises the production mode-selection helper, one-use native-fire permit policy, supported mount allowlist, transient state cleanup, and radar-binding policy. It includes structural checks that the generic compact CMI contact/fire loop is absent and the CIWS guard is registered; these checks are not represented as runtime tests.

## Validation evidence and limits

- Java: Microsoft OpenJDK 21.0.11.
- `verifyDependencies --offline`: PASS.
- `clean build --offline`: PASS, including `check`.
- `check --offline`: PASS when run separately.
- `git diff --check`: PASS.
- Mixin configuration JSON: PASS; six exact `fireShot` descriptors verified by `javap`.
- Independent static diff review: no concrete blocker identified.
- Minecraft/runtime behavior, mixin application, interactions, mount transitions, radar tracking, and live spawn-event attribution: PENDING; Minecraft was not started as required.
- No TPS or live performance improvement is claimed.

## Files changed

- `build.gradle`
- `docs/cmi-0.2.0/CYCLE-05A-CBC-COMPATIBILITY.md`
- `src/main/java/local/cmi/mixin/safety/CiwsFireGuardMixin.java`
- `src/main/java/local/cmi/weapons/CiwsCoordinator.java`
- `src/main/java/local/cmi/weapons/CiwsPolicy.java`
- `src/main/java/local/cmi/weapons/CompactControlPolicy.java`
- `src/main/java/local/cmi/weapons/CompactCoordinator.java`
- `src/main/java/local/cmi/weapons/WeaponAdapters.java`
- `src/test/java/local/cmi/core/CBCCompatibilityRegression.java`
- `src/test/java/local/cmi/weapons/AutomaticWeaponIntegrationRegression.java`
- `src/test/java/local/cmi/weapons/CiwsPolicyRegression.java`

## Artifact

- JAR: `build/libs/create-military-integration-0.1.0-dev.jar`
- Size: 476,257 bytes
- SHA-256: `7507C7FE96AC83E5756D2068E95368B8D6E6B73DF64359A4D9AC49B4BC755797`
