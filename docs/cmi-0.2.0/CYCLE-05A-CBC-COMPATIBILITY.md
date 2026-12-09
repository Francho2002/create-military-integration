# CMI 0.2.0 — Cycle 05.A: CBC Compatibility

## Scope and baseline

- Branch: `develop/cmi-0.2.0`.
- Approved baseline: `33f86b4f5be93d4247534d0c1469d855b0f68499`.
- Scope: CBC / Neo Warfare / CBC Warium compatibility, current component authority, launch attribution, and the existing Create: Radars binding used by CBC consumers.
- No dependency versions or original JARs were changed. No Minecraft instance, server, KxCraft installation, Prism profile, or world was started or modified.
- The pre-existing untracked `logs/` directory was preserved and excluded from this cycle.

## Pinned dependency artifacts

The SHA-256 values below were recalculated from the dependency fixture and match `dependency-hashes.properties`.

| Artifact | Version | SHA-256 |
|---|---:|---|
| Create | 6.0.10 | `EF87FE5709F1BA1F5B8BB20A2925B5AFB4669E178FD6D8BF10C167759EEFE37A` |
| Create Big Cannons | 5.11.7 | `EA017AB94637032D039899D88404838D173FA0E6286657CAE6A6C3AF459E87CA` |
| CBC Neo Warfare | 0.0.6v | `F8BBFCB4766F08A88C773A60AA154C4EB9704F974266E00F00569C765667A348` |
| CBC Warium CE | 1.2.0 | `A1A6D1F972F61E2CD5BD1A78AA19A858964F9A26E97A238962552073921DE85B` |
| Warium CE | 1.0.4 | `AA0DD2FA8B5C8C2B4FFF40B4FE2189D94BC9D07240F43A5E6AF95D109B39E27E` |
| Create: Radars | 5.1.3 | `F06300FE8A5E663720F38944094B2F367D6912E15A4E1C6C0DAF4369CB6D2C25` |
| Better Targeting | 1.0.0.1 | `D31DCB676ADE66D47F8165001DE339DF195C9BB5B8E8A31877A246A91F70EF55` |
| Sable | 2.0.6 | `9C199157843BF953A47DFF625FC5BB41C01A90538D35AD18E6996BBCB8A617C2` |
| Sable Cleanup | 0.4.0 | `3FDA7E5BC60FD6123025AEBBAD342A82A57789373073F5C848D7649BA4A56964` |

The optional Project: Explosive JAR is not present in either local dependency fixture. Its optional mixin descriptors therefore could not be checked against that JAR; this did not prevent compilation, `verifyDependencies`, or the existing PE policy regressions. No unsupported descriptor verification is claimed for `ProjectExplosiveSmallBombStateMixin` or `ProjectExplosiveBigBombStateMixin`.

## Compatibility matrix

“Static” means signatures, bytecode, source contracts, or fixed JAR metadata were inspected. “Deterministic” means the production decision helper was exercised by the project regression entry points. No row below claims an in-game runtime test.

