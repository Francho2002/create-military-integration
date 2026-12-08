# CMI 0.2.0 — Cycle 04.A.1: Component Ownership Lifecycle

## Scope and baseline

- Branch: `develop/cmi-0.2.0`
- Baseline: `ccf47c07abb898f14345e3475464591102a7e795`
- Java: 21.0.11
- Minecraft / NeoForge: 1.21.1 / 21.1.265
- Dependencies and hashes: unchanged from Cycle 04.A; `verifyDependencies --offline` passed.
- No Minecraft instance, server, client, world, or Prism profile was started or modified.

This change repairs component ownership lifecycle before any native configuration UI is added. It does not alter Sable Cleanup ownership, diplomacy, territorial policy, combat, ballistics, or physics.

## Root cause

`CmiData.claims` was keyed only by `BlockPos.asLong()`. `CombatServices.actor(ServerLevel, BlockPos)` read that entry before resolving the current `BlockEntity`, so a stale position record could identify a removed component, override a replacement's current native owner, and prevent authenticated placement capture. `capturePlacedLandComponent` also rejected a position whenever any such record existed. The write path recorded both the coordinate and component NBT, but only the component-bound copy can follow the component through normal save/load and replacement procedures.

The configuration service checked for stale data when authorizing a mutation, but its returned `Authorization` could still be reused after ownership changed. The setting writers did not re-resolve the player, reference, component instance, and owner immediately before writing.

## Effective ownership authority

`LandComponentOwnership` is now the shared production resolver for world BlockEntities, used by both `CombatServices.actor(level, pos)` and `NativeConfigurationService`:

1. Sable sublevels continue to resolve only through Sable Cleanup. CMI block metadata and historical coordinate records cannot replace that authority.
2. A world `BallisticComputerBlockEntity` uses its native owner and IFF. If its native owner is absent, CMI metadata cannot fill that gap. A contradictory or malformed `cmiOwner` tag fails closed.
3. Other supported land components use a valid `cmiOwner` attached to the currently resolved, non-removed BlockEntity. An absent, malformed, or unavailable component resolves as unknown.
4. Coordinate-keyed entries under the original SavedData NBT key `claims` are loaded and serialized as `legacyClaims` for preservation only. They are no longer read by combat, configuration authorization, placement capture, or `/cmi claim`.

No world-wide migration, record deletion, second owner database, chunk scan, or forced chunk load was added. A stale coordinate entry becomes inactive immediately because it no longer participates in resolution. A later authenticated placement may establish the new component owner without modifying that preserved history. Current component metadata that contradicts a native owner remains blocked.

## Placement, replacement, and freshness

The placement listener captures the exact placed block and BlockEntity, then enqueues one `TickTask` for the next server tick. The deferred task checks the final cancellation state after placement listeners have run. The service then rechecks server thread, authenticated placer, loaded chunk, exact live BlockEntity instance, placed block type, non-Sable location, supported component type, absence of an existing current owner, and absence of an owner tag before writing `cmiOwner` to the BlockEntity.

This is a one-shot event finalization task, not a repeating tick handler. A canceled placement or intervening replacement cannot write a SavedData claim or owner tag. Verified capture no longer consults or writes coordinate-keyed claims. The transitional `/cmi claim` command likewise writes only the current component's NBT, ignores historical coordinate entries, and cannot override components with a native owner source.

Destruction, explosion, or replacement needs no destructive SavedData cleanup: once the old BlockEntity is absent, it has no active identity; its historical position record remains inert. A later real placement can bind the new owner to its own BlockEntity. Chunk unload does not delete ownership; unloaded components resolve unknown until the current component is available again. Resolution checks `hasChunkAt` before looking up a world BlockEntity and does not load chunks.

Configuration write operations now re-resolve, immediately before mutation, the authenticated online player, server thread, reference/dimension, exact original component instance/type, current ownership, and reach. Replaced components, ownership changes, disconnected players, or unavailable APIs cause the write to fail. No persistent authorization token was introduced.

## Lifecycle coverage and limits

