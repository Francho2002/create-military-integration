# CMI 0.2.0 — Cycle 07.A: Project: Explosive Compatibility

## Result

The audit of Project: Explosive 0.7.2-beta is complete against the exact optional JAR. Existing production adapters were retained: this cycle found no reason to alter their runtime policy. The code changes in this cycle update two stale static verifiers; this report records the current contract, provenance evidence, and uncovered effect routes for 07.B.

Project: Explosive remains optional. Its entity types are recognized by registry ID only. Recognition does not grant general targeting, combat, or neutralization authority. The existing experimental Mk 82/Mk 84 CIWS path remains opt-in and defaults to off. No native Project: Explosive damage path is declared protected by this audit.

## Pinned artifacts and optional loading

The fixture JAR was checked before use:

| Artifact | Identity | SHA-256 | Use |
|---|---|---|---|
| `projectexplosive-0.7.2-beta.jar` | `projectexplosive`, `0.7.2-beta` | `3CBF5A76D8B6123A489DF54F0165C31DF6C5F6993DD07E9506232FCB3F3CEBB2` | Isolated verification fixture only |
| `create_radar-5.1.3-1.21.1.jar` | Create: Radars 5.1.3 | `F06300FE8A5E663720F38944094B2F367D6912E15A4E1C6C0DAF4369CB6D2C25` | Pinned API/bytecode verification |

The 13 approved production dependencies and hashes in `dependency-hashes.properties` are unchanged. Project: Explosive is absent from `build.gradle`, the production hash list, and the built CMI JAR. No PE classes or nested dependency JARs are packaged. The two exact-version state bridges use `@Pseudo` and string targets, without importing PE classes. `CmiConfig` also requires the optional mod to be loaded before its experimental setting can take effect. These are static compatibility properties; startup behavior with PE absent remains runtime QA.

## Current entity catalog

The entity IDs below were checked in the pinned PE entity-type registry. Class names are obfuscated names from the supplied JAR; their superclass and implemented interfaces were read from that same artifact with `javap`.

| Registry ID | Exact entity class and nature | Persistence / observed relationship | Current CMI treatment |
|---|---|---|---|
| `projectexplosive:small_bomb` | `lil1llilol11.lo1i1iloioil.l0io0i1o00lll00olo0110ii`; `ThrowableProjectile` (Mk 82) | Uses native projectile owner storage when a creation route sets an owner. Its own impact/detonation state is exposed to CMI only through the optional exact-version bridge. An ICBM-created child is not assigned the parent owner in the audited creation path. | Exact conventional-bomb branch only. No generic acquisition. Optional one-use CIWS impact path remains disabled by default. |
| `projectexplosive:big_bomb` | `lil1llilol11.lo1i1iloioil.llooi0ilol1o11oiliioo1ll`; `ThrowableProjectile` (Mk 84) | Same native owner caveat as Mk 82; custom impact/detonation state, with inherited projectile persistence. | Same narrow policy as Mk 82. |
| `projectexplosive:fire_bomb` | `lil1llilol11.lo1i1iloioil.l0l1o0io1lol11iioiooii0i`; `ThrowableProjectile`, `ItemSupplier` | Projectile identity can only come from its native owner when resolved. Static bytecode includes entity damage and secondary-entity creation. Route-specific owner transfer is not assumed. | Recognized candidate; automatic CIWS selection and generic neutralization remain denied. |
| `projectexplosive:nuclear_bomb` | `lil1llilol11.lo1i1iloioil.l0ii1100ol1i0i00oiiliioo`; `AbstractArrow` | Inherits arrow ownership/persistence behavior. Its impact implementation contains direct block mutation. | Recognized candidate; no new targeting or neutralization authority. |
| `projectexplosive:icbm` | `lil1llilol11.lo1i1iloioil.l11l1oi10liliioloilo0o10`; extends PE class `lo1iioil1oo1i0io01l1i1lo`, which extends `ThrowableProjectile` | Has custom save/read methods. Its tick/flight path creates secondary entities, including conventional bombs; the audited child-bomb path does not transfer the ICBM owner. It also calls the native level explosion API. | Recognized candidate; ICBM and its children are not automatically acquired or neutralized by CMI. |
| `projectexplosive:icbm_booster` | `lil1llilol11.lo1i1iloioil.llooooioio010iooii10loi0`; `Entity` | Custom entity persistence. The audited class invokes a native level explosion. No CMI owner is inferred from an associated ICBM. | Auxiliary entity, excluded from automatic CIWS selection and generic neutralization. |
| `projectexplosive:smoketrail` | `lil1llilol11.lo1i1iloioil.lo1iioil1oo1i0io01l1i1lo`; `ThrowableProjectile` | Has entity/projectile persistence. Bytecode includes direct block writes, entity damage, effects, and secondary-entity creation; it is not safe to characterize as purely visual. | Auxiliary entity, excluded from automatic CIWS selection and generic neutralization. |
| `projectexplosive:fire_trail` | `lil1llilol11.lo1i1iloioil.lil10l0ol100o1l1l01oo0o1`; `AbstractArrow` | Inherits arrow behavior. No separate CMI identity or permission is propagated to it. | Auxiliary entity, excluded from automatic CIWS selection and generic neutralization. |
| `projectexplosive:multi_block` | `lil1llilol11.lo1i1iloioil.l0oiil00li01l1i11110ii01`; `Entity`, `IEntityWithComplexSpawn` | Stores block-state data in a map and implements entity spawn-data serialization; its class includes entity-damage behavior but no direct block write was found there. Downstream consumers were not proven covered. | Auxiliary entity, excluded from automatic CIWS selection and generic neutralization. |

