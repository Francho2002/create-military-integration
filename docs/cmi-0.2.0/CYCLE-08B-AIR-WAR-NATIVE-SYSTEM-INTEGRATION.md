# CMI 0.2.0 — Cycle 08.B: Air War Native System Integration

## Scope and decision

This change integrates only the three placed Air War components approved in 08.A:

| Registry ID | CMI integration | Effective restriction |
| --- | --- | --- |
| `create_the_air_wars:anti_aircraft_launcher` | Authenticated placement ownership, original menu/update authorization, native Create value-setting gate, target authorization | Native list filters remain restrictive; CMI rechecks combat or existing neutralization permission before launch. Unresolved identity and Sable targets are blocked. |
| `create_the_air_wars:rocket_data_link` | Authenticated placement ownership, original tool/UI authorization, endpoint identity records, bounded action session | Start and positive redstone power require the complete native link set to be current. Stop and power zero filter endpoints individually, allowing safe shutdown of valid motors when another link is stale. |
| `create_the_air_wars:rocket_engine` | Authenticated placement ownership and validation as a Rocket Data Link endpoint | A link is usable only while the loaded engine identity, owner and dimension match the controller’s native link and CMI record. |

Other Air War blocks, entities and procedures are not promoted to supported components by this change. Air War remains optional; its classes are not packaged or added to the mandatory dependency set. All new Air War targets are string targets on `@Pseudo` mixins. The shared production adapter contains no Air War class references.

**Development decision: GO.** The static integration and deterministic regression suite pass. This is not runtime certification: Minecraft was not started, and the original screens, redstone updates, packet weaving and component replacement behavior remain for Cycle 10 QA.

## Ownership and configuration contract

`NativeComponentOwnershipPolicy` accepts placement capture for the exact three registry IDs above. `NativeConfigurationService.capturePlacedLandComponent` remains the ownership authority: it records only the authenticated player who actually placed the current loaded land component after placement commits. The existing deferred placement event still checks cancellation and exact block-entity identity. The Rocket Data Link item’s native placement path also captures the placed controller after the original placement operation, before recording any selected links. Neither path assigns ownership by first interaction, proximity, terrain ownership or a coordinate-only history.

Every later configuration/link operation resolves the current `BlockEntity`, dimension, exact instance, loaded chunk, distance and current owner through `NativeConfigurationService` and `LandComponentOwnership`. Identity conflicts, unknown owners, replaced blocks, off-thread requests, unavailable chunks and Sable plots fail closed. Sable Cleanup remains the only owner authority for sublevels; no new Sable operation was enabled.

The original Air War anti-aircraft menu and its Create `ValueSettingsPacket` remain in use. The server update handler checks its authenticated sender, bounded payload, current launcher instance, dimension, owner and reach, then verifies that the sender’s original menu is bound to that same instance and is still valid. The inherited Create settings packet is restricted only for the exact Air War launcher; other Create components keep their original handling. Filter inputs are capped at 128 entries, 256 characters per entry and 4096 total characters, without changing accepted native values.

## Anti-aircraft decision matrix

| Check | Result |
| --- | --- |
| Air War’s original allow/deny filter rejects a target | CMI does not restore it. |
| Original filter accepts an entity and current CMI combat policy allows it | Native launch may proceed after final identity/world/position revalidation. |
| Target is a projectile | The separate, already-existing `NeutralizationPolicy` and `CombatServices.canNeutralize` path must allow it; combat permission is insufficient. No neutralization family was added. |
| Target is creative, spectator, removed, stale, cross-dimensional, Sable-resolved or identity-unknown | Launch is denied. |
| Target is a Sable sublevel coordinate | The native sublevel launch path is blocked in 08.B because a safe physical target mapping is not established. |
| Native Air War list says a target is acceptable but CMI does not authorize it | Launch is denied. Native names/categories are not diplomacy and never grant authorization. |

The native selector, range calculation, guidance, rocket actuation, lists and stored list values are not rewritten. FTB Teams remains CMI’s diplomatic authority. No list is synchronized to diplomacy.

## Rocket Data Link contract

