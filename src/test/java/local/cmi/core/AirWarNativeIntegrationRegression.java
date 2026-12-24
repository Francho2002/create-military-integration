package local.cmi.core;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

/** Deterministic production-policy checks; this does not start Minecraft or claim runtime mixin application. */
public final class AirWarNativeIntegrationRegression {
    private static int assertions;
    private static final UUID OWNER = UUID.fromString("c88d47bb-64d9-49d0-a5e0-10a99a445042");
    private static final UUID OTHER = UUID.fromString("f59e8a0a-976a-4f31-8b89-963aa2e8075a");
    private static final UUID CONTROLLER = UUID.fromString("cf9f227a-3f49-4b4b-a3f0-6da7bd8b9e11");
    private static final UUID ENGINE = UUID.fromString("e1020ca9-e80c-4ad3-9c91-37e73a7355bd");
    private static final ResourceLocation OVERWORLD = ResourceLocation.parse("minecraft:overworld");
    private static final ResourceLocation NETHER = ResourceLocation.parse("minecraft:the_nether");

    private AirWarNativeIntegrationRegression() {}

    public static void main(String[] args) throws Exception {
        placementAndIdentity();
        antiAircraftPolicy();
        linkLifecyclePolicy();
        nativeControlConsistency();
        placementLifecycle();
        optionalIntegrationStructure();
        System.out.println("Air War native integration regression passed: " + assertions + " assertions");
    }

    private static void placementAndIdentity() {
        var copied = new net.minecraft.nbt.CompoundTag();
        copied.putUUID("cmiAirWarComponentId", ENGINE);
        copied.putString("cmiAirWarDimension", OVERWORLD.toString());
        copied.putString("unrelated", "preserved");
        AirWarNativeControls.revokeComponentIdentity(copied);
        check(!copied.contains("cmiAirWarComponentId") && !copied.contains("cmiAirWarDimension") &&
                        "preserved".equals(copied.getString("unrelated")),
                "observed placement clears copied administrative identity without modifying unrelated data");
        check(NativeComponentOwnershipPolicy.supportsPlacementCaptureId("create_the_air_wars:anti_aircraft_launcher") &&
                        NativeComponentOwnershipPolicy.supportsPlacementCaptureId("create_the_air_wars:rocket_data_link") &&
                        NativeComponentOwnershipPolicy.supportsPlacementCaptureId("create_the_air_wars:rocket_engine"),
                "only the three audited Air War land components accept authenticated placement ownership");
        check(!NativeComponentOwnershipPolicy.supportsPlacementCaptureId("create_the_air_wars:machinegun") &&
                        !NativeComponentOwnershipPolicy.supportsPlacementCaptureId("example:rocket_engine"),
                "unreviewed Air War components and lookalike IDs are not captured");
        check(AirWarNativeControlsPolicy.antiAircraftType("create_the_air_wars:anti_aircraft_launcher") &&
                        AirWarNativeControlsPolicy.dataLinkType("create_the_air_wars:rocket_data_link") &&
                        AirWarNativeControlsPolicy.rocketEngineType("create_the_air_wars:rocket_engine"),
                "runtime adapters classify exact registry identities without linking optional Air War classes");
    }