| Family | Static compatibility / current CMI path | Deterministic result | Runtime |
|---|---|---|---|
| CBC big cannons and original large-calibre mounts | CBC `MountedBigCannonContraption.fireShot(ServerLevel, PitchOrientedContraptionEntity): void` is wrapped for launch scope. Existing CBC / Better Targeting handling remains in place. The exact CIWS allowlist does **not** include the big-cannon mount. | Existing projectile classification and neutralization policy regressions pass; big-cannon mount remains excluded from CIWS authority. | Not tested. |
| CBC autocannon mounts | CBC `MountedAutocannonContraption.fireShot(...)` is wrapped. `WeaponAdapters.cbcVelocity` reads the live breech, ammunition, material, barrel walk, speed, spread and CBC lifetime. CIWS supports only the exact CBC mount class and existing inert round allowlist. | Exact class and projectile policy checks pass; no permission or neutralization expansion. | Not tested. |
| CBC Neo Warfare compact mount | Existing `CiwsCoordinator` uses the native compact contraption and current physical radar; its Create behavior remains unchanged. | Existing CIWS suites and the new exact-class allowlist check pass. | Not tested. |
| Neo Warfare medium cannon | `MountedMediumcannonContraption.fireShot(...)` is wrapped. The adapter reads the native breech, ammunition, material speed/spread and barrel geometry. The pinned medium API exposes no verifiable projectile lifetime. CMI keeps lifetime at `0`; `CannonProbeNeoMixin`, `BallisticSafetyMixin`, and CIWS trajectory validation consequently fail closed. No arbitrary timeout was introduced. | Added a regression proving lifetime `0` is rejected by the same positive bounded-lifetime helper used by production; exact supported mount remains recognized. | Not tested. |
| Neo Warfare rotary cannon | `MountedRotarycannonContraption.fireShot(...)` is wrapped. The adapter reads its native lifetime and ammo and retains the exact existing inert-round check. | Existing CIWS motion/policy suites pass. | Not tested; interaction between native inherited velocity and moving/Sable platforms remains a runtime limitation. No physics was changed. |
| Neo Warfare contraption launcher / guided munition | `MountedMunitionsLauncherContraption.fireShot(...)` is wrapped. `MunitionsPhysicsContraptionEntity` is recognized despite not deriving from vanilla `Projectile`. | Production classifier recognizes the exact family; destructive permissions remain separate. | Not tested. |
| CBC original munitions | `AbstractCannonProjectile` remains the family recognition contract. CIWS kinetic authorization is an exact class allowlist, distinct from general recognition. | CBC/Warium classification and unchanged neutralization policy pass. | Not tested. |
| CBC Warium CE Shupapium autocannon | `MountedShupapiumACContraption` overrides CBC `fireShot(...)`; it is added as a separate scoped-attribution mixin target. Its `ShupapiumAmmoItem` creates a native `AbstractArrow`, not CBC `AutocannonAmmoItem`. The spawn hook's production rule is broader than Shupapium: any vanilla `Projectile` spawned synchronously inside one of the six authenticated, wrapped native `fireShot` calls can receive versioned attribution, but a complete tuple is required before it becomes a CMI contact. The exact CIWS allowlist intentionally excludes this subtype and `WariumLoadout.inspect()` remains unused. | Tests exercise attribution record/validation, recognition of the versioned projectile, rejection of incomplete tuples, and exclusion from neutralization/CIWS. | Not tested. |
| CBC Warium CE and Warium CE rocket/seeker entities | Existing explicit entity-ID recognition is preserved. Recognizing an entity does not grant it neutralization, fire, or structural-damage permission. | All six existing Warium IDs are covered by the new deterministic classifier suite; the separate legacy neutralization gate remains unchanged. | Not tested. |
| Warium Radar Spear loaded/empty hardpoint | Native hand-empty reload and CMI wrench controls are distinct in the inspected interaction code. Warium’s reload path copies block-entity metadata between loaded/empty variants; CMI’s radar association is now revalidated against current network and owner identities on use. | Radar identity helpers cover owner/controller/radar replacement and preserve unrelated tag data. | Loaded↔empty transfer, restart persistence, and real interaction remain untested. |

## Mixin and consumer bytecode checks

`javap -p -s` against the pinned artifacts confirmed the six launch-hook targets declare `fireShot(ServerLevel, PitchOrientedContraptionEntity): void` with descriptor `(Lnet/minecraft/server/level/ServerLevel;Lrbasamoyai/createbigcannons/cannon_control/contraption/PitchOrientedContraptionEntity;)V`, including the independent Shupapium override. Existing consumer mixins inspected against their pinned artifacts were also signature-compatible:

- Better Targeting `CannonProbe.loadout(ServerLevel, PitchOrientedContraptionEntity): CannonProbe.Loadout`.
- Better Targeting `ComputerFireControl.run(WeaponFiringControl, FireControlAccess, State, BallisticComputerBlockEntity, ServerLevel, long): void`.
- Create: Radars `WeaponFiringControl.tryFireCannon(): void` and `stopFireCannon(): void`.

These signature checks do not prove Mixin application or execution in a running game.

## Create: Radars authority contract

Create: Radars 5.1.3 exposes a live network view keyed by dimension and controller position, but no durable public network UUID or controller-instance identity. `StationaryRadarBlockEntity` and `RadarBearingBlockEntity` do expose and persist `getEmitterId()`.