| Scenario | Deterministic evidence | Runtime status |
|---|---|---|
| Initial authenticated placement | Production placement gate and NBT writer bind the placer to the current component. | Not tested in Minecraft. |
| Canceled placement | Production writer rejects an uncommitted event and leaves its component tag unchanged; event handler defers to the next tick and rechecks cancellation. | Event-bus cancellation ordering not runtime-tested. |
| Destruction and replacement by another owner | Missing component resolves unknown; a later authenticated placement writes the new owner despite the preserved coordinate record. | Not tested in Minecraft. |
| Historical claim with no current BlockEntity | Current-component resolver returns unknown; serialized legacy record remains present. | Not tested against a world save. |
| Historical claim conflicting with current component | Current component tag/native source determines identity; coordinate record is inert. Contradictory current native/tag values are rejected. | Not tested in Minecraft. |
| Native owner differs from old coordinate entry | Native owner remains effective when current component metadata is absent; contradictory component metadata fails closed. | Not tested in Minecraft. |
| Chunk unload/reload | No-component state is unknown; the same persisted component tag resolves when present again. No invalidation occurs on unload. | Actual chunk unload/reload not tested. |
| Radar Spear loaded/empty transition | Existing Warium bytecode verifier confirms spawn → `saveWithFullMetadata` → block replacement → `loadWithComponents`; deterministic tag-copy fixture preserves owner/profile and unrelated data. If metadata transfer fails, identity is unknown. | Warium transition and swallowed-error path remain runtime-pending. |
| Create movement/assembly | Ownership is attached to current BlockEntity metadata; if a move cannot provide the same metadata, resolution remains unknown rather than following coordinates. | Create movement/assembly transfer is not proven by this cycle. |
| Stale authorization object | Production write path calls fresh authorization; deterministic predicate rejects changed owner, player, component, or failed authorization. | Concurrent in-game mutation not runtime-tested. |
| Sable Cleanup exclusivity | Sable branch remains Cleanup-backed; tests cover current owner and rejection of legacy authority. | No Sable world was loaded. |
| Combat/configuration identity agreement | Both production paths share `LandComponentOwnership`; regression checks matching output and fail-closed cases. | No in-game component was exercised. |

The Create and Warium procedures remain external lifecycle sources. CMI does not add transfer hooks or infer continuity from a reused position. The Radar Spear bytecode check is static evidence only; the fixture test does not prove the third-party transition executes successfully. Any missing or ambiguous component identity remains blocked.

## Regression suite

All 25 baseline suites remain registered. With `nativeConfigurationRegression`, the build executes 26 suites. The new suite passed 53 deterministic assertions, covering the 12 requested lifecycle cases plus shared authorization and preservation invariants. `sableOwnershipAdapterRegression` was updated to assert that historical coordinate records remain saved but cannot become active ownership.

The deterministic checks exercise production ownership resolution, configuration-consistency checks, placement capture gates/writers, the fresh-authorization predicate, and CmiData serialization. They do not represent in-game validation of NeoForge event dispatch, loaded chunks, Create contraptions, Warium block replacement, or Sable Cleanup runtime behavior.

## Validation

| Check | Result | Evidence |
|---|---|---|
| `verifyDependencies --offline` | PASS | Pinned external dependency hashes verified with the supplied candidate and modpack directories. |
| `clean build --offline` | PASS | Java 21 compilation and all 26 regression suites completed. |
| `check --offline` | PASS | 26 suites executed; `NativeConfigurationRegression` passed 53 assertions. |
| `git diff --check` | PASS | No whitespace errors in the publishable diff. |
| Runtime/game/world tests | NOT TESTED | Explicitly prohibited by this cycle. |

## Changed files

- `src/main/java/local/cmi/core/LandComponentOwnership.java` — shared live component resolver.
- `src/main/java/local/cmi/core/CombatServices.java` — no coordinate lookup; loaded world component required.
- `src/main/java/local/cmi/core/CmiData.java` — original NBT key retained; coordinate claims exposed as history only.
- `src/main/java/local/cmi/core/NativeConfigurationService.java` — current component authority, committed placement capture, and immediate write revalidation.
- `src/main/java/local/cmi/CreateMilitaryIntegration.java` — deferred cancellation-aware placement capture and component-only `/cmi claim` writes.
- `src/test/java/local/cmi/core/NativeConfigurationRegression.java` — lifecycle and freshness cases.
- `src/test/java/local/cmi/core/SableOwnershipAdapterRegression.java` — historical claims remain inert.
- `docs/cmi-0.2.0/CYCLE-04A-NATIVE-CONFIGURATION-FOUNDATION.md` — suite/assertion count correction.
- `docs/cmi-0.2.0/CYCLE-04A.1-COMPONENT-OWNERSHIP-LIFECYCLE.md` — this report.

## Artifact

- JAR: `build/libs/create-military-integration-0.1.0-dev.jar`
- Size: **457,275 bytes**
- SHA-256: `1997775836816BFF170734FFB2FA168DCF3FADFC84B8C337B5BF5E2244964CBB`

Runtime validation remains pending. This report certifies deterministic build/regression checks only; it does not claim functional validation inside Minecraft.
