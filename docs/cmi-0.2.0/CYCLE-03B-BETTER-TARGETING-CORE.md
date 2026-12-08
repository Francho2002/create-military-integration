# CMI 0.2.0 — Cycle 03.B: Better Targeting Core

## Baseline and scope

Implemented on `develop/cmi-0.2.0` from approved baseline `9373fd6c39707f8d96cb525be4baf80b23155c9d`.
This change integrates CMI's current operational decision with Better Targeting 1.0.0.1 contacts. It does not modify Better Targeting, Create Radars, dependencies, ballistics, detection, diplomacy, territorial policy, or neutralization policy.

Pinned Better Targeting artifact:

- File: `create-better-targeting-1.0.0.1.jar`
- SHA-256: `D31DCB676ADE66D47F8165001DE339DF195C9BB5B8E8A31877A246A91F70EF55`

## Verified Better Targeting bytecode

The exact JAR above was inspected with `javap -p -s` and `javap -p -c` before adding injections. The following signatures were observed:

- `ComputerFireControl.resolveTarget(WeaponFiringControl, FireControlAccess, State, BallisticComputerBlockEntity, ServerLevel, SubLevelAccess, long, String, String): ComputerFireControl.Target`
- Descriptor: `(Lcom/happysg/radar/block/behavior/networks/WeaponFiringControl;Lcom/mrvew/firecontrol/control/FireControlAccess;Lcom/mrvew/firecontrol/control/ComputerFireControl$State;Lcom/mrvew/firecontrol/block/BallisticComputerBlockEntity;Lnet/minecraft/server/level/ServerLevel;Ldev/ryanhcode/sable/companion/SubLevelAccess;JLjava/lang/String;Ljava/lang/String;)Lcom/mrvew/firecontrol/control/ComputerFireControl$Target;`
- `BallisticComputerBlockEntity.allContacts(): List<Contact>` occurs exactly three times in `resolveTarget`, at bytecode offsets 18, 303, and 574 (gunner lookup, designated-contact lookup, and automatic selection).
- Extended `AutoTargeting.pick(List<Contact>, int, Role, Vec3, double, double, Memory, Map<String, Long>, long, Distribution, Map<String, Integer>, Predicate<Contact>): Contact` is the selector used by `resolveTarget`.
- `AutoTargeting.engageable(Contact, int)` checks `Contact.kind().bit` and `Contact.side()` before the additional predicate; `UNKNOWN_HOSTILE` can admit an unknown non-missile contact before that predicate.
- `Contact` is the record `(Kind kind, String key, UUID id, String label, Iff.Side side, Vec3 pos, boolean airborne)`.
- `ComputerFireControl.Target.key(): String` is the selected-target identity consumed by the existing accessor mixin.

Both CMI mixins name the pinned `resolveTarget` descriptor. `BetterTargetingSelectionMixin` targets `allContacts()` with `require=3` and `expect=3`. The bytecode inspection verifies target descriptors and call counts; it does **not** verify that NeoForge applies the mixins at runtime.

## Contact identity and selection

`BetterTargetingContactAdapter` accepts only canonical UUID identities whose kind and key prefix agree:

| Better Targeting kind | Required key | CMI target | Handling |
|---|---|---|---|
| `SHIP` | `ship:<uuid>` | Sable sublevel | Resolve in the computer's current server dimension; require a live non-missile sublevel |
| `MISSILE` | `missile:<uuid>` | Sable sublevel | Resolve in the current dimension and verify the Sable missile classification; never reclassify it as a vanilla entity projectile |
| `PLAYER`, `FLYER`, `MOB` | `ent:<uuid>` | Minecraft entity | Resolve the same UUID in the current `ServerLevel`; verify the entity category and liveness |
| `BASE`, `GUN` | No supported dynamic key | None | Excluded because this integration has no CMI structural-damage authorization for static contacts |

Names and coordinates are not used to identify targets. Contact coordinates must be finite, but live authorization uses the target's current position. Entities must resolve in the same `ServerLevel`; Sable contacts must resolve through that level's Sable container. Key/UUID mismatches, noncanonical UUID strings, unsupported keys, stale entities, and type mismatches fail closed.

At all three native `allContacts()` read points, CMI creates a one-operation list of eligible contacts. It keeps list order, kind, key, UUID, label, position, airborne state, and all other fields. It removes contacts without current `combatAuthorized` evidence and static/unknown identities. Only after current CMI authorization may a non-friendly contact be projected to `Iff.Side.ENEMY`, allowing a valid `HOSTILE_INTRUDER` under `DEFENSIVE` to pass Better Targeting's earlier `engageable` gate. This side is a selector projection only; it is not a diplomatic relation, structural permission, or neutralization permission.

