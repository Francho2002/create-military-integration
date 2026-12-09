# CMI 0.2.0 — Cycle 05.C: Guided Munitions

Baseline: `60db524b5512b2e6085bcd6ca324f54ce5789ced`

Branch: `develop/cmi-0.2.0`

## Scope and result

This cycle makes the installed IR seeker the authority for CMI-guided launch mode, reconciles controller ownership for compact and standard CBC mounts, and removes the Brigadier route `/cmi interceptor`. The existing missile physics, turn model, diplomacy, territory, fire authorization and neutralization rules remain in place.

No Minecraft client or server was started. The build and deterministic regressions do not validate mixin application or in-game firing.

## Seeker modes and configuration

The existing crouch + right-click with an empty main hand on an IR seeker now cycles the existing choices:

| Setting | Behavior |
| --- | --- |
| `NATIVE` | CMI does not take the launcher control slot; the dependency's existing behavior remains available. This is the default when no valid CMI opt-in exists. |
| `MANAGED` | The existing CMI IR path selects hot contacts and retains its combat authorization checks. |
| `INTERCEPTOR` | The existing CMI interceptor path selects eligible incoming projectiles and retains its separate neutralization authorization checks. |
| `INVALID` | Malformed, conflicting or unsupported explicit settings do not select another mode. CMI takes no action and Better Targeting yields only for the current configured mount context. |

The typed `cmiGuidanceMode` value is persisted on the actual seeker. The server reauthorizes the current component, owner, dimension and player before writing; it synchronizes the updated block entity. No launcher, owner, or mount setting is treated as consent.

For migration, a legacy `cmiInterceptor=true` on the seeker remains an explicit interceptor selection. Legacy false or missing values resolve to native behavior. A mount's historic `cmiInterceptor` value is ignored and is never copied onto the seeker. An explicit new selection replaces the old seeker boolean while preserving unrelated NBT. Unknown or contradictory mode data fails closed.

Only a currently installed launcher contraption with one supported IR seeker, an actual complete inert warhead and a propulsion block can enter the existing managed launch path. The loaded seeker mode is checked again against the inspected profile before target selection and fire. The coordinator no longer reads its mode from the mount and no longer changes the seeker's configured mode while preparing a shot; it writes the existing per-shot managed/designation fields from the selected seeker mode.

## Controller ownership

Compact mount arbitration now depends on both the currently mounted weapon and the current seeker setting:

| Current component | Persisted state | Effective controller |
| --- | --- | --- |
| CIWS-compatible gun | CIWS true | CIWS exclusively |
| CIWS-compatible gun | CIWS false or absent | Native / Better Targeting, unless a managed seeker is actually installed |
| Guided launcher | Any old CIWS value | The old CIWS flag is ignored; native mode stays native, and an explicit seeker mode selects CMI |
| Any guided launcher | Invalid seeker setting | Fail closed; no competing Better Targeting actuation |

Thus a historical CIWS value does not disable or activate a subsequently installed guided launcher. A supported gun still retains CIWS priority when its current setting is explicitly enabled. The existing Better Targeting tick handoff now also checks a current standard CBC mount when its installed seeker explicitly selects a managed mode. It validates the current mount context and does not load chunks.

The standard CBC launcher tick continues through `LauncherCoordinator`; it now applies the same seeker-mode and loaded-ammunition checks. Compact and standard mounts therefore use the same mode authority. These are static integration results, not runtime proof of controller exclusivity.

## CBC compatibility matrix

| Path or family | Cycle 05.C handling | Evidence boundary |
| --- | --- | --- |
| Neo Warfare powered guided launcher on compact mount | Explicit `MANAGED` or `INTERCEPTOR` mode only; actual IR seeker and loaded munition are inspected before CMI aims or fires. | Production path and policy exercised deterministically; in-game assembly and firing remain unverified. |
| Neo Warfare powered guided launcher on standard CBC mount | Same seeker-mode and munition checks through the existing standard mount mixin. | Source/descriptor compatibility; runtime firing remains unverified. |
| Native IR seeker behavior | Preserved when the seeker is unconfigured, explicitly `NATIVE`, or has only legacy false/missing interceptor state. | Deterministic mode policy; native behavior not launched in Minecraft. |
| Unsupported guidance block, conflicting seeker choices, malformed mode or incomplete managed ammunition | No CMI guided action. Invalid explicit seeker configuration does not silently convert to another CMI mode. The inspected loadout remains constrained by the existing single-seeker and inert-warhead checks. | Deterministic policy and static production wiring. |
| CBC CIWS families | Existing exact CIWS allowlist and safety gates remain; stale CIWS state is applicable only to a currently supported weapon family. | Existing CIWS regressions plus updated controller arbitration; runtime behavior remains unverified. |
| Other cannon and munition families | Not promoted by this cycle. No new whitelist entries, guidance algorithms, damage profiles or neutralizable types were added. | Existing compatibility and neutralization gates remain authoritative. |

No custom ballistic solver or new flight model was added. The original guidance mixin continues to use the existing CBC/Neo Warfare turn model, target checks, trajectory safeguards and shot attribution.

## Authorization, attribution and thermal evidence

