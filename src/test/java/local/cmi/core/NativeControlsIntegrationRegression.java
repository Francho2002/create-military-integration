package local.cmi.core;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

/** Deterministic policy and production-wiring regression; it does not start Minecraft. */
public final class NativeControlsIntegrationRegression {
    private static int assertions;
    private static final UUID OWNER = UUID.fromString("5f4f3141-979e-4e11-8ea8-cb274d123841");
    private static final UUID OTHER = UUID.fromString("dc455626-a3d2-4835-8a19-2081ffbe2abd");
    private static final ResourceLocation DIM = ResourceLocation.parse("minecraft:overworld");
    private static final BlockPos CONTROLLER = new BlockPos(11, 70, -4);

    private NativeControlsIntegrationRegression() {}

    public static void main(String[] args) throws Exception {
        check(NativeConfigurationService.decide(new NativeConfigurationService.AccessFacts(true, true, true, true, true,
                        true, true, true, OWNER, OWNER, true)) == NativeConfigurationService.Denial.NONE,
                "a confirmed component owner can configure without any OP permission input");
        check(NativeConfigurationService.decide(new NativeConfigurationService.AccessFacts(true, true, true, true, true,
                        true, true, true, OWNER, OTHER, true)) == NativeConfigurationService.Denial.OWNER_MISMATCH,
                "a non-owner is denied by the production authorization gate");
        check(!NativeConfigurationService.currentAuthorizationMatches(true, OWNER, OWNER, OWNER, OTHER, true),
                "an owner change between endpoint selection and final write invalidates the authorization");
        check(!NativeConfigurationService.currentAuthorizationMatches(true, OWNER, OWNER, OWNER, OWNER, false),
                "a replaced block entity invalidates the authorization");
        check(NativeControlsPolicy.validCiwsSetting(0, 0) && NativeControlsPolicy.validCiwsSetting(0, 1) &&
                        !NativeControlsPolicy.validCiwsSetting(1, 1) && !NativeControlsPolicy.validCiwsSetting(0, 2),
                "Create value settings accept only the two declared CIWS states");
        CompoundTag spear = new CompoundTag();
        check(NativeControlsPolicy.nextRadarSpearMode(spear) == NativeControlsPolicy.RadarSpearMode.DIRECT_SABLE,
                "a new hardpoint advances from native Warium mode to the first existing managed profile");
        spear.putBoolean("cmiManaged", true);
        spear.putString("cmiRadarProfile", "direct_sable");
        check(NativeControlsPolicy.nextRadarSpearMode(spear) == NativeControlsPolicy.RadarSpearMode.EXPLOSIVE_SABLE,
                "profile cycling preserves the existing direct Sable profile");
        spear.putString("cmiRadarProfile", "explosive_sable");
        check(NativeControlsPolicy.nextRadarSpearMode(spear) == NativeControlsPolicy.RadarSpearMode.NATIVE,
                "the profile cycle can return to native Warium management");
        spear.putBoolean("cmiRadarAuto", true);
        check(NativeControlsPolicy.nextRadarSpearMode(spear) == NativeControlsPolicy.RadarSpearMode.LOCKED,
                "profile changes are refused while Radar Spear automatic mode is active");
        spear.putBoolean("cmiRadarAuto", false);
        spear.putString("unrelated", "preserved");
        check(NativeConfigurationService.writeRadarSpearProfileValue(spear, "direct_sable", OWNER) &&
                        spear.getBoolean("cmiManaged") && spear.getUUID("cmiOwner").equals(OWNER) &&
                        spear.getString("unrelated").equals("preserved"),
                "server profile persistence retains unrelated NBT while writing only the supported profile");
        check(!NativeConfigurationService.writeRadarSpearProfileValue(spear, "unlisted", OWNER),
                "unsupported profiles are rejected");
        CompoundTag interceptor = new CompoundTag();
        interceptor.putString("unrelated", "preserved");
        check(NativeConfigurationService.writeBooleanValue(interceptor, "cmiInterceptor", true) &&
                        interceptor.getBoolean("cmiInterceptor") && interceptor.getString("unrelated").equals("preserved") &&
                        !NativeConfigurationService.writeBooleanValue(interceptor, "arbitraryNbt", true),
                "interceptor setting writes are typed, allowlisted and preserve unrelated data");

        check(NativeControlsPolicy.pendingLinkMatches(OWNER, OWNER, DIM, DIM, CONTROLLER, CONTROLLER, 40, 80),
                "the native Data Link selection accepts its authenticated same-dimension endpoint within its short-lived session");
        check(!NativeControlsPolicy.pendingLinkMatches(OWNER, OWNER, DIM, DIM, CONTROLLER, CONTROLLER, 81, 80) &&
                        !NativeControlsPolicy.pendingLinkMatches(OTHER, OWNER, DIM, DIM, CONTROLLER, CONTROLLER, 40, 80) &&
                        !NativeControlsPolicy.pendingLinkMatches(OWNER, OWNER, DIM, ResourceLocation.parse("minecraft:the_nether"),
                                CONTROLLER, CONTROLLER, 40, 80),
                "expired, cross-player and cross-dimension Data Link selections are rejected");
        check(NativeControlsPolicy.pendingLinkSessionMatches(OWNER, OWNER, DIM, DIM, CONTROLLER, CONTROLLER,
                        40, 80, true, true, true),
                "a pending link session requires and accepts its original player, hand, stack, item and controller");
        check(!NativeControlsPolicy.pendingLinkSessionMatches(OWNER, OWNER, DIM, DIM, CONTROLLER, CONTROLLER,
                        40, 80, false, true, true) &&
                        !NativeControlsPolicy.pendingLinkSessionMatches(OWNER, OWNER, DIM, DIM, CONTROLLER, CONTROLLER,
                                40, 80, true, false, true) &&
                        !NativeControlsPolicy.pendingLinkSessionMatches(OWNER, OWNER, DIM, DIM, CONTROLLER, CONTROLLER,
                                40, 80, true, true, false) &&
                        !NativeControlsPolicy.pendingLinkSessionMatches(OWNER, OWNER, DIM, DIM, CONTROLLER, CONTROLLER,
                                81, 80, true, true, true),
                "changed hand/stack/tool and expired link sessions are rejected");
        check(NativeControlsPolicy.canCaptureDataLink(false, false, false) &&
                        !NativeControlsPolicy.canCaptureDataLink(true, false, false) &&
                        !NativeControlsPolicy.canCaptureDataLink(false, true, false) &&
                        !NativeControlsPolicy.canCaptureDataLink(false, false, true),
                "cancelled or denied block/item events cannot start a native link session");
        check(NativeControlsPolicy.canHandleBlockControl(false, false, false,
                        net.minecraft.world.InteractionHand.MAIN_HAND) &&
                        !NativeControlsPolicy.canHandleBlockControl(true, false, false,
                                net.minecraft.world.InteractionHand.MAIN_HAND) &&
                        !NativeControlsPolicy.canHandleBlockControl(false, true, false,
                                net.minecraft.world.InteractionHand.MAIN_HAND) &&
                        !NativeControlsPolicy.canHandleBlockControl(false, false, true,
                                net.minecraft.world.InteractionHand.MAIN_HAND) &&
                        !NativeControlsPolicy.canHandleBlockControl(false, false, false,
                                net.minecraft.world.InteractionHand.OFF_HAND),
                "contextual mutations accept only one uncancelled main-hand interaction");
        check(NativeControlsPolicy.exactSingleRadarNetwork(DIM, DIM, CONTROLLER, CONTROLLER,
                        new BlockPos(12, 70, -4), List.of(new BlockPos(12, 70, -4))) &&
                        !NativeControlsPolicy.exactSingleRadarNetwork(DIM, DIM, CONTROLLER, new BlockPos(99, 70, 2),
                                new BlockPos(12, 70, -4), List.of(new BlockPos(12, 70, -4))) &&
                        !NativeControlsPolicy.exactSingleRadarNetwork(DIM, DIM, CONTROLLER, CONTROLLER,
                                new BlockPos(12, 70, -4), List.of()) &&
                        !NativeControlsPolicy.exactSingleRadarNetwork(DIM, DIM, CONTROLLER, CONTROLLER,
                                new BlockPos(12, 70, -4), List.of(new BlockPos(12, 70, -4), new BlockPos(13, 70, -4))) &&
                        !NativeControlsPolicy.exactSingleRadarNetwork(DIM, ResourceLocation.parse("minecraft:the_nether"),
                                CONTROLLER, CONTROLLER, new BlockPos(12, 70, -4), List.of(new BlockPos(12, 70, -4))),
                "native radar membership requires the same dimension/controller and exactly the selected single radar");

        String controls = Files.readString(Path.of("src/main/java/local/cmi/core/NativeBlockControls.java"));
        String links = Files.readString(Path.of("src/main/java/local/cmi/core/NativeRadarDataLinkControls.java"));
        String service = Files.readString(Path.of("src/main/java/local/cmi/core/NativeConfigurationService.java"));
        check(controls.contains("NativeConfigurationService.authorize") && controls.contains("CiwsCoordinator.enableError") &&
                        controls.contains("CiwsCoordinator.setEnabled") && controls.contains("disableNonExecutableMounted") &&
                        controls.contains("MountedBlockReference.currentForLoadedComponent") && controls.contains("mount.sendData()"),
                "CIWS value-box changes reauthorize server-side readiness and synchronize the confirmed state");
        check(controls.contains("cycleGuidanceMode") && controls.contains("persistGuidanceMode") &&
                        controls.contains("RadarSpearAutomation.enableError") && controls.contains("RadarSpearAutomation.setEnabled") &&
                        controls.contains("persistRadarSpearProfile") && controls.contains("persistBoolean"),
                "the seeker and Radar Spear controls reuse typed persistence and current automation gates");
        check(links.contains("RadarDataLinkRegistry.register") && links.contains("RadarDataLinkInteractionRegistry.register") &&
                        links.contains("NativeConfigurationService.authorize") && links.contains("selectedEndpointStillValid") &&
                        links.contains("RadarNetworkApi.getNetworkView") && links.contains("NativeRadarNetworkBinding.selectedNetworkIsCurrent"),
                "Data Link integration uses the pinned native registries and revalidates both ends");
        check(links.contains("dataLinkStack() != pending.dataLinkStack()") && links.contains("event.getHand()") &&
                        links.contains("tickPlayer") && links.contains("clearAll()") && !links.contains("Comparator") &&
                        !links.contains(".min("),
                "link sessions are tied to the exact hand/stack, cleaned on expiry/shutdown, and never choose an arbitrary radar");
        String networkBinding = Files.readString(Path.of("src/main/java/local/cmi/core/NativeRadarNetworkBinding.java"));
        check(networkBinding.contains("RadarNetworkApi.getNetworkView") &&
                        networkBinding.contains("RadarNetworkApi.getNetworkController") &&
                        networkBinding.contains("MountedBlockReference.currentForLoadedComponent") &&
                        networkBinding.contains("resolvePersisted") && networkBinding.contains("ASSOCIATION_VERSION"),
                "the complete consumer/controller/radar reference tuple is re-resolved against the loaded native network");
        check(controls.contains("canHandleBlockControl") && controls.contains("CIWS_BEHAVIOUR_TYPE") &&
                        controls.contains("event.remove(CIWS_BEHAVIOUR_TYPE)") &&
                        controls.contains("getType() { return CIWS_BEHAVIOUR_TYPE; }"),
                "block interactions respect cancellation and use a private Create behavior type to avoid collisions");
        String coordinator = Files.readString(Path.of("src/main/java/local/cmi/weapons/CiwsCoordinator.java"));
        String spearSource = Files.readString(Path.of("src/main/java/local/cmi/missiles/RadarSpearAutomation.java"));
        check(coordinator.contains("resolvePersisted") && spearSource.contains("resolvePersisted") &&
                        coordinator.contains("NativeRadarNetworkBinding.write") && spearSource.contains("NativeRadarNetworkBinding.write"),
                "both CIWS and Radar Spear consumers resolve all three endpoint references before using the native network");
        check(coordinator.contains("CiwsPolicy.mountedActuationAllowed(mainLevel(level, mount.getBlockPos()), false, false)") &&
                        coordinator.contains("CiwsPolicy.mountedActuationAllowed(mainLevel(level, pos), false, false)"),
                "CIWS bind/enable/tick paths provide no unverified mounted geometry or reservation evidence");
        check(service.contains("selectedEndpointStillValid") && service.contains("resolved.blockEntity() != previous.component()"),
                "a distant first Data Link endpoint is rechecked by instance and owner without requiring simultaneous reach");
        check(links.contains("RadarDataLinkEndpointType.CUSTOM") &&
                        links.contains("currentForLoadedComponent(level, controller)") &&
                        links.contains("currentForLoadedComponent(level, component)") &&
                        links.contains("controllerReference().equals(current)"),
                "native Data Link selections retain current typed mounted references and revalidate them at the second endpoint");
        check(controls.contains("reference.space() == MountedBlockReference.Space.SABLE") &&
                        controls.contains("component instanceof com.wariumce.block.entity.RadarSpearMissileHardpointBlockEntity") &&
                        controls.contains("component instanceof com.wariumce.block.entity.EmptyMissileHardpointBlockEntity") &&
                        controls.contains("component instanceof riftyboi.cbcmodernwarfare.cannon_control.compact_mount.CompactCannonMountBlockEntity") &&
                        Files.readString(Path.of("src/main/java/local/cmi/missiles/RadarSpearAutomation.java"))
                                .contains("mountedOrUnknown(level, pos)"),
                "only compact mounts and loaded/empty Radar Spear components enter current Sable identity authorization; automatic fire stays blocked without a native link");
        check(!controls.contains("hasPermission") && !links.contains("hasPermission"),
                "native owner controls do not require OP");

        String integration = Files.readString(Path.of("src/main/java/local/cmi/CreateMilitaryIntegration.java"));
        String mounted = Path.of("src/main/java/local/cmi/MountedSystemCommands.java").toString();
        check(!integration.contains("RegisterCommandsEvent") && !integration.contains("Commands.literal(") &&
                        !integration.contains("CommandDispatcher<") && !integration.contains("dispatcher.register(") &&
                        !Files.exists(Path.of(mounted)) &&
                        !integration.contains("allowLegacyInterceptorCommand"),
                "CMI registers no commands and has no hidden Brigadier interceptor path");
        System.out.println("Native controls integration regression passed: " + assertions + " deterministic assertions");
    }

    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }
}