`ProjectExplosiveCompatibility` maps these nine IDs exactly. The five bomb/ICBM entries are labelled `FUTURE_INTEROPERABILITY_CANDIDATE`; booster, smoke trail, fire trail, and multi-block are `SUPPORT_ENTITY_EXCLUDED_FROM_CIWS`. These are classification labels, not new capabilities. Every PE registry namespace ID—including unlisted future IDs—is blocked from the generic automatic CIWS route. Unknown or malformed IDs fail closed.

## Identity and provenance

CMI keeps separate: registry recognition, the owner returned by the native `Projectile.getOwner()`, and a versioned CMI launch-attribution record. None is substituted for another. The current PE adapter does not invent a CMI launch context from an owner UUID, target, coordinates, proximity, a current vehicle owner, or a secondary entity's parent.

In the inspected direct Mk 82/Mk 84 item-use path, the PE constructors call `setOwner(player)`. The inherited projectile code serializes the owner UUID, and `Projectile.getOwner()` resolves it through the current level. If the owner entity cannot be resolved, the public call returns no owner and CMI treats the identity as unknown. That item-use evidence does not establish that every PE spawn path supplies an owner:

| Creation route inspected | Evidence and consequence |
|---|---|
| Direct Mk 82/Mk 84 item use | Sets the player as native projectile owner; this is native owner evidence, not a CMI `ShotContext`. |
| Airstrike helper | Constructs the bomb with coordinates and adds it without supplying the activating player as owner. No proximity or landing-point fallback is allowed. |
| Custom command route | Constructs and adds a bomb without passing an owner to the entity. |
| Placed-block activation | The audited small/big bomb creation calls do not pass the block placer as projectile owner. |
| ICBM-created conventional bomb | Creates the child with position/flight arguments; the inspected path neither calls `setOwner` nor copies the ICBM owner. |

These findings apply to the creation call sites inspected in the exact JAR. They do not prove that another external system can never mutate ownership. PE entities with absent, unloaded, incomplete, or contradictory provenance do not gain CMI authority. Secondary entities are never assigned their original entity's identity by CMI.

## Existing production contracts

