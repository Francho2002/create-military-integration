package local.cmi.core;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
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
        check(!NativeControlsPolicy.allowLegacyInterceptorCommand(true, false, false) &&
                        NativeControlsPolicy.allowLegacyInterceptorCommand(false, true, false) &&
                        NativeControlsPolicy.allowLegacyInterceptorCommand(false, false, true) &&
                        !NativeControlsPolicy.allowLegacyInterceptorCommand(false, false, false),
                "the retained interceptor command is restricted to mount types without native selection controls");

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

        String controls = Files.readString(Path.of("src/main/java/local/cmi/core/NativeBlockControls.java"));
        String links = Files.readString(Path.of("src/main/java/local/cmi/core/NativeRadarDataLinkControls.java"));
        String service = Files.readString(Path.of("src/main/java/local/cmi/core/NativeConfigurationService.java"));
        check(controls.contains("NativeConfigurationService.authorize") && controls.contains("CiwsCoordinator.enableError") &&
                        controls.contains("CiwsCoordinator.setEnabled") && controls.contains("mount.sendData()"),
                "CIWS value-box changes reauthorize server-side readiness and synchronize the confirmed state");
        check(controls.contains("RadarSpearAutomation.enableError") && controls.contains("RadarSpearAutomation.setEnabled") &&
                        controls.contains("persistRadarSpearProfile") && controls.contains("persistBoolean"),
                "interceptor and Radar Spear controls reuse typed persistence and current automation gates");
        check(links.contains("RadarDataLinkRegistry.register") && links.contains("RadarDataLinkInteractionRegistry.register") &&
                        links.contains("NativeConfigurationService.authorize") && links.contains("selectedEndpointStillValid") &&
                        links.contains("RadarNetworkApi.getRadarPositions"),
                "Data Link integration uses the pinned native registries and revalidates both ends");
        check(service.contains("selectedEndpointStillValid") && service.contains("resolved.blockEntity() != previous.component()"),
                "a distant first Data Link endpoint is rechecked by instance and owner without requiring simultaneous reach");
        check(links.contains("RadarDataLinkEndpointType.CUSTOM") && links.contains("CombatServices.sableSubLevelAt") &&
                        !links.contains("MountedBlockReference.sable("),
                "only loaded world endpoints are exposed and the Sable execution route remains closed");
        check(!controls.contains("hasPermission") && !links.contains("hasPermission"),
                "native owner controls do not require OP");

        String integration = Files.readString(Path.of("src/main/java/local/cmi/CreateMilitaryIntegration.java"));
        String mounted = Path.of("src/main/java/local/cmi/MountedSystemCommands.java").toString();
        Set<String> commandNames = new HashSet<>();
        Pattern pattern = Pattern.compile("Commands\\.literal\\(\"([^\"]+)\"\\)");
        Matcher matcher = pattern.matcher(integration);
        while (matcher.find()) commandNames.add(matcher.group(1));
        check(commandNames.equals(Set.of("cmi", "heat", "interceptor")) && !Files.exists(Path.of(mounted)) &&
                        integration.contains("NativeControlsPolicy.allowLegacyInterceptorCommand"),
                "diagnostic/replaced commands are retired; heat and mount-only interceptor remain documented debt");
        System.out.println("Native controls integration regression passed: " + assertions + " deterministic assertions");
    }

    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }
}
