# CMI 0.2.0 — Cycle 02.B: Native FTB Diplomacy

Date: 2026-12-08
Branch: `develop/cmi-0.2.0`
Implementation base: `c90a5d5e2e4d91570bdecf8533217a1b82ef05ef`
Scope: native FTB Teams diplomacy UI, server-authoritative operations, and `CombatServices` relation integration.

## Implementation

- Added a client-only Mixin to FTB Teams' `MyTeamScreen`. It places a localized **Diplomacy** button in the existing toolbar and opens a FTB Library sub-screen with back navigation. It does not replace the original screen or remove its widgets.
- The sub-screen displays party names, effective relation, each side's declaration, and outgoing, incoming, or reciprocal alliance state. UUIDs remain protocol identifiers and are not rendered. Ordinary members receive a read-only view; owners and officers can edit. The screen waits for a server result before showing an operation as complete.
- Added bounded NeoForge payloads for snapshots, individual relation changes, results, and refreshed snapshots. The server derives the authenticated player's current effective FTB team and rechecks team identity, rank, target validity, self-targeting, operation, and the four expected relation flags. It processes requests on the server thread, rate-limits requests, and rejects malformed, stale, or unauthorized requests.
- Diplomacy remains in the two FTB `StringSetProperty` values from Cycle 02.A. The properties remain `notPlayerEditable()`. Each change modifies one target relation, preserves other valid declarations, uses `Team.setProperty`, and explicitly calls `Team.syncOnePropertyToTeam` for both properties. No separate database, SavedData, or persistent client authority was added.
- The adapter resolves effective FTB teams, using one current team-list snapshot per bulk operation. Same-owner/effective-team and native FTB ally evidence retain precedence. CMI alliance is FRIEND only when reciprocal; a one-sided declaration remains pending. Contradictions resolve to NEUTRAL. Only explicit directed hostility by the observing team resolves to ENEMY. Different teams without an accredited relation remain NEUTRAL; unresolved owners remain UNKNOWN.
- `CombatServices.relation` now consults `FtbDiplomacyAdapter` for known owners instead of historical `CmiData.enemy()` data. Existing same-owner/platform, MineColonies, Better Targeting allied IFF, Sable IFF, unknown-owner, and territorial-protection behavior remains in the production path. Better Targeting's native ENEMY result does not grant CMI authorization.
- Removed `/cmi hostile` and `/cmi hostileuuid`. Legacy hostility data remains readable/serializable for preservation but is not consulted for active authority; no migration was performed.
- Added English and Spanish translations. No Cycle 02.C / FTB Chunks territorial integration was added.

## Pinned dependencies

All 12 entries in `dependency-hashes.properties` remain unchanged. The diplomacy and API dependencies are:

| Component | Pinned version / file | SHA-256 |
|---|---|---|
| FTB Teams | `ftb-teams-neoforge-2101.1.11.jar` | `E6BCD670493624E6906DF872A9C6AF4A33FE6405CAC57A32C59CD4CD5838C655` |
| FTB Chunks | `ftb-chunks-neoforge-2101.1.22.jar` | `4BA1B3352184FA7F6E2AA4BCA76EDD074867697D62344DFA50DCCCDB4DAB5217` |
| Better Targeting | `create-better-targeting-1.0.0.1.jar` | `D31DCB676ADE66D47F8165001DE339DF195C9BB5B8E8A31877A246A91F70EF55` |
| Sable Cleanup | `Sable_Cleanup_0.4.0.jar` | `3FDA7E5BC60FD6123025AEBBAD342A82A57789373073F5C848D7649BA4A56964` |
| Create Radars | `create_radar-5.1.3-1.21.1.jar` | `F06300FE8A5E663720F38944094B2F367D6912E15A4E1C6C0DAF4369CB6D2C25` |

No dependency or third-party JAR was changed or bundled into CMI.

## Regression results

Final validation used Microsoft OpenJDK `21.0.11` and the pinned dependency staging directories.