| Concern | Current implementation and limit |
|---|---|
| Recognition | `ProjectExplosiveCompatibility` reads `BuiltInRegistries.ENTITY_TYPE` and switches on the nine exact IDs. It contains no PE class reference, reflection, or dependency on PE being installed. Recognition is not authorization. |
| Radar observation | `ProjectExplosiveBombObservation.inspect()` is a bounded, read-only helper; no production call site currently invokes it. Active CIWS integration uses the authorization methods against the already-linked, loaded physical radar's current `IRadar.getTracks()` snapshot, not a fabricated/global scan. |
| Create: Radars | The exact 5.1.3 JAR exposes `IRadar.getTracks()` with `RadarTrack`. Existing production binding and current-track checks are retained. The old root note `PROJECT_EXPLOSIVE_PE_02A.md` cites 0.4.9.4 for its historical track inspection; that version-specific evidence is stale for the current dependency and must not be used as the current API contract. |
| Narrow CIWS route | Only small/big conventional bombs can reach the explicit PE branch, and only when the server option `experimental.projectExplosiveConventionalBombInterception` is enabled. It defaults `false` and is inert if PE is absent. The route requires a current physical projectile track, a live bomb and resolved live player owner, consistent metadata, known pre-impact state, current hostile relation, unprotected target, safe path, current mount/radar binding and the existing fire/reservation checks. |
| Impact permit | A managed CBC shot must capture exactly one valid projectile. The permit is short-lived, bound to the exact target/owner/platform, dimension, radar instance, cannon and actor, revalidated at impact, and one-use. Destruction is limited to the existing physical CBC collision callback. This is not generic PE neutralization and is not a new permit type. |
| Generic neutralization | `CombatServices` and `NeutralizationPolicy` do not add PE IDs to the generic projectile whitelist. All PE namespace IDs remain non-neutralizable through the generic path. The pre-existing specialized, opt-in conventional-bomb physical-hit path remains separate. |
| Managed CMI explosions | The CMI-managed explosion handler excludes PE entities from its managed damage/neutralization processing. It does not intercept a native PE bomb, native PE explosion, or unmanaged CBC shot. |
| Optional mixins | The Mk 82/Mk 84 bridges use exact target strings, `@Pseudo`, and the audited boolean field/method contracts. This avoids hard PE linkage; it does not substitute for testing real Mixin application with and without PE. |

The native owner is not proof of a CMI launch. `cmiLaunchContextVerified` remains false in the PE observation adapter. FRIEND/NEUTRAL/UNKNOWN and protected targets reject the experimental candidate; `ENEMY` alone is still insufficient without the remaining current checks.

## Effect and protection coverage matrix

This is an audit/classification matrix, not a claim that all effects are already guarded.

| Route / family | Observed operation | Current protection status | 07.B disposition |
|---|---|---|---|
| Mk 82 / Mk 84 impact | PE custom detonation procedure; bytecode uses `ExplosionInteraction.NONE` and includes direct world/entity side effects. | Not covered by CMI's managed-explosion handler. The optional CIWS bridge authorizes a specific intercept, not the bomb's native detonation effects. It is not established that this custom path passes through `ExplosionEvent` or FTB's ordinary explosion filter. | Pending localized protection audit/integration; do not treat the native explosion event as sufficient without evidence. |
| Fire bomb | Projectile class has entity-damage and secondary-entity operations. | No PE-specific generic CMI effect gate. | Pending route-level classification and protection decision. |
| Nuclear bomb | Arrow-derived impact includes a direct `ServerLevel.setBlock` operation. | Direct mutation is outside the CMI PE interception adapter. | Pending localized direct-mutation protection. |
| ICBM | Calls native `Level.explode` with `MOB` interaction and creates secondary entities. | The standard explosion event may be involved, but CMI has no runtime proof that the full path and all secondary effects are protected. Child ownership is not transferred by the audited route. | Pending event-order/effect verification and secondary-entity handling. |
| ICBM booster | Calls native `Level.explode` with `TNT` interaction. | No PE author is inferred; runtime protection and callback ordering are not certified. | Pending. |
| Smoke trail | Direct block writes, entity damage/effects and secondary-entity creation appear in the class bytecode. | Not merely visual and not protected by the PE CIWS adapter. | Pending localized effects review; avoid broad namespace-wide blocking of unrelated PE behavior. |
| Fire trail | Arrow-derived auxiliary entity; no separate CMI attribution is propagated. | No PE-specific CMI effect protection is claimed. | Pending confirmation of its effective inherited collision/effect route. |
| Multi-block entity | Carries block-state data and spawn serialization; no direct `setBlock` was found in the inspected entity class. | The class alone does not establish whether downstream consumers mutate blocks or apply damage. | Pending consumer tracing; no permission inferred from stored states. |
| Entity effects / secondary entities | PE classes contain direct entity damage, effects, or `addFreshEntity` calls as listed above. | No global `Entity.hurt`, `addEffect`, or `setHealth` hook was added. The CMI-managed explosion path is not a universal PE effect filter. | Pending 07.B route-by-route review. |
| Unknown PE ID or absent owner | No reliable type-specific or author identity. | Generic automated CIWS blocks the namespace; generic neutralization rejects it. No inferred owner is used. | Conservatively blocked from CMI automatic acquisition/neutralization. |

