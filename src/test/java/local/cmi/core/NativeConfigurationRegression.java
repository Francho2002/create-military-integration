package local.cmi.core;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.nbt.CompoundTag;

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
                true, true, true, false, true, true, true, true)), "Sable plot placement never creates a CMI aircraft owner");
        check(!NativeConfigurationService.shouldCapturePlacement(new NativeConfigurationService.PlacementFacts(
                true, true, true, true, true, false, true, true)), "existing legacy claim is preserved without reassignment");
        check(!NativeConfigurationService.shouldCapturePlacement(new NativeConfigurationService.PlacementFacts(
                true, true, true, true, true, true, false, true)), "an existing owner tag is never overwritten during placement capture");
        check(!NativeConfigurationService.shouldCapturePlacement(new NativeConfigurationService.PlacementFacts(
                true, true, true, true, true, true, true, false)), "a component with a native or previously resolved owner is not reassigned");
        check(!NativeConfigurationService.shouldCapturePlacement(new NativeConfigurationService.PlacementFacts(
                true, false, true, true, true, true, true, true)), "unauthenticated or fake placement actors are rejected");
        check(!NativeConfigurationService.shouldCapturePlacement(new NativeConfigurationService.PlacementFacts(
                true, true, false, true, true, true, true, true)), "replaced or unloaded placement component is rejected");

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
                        NativeConfigurationService.componentOwnerConsistent(MountedBlockReference.Space.SABLE,
                                staleMountedOwner, new Actor(OTHER, "", null), false, OTHER, OWNER),
                "Sable mounted component identity follows the current Cleanup owner and ignores stale CMI owner metadata");
        CompoundTag validLandOwner = new CompoundTag();
        validLandOwner.putUUID("cmiOwner", OWNER);
        check(NativeConfigurationService.componentOwnerConsistent(MountedBlockReference.Space.WORLD, validLandOwner,
                        new Actor(OWNER, "", null), false, null, OWNER),
                "a matching legacy CMI claim and BE owner remains compatible");
        check(!NativeConfigurationService.componentOwnerConsistent(MountedBlockReference.Space.WORLD, new CompoundTag(),
                        new Actor(OWNER, "", null), false, null, OWNER),
                "a stale position-only claim without matching component NBT cannot authorize a replacement");
        check(!NativeConfigurationService.componentOwnerConsistent(MountedBlockReference.Space.WORLD, new CompoundTag(),
                        null, true, OTHER, OWNER),
                "a native-owner conflict is rejected");
        String source = Files.readString(Path.of("src/main/java/local/cmi/CreateMilitaryIntegration.java"));
        String mounted = Files.readString(Path.of("src/main/java/local/cmi/MountedSystemCommands.java"));
        Set<String> commands = new HashSet<>();
        Pattern pattern = Pattern.compile("Commands\\.literal\\(\\\"([^\\\"]+)\\\"\\)");
        for (String text : new String[]{source, mounted}) {
            Matcher matcher = pattern.matcher(text);
            while (matcher.find()) commands.add(matcher.group(1));
        }
        check(commands.equals(Set.of("cmi", "claim", "ships", "relation", "heat", "interceptor", "ciwsradar",
                        "ciws", "radarspearprofile", "radarspearradar", "radarspearauto", "managed", "mounted",
                        "inspect", "world", "sable")),
                "command registrations remain exactly the audited baseline set");

        System.out.println("Native configuration regression passed: " + assertions + " deterministic assertions");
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