The original extended `AutoTargeting.pick` call, flags, role, ranges, memory, unreachable map, tick, distribution, assignment map, and custom no-fire-zone predicate remain unchanged. Its priorities, geometric checks, and assignment behavior stay authoritative. CMI does not replace or duplicate the selector.

`Contact.side()` is treated as a scan snapshot, not authorization. Current native and diplomatic FRIEND evidence is recalculated through CMI. A current FRIEND result excludes the target; an old side snapshot cannot authorize or permanently deny a target after its current relationship changes. `Iff.Side.ENEMY` alone never passes CMI's filter.

Ownerless hostile mobs retain the existing CMI `LEGACY_HOSTILE_MOB` decision and their original UNKNOWN side when applicable, so Better Targeting's `UNKNOWN_HOSTILE` option continues to gate those contacts. The option does not admit unknown military contacts through CMI.

## Native IFF and operational authorization

`BallisticComputerBlockEntity.allegiance(ServerLevel)` supplies the complete existing `Iff.Allegiance` record. CMI preserves its owner UUID, owner name, friend names, friend UUIDs, and IFF code, and uses the public native API evidence:

- `Iff.playerId` for owner/player friendship.
- `Iff.ship` with `Sensor.crews` for ship, crew, beacon, and code-based friendship.
- `Iff.claim` for the existing land-claim protection signal.

`Sensor.crews(level)` is computed once per contact-list operation and shared across contacts. Current `OperationalCore.Decision` values are held only for that in-progress list and discarded after selection; no persistent authorization cache or second IFF system is introduced. If the native Allegiance owner does not match the confirmed CMI actor, selection is denied.

`TargetAuthorizationMixin` still performs a fresh final decision after `resolveTarget` returns. It checks the firing mount and computer dimension, matches the Allegiance owner with the firing platform's current actor, parses the target key strictly, resolves the target in the current dimension, and recomputes `CombatServices.operationalDecision`. Fixed-coordinate keys and stale selections fail closed. Current owners, effective FTB teams, diplomacy, territory, and protections are re-evaluated.

The final path calls combat authorization only. It does not call `canNeutralize`, modify `NeutralizationPolicy`, or expand any projectile whitelist. Better Targeting's Sable missile contact remains a Sable sublevel `TargetId`; it is not admitted as an entity-projectile neutralization candidate by this adapter.

There is no global mixin on Better Targeting `Iff`; CMI reads native evidence from the fire-control computer and calls `CombatServices` without re-entering the same IFF method.

## Regression matrix

`betterTargetingIntegrationRegression` executes production contact-identity, projection, selection-list, and final-gate helpers. It also invokes `AutoTargeting.engageable` and the pinned JAR's original extended `AutoTargeting.pick` method with deterministic contacts. The complete Minecraft world, FTB/Sable runtime services, and actual mixin application are not simulated by these tests.

| # | Required case | Result |
|---:|---|---|
| 1 | Own owner/platform | PASS — current FRIEND decision is excluded |
| 2 | FTB faction ally | PASS — current FRIEND decision is excluded |
| 3 | Native IFF owner/player friend | PASS — current FRIEND decision is excluded |
| 4 | Native friend-name/UUID context | PASS — complete Allegiance fields and matching owner are retained; runtime API behavior remains untested |
| 5 | Neutral contact | PASS — no ENEMY projection |
| 6 | Authorized outgoing unilateral hostility | PASS — authorized decision becomes eligible for the original selector |
| 7 | Incoming hostility outside defender territory | PASS — denied decision is filtered |
| 8 | Territorial policy OPEN | PASS — no defensive authorization supplied to projection |
| 9 | Territorial policy WARNING | PASS — no defensive authorization supplied to projection |
| 10 | Territorial policy DEFENSIVE | PASS — authorized `TERRITORIAL_DEFENSE` reaches the original selector |
| 11 | Reciprocal war in unclaimed territory | PASS — authorized reciprocal-war decision reaches the selector |
| 12 | Unknown military target | PASS — filtered even when Better Targeting's `UNKNOWN_HOSTILE` can admit an unknown ship |
| 13 | `UNKNOWN_HOSTILE` does not expand CMI permissions | PASS — unknown Sable contact is filtered; original missile exclusion remains |
| 14 | Ownerless hostile mob | PASS — legacy authorization remains and UNKNOWN side retains the original flag gate |
| 15 | Unconfirmed/provisional Sable identity | PASS — invalid identity cannot enter the selector |
| 16 | Next eligible candidate | PASS — original `pick` selects the next CMI-authorized contact |
| 17 | Category flags | PASS — original kind mask still controls admission |
| 18 | Role filter | PASS — original `ANTI_AIR` role still filters candidates |
| 19 | Original predicate | PASS — custom predicate is called and can reject a nearer candidate |
| 20 | Priorities and distribution | PASS — original `NEAREST`, `SPLIT`, and `FOCUS` behavior is exercised with deterministic assignments |
| 21 | Target removed after detection | PASS — final gate denies a non-current target |
| 22 | Owner changed after detection | PASS — final gate denies a stale authorization decision |
| 23 | Faction changed after detection | PASS — final gate denies a stale authorization decision |
| 24 | War ended before final resolution | PASS — current denied decision overrides the prior snapshot |
| 25 | Territorial policy changed after selection | PASS — current denied decision overrides the prior snapshot |
| 26 | Intruder leaves defender territory | PASS — current denied decision overrides the prior snapshot |
| 27 | Cross-dimension contact | PASS — final target-current predicate must succeed in the current dimension |
| 28 | UUID/key/kind incoherence | PASS — mismatched or noncanonical identity is rejected |
| 29 | Static BASE/GUN contact | PASS — unsupported static identity is excluded |
| 30 | BT MISSILE as CMI neutralization target | PASS — classified as a Sable sublevel, never as an entity-projectile target; runtime interception is not tested |
| 31 | IFF recursion | PASS — no IFF mixin was added; integration is localized to `ComputerFireControl` |
| 32 | Final authorization | PASS — fresh CMI combat decision is mandatory; stale `Side.ENEMY` cannot bypass it |