- Guided combat still requires `CombatServices.canEngage`; interceptor mode still requires `CombatServices.canNeutralize`. The selected mode is not an authorization.
- The existing ownership confirmation, IFF/diplomacy, territory, transit, target identity and projectile attribution paths remain in force.
- No new projectile class is recognized or made neutralizable.
- The CBC Warium CE 1.2.0 source tag `data/shupapium/tags/entity_type/warm.json` classifies entity types through `ShupapiumTags.WARM_OBJECTIVES`. It is not a temperature measurement and provides no evidence of Sable sublevel temperature. CMI's current living-entity/fire-immune heuristic was not changed. Thermal consolidation and `/cmi heat` retirement remain assigned to Cycle 09.

## Command inventory and removal

The registered Brigadier tree now contains only the root `/cmi` and the temporary `/cmi heat` command. `/cmi interceptor`, its mount fallback, command-only translation strings and `allowLegacyInterceptorCommand` were removed. No hidden alias or OP fallback remains. The seeker’s existing contextual interaction is the replacement; mount-side interceptor writes are no longer accepted by `NativeConfigurationService.persistBoolean`.

Historical Cycle 04.A, 04.B and 05.A/05.B reports remain unchanged as records of their then-current state. The current README points to this report for the operational command inventory. Cycle 09 owns the remaining thermal command.

## Regression coverage

The existing 29 regression suites remain registered. The new `guidedMunitionsIntegrationRegression` adds 42 deterministic assertions for:

- Default/native behavior (including a missing serialized NBT tag), legacy seeker migration, three-mode cycling, malformed and contradictory settings, and preservation of unrelated NBT.
- The production seeker-mode resolver for no seeker, a single supported mode, duplicate native seekers, conflicting/duplicate managed seekers and invalid settings.
- Explicit activation, current weapon-family arbitration, historical CIWS-on/off isolation, fail-closed controller ownership, and Better Targeting yield policy.
- The common seeker setting for compact and standard launchers, actual seeker rather than mount authority, the distinct combat/neutralization checks, command removal, and all three translations.

Fixtures and source-wiring assertions are deterministic checks. They are not visual, networked, or in-game tests.

## Validation

Validation used Microsoft OpenJDK 21.0.11 and the pinned dependency directories recorded in the baseline environment.

| Check | Result |
| --- | --- |
| `verifyDependencies --offline` | PASS |
| `clean build --offline` | PASS — Microsoft OpenJDK 21.0.11; all 30 registered regression suites passed |
| `check --offline` | PASS — all 30 registered regression suites passed again after the final NBT-absence correction |
| `git diff --check` | PASS |
| Translation JSON parse (`en_us`, `es_ar`, `es_es`) | PASS |
| Better Targeting `ComputerFireControl.tick` descriptor | PASS — `javap` on pinned 1.0.0.1 JAR confirms `(Lcom/happysg/radar/block/behavior/networks/WeaponFiringControl;Lcom/mrvew/firecontrol/control/FireControlAccess;)Z`, matching the mixin target |

The 30 passing suites are `guidanceModeRegression`, `managedGuidanceNbtRegression`, `geometryIntersectionRegression`, `radarSpearModeRegression`, `radarSpearImpactRegression`, `radarSpearStructuralRegression`, `radarSpearBlastGeometryRegression`, `shotContextRegression`, `shipOwnershipRegression`, `sableOwnershipAdapterRegression`, `ftbDiplomacyRegression`, `ftbDiplomacyIntegrationRegression`, `ftbTerritoryRegression`, `ftbOperationalPolicyRegression`, `radarSpearLockRegression`, `ciwsPolicyRegression`, `mountedBlockReferenceRegression`, `ciwsMotionRegression`, `ciwsCoordinationRegression`, `projectExplosiveCompatibilityRegression`, `projectExplosiveInterceptionRegression`, `projectExplosivePermitRegression`, `operationalCoreRegression`, `betterTargetingIntegrationRegression`, `safetyPerformanceRegression`, `nativeConfigurationRegression`, `nativeControlsIntegrationRegression`, `cbcCompatibilityRegression`, `automaticWeaponIntegrationRegression`, and `guidedMunitionsIntegrationRegression`.

The first Gradle invocation with a fresh project-local Gradle home could not resolve the NeoForge plugin offline; the successful dependency verification used the existing populated Gradle cache. This was a build-cache setup issue, not a dependency-hash failure.

## Limitations and deferred work

- No Minecraft runtime was started; mixin application, visual interaction, mounted-contraption data transfer, native fire and second-launch behavior remain pending runtime validation.
- No world or global migration was performed. Old mount-side `cmiInterceptor` data is inert and preserved; old seeker false/missing state remains native; old seeker true state remains explicit interceptor mode until the player selects a new mode.
- Thermal detection for Sable, `/cmi heat`, Sable launcher execution and any other family-specific weapon integration remain outside this cycle.
- No physical, ballistic, guidance or destructive profile was changed.

## Artifact

Generated artifact: `build/libs/create-military-integration-0.1.0-dev.jar`

Size: 482,005 bytes

SHA-256: `9d030f84fcf94be5f08a2ef315a4ab246bc188f88120dfa31c3b436b891ae71e`
