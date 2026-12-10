# CMI 0.2.0 — Cycle 08.B.2: Placement Lifecycle Consistency

## Scope and decision

This focused correction uses audited baseline `371c0a06cd431c0b741dac9c65f34b7281e7d4f8` on `develop/cmi-0.2.0`. It fixes only Rocket Data Link placement ordering and its transient confirmation lifecycle. The approved 08.B.1 policies remain unchanged.

**Development decision: GO.** The exact NeoForge and Air War contracts were checked, the production build and regression tasks pass, and the required static verifiers pass. This is not a playable-runtime certification: Minecraft was not started. Cycle 08.C was not started.

## Defect and exact ordering evidence

The previous placement wrapper attempted to inspect `EntityPlaceEvent` from inside Air War's `RocketDataLinkItem.placeBlock()`/`useOn()` call. That event does not exist yet at that point, so a legitimate placement could be treated as rejected and its provisional links discarded.

The order was verified from the generated NeoForge 21.1.265 artifact at `build/moddev/artifacts/neoforge-21.1.265.jar`, not inferred from a nearby game version:

| Exact method | Descriptor | Bytecode evidence |
| --- | --- | --- |
| `CommonHooks.onPlaceItemIntoWorld` | `(UseOnContext)InteractionResult` | Invokes `Item.useOn(UseOnContext)` at offset 115 before the later call to `EventHooks.onBlockPlace` at offset 251. |
| `EventHooks.onBlockPlace` | `(Entity, BlockSnapshot, Direction)Z` | Constructs `BlockEvent.EntityPlaceEvent` and posts that event on `NeoForge.EVENT_BUS`. |
| Air War `RocketDataLinkItem.useOn` | `(UseOnContext)InteractionResult` | Calls through its block-placement path; the return reaches `CommonHooks` before the event is posted. |
| Air War `RocketDataLinkItem.placeBlock` | `(BlockPlaceContext, BlockState)Z` | Reports the initial native placement result; this is not final event acceptance. |

The bytecode agrees with the [NeoForge 1.21.1 `CommonHooks` source](https://github.com/neoforged/NeoForge/blob/1.21.1/src/main/java/net/neoforged/neoforge/common/CommonHooks.java#L594-L670). The source link is corroboration; the descriptors and call order used for this correction were checked against the pinned generated 21.1.265 artifact. The Air War fixture JAR SHA-256 is `09F87736350CC23EB578B9868D7767268EF748B1EDE8A995C51EE788282E6C1C`.

## Corrected placement lifecycle

The operation now distinguishes the native block write, provisional Air War links, `useOn()`'s result, event dispatch, final world state, ownership capture, and persistent CMI link metadata:

1. The localized `placeBlock` wrapper retains the expected position, prior component instance, and expected block in a thread-scoped operation context.
2. Air War performs its original block write and may add the selected engine positions to its native `LinkedEngines` list. CMI snapshots those positions and the selected endpoint identities only when the returned component is the exact new controller and the native coordinates match the selection. This phase writes no owner or CMI link record and conveys no CMI authority.
3. After Air War's `useOn()` returns, the wrapper stages a bounded, one-use candidate only if both the native write and `useOn()` report success and the exact controller remains current.
4. NeoForge then posts the matching placement event. CMI correlates it by authenticated player UUID, dimension, exact position, block ID, and exact new BlockEntity instance. The callback does not commit data.
5. On the next server tick, after event dispatch, CMI rechecks cancellation and the current loaded world state. It also revalidates the player, controller identity, native `LinkedEngines` positions, and each selected loaded engine's current identity, dimension, and owner. Only then does it capture the controller owner and persist the component/link identities.

The persistent writes occur only after the final validation. A rejected or mismatched placement clears provisional native links only if the same newly placed controller is still at that position; it never clears links on the previous or replacement component. A Data Link controller without a correlated confirmation is excluded from the generic placement-owner fallback.

## Bounded context and cleanup

`AirWarPlacementLifecycle` is server-thread-only and keeps at most 256 pending candidates for at most two server ticks. It stores only the exact component references and placement/selected-endpoint identity needed for correlation and final revalidation. There is no global polling task, chunk loading, or persistent authorization derived from a candidate.

Pending state is revoked on rejection, exception, failed or cancelled final check, missing event expiry, endpoint/controller chunk unload, level unload, player disconnect or dimension change, and server stop. The existing player tick expires an eventless candidate. Thread-scoped placement/use contexts are restored in `finally` blocks. Cleanup touches native provisional links only when the exact newly placed component remains loaded and current.

## Regression results

`AirWarNativeIntegrationRegression` now passes **47 assertions**. Its deterministic sequence exercises the production `AirWarPlacementLifecycle` used by the adapter: `placeBlock` success before the enclosing `useOn` result, later event observation, exact-controller mismatch, one-use deferred confirmation, cancellation/exception revocation, event absence and expiry, unload invalidation, and the hard capacity bound. It also checks that the production wiring does not capture owner/link metadata during the provisional phase, shutdown clears pending candidates, and a failed initial write cannot cause cleanup to mutate a prior/replacement component.

The regression tasks that previously assumed the old event order were updated without removing their placement-ownership coverage:

- `NativeConfigurationRegression`: 53 assertions; verifies deferred event/cancellation checks and that Air War capture uses the final confirmation path.
- `SableOwnershipAdapterRegression`: 53 assertions; preserves coverage that placement capture, rather than a manual claim command, is the land-component ownership path.
- The full existing regression set remains enabled and passes under `check`.

These are deterministic production-policy/lifecycle tests plus structural checks of the integration call path. They do not demonstrate Minecraft event dispatch, actual mixin weaving, GUI behavior, or runtime persistence.

## Validation

All commands used Java 21 and the pinned isolated dependency fixture:

- `verifyDependencies --offline` — passed.
- `clean build --offline` — passed; all existing regression tasks and `check` completed successfully.
- `check --offline` — passed.
- `git diff --check` — passed with the report present; it is rerun on the final staged change set before commit.
- `Verify-MixinTargets.ps1` — found 294 target classes and declared injection method names. Its output explicitly does not certify full descriptors or runtime weaving.
- `Verify-ProjectExplosiveCompatibility.ps1` — 55 passed, 0 failed.
- `Verify-ProjectExplosiveInterception.ps1` — 66 passed, 0 failed; static only.
- Exact `javap` checks confirmed the Air War method descriptors and the NeoForge call order above.

## Artifact

- File: `build/libs/create-military-integration-0.1.0-dev.jar`
- Size: 677,412 bytes
- SHA-256: `688715C70D15EDB3C05EE036143EFDE1FF048BCCEC3FA6A354576A888D7290C9`

Air War remains optional and the 13 production dependencies are unchanged. Runtime validation, including real placement cancellation/replacement and mixin weaving, remains for Cycle 10 QA.
