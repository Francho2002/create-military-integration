# CMI 0.2.0 — Cycle 03.A.1: Authorization Separation

## Scope

Corrected the audited 03.A integration on baseline `e3f678fda66313b4596b5a27e2318c60429c4722`. This change separates contextual combat authorization from projectile neutralization and restores accredited historical launch attribution for recognized CBC Neo Warfare munitions. Diplomacy, territorial policy, weapon whitelists, dependencies, and Minecraft runtime state were not changed.

## Root causes and corrections

### Neutralization authority

`CombatServices.neutralize()` previously reused `canEngage()`. The 03.A operational core allows target-scoped defensive combat against an authenticated intruder under the `DEFENSIVE` territory policy. Reusing that wider combat decision for interception could consequently expand neutralization permissions even though `NeutralizationPolicy` itself had not changed.

`CombatServices.canNeutralize()` and `neutralize()` now share a strict gate that re-resolves the entity by `TargetId` and checks that it is still present, alive, in the same level, recognized by the existing projectile rules, attributed to a confirmed attacker and target, currently hostile (`Relation.ENEMY`), outside applicable protections, and allowed by `NeutralizationPolicy`. It does not consult the territorial combat exception. `neutralize()` repeats this decision immediately before discarding the target, through the same `executeIfAuthorized` action gate exercised by regression tests.

Interception selection and impact, managed-explosion projectile filtering, CIWS/compact/launcher interception, infrared interception, and Radar Spear projectile handling now use the neutralization gate. Ordinary combat and ordinary entity damage continue to use combat authorization. Project: Explosive keeps its separate targeting policy and single-use impact permissions; it is not added to the generic neutralization whitelist.

### Historical munition attribution

`MunitionsPhysicsContraptionEntity` is recognized by CMI as military projectile-like ammunition but does not extend Minecraft's `Projectile` class. The 03.A history/platform logic only checked `instanceof Projectile`, so it missed this already-recognized CBC Neo Warfare class. The attribution predicate now covers native `Projectile` entities and the existing CMI-recognized non-Projectile ammunition without changing the military recognition or neutralization whitelist.

`Actor` now explicitly marks accredited launch context. CMI launch paths write the complete historical owner/IFF/platform tuple and a version marker only after confirming the launcher's identity. A lone owner UUID, malformed platform, or unsupported marker version is rejected; where available, native projectile ownership remains the fallback. Historical authorship remains fixed after a platform owner change, while effective faction and diplomacy are resolved afresh. Historical platform equality alone does not imply friendship. Active Sable platforms still require current confirmed ownership through Sable Cleanup.

## Consumers updated

- `CombatServices` and `NeutralizationPolicy`: independent, strict current-target neutralization authorization.
- `CannonInterceptionMixin`: both collision eligibility and impact use the strict gate.
- `CreateMilitaryIntegration`: managed explosion interception of projectiles uses the strict gate; regular entity damage remains combat-authorized.
- `CiwsCoordinator`, `CompactCoordinator`, `LauncherCoordinator`, and `InfraredGuidanceMixin`: projectile interception uses the strict gate; normal combat remains unchanged.
- Radar Spear bridge, impact, area-damage, and structural context preserve historical launch actors; projectile neutralization is checked separately from living-target combat.
- Project: Explosive keeps its existing specialized authorization and one-use permits.

## Regression coverage

`OperationalCoreRegression` now exercises 46 deterministic assertions, including:

- Defensive territorial combat does not authorize neutralization.
- Existing whitelisted hostile projectiles remain neutralizable only with current attribution and no applicable protection.
- Project: Explosive remains outside generic neutralization.
- Stale, protected, unattributed, or no-longer-hostile targets fail closed.
- Historical owner/IFF/platform survive a later platform-owner change.
- Isolated UUIDs, malformed platform metadata, and unsupported provenance versions do not grant attribution.
- Recognized CBC Neo Warfare non-Projectile ammunition follows the same historical attribution handling, and shared historical platform does not imply FRIENDLY.
- Active provisional Sable identity remains unconfirmed.
- The destructive callback used by the production neutralization path is not called for a defensive-only target and is called for an eligible hostile target.

The other regression suites were retained and adjusted only where their old source assertions encoded the replaced authorization path. The final offline `check` result is recorded below.

## Changed files

- `src/main/java/local/cmi/CreateMilitaryIntegration.java`
- `src/main/java/local/cmi/core/Actor.java`
- `src/main/java/local/cmi/core/CombatServices.java`
- `src/main/java/local/cmi/core/NeutralizationPolicy.java`
- `src/main/java/local/cmi/core/ProjectExplosiveBombObservation.java`
- `src/main/java/local/cmi/core/ProjectExplosiveInterception.java`
- `src/main/java/local/cmi/missiles/RadarSpearAreaDamage.java`
- `src/main/java/local/cmi/missiles/RadarSpearBridge.java`
- `src/main/java/local/cmi/missiles/RadarSpearImpact.java`
- `src/main/java/local/cmi/missiles/RadarSpearStructural.java`
- `src/main/java/local/cmi/mixin/missiles/InfraredGuidanceMixin.java`
- `src/main/java/local/cmi/mixin/safety/CannonInterceptionMixin.java`
- `src/main/java/local/cmi/weapons/CiwsCoordinator.java`
- `src/main/java/local/cmi/weapons/CompactCoordinator.java`
- `src/main/java/local/cmi/weapons/LauncherCoordinator.java`
- `src/test/java/local/cmi/core/OperationalCoreRegression.java`
- `src/test/java/local/cmi/core/ProjectExplosiveCompatibilityRegression.java`
- `src/test/java/local/cmi/missiles/GuidanceModeRegression.java`
- `src/test/java/local/cmi/missiles/RadarSpearModeRegression.java`
- `src/test/java/local/cmi/weapons/CiwsMotionRegression.java`
- `src/test/java/local/cmi/weapons/CiwsPolicyRegression.java`

No dependency files or third-party JARs were modified. The unrelated, untracked `logs/` directory was preserved and excluded.

## Validation

- `verifyDependencies --offline`: PASS.
- `clean build --offline`: PASS.
- `check --offline`: PASS; all 23 regression suites passed, including 46 assertions in `operationalCoreRegression`.
- `git diff --check`: PASS.
- Minecraft/runtime validation: NOT TESTED, as required by the cycle restrictions.

## Artifact

- JAR: `build/libs/create-military-integration-0.1.0-dev.jar` (local build output; not committed).
- Size: 409,941 bytes.
- SHA-256: `93ABAB5F174B7D5DDD1118ADEFBC232077A18D89E09D559437A4765FD3C866C0`.

The JAR hash is an artifact checksum, not a runtime compatibility claim. No Minecraft instance was launched.