    private static void antiAircraftPolicy() {
        check(AirWarNativeControlsPolicy.validAntiAircraftFilter(List.of()) &&
                        AirWarNativeControlsPolicy.validAntiAircraftFilter(List.of("players", "aeronautics", "pilot name")),
                "native allow/deny filter values remain unchanged when within bounds");
        check(!AirWarNativeControlsPolicy.validAntiAircraftFilter(null) &&
                        !AirWarNativeControlsPolicy.validAntiAircraftFilter(java.util.Collections.nCopies(129, "player")) &&
                        !AirWarNativeControlsPolicy.validAntiAircraftFilter(List.of("x".repeat(257))) &&
                        !AirWarNativeControlsPolicy.validAntiAircraftFilter(List.of("x".repeat(256), "y".repeat(256),
                                "z".repeat(256), "a".repeat(256), "b".repeat(256), "c".repeat(256),
                                "d".repeat(256), "e".repeat(256), "f".repeat(256), "g".repeat(256),
                                "h".repeat(256), "i".repeat(256), "j".repeat(256), "k".repeat(256),
                                "l".repeat(256), "m".repeat(256), "n".repeat(256))),
                "malformed, oversized-count and oversized-total filter updates are rejected");
        check(AirWarNativeControlsPolicy.targetActionAllowed(true, true, true, true,
                        false, false, false, false, true),
                "a target-specific CMI combat authorization may pass after the original native filter");
        check(!AirWarNativeControlsPolicy.targetActionAllowed(false, true, true, true,
                        false, false, false, false, true),
                "CMI never broadens a candidate rejected by Air War's original list filter");
        check(!AirWarNativeControlsPolicy.targetActionAllowed(true, true, true, true,
                        false, false, false, false, false),
                "a permissive native Air War list is not combat authority by itself");
        check(!AirWarNativeControlsPolicy.targetActionAllowed(true, false, true, true,
                        false, false, false, false, true) &&
                        !AirWarNativeControlsPolicy.targetActionAllowed(true, true, false, true,
                                false, false, false, false, true),
                "unknown launcher ownership and stale targets fail closed");
        check(!AirWarNativeControlsPolicy.targetActionAllowed(true, true, true, true,
                        true, false, false, false, true) &&
                        !AirWarNativeControlsPolicy.targetActionAllowed(true, true, true, true,
                                false, true, false, false, true),
                "Sable plot targets and protected player modes remain blocked");
        check(!AirWarNativeControlsPolicy.targetActionAllowed(true, true, true, true,
                        false, false, true, false, true) &&
                        AirWarNativeControlsPolicy.targetActionAllowed(true, true, true, true,
                                false, false, true, true, false),
                "projectile targets require the independent pre-existing neutralization permission");
        check(AirWarNativeControlsPolicy.launchContextMatches(true, true) &&
                        !AirWarNativeControlsPolicy.launchContextMatches(false, true) &&
                        !AirWarNativeControlsPolicy.launchContextMatches(true, false),
                "the final launch boundary rejects a changed world or mismatched launcher position");
        check(AirWarNativeControlsPolicy.placementTargetMatches(true, true, false) &&
                        !AirWarNativeControlsPolicy.placementTargetMatches(true, false, false) &&
                        !AirWarNativeControlsPolicy.placementTargetMatches(true, true, true) &&
                        !AirWarNativeControlsPolicy.placementTargetMatches(false, true, false),
                "placement linking touches only the exact committed new controller, never a prior or adjacent one");
    }

