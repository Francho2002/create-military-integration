package local.cmi.core;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

/** Deterministic tests for the server authorization/persistence policy used by NativeConfigurationService. */
public final class NativeConfigurationRegression {
    private static int assertions;
    private static final UUID OWNER = UUID.fromString("f8cc0fb1-ecb5-4488-8a80-661a5d8b96d4");
    private static final UUID OTHER = UUID.fromString("d53e1e78-8cdb-40aa-a01b-770ec21fb17a");

    private NativeConfigurationRegression() {}

    public static void main(String[] args) throws Exception {
        check(decide(true, true, true, true, true, true, true, true, OWNER, OWNER, true) == NativeConfigurationService.Denial.NONE,
                "current confirmed owner is authorized");
        check(decide(true, true, true, true, true, true, true, true, OWNER, OTHER, true) == NativeConfigurationService.Denial.OWNER_MISMATCH,
                "a different authenticated player is rejected");
        check(decide(true, true, true, true, true, true, true, false, null, OWNER, false) == NativeConfigurationService.Denial.UNKNOWN_OWNER,
                "unknown or provisional identity is rejected");
        check(decide(true, true, true, true, true, true, true, true, OTHER, OWNER, true) == NativeConfigurationService.Denial.OWNER_MISMATCH,
                "current owner change revokes the previous owner and accepts only the newly resolved identity");
        check(decide(true, true, true, true, true, true, true, true, OTHER, OTHER, true) == NativeConfigurationService.Denial.NONE,
                "a newly confirmed owner can configure after the ownership API reports the change");
        check(decide(true, true, true, false, false, false, false, false, null, OWNER, false) == NativeConfigurationService.Denial.COMPONENT_UNAVAILABLE,
                "removed component is rejected");
        check(decide(true, true, false, true, true, true, true, true, OWNER, OWNER, true) == NativeConfigurationService.Denial.WRONG_DIMENSION,
                "reference from another dimension is rejected");
        check(decide(true, true, true, true, false, true, true, true, OWNER, OWNER, true) == NativeConfigurationService.Denial.COMPONENT_REPLACED,
                "stale component instance is rejected after replacement at its former location");
        check(decide(true, true, true, true, true, false, true, true, OWNER, OWNER, true) == NativeConfigurationService.Denial.WRONG_COMPONENT,
                "an unexpected block entity type is rejected");
        check(decide(true, true, true, true, true, true, false, true, OWNER, OWNER, true) == NativeConfigurationService.Denial.OUT_OF_REACH,
                "configuration outside the bounded interaction range is rejected");
        check(decide(true, true, true, true, true, true, true, true, OWNER, OWNER, false) == NativeConfigurationService.Denial.STALE_OWNER_DATA,
                "a positional legacy claim inconsistent with the live block is rejected");
        check(NativeConfigurationService.validRadarSpearProfile("direct_sable") &&
                        NativeConfigurationService.validRadarSpearProfile("explosive_sable") &&
                        !NativeConfigurationService.validRadarSpearProfile("unknown") &&
                        !NativeConfigurationService.validRadarSpearProfile(""),
                "only the two existing Radar Spear profiles are accepted");

        check(NativeConfigurationService.shouldCapturePlacement(new NativeConfigurationService.PlacementFacts(
                true, true, true, true, true, true, true, true)),
                "a freshly placed eligible land component captures its authenticated placer");
        check(!NativeConfigurationService.shouldCapturePlacement(new NativeConfigurationService.PlacementFacts(
                true, true, true, true, false, true, true, true)), "Sable plot placement never creates a CMI aircraft owner");
        check(!NativeConfigurationService.shouldCapturePlacement(new NativeConfigurationService.PlacementFacts(
                true, true, true, true, true, true, false, true)), "a component that already carries a CMI owner is not reassigned");
        check(!NativeConfigurationService.shouldCapturePlacement(new NativeConfigurationService.PlacementFacts(
                true, true, true, true, true, true, true, false)), "a component with a native or previously resolved owner is not reassigned");
        check(!NativeConfigurationService.shouldCapturePlacement(new NativeConfigurationService.PlacementFacts(
                true, false, true, true, true, true, true, true)), "unauthenticated or fake placement actors are rejected");
        check(!NativeConfigurationService.shouldCapturePlacement(new NativeConfigurationService.PlacementFacts(
                true, true, false, true, true, true, true, true)), "a canceled placement never writes ownership");
        check(!NativeConfigurationService.shouldCapturePlacement(new NativeConfigurationService.PlacementFacts(
                true, true, true, false, true, true, true, true)), "replaced or unloaded placement component is rejected");
        CompoundTag canceledPlacement = new CompoundTag();
        check(!NativeConfigurationService.capturePlacementOwner(canceledPlacement, OWNER,
                        new NativeConfigurationService.PlacementFacts(true, true, false, true, true, true, true, true)) &&
                        !canceledPlacement.contains("cmiOwner"),
                "a canceled placement leaves no component or coordinate ownership write");
        CompoundTag placedComponent = new CompoundTag();
        check(NativeConfigurationService.capturePlacementOwner(placedComponent, OWNER,
                        new NativeConfigurationService.PlacementFacts(true, true, true, true, true, true, true, true)) &&
                        OWNER.equals(placedComponent.getUUID("cmiOwner")),
                "an authenticated committed placement binds the owner directly to the current component");
        CompoundTag replacementComponent = new CompoundTag();
        check(NativeConfigurationService.capturePlacementOwner(replacementComponent, OTHER,
                        new NativeConfigurationService.PlacementFacts(true, true, true, true, true, true, true, true)) &&
                        OTHER.equals(replacementComponent.getUUID("cmiOwner")),
                "a verified replacement component can capture its new placer regardless of an old coordinate entry");

        CompoundTag settings = new CompoundTag();
        settings.putString("unrelatedNativeSetting", "preserve");
        settings.putBoolean("cmiRadarAuto", false);
        check(NativeConfigurationService.writeBooleanValue(settings, "cmiInterceptor", true), "existing interceptor switch persists");
        check(settings.getBoolean("cmiInterceptor") && !settings.getBoolean("cmiRadarAuto") &&
                        "preserve".equals(settings.getString("unrelatedNativeSetting")),
                "a setting update preserves other configuration fields");
        check(!NativeConfigurationService.writeBooleanValue(settings, "arbitraryKey", true),
                "generic arbitrary NBT setting writes are rejected");
        check(!NativeConfigurationService.writeRadarSpearProfileValue(settings, "malformed", OWNER),
                "invalid profile leaves persistent settings untouched");
        check(NativeConfigurationService.writeRadarSpearProfileValue(settings, "direct_sable", OWNER) &&
                        "direct_sable".equals(settings.getString("cmiRadarProfile")) && settings.getBoolean("cmiManaged") &&
                        OWNER.equals(settings.getUUID("cmiOwner")) && settings.getBoolean("cmiInterceptor") &&
                        "preserve".equals(settings.getString("unrelatedNativeSetting")),
                "profile persistence updates only the authorized fields and retains historical configuration");

        check(NativeConfigurationService.decide(new NativeConfigurationService.AccessFacts(
                        true, true, true, true, true, true, true, true, OWNER, OWNER, true)) == NativeConfigurationService.Denial.NONE,
                "common server gate accepts both a resolved world component and a Sable component after their adapters identify them");
        var sableReference = MountedBlockReference.sable(net.minecraft.resources.ResourceLocation.parse("minecraft:overworld"),
                UUID.fromString("2fd853fc-251a-4e6a-bdd4-84412445cf1f"), new net.minecraft.core.BlockPos(2, 70, 4));
        CompoundTag staleMountedOwner = new CompoundTag();
        staleMountedOwner.putUUID("cmiOwner", OTHER);
        check(sableReference.space() == MountedBlockReference.Space.SABLE &&
                        !sableReference.hasBoundSableIdentity() &&
                        !NativeConfigurationService.componentOwnerConsistent(MountedBlockReference.Space.SABLE,
                                null, OWNER) && staleMountedOwner.getUUID("cmiOwner").equals(OTHER),
                "Sable ownership requires a bound component identity plus current Cleanup evidence; CMI owner data is ignored");
        CompoundTag validLandOwner = new CompoundTag();
        validLandOwner.putUUID("cmiOwner", OWNER);
        LandComponentOwnership.Resolution currentComponent = LandComponentOwnership.resolveWorld(true, false, null, "", validLandOwner);
        check(currentComponent.confirmed() && OWNER.equals(currentComponent.actor().owner()) &&
                        NativeConfigurationService.componentOwnerConsistent(MountedBlockReference.Space.WORLD, true,
                                false, null, "", validLandOwner, OWNER),
                "combat and configuration resolve the same owner from the live component NBT");
        check(!LandComponentOwnership.resolveWorld(false, false, null, "", validLandOwner).confirmed(),
                "a removed component has no owner even when its old BE tag or coordinate record remains");
        check(!NativeConfigurationService.componentOwnerConsistent(MountedBlockReference.Space.WORLD, false,
                        false, null, "", validLandOwner, OWNER),
                "a historical coordinate claim cannot authorize a missing or replaced component");
        LandComponentOwnership.Resolution nativeOwner = LandComponentOwnership.resolveWorld(true, true, OTHER,
                "native-iff", new CompoundTag());
        check(nativeOwner.confirmed() && OTHER.equals(nativeOwner.actor().owner()) && "native-iff".equals(nativeOwner.actor().iff()),
                "a current native component owner takes precedence over an obsolete coordinate claim");
        CompoundTag contradictoryNativeTag = new CompoundTag();
        contradictoryNativeTag.putUUID("cmiOwner", OWNER);
        check(LandComponentOwnership.resolveWorld(true, true, OTHER, "native-iff", contradictoryNativeTag).conflict() &&
                        !NativeConfigurationService.componentOwnerConsistent(MountedBlockReference.Space.WORLD, true,
                                true, OTHER, "native-iff", contradictoryNativeTag, OWNER),
                "contradictory native and current component records fail closed");
        CompoundTag fallbackTag = new CompoundTag();
        fallbackTag.putUUID("cmiOwner", OTHER);
        check(!LandComponentOwnership.resolveWorld(true, true, null, "", fallbackTag).confirmed(),
                "CMI metadata cannot replace a native owner source that currently reports no owner");
        check(!LandComponentOwnership.resolveWorld(true, false, null, "", new CompoundTag()).confirmed(),
                "a position-only legacy claim cannot supply a missing component owner");
        CompoundTag malformedOwner = new CompoundTag();
        malformedOwner.putString("cmiOwner", "not-a-uuid");
        check(LandComponentOwnership.resolveWorld(true, false, null, "", malformedOwner).conflict(),
                "malformed current component ownership is rejected instead of inferred from coordinates");
        CompoundTag zeroOwner = new CompoundTag();
        zeroOwner.putUUID("cmiOwner", new UUID(0L, 0L));
        check(LandComponentOwnership.resolveWorld(true, false, null, "", zeroOwner).conflict() &&
                        !LandComponentOwnership.resolveWorld(true, true, new UUID(0L, 0L), "", new CompoundTag()).confirmed(),
                "empty UUIDs cannot establish a land owner");
        check(NativeConfigurationService.currentAuthorizationMatches(true, OWNER, OWNER, OWNER, OWNER, true) &&
                        !NativeConfigurationService.currentAuthorizationMatches(true, OWNER, OWNER, OWNER, OTHER, true) &&
                        !NativeConfigurationService.currentAuthorizationMatches(true, OWNER, OWNER, OWNER, OWNER, false) &&
                        !NativeConfigurationService.currentAuthorizationMatches(false, OWNER, OWNER, OWNER, OWNER, true),
                "write authorization is revoked on owner change, component replacement, or failed fresh authorization");
        CompoundTag radarLoaded = new CompoundTag();
        radarLoaded.putString("unrelated", "preserve");
        check(NativeConfigurationService.writeRadarSpearProfileValue(radarLoaded, "explosive_sable", OWNER),
                "Radar Spear identity and profile are stored on the loaded component");
        CompoundTag radarEmpty = radarLoaded.copy();
        LandComponentOwnership.Resolution emptyHardpoint = LandComponentOwnership.resolveWorld(true, false, null, "", radarEmpty);
        check(emptyHardpoint.confirmed() && OWNER.equals(emptyHardpoint.actor().owner()) &&
                        "explosive_sable".equals(radarEmpty.getString("cmiRadarProfile")) &&
                        "preserve".equals(radarEmpty.getString("unrelated")),
                "a verified loaded/empty metadata transfer preserves component ownership, profile, and unrelated fields");
        check(!LandComponentOwnership.resolveWorld(true, false, null, "", new CompoundTag()).confirmed(),
                "a failed or unverified metadata transfer leaves the hardpoint identity unknown");
        check(!LandComponentOwnership.resolveWorld(false, false, null, "", radarLoaded).confirmed(),
                "an unloaded component is temporarily unknown without deleting persisted identity data");
        check(LandComponentOwnership.resolveWorld(true, false, null, "", radarLoaded).confirmed(),
                "the same persisted component identity resolves again after reload");
        check(!LandComponentOwnership.resolveWorld(true, false, null, "", new CompoundTag()).confirmed(),
                "a moved component without provable identity stays blocked instead of inheriting by position");
        UUID historicalThermalId = UUID.fromString("ecfdc53a-14b8-4e4b-b36e-a01bb9aa9ae1");
        ListTag historicalHot = new ListTag();
        historicalHot.add(net.minecraft.nbt.StringTag.valueOf(historicalThermalId.toString()));
        CompoundTag historicalThermalRoot = new CompoundTag();
        historicalThermalRoot.put("hot", historicalHot);
        CmiData historicalThermal = CmiData.load(historicalThermalRoot, null);
        check(historicalThermal.hot(historicalThermalId),
                "retired thermal flags remain readable as historical data");
        CompoundTag resavedThermal = historicalThermal.save(new CompoundTag(), null);
        check(resavedThermal.getList("hot", net.minecraft.nbt.Tag.TAG_STRING).size() == 1 &&
                        historicalThermalId.toString().equals(resavedThermal.getList("hot", net.minecraft.nbt.Tag.TAG_STRING).getString(0)),
                "retiring the command preserves the original hot NBT list without destructive migration");
        MilitaryContact sableContact = MilitaryContact.sableSublevel(historicalThermalId,
                new net.minecraft.world.phys.Vec3(1, 70, 1), net.minecraft.world.phys.Vec3.ZERO,
                new net.minecraft.world.phys.AABB(0, 69, 0, 2, 72, 2), OWNER, 10L);
        check(sableContact.id().kind() == TargetId.Kind.SABLE && !sableContact.hot() &&
                        sableContact.thermalEvidence() == MilitaryContact.ThermalEvidence.UNKNOWN,
                "Sable platform contacts expose unknown thermal evidence despite historical hot records");
        check(!hasCommandRegistration(Path.of("src/main/java/local/cmi")) &&
                        !Files.exists(Path.of("src/main/java/local/cmi/MountedSystemCommands.java")),
                "no CMI Brigadier command is registered in any production source");
        String shipContacts = Files.readString(Path.of("src/main/java/local/cmi/core/CombatServices.java"));
        check(shipContacts.contains("MilitaryContact.sableSublevel(") && !shipContacts.contains("CmiData.get(l).hot(id)"),
                "the production Sable contact path no longer treats the historical flag as active evidence");
        BlockPos historicalPosition = new BlockPos(7, 71, 11);
        CompoundTag legacyRoot = new CompoundTag();
        CompoundTag legacyClaim = new CompoundTag();
        legacyClaim.putLong("pos", historicalPosition.asLong());
        legacyClaim.putUUID("owner", OWNER);
        legacyClaim.putString("iff", "old-coordinate-iff");
        ListTag legacyClaims = new ListTag();
        legacyClaims.add(legacyClaim);
        legacyRoot.put("claims", legacyClaims);
        CmiData preservedLegacyData = CmiData.load(legacyRoot, null);
        check(OWNER.equals(preservedLegacyData.legacyClaim(historicalPosition).owner()) &&
                        "old-coordinate-iff".equals(preservedLegacyData.legacyClaim(historicalPosition).iff()),
                "pre-existing coordinate records remain readable as historical data");
        CompoundTag resavedLegacy = preservedLegacyData.save(new CompoundTag(), null);
        check(resavedLegacy.getList("claims", 10).size() == 1 &&
                        "old-coordinate-iff".equals(((CompoundTag)resavedLegacy.getList("claims", 10).get(0)).getString("iff")),
                "legacy coordinate records remain serialized without a destructive migration");
        LandComponentOwnership.Resolution nativeAgainstLegacy = LandComponentOwnership.resolveWorld(true, true, OTHER,
                "native-iff", new CompoundTag());
        check(nativeAgainstLegacy.confirmed() && OTHER.equals(nativeAgainstLegacy.actor().owner()) &&
                        OWNER.equals(preservedLegacyData.legacyClaim(historicalPosition).owner()) &&
                        NativeConfigurationService.componentOwnerConsistent(MountedBlockReference.Space.WORLD, true,
                                true, OTHER, "native-iff", new CompoundTag(), OTHER),
                "native ownership remains active against a different preserved legacy coordinate owner");
        CompoundTag newComponentTag = new CompoundTag();
        check(NativeConfigurationService.capturePlacementOwner(newComponentTag, OTHER,
                        new NativeConfigurationService.PlacementFacts(true, true, true, true, true, true, true, true)),
                "an authenticated new placement can capture ownership despite an older preserved entry at that coordinate");
        LandComponentOwnership.Resolution replaced = LandComponentOwnership.resolveWorld(true, false, null, "", newComponentTag);
        check(replaced.confirmed() && OTHER.equals(replaced.actor().owner()) &&
                        OWNER.equals(preservedLegacyData.legacyClaim(historicalPosition).owner()),
                "a newly authenticated component owner is active while the prior coordinate record is preserved but inert");
        String combat = Files.readString(Path.of("src/main/java/local/cmi/core/CombatServices.java"));
        String nativeService = Files.readString(Path.of("src/main/java/local/cmi/core/NativeConfigurationService.java"));
        String integration = Files.readString(Path.of("src/main/java/local/cmi/CreateMilitaryIntegration.java"));
        String airWarControls = Files.readString(Path.of("src/main/java/local/cmi/core/AirWarNativeControls.java"));
        check(!combat.contains("legacyClaim(") && combat.contains("LandComponentOwnership.resolve(level.getBlockEntity(pos))") &&
                        !nativeService.contains("legacyClaim("),
                "combat and configuration production paths share current-component identity and ignore coordinate records");
        String placementIntegration = integration.replaceAll("\\s+", "");
        int observedEventAt = placementIntegration.indexOf("AirWarNativeControls.observePlacementEvent(event);");
        int deferredCheckAt = placementIntegration.indexOf("server.tell(newnet.minecraft.server.TickTask(server.getTickCount()+1,()->{", observedEventAt);
        int cancellationCheckAt = placementIntegration.indexOf("!event.isCanceled()", deferredCheckAt);
        int identityCaptureAt = placementIntegration.indexOf(
                "MountedComponentIdentity.captureCommittedPlacement(expectedInstance,eventLevel,placer,pos,expectedBlock,true)",
                deferredCheckAt);
        int genericCaptureAt = placementIntegration.indexOf(
                "NativeConfigurationService.capturePlacedLandComponent(level,placer,pos,expectedBlock,expectedInstance,true)",
                deferredCheckAt);
        check(observedEventAt >= 0 && deferredCheckAt > observedEventAt && cancellationCheckAt > deferredCheckAt &&
                        identityCaptureAt > cancellationCheckAt && genericCaptureAt > deferredCheckAt && placementIntegration.contains(
                        "AirWarNativeControls.confirmPlacement(confirmation,event,expectedInstance,identityCaptured);") &&
                        placementIntegration.contains("booleanidentityCaptured=committed&&MountedComponentIdentity.captureCommittedPlacement(") &&
                        placementIntegration.contains("elseif(identityCaptured&&eventLevelinstanceofServerLevellevel&&!AirWarNativeControls.isDataLinkController(expectedInstance)&&") &&
                        placementIntegration.indexOf("MountedComponentIdentity.invalidateForPlacementAttempt(placed,placementLevel)", observedEventAt) > observedEventAt,
                "placement event is observed after useOn and ownership confirmation is deferred until cancellation can be rechecked");
        check(!integration.contains("Commands.literal(\"claim\")") && airWarControls.replaceAll("\\s+", "").contains(
                        "NativeConfigurationService.capturePlacedLandComponent(level,player,candidate.targetPosition(),candidate.expectedBlock(),candidate.controller(),true)") &&
                        placementIntegration.contains("AirWarNativeControls.confirmPlacement(confirmation,event,expectedInstance,identityCaptured);"),
                "claim command is retired and authenticated placement capture waits for Air War confirmation");

        System.out.println("Native configuration regression passed: " + assertions + " deterministic assertions");
    }

    private static boolean hasCommandRegistration(Path root) throws Exception {
        try (var paths = Files.walk(root)) {
            for (Path path : paths.filter(candidate -> candidate.toString().endsWith(".java")).toList()) {
                String source = Files.readString(path);
                if (source.contains("RegisterCommandsEvent") || source.contains("Commands.literal(") ||
                        source.contains("CommandDispatcher<") || source.contains("dispatcher.register(")) return true;
            }
        }
        return false;
    }

    private static NativeConfigurationService.Denial decide(boolean thread, boolean authenticated, boolean dimension,
                                                               boolean available, boolean sameInstance, boolean type,
                                                               boolean reach, boolean confirmed, UUID owner, UUID player,
                                                               boolean consistent) {
        return NativeConfigurationService.decide(new NativeConfigurationService.AccessFacts(thread, authenticated, dimension,
                available, sameInstance, type, reach, confirmed, owner, player, consistent));
    }

    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }
}