The suite passed 63 deterministic assertions. All 23 pre-existing regression entry points remain registered; `check` includes those 23 plus this new suite.

## Files changed

- `build.gradle` — registers `betterTargetingIntegrationRegression` under `check`.
- `src/main/java/local/cmi/core/BetterTargetingContactAdapter.java` — contact identity, selection projection, one-operation evaluation, and final authorization.
- `src/main/java/local/cmi/core/CombatServices.java` — optional complete native Allegiance and shared crew snapshot for BT decisions; existing default call paths retain their prior context.
- `src/main/java/local/cmi/mixin/safety/BetterTargetingSelectionMixin.java` — filters the three verified `allContacts()` sites.
- `src/main/java/local/cmi/mixin/safety/TargetAuthorizationMixin.java` — exact-descriptor final revalidation through the adapter.
- `src/main/resources/cmi.mixins.json` — registers the localized selection mixin.
- `src/test/java/local/cmi/core/BetterTargetingIntegrationRegression.java` — deterministic regression suite.
- `docs/cmi-0.2.0/CYCLE-03B-BETTER-TARGETING-CORE.md` — this report.

No dependency, third-party JAR, Better Targeting algorithm, mixin configuration outside CMI, or modpack file was changed. The pre-existing untracked `logs/` directory was preserved and excluded.

## Validation and limitations

Environment: Microsoft OpenJDK 21.0.11 (2026-04-21), Gradle wrapper, offline dependencies.

| Check | Result |
|---|---|
| `verifyDependencies --offline` | PASS — pinned dependency hashes, including Better Targeting, accepted |
| `clean build --offline` | PASS — compiled and packaged; build lifecycle also ran all 24 regression entry points |
| `check --offline` | PASS — all 23 existing regression entry points and the new suite completed successfully |
| `git diff --check` | PASS |
| `cmi.mixins.json` parse and registration check | PASS — valid JSON; localized selection mixin present |
| New Better Targeting regression | PASS — 63 deterministic assertions; invokes the pinned JAR's original `AutoTargeting.engageable` and extended `pick` |

The 24 regression entry points comprise the 23 previously registered suites plus `betterTargetingIntegrationRegression`. Warnings from the console logging library about advanced terminal features appeared in some suites; no suite failed. The tests exercise deterministic policy seams and the original selector, but do not instantiate live FTB/Sable world services.

The mixin target descriptors and three invocation sites were checked against the exact Better Targeting JAR with `javap`. This is static bytecode evidence only. Java/Minecraft runtime validation is NOT TESTED: no Minecraft instance was started, no mixin was applied in a live game, and no live sensor/FTB/Sable interaction was exercised. These checks do not claim runtime compatibility.

## Artifact

Validated artifact: `build/libs/create-military-integration-0.1.0-dev.jar`.

- Size: 420,885 bytes.
- SHA-256: `E1EE95528D09C722BBCFEA0EC730D783E4734E65BAA2D7DCA97823D5BAB81E4E`.

The pre-existing untracked `logs/` directory was preserved and is not part of the artifact or intended commit.