| Check | Result | Evidence |
|---|---|---|
| `verifyDependencies --offline` | PASS | `BUILD SUCCESSFUL` |
| `clean build --offline` | PASS | `BUILD SUCCESSFUL`; 30 actionable tasks, 28 executed and 2 from cache; includes `check` |
| `check --offline` | PASS | `BUILD SUCCESSFUL`; 28 actionable tasks, 21 executed and 7 up-to-date |
| `git diff --check` | PASS | Exit code 0, no whitespace errors |
| `ftbDiplomacyIntegrationRegression --offline` | PASS | 36 deterministic assertions; includes production authorization/planning and relation gates, actual Brigadier command registration, and territorial engagement decision |

The final `check` passed all 20 registered regression suites:

1. `guidanceModeRegression`
2. `managedGuidanceNbtRegression`
3. `geometryIntersectionRegression`
4. `radarSpearModeRegression`
5. `radarSpearImpactRegression`
6. `radarSpearStructuralRegression`
7. `radarSpearBlastGeometryRegression`
8. `shotContextRegression`
9. `shipOwnershipRegression`
10. `sableOwnershipAdapterRegression`
11. `ftbDiplomacyRegression`
12. `ftbDiplomacyIntegrationRegression`
13. `radarSpearLockRegression`
14. `ciwsPolicyRegression`
15. `mountedBlockReferenceRegression`
16. `ciwsMotionRegression`
17. `ciwsCoordinationRegression`
18. `projectExplosiveCompatibilityRegression`
19. `projectExplosiveInterceptionRegression`
20. `projectExplosivePermitRegression`

The existing FTB diplomacy foundation suite reports 36 deterministic assertions; the Sable ownership adapter suite reports 52. Other legacy suites do not all print a uniform assertion total, so no combined assertion count is claimed.

## Files changed

- `build.gradle`
- `src/main/java/local/cmi/CreateMilitaryIntegration.java`
- `src/main/java/local/cmi/core/CombatServices.java`
- `src/main/java/local/cmi/diplomacy/FtbDiplomacyAdapter.java`
- `src/main/java/local/cmi/diplomacy/FtbDiplomacyProperties.java`
- `src/main/java/local/cmi/diplomacy/FtbDiplomacyService.java` (new)
- `src/main/java/local/cmi/diplomacy/network/FtbDiplomacyPayloads.java` (new)
- `src/main/java/local/cmi/diplomacy/network/FtbDiplomacyNetwork.java` (new)
- `src/main/java/local/cmi/client/diplomacy/DiplomacyScreen.java` (new)
- `src/main/java/local/cmi/client/diplomacy/FtbDiplomacyClient.java` (new)
- `src/main/java/local/cmi/mixin/client/diplomacy/MyTeamScreenMixin.java` (new)
- `src/main/resources/cmi.mixins.json`
- `src/main/resources/assets/create_military_integration/lang/en_us.json` (new)
- `src/main/resources/assets/create_military_integration/lang/es_es.json` (new)
- `src/test/java/local/cmi/DiplomacyCommandTestAccess.java` (new)
- `src/test/java/local/cmi/core/DiplomacyProductionTestAccess.java` (new)
- `src/test/java/local/cmi/core/ShipOwnershipRegression.java`
- `src/test/java/local/cmi/diplomacy/FtbDiplomacyRegression.java`
- `src/test/java/local/cmi/diplomacy/FtbDiplomacyIntegrationRegression.java` (new)
- `docs/cmi-0.2.0/CYCLE-02B-NATIVE-DIPLOMACY.md` (new)

## Artifact and limitations

After the final successful clean build, `build/libs/create-military-integration-0.1.0-dev.jar` is 350,787 bytes with SHA-256:

`65BC8E8B79A44353395D4E8B506A078DA559356A78A4FB10AF3A271C891D941A`

No Minecraft client/server was launched. The FTB screen has not been visually or interactively validated in game. FTB property persistence across a real world save/restart, payload synchronization with a real client, and multiplayer permission races remain NOT TESTED in Minecraft. Deterministic regressions and compilation are not a substitute for those runtime checks.

## Commit handoff

This report records the implementation and build evidence only. The final code commit and push are to `develop/cmi-0.2.0` with message `feat(cmi): integrate native FTB diplomacy interface and relations`; no merge to `main` or Cycle 02.C is part of this work.
