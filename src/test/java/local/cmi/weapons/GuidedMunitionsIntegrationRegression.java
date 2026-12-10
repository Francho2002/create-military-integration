package local.cmi.weapons;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import local.cmi.missiles.GuidanceMode;
import local.cmi.missiles.ManagedGuidanceData;
import net.minecraft.nbt.CompoundTag;
import riftyboi.cbcmodernwarfare.munitions.munitions_contraption_launcher.guidance.infrared_homing.InfraredSeekerGuidanceBlock;
import riftyboi.cbcmodernwarfare.munitions.munitions_contraption_launcher.guidance.manual.ManualCommandGuidanceBlock;
import riftyboi.cbcmodernwarfare.munitions.munitions_contraption_launcher.guidance.optical.OpticalCommandGuidanceBlock;

/** Deterministic mode, persistence, arbitration and command-removal checks; no Minecraft runtime is started. */
public final class GuidedMunitionsIntegrationRegression {
    private static int assertions;

    private GuidedMunitionsIntegrationRegression() {}

    public static void main(String[] args) throws Exception {
        seekerConfiguration();
        serializedSeekerConfiguration();
        explicitActivationAndMigration();
        controllerArbitration();
        productionWiringAndCommands();
        translations();
        System.out.println("Guided munitions integration regression passed: " + assertions + " deterministic assertions");
    }