The Data Link `CUSTOM` endpoint type used for the CMI consumers is not accepted as a native network member by the inspected Data Link attachment path. The consumer therefore remains a CMI-held physical radar reference; this change does **not** claim that the consumer itself becomes a native endpoint or persists membership in the native network. CMI continues to restrict operation to one radar and checks live native membership when used; multiple-radar selection is not enabled.

`NativeRadarNetworkBinding` now validates the confirmed current owner of controller, radar and consumer together. A persisted reference also records the owner, radar emitter UUID and a CMI controller-instance token. Missing/legacy identity fails closed and requires relinking. A controller replaced at the same position receives a different token unless its persistent NBT is copied intact; because the pinned public API supplies no controller UUID, a copied controller token remains an explicit identity limitation. No chunks are loaded to perform these checks.

## Ownership and launch attribution

- Current land components still resolve through `LandComponentOwnership` on the exact live `BlockEntity`; coordinate-only historical claims are not authority.
- Sable sublevel ownership remains exclusively sourced from Sable Cleanup.
- `ShotOwnershipMixin` now wraps six exact `fireShot(ServerLevel, PitchOrientedContraptionEntity): void` implementations: CBC big cannon, CBC autocannon, Neo Warfare medium, rotary, launcher, and CBC Warium CE Shupapium autocannon. `javap -p -s` against the exact six target JAR classes returned the same descriptor for each.
- `EntityJoinLevelEvent` may record attribution for any vanilla `Projectile` spawned while one of the six pinned `fireShot(ServerLevel, PitchOrientedContraptionEntity)` wrappers has an authenticated `ShotContext`; this covers Shupapium’s `AbstractArrow` and is not a Shupapium-only classifier. The inspected bytecode shows the native ammunition launch path and casing side effects of `ItemEntity`; no additional projectile spawn was observed in the six targeted methods. The writer rechecks identity before writing, clears incompatible residual tuple fields, validates its version marker, and leaves projectiles outside that scope unclassified. Runtime event ordering is not claimed as tested.
- Recognition of a CMI-attributed projectile does not alter neutralization policy: the destructive path uses the pre-existing CBC/Warium classifier and `NeutralizationPolicy`, not the broader contact classifier.
- Better Targeting’s selector, priorities, contacts, and firing control were not replaced. Existing Better Targeting regressions pass.

## Existing configuration and thermal sources

- `/cmi interceptor` remains a temporary development command for CBC Cannon Mount and Neo Warfare compact mount; removal and its effective native replacement are assigned to 05.C. The seeker's own toggle does not alone establish the effective launcher setting: `LauncherCoordinator` copies the mount's setting onto the seeker before loading. No command was removed in 05.A.
- The Warium Spear's existing automatic/profile state and CBC/Neo Warfare mount configuration were not redesigned. Shupapium's loadout reader remains unused because its ammo/material contract differs from CBC's `AutocannonAmmoItem`; it is not treated as CBC-compatible by class inheritance.
- **Correction recorded in 05.B:** the prior statement that CBC Warium CE exposed no thermal-related entity tag was incorrect. CBC Warium CE 1.2.0 contains `data/shupapium/tags/entity_type/warm.json` and `net.ato.shupapium.ShupapiumTags.WARM_OBJECTIVES`; `IRSeekerBCProjectile` checks the target entity type against this tag. The pinned tag lists `wariumce:flare_projectile`, `wariumce:flamer`, `wariumce:reaper`, `minecraft:fireball`, `minecraft:blaze`, `minecraft:magma_cube`, `minecraft:glow_squid`, `shupapium:dummy_ragdoll`, and `shupapium:heavy_dummy_ragdoll`. This is static entity-type membership used by that seeker, not a measured temperature API and not evidence of heat for Sable sublevels. `isIncendiary` still describes ammunition, not target heat. The current general contact flag (`LivingEntity && !fireImmune`) remains a heuristic, not an active-fire or thermal signature. Sable ships still use historical manual `CmiData.hotShips` and `/cmi heat`; automatic Sable thermal classification remains Cycle 09. No thermal simulation or mass-hot classification was added.

