# CMI 0.2.0 — Cycle 06.C.1: Native Explosion Protection

## Scope and result

This change adds a separate, restrictive `ExplosionEvent.Detonate` handler for the one native source whose event identity and direct explosion calls are established by the pinned artifacts: Better Missiles `HunterSpearMissileEntity`, registry ID `more_missiles:hunter_spear_missile`.

The handler is separate from `CreateMilitaryIntegration.explosion()`, which remains the managed-shot path and retains its existing neutralization behavior. The new handler does not add or restore affected blocks, create a war exception, call `discard()` or `neutralize()`, or alter projectile physics, guidance, power, or profiles. No mixin or global `Level` mutation hook was added.

## Artifact and bytecode evidence

| Artifact/source | Static evidence | 06.C.1 disposition |
| --- | --- | --- |
| `more_missiles-1.1.0-NEOFORGE.jar` — SHA-256 `F4D8F60C09F7F51910F024B33A25A71BBAA35B3EDBCCF5D4B81E45C7A987FE9` | `HunterSpearMissileEntity` is an `AbstractArrow`; its `explode()` method calls `Level.explode(this, …, 4.0F, TNT)` and `Level.explode(this, …, 9.0F, NONE)`. The stable type ID is `more_missiles:hunter_spear_missile`. | Included by exact registry ID. Both direct-source events are eligible for the new restrictions. |
| `wariumce-1.0.4.jar` — SHA-256 `AA0DD2FA8B5C8C2B4FFF40B4FE2189D94BC9D07240F43A5E6AF95D109B39E27E` | The entity scan found no direct `Level.explode` call. `SpaceThermalRadEntityEntity` calls `SpaceThermalExplosionProcedure`; that procedure passes `null` as the `Level.explode` source. The parameter entity is used for ray/clip calculations. | Not classifiable from `ExplosionEvent` source. Not included by entity name or package. |
| Warium explosive block callbacks | `cluster_of_bombs`, `gas_bomb`, `redstone_tnt`, and `small_bomb` invoke procedures from `Block.wasExploded(Level, BlockPos, Explosion)`; those procedures have no entity source. Their `Level.explode` calls pass `null`. | Not classifiable by a source-scoped event handler. Direct/delayed world effects remain for 06.C.2. |
| Warium projectile IDs already in CMI’s projectile allowlist | Projectile recognition does not establish the source of the procedures’ explosions. | Not treated as explosion-source evidence; IDs such as `wariumce:ir_missile` are not added to this handler. |
| `destroyed_concrete` | Its callback invokes a secondary block-response procedure, not another `Level.explode` source. | Direct world changes remain outside 06.C.1. |

The source list is deliberately limited to the Hunter Spear ID. Other Minecraft, Warium, or modded explosions are unaffected by this handler.

## Event order and production behavior

`NativeExplosionProtection` is registered on NeoForge’s `ExplosionEvent.Detonate` at `LOWEST`. In the pinned Architectury artifact, `EventHandlerImplCommon.eventExplosionEvent(ExplosionEvent.Detonate)` is a `HIGH` listener that dispatches the Architectury explosion event used by FTB Chunks. The CMI handler therefore runs after that bridge and can only remove additional effects from the event’s existing lists. It never repopulates the block list filtered by FTB Chunks.

For recognized Hunter Spear events:

- **Blocks:** FTB claims and indeterminate/unloaded territory states are protected without a reciprocal-war exception. MineColonies protection is checked independently. Only the event’s surviving affected-block list is examined. Chunk lookups are cached for this event; unloaded chunks are not loaded.
- **Entities with confirmed authorship:** the handler accepts only complete CMI launch attribution or a confirmed native `Projectile` owner. If CMI attribution fields exist but are incomplete or malformed, they are not replaced with a native owner fallback. Current CMI identity and `canEngage` are re-evaluated for each non-projectile target; unresolved or unauthorized targets are removed from this explosion’s affected-entity list.
- **Entities with unknown/contradictory authorship:** players are protected from this unknown attack. Non-player targets are protected in claimed or indeterminate FTB territory and MineColonies areas; ordinary effects on unclaimed, otherwise unprotected targets remain native.
- **Projectiles and the source:** retained in the event list. This handler does not implement interception or neutralization.
- **Fail-closed limits:** at most 12,000 affected blocks, 256 distinct territory chunks, and 256 affected entities are evaluated. Exceeding the block/chunk budget clears this source’s remaining block effects; exceeding the entity budget removes non-source, non-projectile entities from this event’s effect list. The entity itself is never discarded from the world.

These rules only restrict a recognized explosion’s existing effects. They do not authorize structural damage during war and do not change FTB Chunks settings.

## Files changed

- `CreateMilitaryIntegration.java` — registers the independent low-priority native explosion listener.
- `diplomacy/NativeExplosionProtection.java` — exact source classification, attribution selection, event-scoped budgets, and restrictive block/entity filtering.
- `diplomacy/FtbTerritoryAdapter.java` — shared conservative policy for native-explosion territory and MineColonies status.
- `test/diplomacy/WariumStructuralProtectionRegression.java` — extends the existing suite; no new suite was added.

The legacy managed explosion handler, `FtbTerritoryExplosionContext`, mixins, neutralization policy, diplomatically approved war policy, and dependency declarations were not changed.

## Regression and validation

- Existing 32 regression suites remain registered. The existing `wariumStructuralProtectionRegression` now passes **63 deterministic assertions**, including exact/unknown source IDs, valid versus malformed attribution, claimed/unclaimed/indeterminate territory, MineColonies protection, player restrictions, unauthorized/authorized targets, and preservation of source/projectile entities.
- `verifyDependencies --offline`: PASS.
- `clean build --offline`: PASS; includes the complete `check` task and all 32 suites.
- `check --offline` standalone: PASS; all 32 regression suites completed.
- `git diff --check`: PASS.
- Mixin descriptor check: not applicable; no mixins changed.
- Minecraft/runtime validation: not performed, as required. The event ordering and source calls were inspected statically in the pinned JARs; this does not prove behavior in a live game.

## Coverage still pending for 06.C.2

Explosion events with a null source cannot be safely mapped back to their originating Warium entity or block callback through this event contract. Warium’s identified explosive block procedures and the Space Thermal procedure therefore remain uncovered here. Direct/delayed block changes and secondary world mutations are also outside this listener. They require the separate 06.C.2 analysis and must not be reported as protected by this change.

## Build artifact

- File: `build/libs/create-military-integration-0.1.0-dev.jar`
- Size: 507,775 bytes.
- SHA-256: `27A410A391ED399B0B098DAE7DAF7A0366EC31CB4951ACC72A9EEAC47099B59E`