    private static void seekerConfiguration() {
        CompoundTag seeker = new CompoundTag();
        check(GuidanceMode.fromPersistentData(seeker) == GuidanceMode.Configuration.NATIVE,
                "an unconfigured seeker retains the dependency's native behavior");
        check(GuidanceMode.fromSerializedBlockEntity(null) == GuidanceMode.Configuration.NATIVE,
                "a null StructureBlockInfo tag means there is no persisted CMI opt-in");
        seeker.putBoolean(ManagedGuidanceData.INTERCEPTOR, false);
        check(GuidanceMode.fromPersistentData(seeker) == GuidanceMode.Configuration.NATIVE,
                "legacy false does not become managed consent during migration");
        seeker.putBoolean(ManagedGuidanceData.INTERCEPTOR, true);
        check(GuidanceMode.fromPersistentData(seeker) == GuidanceMode.Configuration.INTERCEPTOR,
                "a legacy explicit seeker interceptor setting remains recognized");

        seeker.remove(ManagedGuidanceData.INTERCEPTOR);
        seeker.putString(GuidanceMode.CONFIGURATION, "MANAGED");
        check(GuidanceMode.fromPersistentData(seeker) == GuidanceMode.Configuration.MANAGED,
                "the canonical mode on the actual seeker overrides the historical boolean");
        check(!GuidanceMode.storeConfiguration(seeker, GuidanceMode.Configuration.INVALID),
                "invalid mode values cannot be persisted");
        check(GuidanceMode.storeConfiguration(seeker, GuidanceMode.Configuration.NATIVE) &&
                        GuidanceMode.fromPersistentData(seeker) == GuidanceMode.Configuration.NATIVE &&
                        !seeker.contains(ManagedGuidanceData.INTERCEPTOR),
                "an explicit native selection replaces the legacy mode without erasing unrelated seeker data");
        seeker.putString("unrelated", "preserved");
        check(GuidanceMode.storeConfiguration(seeker, GuidanceMode.Configuration.MANAGED) &&
                        seeker.getString(GuidanceMode.CONFIGURATION).equals("MANAGED") &&
                        seeker.getString("unrelated").equals("preserved"),
                "managed mode persistence changes only the typed setting and legacy mode field");

        check(GuidanceMode.Configuration.NATIVE.next() == GuidanceMode.Configuration.MANAGED &&
                        GuidanceMode.Configuration.MANAGED.next() == GuidanceMode.Configuration.INTERCEPTOR &&
                        GuidanceMode.Configuration.INTERCEPTOR.next() == GuidanceMode.Configuration.NATIVE &&
                        GuidanceMode.Configuration.INVALID.next() == GuidanceMode.Configuration.INVALID,
                "the contextual control cycles only the three existing modes and cannot repair invalid state silently");
        check(LauncherSupport.resolveConfiguration(List.of()) == GuidanceMode.Configuration.NATIVE &&
                        LauncherSupport.resolveConfiguration(List.of(GuidanceMode.Configuration.NATIVE)) == GuidanceMode.Configuration.NATIVE &&
                        LauncherSupport.resolveConfiguration(List.of(GuidanceMode.Configuration.INTERCEPTOR)) == GuidanceMode.Configuration.INTERCEPTOR &&
                        LauncherSupport.resolveConfiguration(List.of(GuidanceMode.Configuration.MANAGED)) == GuidanceMode.Configuration.MANAGED,
                "the production resolver keeps no-mode native and accepts one installed seeker mode");
        check(LauncherSupport.resolveConfiguration(List.of(GuidanceMode.Configuration.NATIVE, GuidanceMode.Configuration.NATIVE)) ==
                        GuidanceMode.Configuration.NATIVE &&
                        LauncherSupport.resolveConfiguration(List.of(GuidanceMode.Configuration.MANAGED, GuidanceMode.Configuration.NATIVE)) ==
                                GuidanceMode.Configuration.INVALID &&
                        LauncherSupport.resolveConfiguration(List.of(GuidanceMode.Configuration.MANAGED, GuidanceMode.Configuration.INTERCEPTOR)) ==
                                GuidanceMode.Configuration.INVALID &&
                        LauncherSupport.resolveConfiguration(List.of(GuidanceMode.Configuration.INVALID)) ==
                                GuidanceMode.Configuration.INVALID,
                "duplicate or conflicting managed seekers and invalid installed settings fail closed");
        CompoundTag malformedType = new CompoundTag();
        malformedType.putInt(GuidanceMode.CONFIGURATION, 1);
        check(GuidanceMode.fromPersistentData(malformedType) == GuidanceMode.Configuration.INVALID,
                "a non-string configuration fails closed");
        CompoundTag malformedValue = new CompoundTag();
        malformedValue.putString(GuidanceMode.CONFIGURATION, "AUTOMATIC");
        check(GuidanceMode.fromPersistentData(malformedValue) == GuidanceMode.Configuration.INVALID,
                "an unknown persisted mode fails closed");
        CompoundTag contradictory = new CompoundTag();
        contradictory.putString(GuidanceMode.CONFIGURATION, "NATIVE");
        contradictory.putBoolean(ManagedGuidanceData.INTERCEPTOR, true);
        check(GuidanceMode.fromPersistentData(contradictory) == GuidanceMode.Configuration.INVALID,
                "a stale interceptor flag cannot override an explicit native choice");
        CompoundTag malformedLegacy = new CompoundTag();
        malformedLegacy.putString(ManagedGuidanceData.INTERCEPTOR, "true");
        check(GuidanceMode.fromPersistentData(malformedLegacy) == GuidanceMode.Configuration.INVALID,
                "malformed legacy seeker data does not activate a different mode");
    }

