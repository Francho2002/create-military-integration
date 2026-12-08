# CMI 0.2.0 — Cycle 03.C: Safety & Performance

## Scope and baseline

- Branch: `develop/cmi-0.2.0`
- Baseline: `055749aa7b7bf10cc552d06b58b82bed1c8ca10d`
- Java: 21.0.11
- Minecraft runtime: not started
- Dependencies and original mod JARs: unchanged

This cycle tightens temporary authorization handling, bounds corridor traversal, reduces repeated territorial reads within one decision, and routes WARNING notices through the operational classifier already used by targeting consumers. It does not change diplomacy, territorial policy, damage rules, projectile lists, neutralization permissions, or ballistic physics.

## Changes

- `FireAuthorization.permits` now rejects a null firing component even when the thread-local is empty. `run` treats a null component or callback as a no-op and retains nested-scope restoration in `finally`.
- `SafetyQueryBudget` adds per-invocation 12,000-unit fail-closed bounds. In `TrajectorySafety.clear`, geometry cells/world chunks, entity traversal, and sublevel candidates each have separate 12,000-unit ceilings; this preserves the existing geometry ceiling while bounding the other traversals. `SableFirstHit.evaluate` applies separate 12,000-unit ceilings to plot geometry, entity traversal, and candidate/chunk scans. `SableFirstHit.mainWorldCorridorClear` retains a 12,000-cell geometry ceiling.
- `ScopedSafetyQueries` memoizes only identical block-protection reads and FTB claim reads keyed by `ChunkPos`, and exists only for the current call. Exceptions and invalid input return the restrictive result. No authorization or query result survives into a later call.
- `FtbTerritoryAdapter.resolvePair` creates actor-specific views of one physical claim using a single `ClaimedChunkManager.getChunk` call. `CombatServices.operationalDecision` reuses that result for both actors and FTB's policy decision. Position, world-border, loaded-chunk, dimension, record, and server-thread checks remain fail-closed.
- Operational WARNING notices now run after a fresh `OperationalCore` decision in the existing `CombatServices.operationalDecision` route. They use the existing per-dimension/territory/intruder limiter (60 seconds, capped at 1,024 keys). This is event-driven by existing targeting/combat queries, not a movement monitor.
- `TrajectorySafety` now validates its path before world access: authenticated owner, 2–6,001 finite in-world points, finite blast radius from 0 through 64, and server-thread execution.
- `SableFirstHit` checks server-thread execution and uses the same per-operation query budget. Its strict territory gate still requires the queried physical chunk to be unclaimed and independently unprotected.

## Deterministic measurements

`FtbTerritoryRegression` counts calls through an API proxy:

| Same-position operational lookup shape | `getChunk` calls |
| --- | ---: |
| Previous separate observer, target, and protection lookups | 3 |
| Pair lookup plus protection evaluation on the resolved view | 1 |

That is two fewer FTB Chunks manager reads (66.7%) for this specific same-position decision path. This is a deterministic call-count measurement, not a TPS or runtime-performance claim. The regression also proves that the next operation reads an updated claim rather than reusing an earlier snapshot.

`SafetyPerformanceRegression` verifies one backing read for repeated identical scoped reads, a fresh read in a new operation, and the 12,000-unit budget boundary. It exercises production policy functions for current-target, diplomacy, policy, territory, transit, and protection decisions. It does not model Minecraft world execution.

## WARNING coverage

The existing warning path in `FtbTerritoryAdapter.classifyOperational` remains available. Existing live targeting/combat consumers that call `CombatServices.operationalDecision` now also issue the rate-limited WARNING notice when the freshly evaluated state is `HOSTILE_INTRUDER` and the current policy is `WARNING`. Relevant routes include Better Targeting selection/final checks, `canEngage`, and `canEngageForTransit`.

There is still no global movement monitor. Merely crossing a territory without a consumer requesting an operational decision does not produce a notice. Direct integrations in other mods that do not call these CMI routes remain outside this cycle. No GUI or new alert system was added.

## Conservative policy conflicts retained for SOL

Two existing corridor policies remain stricter than the territorial war policy. They are deliberately unchanged because relaxing them would alter an approved protection rule:

1. `TrajectorySafety.clear` applies general territorial protection along the entire physical corridor. Own, allied, and neutral claims may therefore block traversal, including a defensive launch path through the defender's own base. Transit approval is not converted into impact, structural-damage, or neutralization permission.
2. `SableFirstHit.territoryClear` requires each checked physical chunk to be unclaimed. As a result, Radar Spear structural/area-hit paths using `SableFirstHit` remain blocked in all claimed territory, including an enemy claim during reciprocal war. The localized FTB standard-explosion exception does not change this custom first-hit gate.

These are known conservative conflicts requiring SOL's policy decision and later route-specific work. No claimed-territory protection was removed in this cycle.

## Protections preserved

FTB Chunks and Teams, MineColonies, native IFF claim evidence, Sable ownership confirmation, PvP permissions, third-party and unknown-owner protections, bilateral-war checks, `NeutralizationPolicy`, Project: Explosive one-use permits, geometric collision checks, and fire-context scope boundaries remain in force. No entity whitelist, destructive profile, dependency, or original JAR changed.

The entity and geometry budgets cap CMI's traversal after the provider returns its candidate collection. They do not constrain internal allocation performed by Minecraft or Sable while producing that collection; the queries remain limited to the existing corridor/region bounds and never force-load chunks.

## Regression results

All 24 pre-existing regression entry points and the new `safetyPerformanceRegression` passed under `check --offline` (25 suites total). The new suite passed 42 deterministic assertions; `ftbTerritoryRegression` passed 75, including the query-count comparison. The previous Better Targeting suite also passed (86 assertions), preserving the native IFF and no-global-IFF-mixin checks. Full per-suite output was produced by the Gradle `clean build` and `check` runs.

The suites cover the prior diplomacy, ownership, authorization, interception, projectile-attribution, MineColonies, FTB territory, IFF, and policy regressions as well as the new scope, input, budget, revocation, and WARNING gates. No regression is represented as a live Minecraft test.

## Validation and artifact

Executed with Java 21 and the pinned KxCraft 1.0.24 dependency directories:

- `verifyDependencies --offline` — PASS
- `clean build --offline` — PASS; all 25 regression entry points passed
- `check --offline` — PASS; all 25 regression entry points passed
- `git diff --check` — PASS

Runtime behavior, mixin application inside Minecraft, actual warning delivery, live TPS/MSPT, and multiplayer synchronization were not tested. The required build artifact size and SHA-256 are recorded at commit time after final packaging.

Built JAR: `build/libs/create-military-integration-0.1.0-dev.jar`

Size: 431,009 bytes

SHA-256: `70CBFD52EF8A58769152243C824F655CDDEBB888E4B3C678122AA32B05ED6052`

## Files changed

- `build.gradle`
- `src/main/java/local/cmi/core/CombatServices.java`
- `src/main/java/local/cmi/core/SableFirstHit.java`
- `src/main/java/local/cmi/core/SafetyQueryBudget.java`
- `src/main/java/local/cmi/core/ScopedSafetyQueries.java`
- `src/main/java/local/cmi/core/TrajectorySafety.java`
- `src/main/java/local/cmi/diplomacy/FtbTerritoryAdapter.java`
- `src/main/java/local/cmi/mixin/safety/FireAuthorization.java`
- `src/test/java/local/cmi/core/SafetyPerformanceRegression.java`
- `src/test/java/local/cmi/diplomacy/FtbTerritoryRegression.java`
- `docs/cmi-0.2.0/CYCLE-03C-SAFETY-PERFORMANCE.md`
