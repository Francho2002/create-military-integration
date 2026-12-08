# CMI 0.2.0 — Cycle 03.A.2: Identity Invariants

## Baseline and scope

Implemented on audited baseline `0869ee136ab6e14036dcedb8e6b5be1d1a85a080`, on `develop/cmi-0.2.0`. This cycle corrects only historical platform identity, one-time launch attribution, and the requirement for known territory at the final OperationalCore combat/transit gates. It does not change diplomacy, territory policy, neutralization policy, dependencies, or weapon mechanics.

## Corrections

### Historical versus current platform identity

Previously, `CombatServices.samePlatformFriendly` suppressed same-platform friendship when the target was a projectile, but did not suppress it when the observer was a projectile carrying a historical launch platform. `OperationalCore` also lacked a historical-launch bit in its identity evidence.

`Actor` now identifies whether platform membership is current. `CombatServices` applies the shared-platform rule only when neither actor represents a historical launch and the target is not an attributed projectile. `OperationalCore.Identity` carries the same history flag and applies the rule symmetrically for either side. Current actors on one platform retain the existing behavior. Owner equality, effective FTB friendship, and native IFF friendship are still evaluated independently and remain authoritative.

`confirmedIdentity` returns an already-accredited historical owner without querying Sable Cleanup for the old launch platform. Active actors still require current Sable Cleanup confirmation when attached to a platform.

### One-time launch attribution

The infrared guidance hook previously copied attribution fields and called `markLaunchAttribution` on each `guideEntity` invocation, without using the returned result. It now calls the shared `preserveOrRecordLaunchAttribution` path: a valid current or legacy historical tuple is preserved unchanged; a missing or invalid tuple is captured once from the active launcher only after identity confirmation. Failure aborts guided flight without retaining attribution fields.

`recordLaunchAttribution` clears old owner/IFF/platform/version fields before creating a new record. It checks the identity result before writing the tuple, checks the result of `markLaunchAttribution`, validates the resulting tuple, and clears all partial fields if marking or validation fails. The entity-join writer and Radar Spear launch writer now use and check this path. Radar Spear clears the new tuple if its impact context cannot be armed.

`projectileAuthor` continues to accept complete legacy tuples without a version marker. Isolated UUIDs, incomplete tuples, malformed platform data, and unsupported marker versions remain untrusted.

### Known-territory invariant

OperationalCore still classifies territory as unknown where appropriate, but its final `combatAuthorized` and `transitAuthorized` results now explicitly require `territory.known()`. Permissive/inconsistent protection flags cannot authorize actions when territorial evidence is indeterminate. Existing hostile-mob combat remains available in known territory and fails closed when territory is unknown.

## Regression evidence

`OperationalCoreRegression` passed 63 deterministic assertions exercising production helpers and the pure production classifier, including:

- Historical observer versus current target on the same platform; historical target versus current observer; and two current actors sharing a platform.
- Owner and native IFF friendship, plus explicit diplomatic FRIEND, remain effective independently of platform history.
- Historical owner remains unchanged after a platform-owner change; active platform membership remains subject to current confirmation.
- Complete legacy metadata is preserved without a rewrite during flight; missing/incomplete metadata is not accepted.
- Failed identity accreditation writes no tuple; a rejected marker or unsupported final marker clears the partial tuple.
- Successful attribution is complete and versioned, and subsequent flight processing does not replace it with a new launcher identity.
- Unknown territory with permissive protection indicators denies combat and transit; known-territory hostile mobs retain their approved path.
- Existing neutralization separation and defensive-combat behavior remain covered.

`ShotContextRegression` additionally verifies the production entity-join wiring delegates to the checked attribution writer and that cleanup is present for failed accreditation. All 23 existing Gradle regression suites passed; no suite was removed.

`GuidanceModeRegression` verifies the infrared flight hook uses the preserve-or-record helper, does not write attribution fields or call the marker on each flight update, and aborts if attribution cannot be resolved. `RadarSpearModeRegression` verifies the launch hook checks the writer result and clears attribution if impact-context arming fails.

## Files changed

- `src/main/java/local/cmi/core/Actor.java`
- `src/main/java/local/cmi/core/CombatServices.java`
- `src/main/java/local/cmi/core/OperationalCore.java`
- `src/main/java/local/cmi/CreateMilitaryIntegration.java`
- `src/main/java/local/cmi/mixin/missiles/InfraredGuidanceMixin.java`
- `src/main/java/local/cmi/missiles/RadarSpearBridge.java`
- `src/test/java/local/cmi/core/OperationalCoreRegression.java`
- `src/test/java/local/cmi/core/ShotContextRegression.java`
- `src/test/java/local/cmi/missiles/GuidanceModeRegression.java`
- `src/test/java/local/cmi/missiles/RadarSpearModeRegression.java`

No dependencies or third-party JARs changed. The pre-existing untracked `logs/` directory was preserved and excluded.

## Validation

Executed with Microsoft OpenJDK 21.0.11, pinned dependencies, and offline Gradle tasks:

- `verifyDependencies --offline`: PASS.
- `clean build --offline`: PASS.
- `check --offline`: PASS; all 23 suites passed, including 63 `operationalCoreRegression` assertions.
- `git diff --check`: PASS.
- Minecraft/runtime validation: NOT TESTED, as required. No Minecraft instance was started.

## Artifact

- JAR: `build/libs/create-military-integration-0.1.0-dev.jar` (local build output; not committed).
- Size: 410,958 bytes.
- SHA-256: `85A73D35DC949E15BB1A528C42841C723CDDFD2FB62C86F5C0776AA236E0C135`.

The checksum identifies this build artifact; it does not claim runtime validation.