    private static void serializedSeekerConfiguration() {
        CompoundTag rootWithoutNeoForgeData = fullBlockEntityTag();
        rootWithoutNeoForgeData.putString(GuidanceMode.CONFIGURATION, "MANAGED");
        rootWithoutNeoForgeData.putBoolean(ManagedGuidanceData.INTERCEPTOR, true);
        check(GuidanceMode.fromSerializedBlockEntity(rootWithoutNeoForgeData) == GuidanceMode.Configuration.NATIVE,
                "sibling CMI-looking fields outside NeoForgeData do not grant a serialized seeker mode");

        CompoundTag emptyNeoForgeData = fullBlockEntityTag();
        emptyNeoForgeData.put(GuidanceMode.NEOFORGE_DATA, new CompoundTag());
        check(GuidanceMode.fromSerializedBlockEntity(emptyNeoForgeData) == GuidanceMode.Configuration.NATIVE,
                "an empty NeoForgeData compound is a legitimate unconfigured seeker");

        CompoundTag storedNative = new CompoundTag();
        storedNative.putString(GuidanceMode.CONFIGURATION, "NATIVE");
        check(serializedMode(storedNative, InfraredSeekerGuidanceBlock.class) == GuidanceMode.Configuration.NATIVE,
                "NATIVE mode round-trips from the serialized BlockEntity compound");
        CompoundTag storedManaged = new CompoundTag();
        storedManaged.putString(GuidanceMode.CONFIGURATION, "MANAGED");
        check(serializedMode(storedManaged, InfraredSeekerGuidanceBlock.class) == GuidanceMode.Configuration.MANAGED,
                "MANAGED mode round-trips from the serialized BlockEntity compound");
        CompoundTag storedInterceptor = new CompoundTag();
        storedInterceptor.putString(GuidanceMode.CONFIGURATION, "INTERCEPTOR");
        check(serializedMode(storedInterceptor, InfraredSeekerGuidanceBlock.class) == GuidanceMode.Configuration.INTERCEPTOR,
                "INTERCEPTOR mode round-trips from the serialized BlockEntity compound");

        CompoundTag storedLegacyInterceptor = new CompoundTag();
        storedLegacyInterceptor.putBoolean(ManagedGuidanceData.INTERCEPTOR, true);
        CompoundTag storedLegacyNative = new CompoundTag();
        storedLegacyNative.putBoolean(ManagedGuidanceData.INTERCEPTOR, false);
        check(serializedMode(storedLegacyInterceptor, InfraredSeekerGuidanceBlock.class) ==
                        GuidanceMode.Configuration.INTERCEPTOR &&
                        serializedMode(storedLegacyNative, InfraredSeekerGuidanceBlock.class) ==
                                GuidanceMode.Configuration.NATIVE,
                "legacy cmiInterceptor values are read only from NeoForgeData and keep their historical meaning");

        CompoundTag malformedNeoForgeData = fullBlockEntityTag();
        malformedNeoForgeData.putString(GuidanceMode.NEOFORGE_DATA, "not a compound");
        check(GuidanceMode.fromSerializedBlockEntity(malformedNeoForgeData) == GuidanceMode.Configuration.INVALID,
                "a wrong-typed NeoForgeData container is rejected rather than normalized to empty data");

        CompoundTag contradiction = new CompoundTag();
        contradiction.putString(GuidanceMode.CONFIGURATION, "NATIVE");
        contradiction.putBoolean(ManagedGuidanceData.INTERCEPTOR, true);
        check(serializedMode(contradiction, InfraredSeekerGuidanceBlock.class) == GuidanceMode.Configuration.INVALID,
                "contradictory canonical and legacy values fail closed after serialization");

        CompoundTag customData = new CompoundTag();
        customData.putString(GuidanceMode.CONFIGURATION, "MANAGED");
        customData.putString("cbcNativeField", "preserve");
        CompoundTag serialized = fullBlockEntityTag();
        serialized.put(GuidanceMode.NEOFORGE_DATA, customData.copy());
        CompoundTag before = serialized.copy();
        GuidanceMode.Configuration configMode = LauncherSupport.configurationForGuidanceData(
                serialized, InfraredSeekerGuidanceBlock.class);
        GuidanceMode.Configuration decodedMode = GuidanceMode.fromSerializedBlockEntity(serialized);
        check(configMode == GuidanceMode.Configuration.MANAGED && decodedMode == configMode &&
                        serialized.equals(before) &&
                        serialized.getCompound(GuidanceMode.NEOFORGE_DATA).getString("cbcNativeField").equals("preserve"),
                "the launcher production decoder reads the shared serialized format without rewriting native data");

        CompoundTag absentConfig = fullBlockEntityTag();
        CompoundTag unrelatedPersistent = new CompoundTag();
        unrelatedPersistent.putString("cbcNativeField", "preserve");
        absentConfig.put(GuidanceMode.NEOFORGE_DATA, unrelatedPersistent);
        check(LauncherSupport.configurationForGuidanceData(absentConfig, ManualCommandGuidanceBlock.class) ==
                        GuidanceMode.Configuration.NATIVE &&
                        LauncherSupport.configurationForGuidanceData(absentConfig, OpticalCommandGuidanceBlock.class) ==
                                GuidanceMode.Configuration.NATIVE &&
                        LauncherSupport.resolveConfiguration(List.of(GuidanceMode.Configuration.NATIVE,
                                GuidanceMode.Configuration.NATIVE)) == GuidanceMode.Configuration.NATIVE,
                "unconfigured manual and optical guidance blocks preserve their native behavior");

        CompoundTag incompatibleManaged = fullBlockEntityTag();
        CompoundTag incompatibleData = new CompoundTag();
        incompatibleData.putString(GuidanceMode.CONFIGURATION, "MANAGED");
        incompatibleManaged.put(GuidanceMode.NEOFORGE_DATA, incompatibleData);
        check(LauncherSupport.configurationForGuidanceData(incompatibleManaged, ManualCommandGuidanceBlock.class) ==
                        GuidanceMode.Configuration.INVALID &&
                        LauncherSupport.configurationForGuidanceData(incompatibleManaged, OpticalCommandGuidanceBlock.class) ==
                                GuidanceMode.Configuration.INVALID,
                "explicit CMI-managed settings are rejected on unsupported manual and optical guidance blocks");

    }