    private static void linkLifecyclePolicy() {
        check(AirWarNativeControlsPolicy.selectionSessionMatches(true, true, true, true, 500, 499),
                "a current native tool selection retains its bounded server session");
        check(!AirWarNativeControlsPolicy.selectionSessionMatches(false, true, true, true, 500, 499) &&
                        !AirWarNativeControlsPolicy.selectionSessionMatches(true, false, true, true, 500, 499) &&
                        !AirWarNativeControlsPolicy.selectionSessionMatches(true, true, false, true, 500, 499) &&
                        !AirWarNativeControlsPolicy.selectionSessionMatches(true, true, true, false, 500, 499) &&
                        !AirWarNativeControlsPolicy.selectionSessionMatches(true, true, true, true,
                                500 + AirWarNativeControlsPolicy.SELECTION_TTL_TICKS + 1, 500),
                "missing, copied, switched-hand, cross-dimension and expired selections are revoked");
        BlockPos enginePosition = new BlockPos(2, 70, 5);
        check(AirWarNativeControlsPolicy.selectedCoordinatesMatch(List.of(enginePosition), Set.of(enginePosition)) &&
                        !AirWarNativeControlsPolicy.selectedCoordinatesMatch(List.of(enginePosition), Set.of()) &&
                        !AirWarNativeControlsPolicy.selectedCoordinatesMatch(List.of(enginePosition, enginePosition),
                                Set.of(enginePosition)),
                "native coordinate selections require a one-to-one match to authenticated temporary endpoints");
        check(AirWarNativeControlsPolicy.linkIdentityMatches(true, true, true, true, OWNER, OWNER,
                        ENGINE, ENGINE, OVERWORLD, OVERWORLD, CONTROLLER, CONTROLLER),
                "current same-owner endpoints with matching component and dimension identities form a valid link");
        check(!AirWarNativeControlsPolicy.linkIdentityMatches(false, true, true, true, OWNER, OWNER,
                        ENGINE, ENGINE, OVERWORLD, OVERWORLD, CONTROLLER, CONTROLLER) &&
                        !AirWarNativeControlsPolicy.linkIdentityMatches(true, false, true, true, OWNER, OWNER,
                                ENGINE, ENGINE, OVERWORLD, OVERWORLD, CONTROLLER, CONTROLLER) &&
                        !AirWarNativeControlsPolicy.linkIdentityMatches(true, true, false, true, OWNER, OWNER,
                                ENGINE, ENGINE, OVERWORLD, OVERWORLD, CONTROLLER, CONTROLLER),
                "a removed native link, unloaded endpoint or replaced engine is not current");
        check(!AirWarNativeControlsPolicy.linkIdentityMatches(true, true, true, true, OWNER, OTHER,
                        ENGINE, ENGINE, OVERWORLD, OVERWORLD, CONTROLLER, CONTROLLER) &&
                        !AirWarNativeControlsPolicy.linkIdentityMatches(true, true, true, true, OWNER, OWNER,
                                ENGINE, OTHER, OVERWORLD, OVERWORLD, CONTROLLER, CONTROLLER) &&
                        !AirWarNativeControlsPolicy.linkIdentityMatches(true, true, true, true, OWNER, OWNER,
                                ENGINE, ENGINE, OVERWORLD, NETHER, CONTROLLER, CONTROLLER) &&
                        !AirWarNativeControlsPolicy.linkIdentityMatches(true, true, true, true, OWNER, OWNER,
                                ENGINE, ENGINE, OVERWORLD, OVERWORLD, CONTROLLER, OTHER),
                "owner changes, engine replacement, dimension changes and controller replacement revoke a link");
        check(!AirWarNativeControlsPolicy.linkIdentityMatches(true, true, true, true,
                        OTHER, OWNER, OWNER, ENGINE, ENGINE, OVERWORLD, OVERWORLD, CONTROLLER, CONTROLLER),
                "a stored owner mismatch revokes a link even after both live endpoints transfer to the same owner");
    }