## Changes

- Revalidated native radar ownership at binding and every use; added controller-generation and radar-emitter identity, plus fail-closed handling for legacy position-only records.
- Added the CBC Warium CE Shupapium `fireShot` override as a separate launch-attribution target and permitted only complete versioned attribution for its native spawned projectile.
- Kept neutralization and CIWS lists unchanged; factored their exact production classification/allowlist for deterministic tests.
- Factored the existing positive bounded lifetime condition into `WeaponAdapters.validLifetime`; lifetime `0` remains rejected without assigning an invented value.
- Registered `cbcCompatibilityRegression` in `check`; adjusted four legacy source assertions to follow the refactored production classifier/event flow while the new suite exercises the classification and attribution helpers directly.

## Validation

Commands used with Java 21.0.11 and the dependency fixture at `C:\Users\panch\AppData\Local\Temp\cmi-cycle01-dependencies-b6bccc40f6c8455db06c918fd67f3810`:

```powershell
java -version
.\gradlew.bat verifyDependencies --offline "-PmodpackDir=C:\Users\panch\AppData\Local\Temp\cmi-cycle01-dependencies-b6bccc40f6c8455db06c918fd67f3810\modpack-mods" "-PcandidatesDir=C:\Users\panch\AppData\Local\Temp\cmi-cycle01-dependencies-b6bccc40f6c8455db06c918fd67f3810\candidate-jars"
.\gradlew.bat clean build --offline "-PmodpackDir=C:\Users\panch\AppData\Local\Temp\cmi-cycle01-dependencies-b6bccc40f6c8455db06c918fd67f3810\modpack-mods" "-PcandidatesDir=C:\Users\panch\AppData\Local\Temp\cmi-cycle01-dependencies-b6bccc40f6c8455db06c918fd67f3810\candidate-jars"
.\gradlew.bat check --offline "-PmodpackDir=C:\Users\panch\AppData\Local\Temp\cmi-cycle01-dependencies-b6bccc40f6c8455db06c918fd67f3810\modpack-mods" "-PcandidatesDir=C:\Users\panch\AppData\Local\Temp\cmi-cycle01-dependencies-b6bccc40f6c8455db06c918fd67f3810\candidate-jars"
git diff --check
```

Results: `verifyDependencies --offline` PASS; `clean build --offline` PASS; `check --offline` PASS; `git diff --check` PASS. Java is Microsoft OpenJDK 21.0.11. All 28 registered JavaExec regression suites passed: `betterTargetingIntegrationRegression`, `cbcCompatibilityRegression` (31 assertions), `ciwsCoordinationRegression`, `ciwsMotionRegression`, `ciwsPolicyRegression`, `ftbDiplomacyIntegrationRegression` (61), `ftbDiplomacyRegression` (44), `ftbOperationalPolicyRegression` (42), `ftbTerritoryRegression` (86), `geometryIntersectionRegression`, `guidanceModeRegression`, `managedGuidanceNbtRegression`, `mountedBlockReferenceRegression`, `nativeConfigurationRegression` (53), `nativeControlsIntegrationRegression` (31), `operationalCoreRegression` (63), `projectExplosiveCompatibilityRegression`, `projectExplosiveInterceptionRegression`, `projectExplosivePermitRegression`, `radarSpearBlastGeometryRegression`, `radarSpearImpactRegression`, `radarSpearLockRegression`, `radarSpearModeRegression`, `radarSpearStructuralRegression`, `sableOwnershipAdapterRegression` (53), `safetyPerformanceRegression` (1,088), `shipOwnershipRegression`, and `shotContextRegression`. These are compile-time and deterministic checks only. Mixins were checked statically against pinned bytecode; their application, CBC firing, radar Data Link behavior, Warium hand interactions, hardpoint replacement/reload, and save/restart persistence remain **NOT TESTED** in Minecraft.

### Artifact

`build/libs/create-military-integration-0.1.0-dev.jar` — 476,095 bytes; SHA-256 `B68103BADA9B2171FE6D4BB417375D018E19B9BD37E2542A73139778DA242F4B`.