    private static GuidanceMode.Configuration serializedMode(CompoundTag customPersistentData, Class<?> guidanceBlock) {
        CompoundTag fullBlockEntity = fullBlockEntityTag();
        fullBlockEntity.put(GuidanceMode.NEOFORGE_DATA, customPersistentData.copy());
        return LauncherSupport.configurationForGuidanceData(fullBlockEntity, guidanceBlock);
    }

    /** Full BlockEntity NBT shape: metadata at root and BlockEntity.getPersistentData() under NeoForgeData. */
    private static CompoundTag fullBlockEntityTag() {
        CompoundTag full = new CompoundTag();
        full.putString("id", "cbcmodernwarfare:infrared_seeker_guidance");
        full.putInt("x", 12);
        full.putInt("y", 64);
        full.putInt("z", -4);
        return full;
    }

    private static void explicitActivationAndMigration() {
        CompoundTag mountHistory = new CompoundTag();
        mountHistory.putBoolean(ManagedGuidanceData.INTERCEPTOR, true);
        CompoundTag seeker = new CompoundTag();
        check(GuidanceMode.fromPersistentData(seeker) == GuidanceMode.Configuration.NATIVE &&
                        CompactControlPolicy.select(false, true, true, false,
                                GuidanceMode.fromPersistentData(seeker)) == CompactControlPolicy.Mode.NATIVE_OR_BETTER_TARGETING,
                "a historical mount interceptor flag cannot activate a native seeker");

        seeker.putString(GuidanceMode.CONFIGURATION, "MANAGED");
        check(GuidanceMode.fromPersistentData(seeker).isManaged() &&
                        CompactControlPolicy.select(false, true, true, false,
                                GuidanceMode.fromPersistentData(seeker)) == CompactControlPolicy.Mode.MANAGED_GUIDED_LAUNCHER,
                "managed guidance requires a positive mode stored on the installed seeker");
        check(!ManagedGuidanceData.managed(seeker),
                "configuration alone does not turn a loaded seeker into an already launched managed missile");

        CompoundTag shot = new CompoundTag();
        shot.putBoolean(ManagedGuidanceData.MARKER, true);
        shot.putBoolean(ManagedGuidanceData.DESIGNATED, true);
        shot.putBoolean(ManagedGuidanceData.INTERCEPTOR, true);
        check(ManagedGuidanceData.validMode(shot) && ManagedGuidanceData.managed(shot),
                "a launch explicitly marked by CMI retains its runtime guidance mode");
        shot.putString(GuidanceMode.CONFIGURATION, "BROKEN");
        check(!ManagedGuidanceData.validMode(shot) && ManagedGuidanceData.managed(shot),
                "invalid mode data remains fail-closed after launch");
        CompoundTag staleNativeShot = new CompoundTag();
        staleNativeShot.putString(GuidanceMode.CONFIGURATION, "NATIVE");
        staleNativeShot.putBoolean(ManagedGuidanceData.MARKER, true);
        check(!ManagedGuidanceData.validMode(staleNativeShot) && ManagedGuidanceData.managed(staleNativeShot),
                "stale launch markers cannot silently override an explicit native mode");
    }