The existing `RocketDataLinkItem` and `RocketDataLinkScreen` remain the user-facing controls. The native `SelectedEngines` item data remains intact except that CMI clears that exact native selection key when its matching session is cancelled or invalidated; unrelated item custom data is preserved. CMI keeps only a bounded, transient session keyed by the authenticated player and exact item stack, hand and dimension. A per-player tick listener checks only that player’s session and currently held stack; it expires the selection after 6000 server ticks of inactivity or clears it when the tool/hand changes. This is not a scheduled global task and does not scan entities or chunks. Sessions also clear on dimension change, logout, selected-chunk unload, level unload and server stop, and hold endpoint values rather than live block-entity references. A player may select distant engines in consecutive nearby interactions; both endpoints must be in loaded chunks and authorized individually when selected.

For a controller created through the native linking item, a scoped placement context admits only the selected, authenticated endpoints while Air War performs its original `placeBlock`/`addEngine` sequence. It mirrors Air War’s exact survival/adjacent-position calculation and retains the prior block-entity instance for that one synchronous placement. Finalization and endpoint addition require the exact chosen position to contain a new controller instance; an existing controller at the clicked or neighboring position cannot be selected or cleared accidentally. The controller identity is initialized after a committed placement. At both endpoints CMI records versioned identity metadata in the active block entity’s NeoForge persistent data (`cmiAirWarComponentId`, dimension and the controller’s `cmiAirWarLinks`). Air War’s native `LinkedEngines` position list remains required and authoritative for which endpoints are linked; the CMI metadata only proves continuity and matching ownership. This is not a second motor network. Old position-only links without matching current CMI identity evidence do not actuate until legitimately relinked. Removal/cleanup remains available through the current controller owner’s original action session even when an endpoint has become stale.

The native controller packet’s synchronous server handler is wrapped only for the duration of its original action callback. Start requires a live owner session for the exact controller and the complete, current native link set. Stop requires the same owner session but filters each engine lookup through its own recorded identity, dimension and current owner; stale endpoints are skipped while verified engines can still stop. Redstone needs no player per signal: positive power requires the complete set, while power zero applies only to individually verified, loaded endpoints. CMI checks `hasChunkAt` before endpoint lookup and adds no chunk tickets, chunk loads, global tasks or radar-network semantics. Native removal remains available to the current controller owner for stale links.

## Localized integration points

| Optional/native target | Exact method descriptor or boundary | Integration |
| --- | --- | --- |
| `hi.world.inventory.AntiAircraftLauncherMenu` | `stillValid(Player)Z` | Adds current component-owner authorization; bridge exposes the original bound block entity. |
| `hi.network.AntiAircraftLauncherUpdatePacket` | `lambda$handleData$1(IPayloadContext, AntiAircraftLauncherUpdatePacket)V` | Cancels before the original persistent list writes unless all server checks pass. |
| `com.simibubi.create...ValueSettingsPacket` | `applySettings(ServerPlayer, SmartBlockEntity)V` | Preserves original Create behavior except the Air War launcher owner gate. |
| `hi.block.entity.AntiAircraftLauncherBlockEntity` | `isTargetAllowed(Entity)Z`; `launchRocket(Level, BlockPos, BlockState, Entity)V`; `launchRocketAtSubLevel(Level, BlockPos, BlockState, TrackedSubLevelTarget)V` | Intersects native target filter with current CMI authorization and repeats at launch; keeps the unresolved Sable route closed. |
| `hi.item.RocketDataLinkItem` | `use(Level, Player, InteractionHand)InteractionResultHolder`; `useOn(UseOnContext)InteractionResult`; `placeBlock(BlockPlaceContext, BlockState)Z` | Scopes existing tool selections, controller links and committed placement. |
| `hi.block.RocketDataLinkBlock` | `useWithoutItem(BlockState, Level, BlockPos, Player, BlockHitResult)InteractionResult` | Creates a short owner-bound session for the original client screen. |
| `hi.block.entity.RocketDataLinkBlockEntity` | `addEngine(BlockPos)V`; `removeEngine(BlockPos)V`; `startAllEngines()V`; `stopAllEngines()V`; `updateAllEnginesPower(I)V` | Revalidates endpoints before administrative or redstone actuation; allows owner-authorized unlink cleanup. |
| `hi.network.RocketDataLinkPacket` | `lambda$handleData$1(IPayloadContext, RocketDataLinkPacket)V` | Carries the authenticated sender only across the synchronous native callback and restores nested context in `finally`. |

