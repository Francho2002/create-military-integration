# CMI 0.2.0 — Cycle 02.C: FTB Territorial Protection

## Baseline and scope

- Branch: `develop/cmi-0.2.0`
- Baseline: `707b8a1db0237b697dd10667dc48bb3fcce7e959`
- Minecraft / NeoForge target: 1.21.1 / 21.1.265
- FTB Chunks: 2101.1.22, SHA-256 `4BA1B3352184FA7F6E2AA4BCA76EDD074867697D62344DFA50DCCCDB4DAB5217`
- No dependency was added or changed.

This cycle uses the public FTB Chunks read API for physical, already-loaded chunks and the existing FTB Teams diplomacy properties. It does not mutate claims, load chunks, change world configuration, or persist a second territory/diplomacy database.

## Territory decisions

`FtbTerritoryAdapter` distinguishes unclaimed, claimed, unknown-owner, unavailable-manager, unloaded, and invalid records/positions. Unclaimed territory proceeds to later CMI checks; all indeterminate states fail closed. PvP permission and explosion-terrain permission remain separate.

The diplomacy relation remains directional. Structural damage to a claimed territory is allowed through the FTB explosion filter only for an accredited CMI-managed explosion whose current attacker and territory owner are in reciprocal war. A unilateral declaration does not authorize structural damage. The mixin scopes the exception to FTB Chunks' `explosionDetonate` evaluation and its per-chunk predicate, always invokes the original handler, and does not mutate FTB settings or bypass its protection system. Each affected territory is checked independently. The managed explosion path also rechecks affected entities through CMI authorization.

Sable checks use physical world-hit coordinates. Unresolved Sable ownership, unknown territory ownership, third parties, and unaccredited explosions remain protected.

## Operational states and territorial policy amendment

`OperationalState` is independent from `Relation`:

| State | Meaning |
| --- | --- |
| `FRIENDLY` | Same team, FTB ally, or diplomatically friendly; takes precedence. |
| `NEUTRAL` | No hostile context, or an open-policy territory. |
| `HOSTILE_INTRUDER` | Current one-way hostility plus entry into a claimed territory whose policy is `WARNING` or `DEFENSIVE`; contextual and not persisted. |
| `ENEMY` | Current reciprocal war only. |
| `UNKNOWN` | Ownership, diplomacy, position, or manager cannot be resolved. |

The current state is recomputed from the physical position, confirmed Sable owner where applicable, effective FTB team, current territorial team, directional declarations, and the current policy. Leaving the claim, changing teams/ownership, changing declarations, or changing policy therefore removes the contextual classification on the next evaluation. It never writes an alliance or hostility declaration.

FTB Teams property `create_military_integration:territorial_policy` is a non-player-editable `StringProperty`, registered through `TeamEvent.COLLECT_PROPERTIES`. New teams default to `WARNING`; invalid stored strings fail safely to `WARNING`.

| Policy | Operational behavior | Defensive authorization |
| --- | --- | --- |
| `OPEN` | A one-way hostile entrant is not promoted to `HOSTILE_INTRUDER`; ordinary diplomacy still remains directional. | None. |
| `WARNING` | Classifies the hostile entrant and sends online team members a warning, limited to one notification per dimension/defending-team/intruder-team per 60 seconds. | None. |
| `DEFENSIVE` | Classifies the hostile entrant. | Enables only the contextual defensive-combat predicate on the defender's own claim, with confirmed ownership and current one-way hostility. It does not authorize structural damage or retaliation against another team's base. |

The existing FTB Teams Diplomacy screen displays the current policy and lets team owners/officers cycle it. The server checks the authenticated player's effective team, opened-team identity, current rank, requested team identity, and expected old policy; it stores and synchronizes the new value through FTB `Team.setProperty` / `syncOnePropertyToTeam`. Ordinary members remain read-only. The client waits for server confirmation. The payload protocol was raised from `2` to `3` because its wire format now carries the policy.

This cycle exposes the common classification and defensive authorization contracts; it does not yet connect them to radar, interceptor, guidance, or other weapon-specific controllers. The warning is emitted when an integrated caller evaluates the operational classifier; there is no autonomous player-movement monitor in this cycle.

## Validation

All build validation was performed with Java 21 and the pinned dependency paths. No Minecraft client/server was started and no GUI or gameplay behavior is claimed as tested.

| Validation | Result |
| --- | --- |
| `verifyDependencies --offline` | PASS, run as part of the clean build. |
| `clean build --offline` | PASS. |
| `check --offline` | PASS; all configured deterministic regression tasks completed. |
| `ftbDiplomacyRegression` | PASS, 44 assertions. |
| `ftbDiplomacyIntegrationRegression` | PASS, 60 assertions. |
| `ftbTerritoryRegression` | PASS, 71 assertions. |
| `ftbOperationalPolicyRegression` | PASS, 33 assertions. |
| Locale JSON parsing and `en_us`/`es_es` key parity | PASS, 62 keys. |
| `git diff --check` | PASS after implementation and documentation. |
| Minecraft runtime, live FTB team persistence, in-game GUI, weapon-specific integration | NOT TESTED. |

The 208 assertions above are deterministic policy, API-proxy, serialization, authorization, and payload tests. They are not evidence of persistence in a live world, successful client/server negotiation, visual layout, or functional combat in Minecraft.

## Artifact

- `build/libs/create-military-integration-0.1.0-dev.jar`
- Size: 390,400 bytes
- SHA-256: `875126F601D24F39E06FB3155B77ED79A7B41994876A8589EFBDB643286C9740`

## Changed files

- `src/main/java/local/cmi/diplomacy/FtbTerritoryAdapter.java`
- `src/main/java/local/cmi/diplomacy/FtbTerritoryExplosionContext.java`
- `src/main/java/local/cmi/diplomacy/OperationalState.java`
- `src/main/java/local/cmi/mixin/safety/FtbChunksWarExplosionMixin.java`
- `src/main/java/local/cmi/diplomacy/FtbDiplomacyAdapter.java`
- `src/main/java/local/cmi/diplomacy/FtbDiplomacyProperties.java`
- `src/main/java/local/cmi/diplomacy/FtbDiplomacyService.java`
- `src/main/java/local/cmi/diplomacy/network/FtbDiplomacyNetwork.java`
- `src/main/java/local/cmi/diplomacy/network/FtbDiplomacyPayloads.java`
- `src/main/java/local/cmi/client/diplomacy/DiplomacyScreen.java`
- `src/main/java/local/cmi/core/CombatServices.java`
- `src/main/java/local/cmi/missiles/RadarSpearStructural.java`
- `src/main/java/local/cmi/CreateMilitaryIntegration.java`
- `src/main/resources/cmi.mixins.json`
- `src/main/resources/assets/create_military_integration/lang/en_us.json`
- `src/main/resources/assets/create_military_integration/lang/es_es.json`
- `src/test/java/local/cmi/diplomacy/FtbTerritoryRegression.java`
- `src/test/java/local/cmi/diplomacy/FtbOperationalPolicyRegression.java`
- Existing diplomacy regression files and `build.gradle` were updated to exercise the new property, payload protocol, and test task.

## Handoff

No Cycle 03 work, game installation, server/world change, or release was performed. Review of runtime behavior and weapon-specific callers remains with SOL before further cycle work.