    private static void controllerArbitration() {
        var nativeMode = GuidanceMode.Configuration.NATIVE;
        var managed = GuidanceMode.Configuration.MANAGED;
        var interceptor = GuidanceMode.Configuration.INTERCEPTOR;
        check(CompactControlPolicy.select(false, true, true, false, nativeMode) ==
                        CompactControlPolicy.Mode.NATIVE_OR_BETTER_TARGETING,
                "an unconfigured seeker uses the native controller");
        check(CompactControlPolicy.select(false, true, true, false, managed) ==
                        CompactControlPolicy.Mode.MANAGED_GUIDED_LAUNCHER &&
                        CompactControlPolicy.select(false, true, true, false, interceptor) ==
                                CompactControlPolicy.Mode.MANAGED_GUIDED_LAUNCHER,
                "both explicit managed seeker modes own the launcher controller slot");
        check(CompactControlPolicy.select(true, true, true, false, managed) ==
                        CompactControlPolicy.Mode.MANAGED_GUIDED_LAUNCHER,
                "a historical explicit CIWS-off value does not suppress a subsequently installed managed launcher");
        check(CompactControlPolicy.select(false, true, true, false, managed) ==
                        CompactControlPolicy.Mode.MANAGED_GUIDED_LAUNCHER,
                "a historical CIWS-on value is ignored for a weapon family that cannot use CIWS");
        check(CompactControlPolicy.select(true, true, true, true, managed) == CompactControlPolicy.Mode.CIWS,
                "an actually installed CIWS-compatible weapon retains the explicit CIWS priority");
        check(CompactControlPolicy.select(true, true, true, false, nativeMode) ==
                        CompactControlPolicy.Mode.NATIVE_OR_BETTER_TARGETING,
                "explicit CIWS off restores the original controller for a supported gun");
        check(CompactControlPolicy.select(true, true, false, true, nativeMode) ==
                        CompactControlPolicy.Mode.FAIL_CLOSED &&
                        CompactControlPolicy.select(false, false, true, false, GuidanceMode.Configuration.INVALID) ==
                                CompactControlPolicy.Mode.FAIL_CLOSED,
                "malformed applicable state cannot fall through to another controller");
        check(CompactControlPolicy.suppressBetterTargetingTick(true, managed.ownsController()) &&
                        CompactControlPolicy.suppressBetterTargetingTick(true, interceptor.ownsController()) &&
                        CompactControlPolicy.suppressBetterTargetingTick(true, GuidanceMode.Configuration.INVALID.ownsController()) &&
                        !CompactControlPolicy.suppressBetterTargetingTick(false, managed.ownsController()) &&
                        !CompactControlPolicy.suppressBetterTargetingTick(true, nativeMode.ownsController()),
                "Better Targeting yields only for a live configured CMI mode, including invalid state");
    }