Ordinary `Level.explode` calls and custom/direct operations must not be conflated. A native event may permit a restriction at a specific point, while direct `setBlock` or deferred work may not traverse that event. This audit did not alter the native protection behavior, restore filtered blocks, add global hooks, or modify PE effects. Runtime event ordering, FTB Chunks behavior for each native PE path, and already-scheduled/secondary effects remain unverified and belong to 07.B/QA.

## Regressions and verification

The Java regression harness retains all **32 existing suites**. The three PE suites exercise production policy/value methods for the exact ID catalog, future/unknown ID denial, the current conventional-bomb observation gate, generic-vs-specialized neutralization separation, and one-use permit policy. They are deterministic tests, not Minecraft simulation.

The two static verifier updates replace checks for obsolete source shapes with checks of the current production contracts. They do not weaken failure conditions:

- `tools/Verify-ProjectExplosiveCompatibility.ps1` now checks current `CiwsCoordinator` transit/reservation/native-fire gates, `CombatServices` neutralization re-resolution, exact optional pseudo-mixin targets, and default-off optional configuration.
- `tools/Verify-ProjectExplosiveInterception.ps1` now pins `create_radar-5.1.3-1.21.1.jar` and checks the current `safePath` / `TrajectorySafety.clearForAuthorizedTransit` contract. It verifies the exact Mk 82/Mk 84 target classes, fields, methods, and descriptors against the provided PE JAR.

| Validation | Result | What it establishes |
|---|---|---|
| `verifyDependencies --offline` | PASS | The 13 pinned production dependency hashes match the isolated fixture. PE is not made mandatory. |
| `clean build --offline` | PASS | Java 21 compilation and packaging succeed. All 32 regression suites pass. |
| `check --offline` | PASS | All configured checks and regression suites pass. |
| `git diff --check` | PASS | No whitespace errors in the final diff. |
| `Verify-ProjectExplosiveCompatibility.ps1` | PASS, 55 checks | Current CMI source and built artifact satisfy the PE compatibility contract. |
| `Verify-ProjectExplosiveInterception.ps1` | PASS, 66 checks | Static bytecode/API checks against PE 0.7.2-beta, CBC, Neo Warfare, Radars 5.1.3 and the generated Minecraft artifact. |
| `Verify-MixinTargets.ps1` | PASS, 267 target classes/method names | All configured target classes and declared injection method names resolve in the fixture. This does not certify full descriptor matching for every mixin or runtime weaving. |

## Files and artifact

Production Java, Gradle dependency declarations, `dependency-hashes.properties`, mixin configuration and third-party JARs were not changed. The PE JAR was used only from the isolated `candidate-jars` fixture and is not tracked or embedded.

Files changed for this cycle:

- `tools/Verify-ProjectExplosiveCompatibility.ps1`
- `tools/Verify-ProjectExplosiveInterception.ps1`
- `docs/cmi-0.2.0/CYCLE-07A-PROJECT-EXPLOSIVE-COMPATIBILITY.md`

Built CMI artifact: `build/libs/create-military-integration-0.1.0-dev.jar` — **581,530 bytes**, SHA-256 `76D7B024AB1F161D30C2E0A088FF977166080B162B6755AD4047D90DAE41705E`.

## Limits and handoff

No Minecraft client/server was started. No runtime assertion is made about PE loading, optional Mixin application, radar tracks in a live world, event order, native impact, FTB territory callbacks, or entity/block effects. The 267-entry general mixin verifier checks class and declared method-name availability, not complete runtime weaving; exact PE bridge descriptors are separately checked by the 66-check verifier.

The cycle's compatibility audit is complete. Direct/custom impact effects, secondary entities, deferred effects, runtime protection coverage, and the exact behavior of all PE explosion routes remain for **07.B** and runtime QA in Cycle 10. No PE damage profile, target family, generic neutralization permission, dependency, or gameplay behavior was expanded in 07.A.
