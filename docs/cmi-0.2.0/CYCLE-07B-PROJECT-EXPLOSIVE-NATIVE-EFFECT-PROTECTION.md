# CMI 0.2.0 — Cycle 07.B: Project: Explosive Native Effect Protection

## Decision

The cycle adds localized, optional protection to the Project: Explosive routes whose callsites were confirmed in the pinned JAR. It does **not** establish complete protection of every native PE effect. The development result is **NO-GO for declaring all PE effects protected**: inherited arrow damage for `fire_trail` and `nuclear_bomb`, and the pre-spawn `FallingBlockEntity` impulse associated with `multi_block`, remain without an adequately scoped local guard. Do not close PE effect coverage based on this cycle alone.

No Minecraft runtime was started. Mixin application, event ordering in a loaded game, and the remaining inherited/secondary routes require QA or a separately authorized follow-up. This does not start 07.C.

## Artifact and dependency boundary

| Item | SHA-256 | Use |
|---|---|---|
| `projectexplosive-0.7.2-beta.jar` | `3CBF5A76D8B6123A489DF54F0165C31DF6C5F6993DD07E9506232FCB3F3CEBB2` | Optional, isolated verification fixture only |
| Built CMI JAR, `create-military-integration-0.1.0-dev.jar` | `8C5D5D5AF13543150730B0D8F37E355044E300ED7BC19FFD8B7599B1F582AC8F` | 599,747 bytes |

The 13 production dependency versions and hashes are unchanged. PE was not added to `build.gradle`, `dependency-hashes.properties`, or the packaged JAR. The JAR contains no PE classes or nested third-party JARs. Experimental Mk 82/Mk 84 interception remains opt-in and defaults off.

## Changes

- Extended `NativeExplosionProtection`'s exact source-ID set for PE `small_bomb`, `big_bomb`, `icbm`, and `icbm_booster`. Its existing `ExplosionEvent.Detonate` listener remains at `LOWEST`, after the earlier FTB Chunks filter. It only removes affected entries when CMI's existing policy says to restrict them; it never restores entries removed by another handler. Null or unknown sources are not classified as PE.
- Added result-preserving and bounded entity-effect scopes to `WariumWorldMutationProtection`. The existing 256-target budget, current territory checks, MineColonies protection, Sable-coordinate rejection, and fail-closed handling are reused. Scope cleanup runs in `finally`; nested scopes do not grant a persistent permission.
- Added optional `@Pseudo` string-target mixins for exact PE mutation/effect callsites. No global hooks for `Level`, `Entity.hurt`, `addEffect`, or `setHealth` were introduced. Unknown identities cannot create an exception. Secondary entities do not inherit author identity automatically.
- Added `ProjectExplosiveEffectProtectionRegression` and registered it in `check` without removing any prior suite.

## Coverage matrix

The matrix is limited to bytecode-confirmed operations in PE 0.7.2-beta. “Protected” means a localized CMI decision is present at the listed operation; it is not a runtime-weaving claim.

| Family | Audited operation | Cycle 07.B result | Remaining limit |
|---|---|---|---|
| Small bomb / Mk 82 | Exact `ServerLevel.setBlockAndUpdate`, `setBlock`, `removeBlock`, `LivingEntity.hurt`, and `LivingEntity.setDeltaMovement` callsites; shared PE helper operations | Direct mutations are gated at the callsite. Entity effects are gated while reached under the source entity's wrapped tick context. The native explosion event path is also filtered when an exact recognized source reaches it. | The native custom detonation path is not assumed to be covered solely by `ExplosionEvent`; runtime event behavior remains unverified. |
| Big bomb / Mk 84 | Exact direct block, damage, and living-target impulse callsites; shared helper operations | Direct mutations are gated at the callsite. Entity effects are gated under the wrapped tick context; exact source ID is eligible for the existing native explosion event filter. | Same custom-detonation/runtime limit as Mk 82. |
| Fire bomb | Exact `LivingEntity.hurt` and `igniteForSeconds` callsites | These entity effects are gated when reached under the source entity's wrapped tick context. | Any created secondary entity is checked on its own route and receives no copied owner or authority. Callers outside that scope are not claimed protected. |
| Nuclear bomb | Exact `onHit(HitResult)` `ServerLevel.setBlock` callsite | Direct block write is protected at the local callsite. | Inherited `AbstractArrow` entity-hit damage has no PE-owned local damage callsite in the inspected class; pending. No global arrow hook was added. |
| ICBM | Exact native `Level.explode` source ID and shared PE block/effect helpers | Restricted by the existing event filter when the explosion enters that event, plus the shared helper guards. | Child-bomb ownership is not copied. Event ordering and every child effect need runtime validation. |
| ICBM booster | Exact native `Level.explode` source ID | Restricted by the existing event filter when the event is emitted. Missing authorship remains conservative in protected areas. | No authority is inferred from an associated ICBM; runtime event behavior remains unverified. |
| Smoke trail | Exact `ServerLevel.setBlock`, `removeBlock`, `LevelChunk.setBlockState`, `LivingEntity.hurt`, and `Player.addEffect` callsites | Block writes are guarded at the callsites. Entity effects are guarded when reached during the smoke entity's wrapped tick. | The route is not treated as purely visual. `allowEntityEffect` intentionally leaves unscoped calls native; any caller outside the wrapped tick has not been proven protected and remains pending. |
| Fire trail | No PE-owned direct entity-damage callsite identified; extends `AbstractArrow` | No new integration claimed. | Inherited arrow collision damage remains pending; no global arrow hook was added. |
| Multi-block | Exact direct `LivingEntity.hurt` callsite | The damage callsite is gated under the auxiliary entity's wrapped tick context. It remains excluded from CMI automatic acquisition and neutralization. | A secondary `FallingBlockEntity.setDeltaMovement(DDD)` occurs before that entity is established in the world. The existing live-target authorization contract cannot safely guard it; pending localized resolution. |
| Shared PE effect helper | Exact `ServerLevel`/`LevelChunk` block writes, `Entity.hurt`, secondary `LivingEntity.hurt`, `Entity.setDeltaMovement(Vec3)`, and `Entity.onExplosionHit(Entity)` | Protected at the identified callsites with operation-scoped checks and bounded entity-effect work. | PE classes/callers outside these exact descriptors are not covered by inference. |
| Unknown/null explosion source | No exact PE source identity | Not processed by this PE-specific source classifier. Existing independent protections remain in force. | Do not classify all source-less explosions as PE. |