    private static void productionWiringAndCommands() throws Exception {
        String launcher = Files.readString(Path.of("src/main/java/local/cmi/weapons/LauncherCoordinator.java"));
        String support = Files.readString(Path.of("src/main/java/local/cmi/weapons/LauncherSupport.java"));
        String compact = Files.readString(Path.of("src/main/java/local/cmi/weapons/CompactCoordinator.java"));
        String ciws = Files.readString(Path.of("src/main/java/local/cmi/weapons/CiwsCoordinator.java"));
        String standardMixin = Files.readString(Path.of("src/main/java/local/cmi/mixin/weapons/StandardLauncherTickMixin.java"));
        String controlMixin = Files.readString(Path.of("src/main/java/local/cmi/mixin/safety/BetterTargetingControllerExclusivityMixin.java"));
        String nativeControls = Files.readString(Path.of("src/main/java/local/cmi/core/NativeBlockControls.java"));
        String service = Files.readString(Path.of("src/main/java/local/cmi/core/NativeConfigurationService.java"));
        String command = Files.readString(Path.of("src/main/java/local/cmi/CreateMilitaryIntegration.java"));

        check(support.contains("modes.add(configurationForGuidanceInfo(info))") &&
                        support.contains("return resolveConfiguration(modes)") &&
                        support.contains("configurationForGuidanceInfo(guidanceInfo)") &&
                        support.contains("configurationForGuidanceData(info.nbt(), info.state().getBlock().getClass())") &&
                        support.contains("cannon.presentBlockEntities.values()") &&
                        support.contains("MunitionsLauncherGuidanceBlock") &&
                        support.contains("return resolveConfiguration(modes)"),
                "the live launcher resolves configuration from its installed guidance component");
        check(launcher.contains("profile.mode().isManaged()") && launcher.contains("profile.mode() ==") &&
                        !launcher.contains("mount.getPersistentData().getBoolean(\"cmiInterceptor\")"),
                "launch control uses the loaded seeker's mode and does not read or overwrite mount history");
        check(launcher.contains("data.putBoolean(\"cmiInterceptor\", interceptor)") &&
                        launcher.contains("CombatServices.canNeutralize") && launcher.contains("CombatServices.canEngage"),
                "shot state is derived from the selected seeker mode while the existing distinct authorization gates remain");
        check(compact.contains("LauncherSupport.configurationMode(entity)") &&
                        compact.contains("supportsCiwsContraption") &&
                        ciws.contains("LauncherSupport.ownsController(mount)"),
                "compact arbitration distinguishes installed weapon family from historical mount flags");
        check(ciws.contains("context.isCurrent()") && ciws.contains("LauncherSupport.ownsController(mount)") &&
                        controlMixin.contains("CiwsCoordinator.controlsBetterTargetingTick(wfc)"),
                "Better Targeting yields only for the exact live CMI-owned mount context");
        check(standardMixin.contains("LauncherCoordinator.tick(level, mount.getContraption(), mount)") &&
                        support.contains("standard.getContraption()"),
                "the standard CBC launcher route uses the same seeker setting and arbitration contract");
        check(nativeControls.contains("cycleGuidanceMode") && nativeControls.contains("persistGuidanceMode") &&
                        service.contains("GuidanceMode.storeConfiguration(data, mode)") &&
                        service.contains("InfraredSeekerGuidanceBlockEntity component"),
                "the existing server-authorized seeker interaction persists only a typed mode on the current seeker");
        int persistBoolean = service.indexOf("public static boolean persistBoolean");
        int persistGuidance = service.indexOf("public static boolean persistGuidanceMode");
        String legacyWritePath = service.substring(persistBoolean, persistGuidance);
        check(!legacyWritePath.contains("cmiInterceptor") &&
                        !legacyWritePath.contains("CannonMountBlockEntity") &&
                        !legacyWritePath.contains("CompactCannonMountBlockEntity"),
                "new interceptor configuration writes are no longer authorized on mounts");

        List<String> registered = command.lines().filter(line -> line.contains("Commands.literal("))
                .map(line -> line.substring(line.indexOf("Commands.literal(")).trim()).toList();
        check(registered.isEmpty() && !command.contains("RegisterCommandsEvent") &&
                        !command.contains("CommandDispatcher<") && !command.contains("dispatcher.register(") &&
                        !command.contains("persistThermalSignature"),
                "no thermal or interceptor Brigadier command remains registered");
        check(!Files.exists(Path.of("src/main/java/local/cmi/MountedSystemCommands.java")) &&
                        !Files.readString(Path.of("src/main/java/local/cmi/core/NativeControlsPolicy.java"))
                                .contains("allowLegacyInterceptorCommand"),
                "no hidden interceptor alias or legacy-command policy remains");
    }

    private static void translations() throws Exception {
        for (String language : List.of("en_us", "es_ar", "es_es")) {
            String json = Files.readString(Path.of("src/main/resources/assets/create_military_integration/lang/" + language + ".json"));
            check(json.contains("cmi.control.guidance.native") && json.contains("cmi.control.guidance.managed") &&
                            json.contains("cmi.control.guidance.interceptor") &&
                            !json.contains("cmi.command.interceptor.") && !json.contains("cmi.command.heat."),
                    language + " explains the three modes and contains no retired command messages");
        }
    }

    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }
}