The descriptors above were checked against `create_the_air_wars-5.00.jar` with SHA-256 `09F87736350CC23EB578B9868D7767268EF748B1EDE8A995C51EE788282E6C1C`. The exact compile-time MixinExtras NeoForge 0.5.5 `Operation.call(Object...)` descriptor was checked with `javap`. Compiled wrapper signatures were compared with their target argument lists: zero-argument start/stop wrappers call `original.call()` and compile to an empty argument array; the packet wrapper forwards exactly the context and packet; item, endpoint and launch wrappers forward their exact target arguments. No new `@WrapOperation` was introduced. The packet bytecode calls its callback synchronously, so the sender ThreadLocal is confined to that callback and restored in `finally`. Static descriptor checks do not prove that Mixin applies successfully in a running game.

## Regression results

`AirWarNativeIntegrationRegression` passed with **23 assertions**. It exercises the production policy seams for exact registry IDs, filter limits, original-filter intersection, separation of combat from neutralization, creative/spectator/Sable rejection, launch boundary identity, selected-position/session matching, session expiry, exact new-instance placement, and link identity revocation on owner, dimension, component or controller replacement. It also verifies optional-target registration and placement/unload lifecycle wiring. The suite is deterministic and does not simulate a playable Minecraft session. The complete `check` task passed all 33 pre-existing regression suites plus this new suite.

Required regression cases are represented as follows:

| Case group | Result |
| --- | --- |
| Exact component identity; unsupported IDs | Covered by production registry-ID policy. |
| Native filter cannot grant or broaden authorization | Covered by `targetActionAllowed` production policy. |
| Combat and neutralization remain independent | Covered; projectile path requires the independent neutralization flag. |
| Stale target, protected player modes, Sable and final launch context | Covered by production policy seams; live entity lookup is additionally enforced in the adapter. |
| Selection session copied, tool/hand changed, dimension changed or expired | Covered by production selection policy and per-player revocation adapter. |
| Native selected positions and authenticated session endpoints | Covered one-to-one, including duplicates and missing endpoints. |
| Controller/engine owner, dimension, identity and native-link changes | Covered by production link identity policy; the adapter re-resolves loaded components for every action. |
| Actual UI packet, original Create behavior, placement order and redstone execution | Static integration only; runtime QA remains pending. |

## Compatibility and limits

- No commands, screens, tools, networks, diplomatic records or military modes were added.
- The original Air War anti-aircraft lists remain technical filters only; current CMI decisions restrict action but do not rewrite diplomacy.
- Rocket Data Link is treated as the original motor-actuation link, never as Create: Radars or a sensor network.
- Air War projectiles are not given CMI authorship from current launcher ownership. This cycle does not integrate their explosions, direct world mutations or entity effects; those routes remain for 08.C.
- Non-owner and unowned legacy Air War components remain blocked. Old native engine coordinates alone do not regain authority; players must establish a fresh authorized link.
- The exact Air War jar was used only from the isolated candidate fixture. It remains outside mandatory dependencies, production packaging and the CMI output jar.
- Runtime menu usability, payload application, link persistence across restart, redstone behavior, packet weaving, absence-load behavior and component replacement require Cycle 10 QA. No runtime claims are made.

## Validation record

Final command outcomes and artifact digest:

- Java: 21.
- `verifyDependencies --offline`: PASS; also rerun by final `clean build` and `check`.
- `clean build --offline`: PASS; Java 21; 44 tasks, including the full build and all checks.
- `check --offline`: PASS; 42 tasks executed and 7 up-to-date.
- `git diff --check`: PASS.
- `Verify-MixinTargets.ps1` with pinned Air War candidate and exact generated NeoForge artifact: PASS, 294 target classes and declared method names checked. The verifier itself states it does not certify runtime weaving or full descriptors; exact new descriptors and wrapper argument contracts were separately checked with `javap` after the final build.
- `Verify-ProjectExplosiveCompatibility.ps1`: PASS, 55 passed / 0 failed.
- `Verify-ProjectExplosiveInterception.ps1`: PASS, 66 passed / 0 failed; static only.
- Air War fixture SHA-256: `09F87736350CC23EB578B9868D7767268EF748B1EDE8A995C51EE788282E6C1C`.
- CMI artifact: 655,698 bytes; SHA-256 `35A4092C1BDA8A3C540F06756B94339B4EC335698AE259B0613A91041FA05CA0`.
- Packaging check: no `hi/` Air War classes in the CMI JAR.
- Runtime validation: not performed, as required; pending Cycle 10 QA.
