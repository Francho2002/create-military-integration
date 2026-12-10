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
        optionalIntegrationStructure();
        System.out.println("Air War native integration regression passed: " + assertions + " assertions");
    }

    private static void placementAndIdentity() {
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
        check(AirWarNativeControlsPolicy.placementEventAccepted(true, true, false, true, true, true) &&
                        !AirWarNativeControlsPolicy.placementEventAccepted(true, true, true, true, true, true) &&
                        !AirWarNativeControlsPolicy.placementEventAccepted(true, false, false, true, true, true) &&
                        !AirWarNativeControlsPolicy.placementEventAccepted(false, true, false, true, true, true),
                "ownership capture requires final non-cancelled NeoForge placement, not merely an initial block write");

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
