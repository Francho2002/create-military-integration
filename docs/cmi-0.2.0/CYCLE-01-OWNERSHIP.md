# CMI 0.2.0 — Cycle 01: Ownership

## Scope and source

- Branch: `develop/cmi-0.2.0`.
- Published baseline: `d114fa34277f657833a14c89c3d08a33ba19e464`.
- Work was performed in a clean clone of that branch. The canonical checkout's unrelated local changes were not copied, edited, or committed.
- Scope is limited to active Sable sublevel ownership. Diplomacy, ballistics, guidance, detection, and military automation behavior were not redesigned.
- No Minecraft client/server was started; no world or active installation was touched.

## Dependency

| File | modId | Version | SHA-256 |
|---|---|---:|---|
| `Sable_Cleanup_0.4.0.jar` | `sablecleanup` | `0.4.0` | `3FDA7E5BC60FD6123025AEBBAD342A82A57789373073F5C848D7649BA4A56964` |

The exact artifact was read from the approved KxCraft server mods path and its SHA-256 matched the authorized value. Its embedded NeoForge metadata reports `modId="sablecleanup"` and `version="0.4.0"`. The public API signatures were checked with `javap`:

```text
SableCleanupApi.getOwner(ServerLevel, UUID): Optional<SubLevelOwner>
SubLevelOwner.playerId(): UUID
SubLevelOwner.name(): String
SubLevelOwner.source(): SubLevelOwner.Source
SubLevelOwnerChangedEvent.getLevel(): ServerLevel
SubLevelOwnerChangedEvent.getSubLevelId(): UUID
SubLevelOwnerChangedEvent.getPrevious(): SubLevelOwner
SubLevelOwnerChangedEvent.getOwner(): SubLevelOwner
```

The API JAR is an external `compileOnly` input. It is not shaded or embedded in the CMI artifact. CMI metadata declares `sablecleanup` required at exact version `[0.4.0]` on `BOTH` sides.

## Ownership policy and behavior

`SableOwnershipAdapter` calls `SableCleanupApi.getOwner(level, subLevelId)` directly on the server thread for each active resolution. It stores no owner database and does not infer an identity from a name.

| Cleanup source | UUID present | Resolution | Authorizes an `Actor` |
|---|---:|---|---:|
| `ASSEMBLED` | yes | confirmed | yes |
| `REPORTED` | yes | confirmed | yes |
| `INHERITED` | yes | provisional | no |
| `MACHINE_PLACER` | yes | provisional | no |
| `GUESSED` | yes | provisional | no |
| any source | no | unknown | no |
| absent record / null source / unknown source | any | unknown | no |

`CombatServices.actor(ServerLevel, BlockPos)`, `actor(ServerLevel, Entity)`, and ship contact construction now resolve sublevel ownership through the adapter before considering old CMI claim/NBT fields. Sable-mounted block references also resolve through Cleanup. Land block claims and block NBT remain in their previous path. A projectile's stored `cmiOwner` remains its launch author and is returned before current vehicle ownership is consulted.

`/cmi shipowner` and `ShipOwnership.assignLoaded()` were removed. `/cmi claim` refuses positions recognized as a Sable sublevel and continues to claim land blocks. `/cmi ships` and `/cmi relation` report the current Cleanup owner and confidence. Mounted CIWS and Radar Spear diagnostics no longer instruct operators to assign a CMI Sable owner.

`SubLevelOwnerChangedEvent` invalidates the contact snapshot for its `ServerLevel` when the previous and current records differ. Invalidation is scheduled onto that level's server thread when necessary. The event is an optimization rather than the authority source: normal resolution queries Cleanup again, so a record removal that emits no event cannot remain an active identity in the next resolution. Contact scans may retain their snapshot only until invalidation or normal expiry; engagement checks resolve the current target again.

`CmiData` no longer exposes a ship-owner getter or writer. Old `ships` NBT is copied into a private preservation-only `ListTag` and serialized back under the same key, retaining unrecognized historical fields too. `claim()` no longer writes there. No migration or call to `SableCleanupApi.setOwner()` occurs.

`ShipOwnership.ownerRelation()` is unchanged: same owner and IFF allies remain friendly; explicit hostility only marks a known non-ally as enemy; unknown owner remains unknown. Existing IFF and territorial checks remain in `CombatServices`.

## Changed files

- Dependency pin, compile-only input, exact required NeoForge dependency, `README.md`, and `COMPATIBILITY.md`.
- New `SableOwnershipAdapter.java` and this report.
- `CombatServices.java`, `CmiData.java`, `ShipOwnership.java`, `MountedBlockReference.java`, and `CreateMilitaryIntegration.java`.
- Updated mounted-system ownership diagnostics in `MountedSystemCommands.java`, `CiwsCoordinator.java`, and `RadarSpearAutomation.java`.
- Ownership-related updates to `ShipOwnershipRegression.java` and `MountedBlockReferenceRegression.java`; new `SableOwnershipAdapterRegression.java`.

## Validation

Environment: Java 21.0.11, Gradle wrapper 9.2.1, offline dependencies. The clean source clone used the exact KxCraft 1.0.24 compile dependencies plus the pinned Sable Cleanup JAR. This is static/build validation, not a Minecraft runtime test.

| Check | Result | Evidence |
|---|---|---|
| Sable Cleanup metadata/API signatures and SHA-256 | PASS | JAR metadata and `javap` signatures checked against the exact artifact; hash matched the authorization. |
| `verifyDependencies --offline` | PASS | All 12 hash pins resolved and matched. |
| `clean build --offline` | PASS | Java compile and registered regression entry points completed successfully. |
| `sableOwnershipAdapterRegression` | PASS | 37 deterministic assertions, including source classification, unknowns, owner changes/removal, historical NBT, claim policy, projectile author, dimension-scoped IDs, and relation rules. |
| `check --offline` | PASS | All 17 baseline regression entry points and the new adapter regression completed successfully. |
| `git diff --check` | PASS | No whitespace errors. |
| Minecraft runtime behavior | NOT TESTED | Explicitly out of scope; no game or server was started. |

Baseline regression entry points (each PASS):

- `ciwsCoordinationRegression`
- `ciwsMotionRegression`
- `ciwsPolicyRegression`
- `geometryIntersectionRegression`
- `guidanceModeRegression`
- `managedGuidanceNbtRegression`
- `mountedBlockReferenceRegression`
- `projectExplosiveCompatibilityRegression`
- `projectExplosiveInterceptionRegression`
- `projectExplosivePermitRegression`
- `radarSpearBlastGeometryRegression`
- `radarSpearImpactRegression`
- `radarSpearLockRegression`
- `radarSpearModeRegression`
- `radarSpearStructuralRegression`
- `shipOwnershipRegression`
- `shotContextRegression`

The deterministic suite verifies classification and source contracts; it does not emulate NeoForge events, Sable physics, actual dimension loading, or live Cleanup record mutation. Those remain runtime validations for a later authorized phase.

## Artifact

The generated private build output is `build/libs/create-military-integration-0.1.0-dev.jar`, 293,500 bytes, SHA-256 `9C8E64F972A31869D33FA04836B518F6FE8C72FE36CDDABAC16E6F59B72CAFF6`. Inspection of its ZIP entries confirmed that no `com/swigbox/sablecleanup` classes are packaged. This artifact is not installed or published.