    private static void nativeControlConsistency() throws Exception {
        check(AirWarNativeControlsPolicy.manualControllerActionAllowed(true, false, false) &&
                        !AirWarNativeControlsPolicy.manualControllerActionAllowed(false, false, false) &&
                        !AirWarNativeControlsPolicy.manualControllerActionAllowed(true, true, false) &&
                        AirWarNativeControlsPolicy.mayRemoveNativeLink(true, true) &&
                        !AirWarNativeControlsPolicy.mayRemoveNativeLink(false, true),
                "an owner can stop with a partial set or remove a stale listed link, while start remains all-links strict");
        check(AirWarNativeControlsPolicy.currentEndpointMayAct(true, true, true) &&
                        !AirWarNativeControlsPolicy.currentEndpointMayAct(true, false, true) &&
                        !AirWarNativeControlsPolicy.currentEndpointMayAct(true, true, false),
                "partial shutdown can reach each current endpoint individually but never an unknown or foreign motor");
        check(AirWarNativeControlsPolicy.powerUpdateRequiresCompleteLinks(1) &&
                        !AirWarNativeControlsPolicy.powerUpdateRequiresCompleteLinks(0),
                "positive redstone power remains all-links strict while zero-power reduction may filter endpoints");
        check(AirWarNativeControlsPolicy.mayResolveLinkedEndpoint(true, true) &&
                        !AirWarNativeControlsPolicy.mayResolveLinkedEndpoint(false, true) &&
                        !AirWarNativeControlsPolicy.mayResolveLinkedEndpoint(true, false),
                "missing chunks and stale link records are rejected before querying native endpoints");
        check(AirWarNativeControlsPolicy.canAddLinkedEngine(63, false, true) &&
                        !AirWarNativeControlsPolicy.canAddLinkedEngine(64, false, true) &&
                        AirWarNativeControlsPolicy.canAddLinkedEngine(64, true, true) &&
                        !AirWarNativeControlsPolicy.canAddLinkedEngine(63, false, false),
                "the 64-link ceiling is checked before mutation while an existing registered position can be refreshed");

        long now = 9000;
        check(AirWarNativeControlsPolicy.controllerSessionMatches(true, true, true, true, true,
                        now, now - AirWarNativeControlsPolicy.CONTROLLER_SESSION_TTL_TICKS) &&
                        !AirWarNativeControlsPolicy.controllerSessionMatches(true, true, true, true, true,
                                now, now - AirWarNativeControlsPolicy.CONTROLLER_SESSION_TTL_TICKS - 1) &&
                        !AirWarNativeControlsPolicy.controllerSessionMatches(true, false, true, true, true, now, now) &&
                        !AirWarNativeControlsPolicy.controllerSessionMatches(true, true, true, true, false, now, now),
                "the five-minute idle session expires and still revokes on dimension or owner changes");
        check(AirWarNativeControlsPolicy.controllerSessionMatches(true, true, true, true, true, now + 1, now),
                "a successful server operation renews the bounded session activity time");
        var engineA = new BlockPos(21, 70, -8);
        var engineB = new BlockPos(22, 70, -8);
        check(AirWarNativeControlsPolicy.placementLinksMatch(List.of(engineA, engineB), List.of(engineA, engineB),
                        Set.of(engineA, engineB)) &&
                        !AirWarNativeControlsPolicy.placementLinksMatch(List.of(engineA, engineB),
                                List.of(engineA, engineB), Set.of(engineA)) &&
                        !AirWarNativeControlsPolicy.placementLinksMatch(List.of(engineA, engineB),
                                List.of(engineA, engineB), Set.of(engineA, new BlockPos(23, 70, -8))) &&
                        !AirWarNativeControlsPolicy.placementLinksMatch(List.of(engineA, engineA),
                                List.of(engineA, engineB), Set.of(engineA, engineB)),
                "placement confirmation requires the current native endpoints to match the selected identity snapshot exactly");

        String controls = Files.readString(Path.of("src/main/java/local/cmi/core/AirWarNativeControls.java"));
        String controllerMixin = Files.readString(Path.of("src/main/java/local/cmi/mixin/airwar/RocketDataLinkControllerAuthorizationMixin.java"));
        String launcherMixin = Files.readString(Path.of("src/main/java/local/cmi/mixin/airwar/AntiAircraftTargetAuthorizationMixin.java"));
        String main = Files.readString(Path.of("src/main/java/local/cmi/CreateMilitaryIntegration.java"));
        check(controls.contains("link.owner(), controllerOwner, engineOwner") &&
                        controllerMixin.contains("mayResolveControllerEndpoint") &&
                        controllerMixin.contains("mayResolveRedstoneEndpoint") &&
                        controllerMixin.contains("cmi$filterStopEndpoint") &&
                        controllerMixin.contains("cmi$filterRedstoneState") &&
                        launcherMixin.contains("boolean nativeAccepted = isTargetAllowed(target)") &&
                        launcherMixin.contains("mayLaunchTarget") &&
                        main.contains("AirWarNativeControls.observePlacementEvent(event)"),
                "production revalidates stored owners, filters shutdown endpoints, checks the native launch filter and observes final placement");
    }