Across these routes, identity confirmation remains separate from family recognition and effect provenance. A missing or contradictory author never grants a territorial exception. Ordinary unprotected territory continues through existing policy; claimed, unknown, MineColonies, or indeterminate positions retain the restrictive outcome. No new war exception, neutralization, acquisition, or destructive profile was added.

## Exact integration evidence

- `Verify-MixinTargets.ps1` passed for 286 target classes and declared injection method names. Its output explicitly does not certify runtime weaving or full descriptors.
- The exact-selector descriptor audit against the supplied PE JAR passed 42 selector descriptors with zero failures. The additional direct-effect wrappers reuse those already checked target method selectors. The newly guarded invocation references were also inspected with `javap -p -c` against the exact PE JAR: `LivingEntity.setDeltaMovement(Vec3)`, `LivingEntity.igniteForSeconds(float)`, `Player.addEffect(MobEffectInstance)`, `Entity.setDeltaMovement(Vec3)`, and `Entity.onExplosionHit(Entity)` appear at the targeted methods. `FallingBlockEntity.setDeltaMovement(double,double,double)` is recorded above as a remaining route.
- `cmi.mixins.json` parses as JSON. The PE mixins use optional string targets and do not import PE classes.
- The exact optional JAR hash was recomputed in the fixture before verification. The compatibility verifier also confirms no PE classes are packaged and no required PE dependency/hash pin was introduced.

Static descriptor checks do not prove Mixin application. Presence/absence startup behavior, actual event ordering, and effect behavior must be tested by QA with PE both loaded and absent.

## Regressions and validation

`check` passed all **33 suites** (the prior 32 plus the new suite). The new suite passed **61 deterministic assertions** covering exact explosion source recognition, unknown/null source rejection, mutation and entity-effect decisions, fail-closed budget behavior, exception cleanup, and the unchanged neutralization policy. These deterministic checks exercise production policy methods; they are not Minecraft simulations.

| Validation | Result | Scope |
|---|---|---|
| `verifyDependencies clean build check --offline` | PASS | Java 21; pinned fixture verification, clean compile/package, and all 33 regression suites |
| `git diff --check` | PASS | Whitespace/error check; rerun after report creation before commit |
| `Verify-MixinTargets.ps1` | PASS | 286 target classes and declared injection method names; static only |
| `Verify-ProjectExplosiveCompatibility.ps1` | PASS, 55 checks | Optional PE compatibility and unchanged interception constraints |
| `Verify-ProjectExplosiveInterception.ps1` | PASS, 66 checks | Exact pinned dependencies and the pre-existing narrow CIWS contract; static only |
| PE selector descriptor audit | PASS, 42 selectors | Exact optional JAR with `javap`; runtime weaving not tested |
| `cmi.mixins.json` parse | PASS | JSON syntax |
| Minecraft runtime / visual QA | NOT RUN | Explicitly outside this cycle's authorization |

## Files changed

- `build.gradle`
- `src/main/java/local/cmi/diplomacy/NativeExplosionProtection.java`
- `src/main/java/local/cmi/diplomacy/WariumWorldMutationProtection.java`
- `src/main/resources/cmi.mixins.json`
- New localized PE mixins: `ProjectExplosiveEffectScopeMixin`, `ProjectExplosiveBombBlockMutationMixin`, `ProjectExplosiveSmallBombRemovalMixin`, `ProjectExplosiveNuclearBlockMutationMixin`, `ProjectExplosiveSmokeBlockMutationMixin`, `ProjectExplosiveSmallBombEffectMixin`, `ProjectExplosiveBigBombEffectMixin`, `ProjectExplosiveFireBombEffectMixin`, `ProjectExplosiveSmokeEntityEffectMixin`, `ProjectExplosiveMultiBlockEffectMixin`, and `ProjectExplosiveSharedEffectsMixin` under `src/main/java/local/cmi/mixin/safety/`.
- `src/test/java/local/cmi/diplomacy/ProjectExplosiveEffectProtectionRegression.java`
- This report.

The pre-existing untracked `logs/` directory was preserved and excluded from the cycle changes.

## Outstanding items

1. Keep PE effect coverage **NO-GO for complete closure** until inherited `AbstractArrow` hit effects for `fire_trail` and `nuclear_bomb` are either covered by a safe, localized contract or documented as outside CMI control, and the `multi_block` pre-spawn debris impulse is resolved or justified as non-protectable without changing native behavior.
2. Run QA with PE present and absent to confirm optional mixin application, event order, direct effect behavior, and restoration of native behavior when CMI has no applicable restriction.
3. No 07.C or later cycle work was started.
