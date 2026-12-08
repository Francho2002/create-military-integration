# CMI 0.2.0 — Cycle 02.A: FTB diplomacy foundation

## Base and scope

- Branch: `develop/cmi-0.2.0`.
- Approved baseline: `a487106cbb16d0c6f6be443c92ce1a267f15f6e1`.
- Java: Microsoft OpenJDK 21.0.11; Gradle checks ran offline against the existing verified dependency staging.
- No dependencies were added or updated. Existing pinned artifacts include FTB Teams 2101.1.11 (`E6BCD670493624E6906DF872A9C6AF4A33FE6405CAC57A32C59CD4CD5838C655`), FTB Chunks 2101.1.22 (`4BA1B3352184FA7F6E2AA4BCA76EDD074867697D62344DFA50DCCCDB4DAB5217`), Better Targeting 1.0.0.1 (`D31DCB676ADE66D47F8165001DE339DF195C9BB5B8E8A31877A246A91F70EF55`), Sable Cleanup 0.4.0 (`3FDA7E5BC60FD6123025AEBBAD342A82A57789373073F5C848D7649BA4A56964`), and Create Radars 5.1.3 (`F06300FE8A5E663720F38944094B2F367D6912E15A4E1C6C0DAF4369CB6D2C25`).
- No Minecraft client/server was started. No world, server, Prism profile, or third-party JAR was modified.
- This cycle registers and tests the diplomacy foundation only. `CombatServices.relation()` and `ShipOwnership.ownerRelation()` remain unchanged; the new resolver is not active in combat. No commands or UI were added.

## FTB properties and storage

`FtbDiplomacyProperties` defines two `StringSetProperty` instances with empty defaults:

- `create_military_integration:allied_teams`
- `create_military_integration:hostile_teams`

Both are marked `notPlayerEditable()` to keep the generic FTB property form from editing diplomacy text. CMI registers them through `TeamEvent.COLLECT_PROPERTIES` in its mod constructor, before server teams are collected. Values are validated as canonical lowercase UUID strings for currently valid FTB team IDs; the team's own ID, malformed/stale IDs, and duplicates are rejected. `setDeclarations` writes normalized values with `Team.setProperty`, leaving serialization and persistence to FTB Teams. Contradictory ally/hostile entries are omitted by the CMI write helper; malformed or legacy stored values are ignored during reads without rewriting existing team data.

No `TeamEvent.PROPERTIES_CHANGED` listener is registered in this cycle because the adapter keeps no relation cache and reads current team properties on each call. A listener would have no cache to invalidate; any UI/event behavior belongs to 02.B.

## Adapter and precedence

`FtbDiplomacyAdapter.resolve(UUID, UUID)` returns the existing `Relation` enum. It checks current teams through `FTBTeamsAPI.api()`, `isManagerLoaded()`, `getManager()`, and `TeamManager.getTeamForPlayerID()`, then verifies team IDs with `getTeamByID()`, `getTeams()`, and `Team.isValid()`. It never uses `getPlayerTeamForPlayerID()` or team names, so faction changes and renamed teams resolve by current effective team and stable UUID.

Resolution order:

1. Missing owner UUID → `UNKNOWN`.
2. Same owner UUID → `FRIEND`.
3. Manager unavailable, unresolved owner team, missing/deleted team → `UNKNOWN`.
4. Same current effective team → `FRIEND`.
5. FTB `TeamRank.ALLY` for either side → `FRIEND`, ahead of CMI declarations. `TeamRank.ENEMY` is not treated as a team war.
6. Contradictory ally/hostile declarations → `NEUTRAL`, never `ENEMY`.
7. Reciprocal CMI team alliance → `FRIEND`.
8. Explicit hostility from observer team toward target team → `ENEMY`.
9. Other pairs of valid teams → `NEUTRAL`.

Historical `CmiData.enemies` is not read or migrated. FTB's property API is the only diplomacy storage prepared here; the new resolver has no independent database or cache.

## Regression and validation results

`ftbDiplomacyRegression` passed 36 deterministic assertions. It exercises the same normalization and relation-decision functions used by production, and checks property collection/registration and `StringSetProperty` NBT serialization. The NBT round-trip is a serializer test, not proof of persistence in an actual world.

| Check | Result |
| --- | --- |
| `verifyDependencies --offline` | PASS |
| `clean build --offline` | PASS |
| `check --offline` | PASS; all 18 existing suites plus the new suite passed |
| `git diff --check` | PASS |
| FTB team manager/world persistence and reload | NOT TESTED; no Minecraft was started |
| Active combat integration or GUI | NOT IMPLEMENTED in 02.A; reserved for later cycles |

The passing regression entry points were `ciwsCoordinationRegression`, `ciwsMotionRegression`, `ciwsPolicyRegression`, `ftbDiplomacyRegression`, `geometryIntersectionRegression`, `guidanceModeRegression`, `managedGuidanceNbtRegression`, `mountedBlockReferenceRegression`, `projectExplosiveCompatibilityRegression`, `projectExplosiveInterceptionRegression`, `projectExplosivePermitRegression`, `radarSpearBlastGeometryRegression`, `radarSpearImpactRegression`, `radarSpearLockRegression`, `radarSpearModeRegression`, `radarSpearStructuralRegression`, `sableOwnershipAdapterRegression`, `shipOwnershipRegression`, and `shotContextRegression`.

## Modified files

- `build.gradle` — registered `ftbDiplomacyRegression` with `check`.
- `src/main/java/local/cmi/CreateMilitaryIntegration.java` — registers FTB properties during mod construction.
- `src/main/java/local/cmi/diplomacy/FtbDiplomacyProperties.java` — native FTB property definitions, registration, normalization and persistence helper.
- `src/main/java/local/cmi/diplomacy/FtbDiplomacyAdapter.java` — effective-team lookup and deterministic relation resolver.
- `src/test/java/local/cmi/diplomacy/FtbDiplomacyRegression.java` — deterministic policy, registration and serializer regression.
- `docs/cmi-0.2.0/CYCLE-02A-FTB-DIPLOMACY.md` — this report.

## Artifact

Built JAR: `build/libs/create-military-integration-0.1.0-dev.jar`

Size: 304,991 bytes

SHA-256: `B143A3610D99C84724CBC1DA6F2FA74A33A889E8A1EDCFA79255588F471347FB`

The build and deterministic policy tests passed. Runtime persistence, FTB manager lifecycle, and use in the active combat path remain unverified and intentionally pending; this is not an in-game certification.