    private static void placementLifecycle() throws Exception {
        var lifecycle = new AirWarPlacementLifecycle<String>();
        var controllerPosition = new BlockPos(4, 82, 9);
        var endpointPosition = new BlockPos(100, 70, 100);
        Object priorComponent = new Object();
        Object placedComponent = new Object();
        var key = new AirWarPlacementLifecycle.Key(OWNER, OVERWORLD.toString(), controllerPosition.asLong(),
                "create_the_air_wars:rocket_data_link", List.of(endpointPosition.asLong()),
                priorComponent, placedComponent);

        check(!lifecycle.stage(key, 100, "write-only", true, false) && lifecycle.size() == 0,
                "a successful placeBlock write alone cannot stage a placement before useOn returns successfully");
        check(!lifecycle.stage(key, 100, "rejected-useOn", false, true) &&
                        !lifecycle.stage(key, 100, "failed-block-write", false, false),
                "failed block writes and non-accepted useOn results cannot create pending authority");
        check(lifecycle.stage(key, 100, "candidate", true, true) && lifecycle.size() == 1,
                "the production lifecycle stages a value-only candidate after both original returns succeed");

        check(lifecycle.observe(OWNER, OVERWORLD.toString(), controllerPosition.asLong(),
                        "create_the_air_wars:rocket_data_link", new Object(), 100) == null && lifecycle.size() == 1,
                "a replacement controller cannot claim another component's pending placement");
        var confirmation = lifecycle.observe(OWNER, OVERWORLD.toString(), controllerPosition.asLong(),
                "create_the_air_wars:rocket_data_link", placedComponent, 100);
        check(confirmation != null && lifecycle.size() == 1,
                "the matching event emitted after useOn observes, but does not yet commit, the candidate");
        check("candidate".equals(lifecycle.complete(confirmation, 101)) && lifecycle.size() == 0 &&
                        lifecycle.complete(confirmation, 101) == null,
                "deferred finalization consumes one exact confirmation once after event dispatch");

        check(lifecycle.stage(key, 200, "cancelled", true, true), "a second independent placement can stage");
        var cancelled = lifecycle.observe(OWNER, OVERWORLD.toString(), controllerPosition.asLong(),
                "create_the_air_wars:rocket_data_link", placedComponent, 200);
        check("cancelled".equals(lifecycle.cancel(cancelled)) && lifecycle.complete(cancelled, 201) == null,
                "event cancellation and exception cleanup revoke the one-use confirmation");

        check(lifecycle.stage(key, 300, "event-absent", true, true) &&
                        lifecycle.expire(OWNER, 302) == null &&
                        "event-absent".equals(lifecycle.expire(OWNER, 303)) && lifecycle.size() == 0,
                "an eventless candidate expires after the bounded two-tick window");

        check(lifecycle.stage(key, 400, "unload", true, true) &&
                        lifecycle.removeIf(pending -> pending.dimension().equals(OVERWORLD.toString()) &&
                                pending.relatedPositions().contains(endpointPosition.asLong())).equals(List.of("unload")) &&
                        lifecycle.size() == 0,
                "unloading either selected engine or controller invalidates the transient placement context");
        check(lifecycle.stage(key, 450, "server-stop", true, true) &&
                        lifecycle.clear().equals(List.of("server-stop")) && lifecycle.size() == 0,
                "server shutdown clears any remaining one-use candidate");

        var capped = new AirWarPlacementLifecycle<String>();
        boolean fullAccepted = true;
        for (int index = 0; index < AirWarPlacementLifecycle.MAX_PENDING; index++) {
            UUID player = UUID.nameUUIDFromBytes(("player-" + index).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            var candidateKey = new AirWarPlacementLifecycle.Key(player, OVERWORLD.toString(), index,
                    "create_the_air_wars:rocket_data_link", List.of(), null, new Object());
            fullAccepted &= capped.stage(candidateKey, 500, "bounded", true, true);
        }
        var overflowKey = new AirWarPlacementLifecycle.Key(UUID.nameUUIDFromBytes("overflow".getBytes(
                java.nio.charset.StandardCharsets.UTF_8)), OVERWORLD.toString(), 1000,
                "create_the_air_wars:rocket_data_link", List.of(), null, new Object());
        check(fullAccepted && capped.size() == AirWarPlacementLifecycle.MAX_PENDING &&
                        !capped.stage(overflowKey, 500, "overflow", true, true),
                "the pending registry enforces its hard size bound rather than relying on eventual expiry");

        String controls = Files.readString(Path.of("src/main/java/local/cmi/core/AirWarNativeControls.java"));
        String integration = Files.readString(Path.of("src/main/java/local/cmi/CreateMilitaryIntegration.java"));
        String itemMixin = Files.readString(Path.of("src/main/java/local/cmi/mixin/airwar/RocketDataLinkItemAuthorizationMixin.java"));
        int finishStart = controls.indexOf("public static void finishPlaceBlock(");
        int finishEnd = controls.indexOf("private static boolean isDataLinkBlock(", finishStart);
        String provisional = finishStart >= 0 && finishEnd > finishStart
                ? controls.substring(finishStart, finishEnd) : "";
        int resultGateAt = provisional.indexOf("if (!placed ||");
        int nativeSnapshotAt = provisional.indexOf("List<BlockPos> nativePositions =", resultGateAt);
        String failedWriteGate = resultGateAt >= 0 && nativeSnapshotAt > resultGateAt
                ? provisional.substring(resultGateAt, nativeSnapshotAt) : "";
        int discardStart = controls.indexOf("private static void discardProvisionalPlacement(");
        int discardEnd = controls.indexOf("private static boolean allSelectedEndpointsCurrentOrEmpty(", discardStart);
        String discardMethod = discardStart >= 0 && discardEnd > discardStart
                ? controls.substring(discardStart, discardEnd) : "";
        check(!failedWriteGate.isEmpty() && !failedWriteGate.contains("clearNativeLinks") &&
                        discardMethod.contains("candidate.controller() == candidate.previousComponent()") &&
                        discardMethod.contains("level.getBlockEntity(position) != candidate.controller()"),
                "a failed initial write cannot clear a pre-existing/replacement component; cleanup is bound to the exact new instance");
        check(provisional.contains("placementCandidate = new PlacementCandidate") &&
                        !provisional.contains("capturePlacedLandComponent") &&
                        !provisional.contains("writeSelectedPlacementLinks") &&
                        controls.contains("PENDING_PLACEMENTS.stage") &&
                        controls.contains("PENDING_PLACEMENTS.complete") &&
                        controls.contains("for (PlacementCandidate candidate : PENDING_PLACEMENTS.clear())") &&
                        integration.contains("AirWarNativeControls.confirmPlacement(confirmation,event,expectedInstance,identityCaptured)") &&
                        integration.contains("!AirWarNativeControls.isDataLinkController(expectedInstance)") &&
                        itemMixin.contains("AirWarNativeControls.finishToolUseOn(token, result)"),
                "production keeps provisional placement non-authorizing and commits only after useOn, the later event, and deferred validation");
    }

    private static void optionalIntegrationStructure() throws Exception {
        String mixins = Files.readString(Path.of("src/main/resources/cmi.mixins.json"));
        String ownerPolicy = Files.readString(Path.of("src/main/java/local/cmi/core/NativeComponentOwnershipPolicy.java"));
        String main = Files.readString(Path.of("src/main/java/local/cmi/CreateMilitaryIntegration.java"));
        String dataLink = Files.readString(Path.of("src/main/java/local/cmi/core/AirWarNativeControls.java"));
        check(mixins.contains("airwar.AntiAircraftUpdateAuthorizationMixin") &&
                        mixins.contains("airwar.RocketDataLinkControllerAuthorizationMixin") &&
                        mixins.contains("airwar.AirWarValueSettingsAuthorizationMixin"),
                "the exact optional packet, controller and inherited Create control guards are registered");
        check(ownerPolicy.contains("supportsPlacementCapture(component.getClass())") &&
                        ownerPolicy.contains("supportsPlacementCaptureId(key.toString())"),
                "Air War placement support is keyed by exact registry identity rather than optional classes");
        check(main.contains("AirWarNativeControls.initializePlacedIdentity(expectedInstance,placer.getUUID())") &&
                        main.contains("AirWarNativeControls::tickPlayer") &&
                        main.contains("AirWarNativeControls.onChunkUnload") && main.contains("AirWarNativeControls.clearAll()"),
                "placement identity and transient sessions follow placement, player, chunk and server lifecycles");
        check(dataLink.contains("NativeConfigurationService.authorize") &&
                        dataLink.contains("MountedBlockReference.world") && dataLink.contains("level.hasChunkAt(pos)") &&
                        !dataLink.contains("NativeRadarNetworkBinding"),
                "native control checks use the current owner, dimension and loaded endpoints without radar-network reuse");
    }

    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }
}
