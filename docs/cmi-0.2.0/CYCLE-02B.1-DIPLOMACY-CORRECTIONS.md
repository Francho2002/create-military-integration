# CMI 0.2.0 — Cycle 02.B.1: Diplomacy Corrections

## Scope and baseline

- Base commit: `7f665f40003b7959d356cefe89ff4b1bc41c5c18` on `develop/cmi-0.2.0`.
- Protocol version: `2` (the four diplomacy payload formats now carry session and request correlation data).
- Dependencies, dependency hashes and third-party JARs were not changed.
- The worktree was created from the audited commit; no pre-existing repository edits were mixed in.

## Corrections

### Common payload registration

`FtbDiplomacyNetwork.register` now registers exactly two `playToServer` payloads and two `playToClient` payloads from the common mod initialization path. Clientbound handlers call `FtbDiplomacyClientDispatch`, a common-only `Consumer` bridge; the client installs its callbacks when opening the diplomacy panel. The previous client-only payload registration was removed. The common network and dispatch classes have no direct references to `net.minecraft.client` or CMI GUI classes.

The protocol is explicitly versioned as `2`. The source regression checks registration ownership and class references; this is not a dedicated-server handshake or runtime classloading test.

### Stored declarations and request validation

`FtbDiplomacyProperties` classifies stored IDs as current, deleted, malformed or self-referential. Only canonical UUIDs for existing, distinct teams contribute active diplomacy. Invalid or deleted references are retained in the original FTB properties and do not prevent valid unrelated relations from loading.

Editing one relation removes only that target's canonical UUID from the two raw sets, applies the validated result for that target, and preserves every other stored entry. No historical values are migrated or silently normalized during reads. Contradictions remain non-authoritative and resolve conservatively.

The service rejects nonpositive or out-of-range request IDs and nonpositive session IDs before any write. It does not clamp identifiers into valid values. Authenticated player, current effective team, current officer/owner rank, target validity, target identity, operation and expected prior state are revalidated on the server thread.

### Screen lifecycle and response correlation

Snapshot requests distinguish initial open from refresh. The panel refreshes every 100 ticks only while open and not editing, and has a manual refresh control. A pending edit disables edit/refresh controls, prevents duplicate edits and times out after 200 client ticks. On a correlated edit result, the client sends a new snapshot request; responses from earlier sessions, teams, requests, timed-out edits or superseded refreshes cannot replace the current view. Closing the panel and disconnecting clears transient client state.

Selection and page are retained when refreshed while the selected team remains present. The row displays the effective `FRIEND`/`NEUTRAL`/`ENEMY`/`UNKNOWN` relation separately from incoming, outgoing, reciprocal, contradictory or absent alliance requests.

### Responsive layout and effective teams

The screen calculates compact or standard row counts from available height and reserves separate regions for the list, details, action, result and navigation controls. Deterministic layout checks cover 220×160, 320×240, 640×360 and 1280×720. No graphical Minecraft session was started; visual interaction remains unverified.

The same server predicate is used for visible and selectable teams: valid party teams and currently effective independent player teams are eligible; inactive personal teams, server teams and invalid teams are excluded. The predicate is exercised with deterministic FTB API proxies in the regression suite.

### Historical hostility and documentation

The operational `CmiData.enemy(UUID, UUID)` and `CmiData.hostile(UUID, UUID, boolean)` methods were removed. The original `enemies` NBT list remains loaded and saved under the same key for preservation, but is not an active authority. The production command tree no longer registers `/cmi hostile` or `/cmi hostileuuid`; the README now describes diplomacy through FTB Teams. Historical cycle reports remain unchanged as records of earlier stages.

## Validation results

| Check | Result | Evidence |
| --- | --- | --- |
| `verifyDependencies --offline` | PASS | Gradle task completed; dependency pins unchanged. |
| `clean build --offline` | PASS | Clean compilation and all 20 registered regression JavaExec tasks completed. |
| `check --offline` | PASS | Separately rerun after the clean build; see final task log. |
| `git diff --check` | PASS | No whitespace errors. |
| Locale JSON syntax and key parity | PASS | Both files parse; `en_us.json` and `es_es.json` have the same 55 keys. |
| Focused `ftbDiplomacyIntegrationRegression` | PASS | 59 deterministic assertions, including payload codec round-trips and production authorization/layout policies. |
| Runtime Minecraft handshake, visual UI, dedicated-server startup | NOT TESTED | Explicitly outside the authorized validation scope. |

The 20 regression tasks that passed in the clean build were: `ciwsCoordinationRegression`, `ciwsMotionRegression`, `ciwsPolicyRegression`, `ftbDiplomacyIntegrationRegression`, `ftbDiplomacyRegression`, `geometryIntersectionRegression`, `guidanceModeRegression`, `managedGuidanceNbtRegression`, `mountedBlockReferenceRegression`, `projectExplosiveCompatibilityRegression`, `projectExplosiveInterceptionRegression`, `projectExplosivePermitRegression`, `radarSpearBlastGeometryRegression`, `radarSpearImpactRegression`, `radarSpearLockRegression`, `radarSpearModeRegression`, `radarSpearStructuralRegression`, `sableOwnershipAdapterRegression`, `shipOwnershipRegression` and `shotContextRegression`.

The diplomacy integration regression covers common registration structure and absence of graphical references, all four codec round-trips, invalid identifiers, stale/deleted references, preservation of unrelated raw declarations, effective-team filtering, incoming/outgoing/reciprocal request display, stale session/team/request rejection, pending-edit guard and timeout gate, responsive layout, legacy NBT round-trip, command removal, historical projectile attribution, territorial protections and unchanged neutralization policy.

## Artifact

- JAR: `build/libs/create-military-integration-0.1.0-dev.jar`
- Size: `362,383` bytes
- SHA-256: `b2c2fd62f8a5295bdb9e2cb1a7d96496f7fde0cfe5949949006a2afef4c2bf27`

The JAR is a development build only; it was not installed. The artifact was built from the working tree before this documentation file was added; documentation is not packaged into the JAR.

## Files changed

- `README.md`
- `src/main/java/local/cmi/client/diplomacy/DiplomacyScreen.java`
- `src/main/java/local/cmi/client/diplomacy/FtbDiplomacyClient.java`
- `src/main/java/local/cmi/client/diplomacy/FtbDiplomacyClientLifecycle.java`
- `src/main/java/local/cmi/core/CmiData.java`
- `src/main/java/local/cmi/diplomacy/FtbDiplomacyProperties.java`
- `src/main/java/local/cmi/diplomacy/FtbDiplomacyService.java`
- `src/main/java/local/cmi/diplomacy/network/FtbDiplomacyClientDispatch.java`
- `src/main/java/local/cmi/diplomacy/network/FtbDiplomacyNetwork.java`
- `src/main/java/local/cmi/diplomacy/network/FtbDiplomacyPayloads.java`
- `src/main/resources/assets/create_military_integration/lang/en_us.json`
- `src/main/resources/assets/create_military_integration/lang/es_es.json`
- `src/test/java/local/cmi/client/diplomacy/DiplomacyUiTestAccess.java`
- `src/test/java/local/cmi/core/ShipOwnershipRegression.java`
- `src/test/java/local/cmi/diplomacy/FtbDiplomacyIntegrationRegression.java`
- `src/test/java/local/cmi/diplomacy/FtbDiplomacyRegression.java`

## Remaining limits

No Minecraft client/server was started, and no multiplayer transport or visual layout was exercised in-game. The common-side class boundary is supported by compilation and deterministic source assertions, not by a dedicated-server runtime test. No dependencies changed and no release was created.
