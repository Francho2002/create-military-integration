package local.cmi.weapons;

import com.mrvew.firecontrol.ballistics.V3;
import java.util.List;
import java.util.UUID;
import local.cmi.core.NativeControlsPolicy;
import local.cmi.missiles.GuidanceMode;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import riftyboi.cbcmodernwarfare.cannon_control.contraption.MountedMediumcannonContraption;
import riftyboi.cbcmodernwarfare.cannon_control.contraption.MountedMunitionsLauncherContraption;
import riftyboi.cbcmodernwarfare.cannon_control.contraption.MountedRotarycannonContraption;
import rbasamoyai.createbigcannons.cannon_control.contraption.MountedAutocannonContraption;
import rbasamoyai.createbigcannons.cannon_control.contraption.MountedBigCannonContraption;

/** Deterministic checks of production mode, family, permit, lifetime, radar and cleanup policies. */
public final class AutomaticWeaponIntegrationRegression {
    private static int assertions;

    private AutomaticWeaponIntegrationRegression() {}

    public static void main(String[] args) throws Exception {
        controllerExclusivity();
        betterTargetingTickArbitration();
        ciwsFirePermit();
        supportedFamiliesAndLifetime();
        radarBindingAndCleanup();
        noCompetingCompactBallisticController();
        System.out.println("Automatic weapon integration regression passed: " + assertions + " assertions");
    }

    private static void controllerExclusivity() {
        var nativeMode = GuidanceMode.Configuration.NATIVE;
        var managedMode = GuidanceMode.Configuration.MANAGED;
        check(CompactControlPolicy.select(false, false, true, false, nativeMode) == CompactControlPolicy.Mode.NATIVE_OR_BETTER_TARGETING,
                "an unconfigured launcher remains under native controls or Better Targeting");
        check(CompactControlPolicy.select(true, true, true, false, nativeMode) == CompactControlPolicy.Mode.NATIVE_OR_BETTER_TARGETING,
                "CIWS explicitly off returns an unconfigured gun to native controls");
        check(CompactControlPolicy.select(true, true, true, true, nativeMode) == CompactControlPolicy.Mode.CIWS,
                "an applicable, explicitly enabled CIWS selects its coordinator exclusively");
        check(CompactControlPolicy.select(true, true, false, true, nativeMode) == CompactControlPolicy.Mode.FAIL_CLOSED,
                "malformed CIWS data blocks a currently compatible gun");
        check(CompactControlPolicy.select(false, false, true, false, managedMode) == CompactControlPolicy.Mode.MANAGED_GUIDED_LAUNCHER,
                "explicit seeker mode owns the launcher without requiring a mount-side setting");
        check(CompactControlPolicy.select(true, true, true, false, managedMode) == CompactControlPolicy.Mode.MANAGED_GUIDED_LAUNCHER,
                "a historical CIWS-off setting cannot suppress a subsequently installed guided launcher");
        check(CompactControlPolicy.select(false, true, true, false, managedMode) == CompactControlPolicy.Mode.MANAGED_GUIDED_LAUNCHER,
                "a historical CIWS-on setting is ignored when the currently installed launcher is not CIWS-compatible");
        check(CompactControlPolicy.select(true, true, true, true, managedMode) == CompactControlPolicy.Mode.CIWS,
                "a compatible explicitly enabled CIWS retains exclusive priority");
        check(CompactControlPolicy.select(false, false, false, false, GuidanceMode.Configuration.INVALID) == CompactControlPolicy.Mode.FAIL_CLOSED,
                "malformed seeker mode cannot silently fall through to native guidance");
        check(!CompactControlPolicy.ciwsOwnsMount(false, true, false) &&
                        !CompactControlPolicy.ciwsOwnsMount(true, true, false) &&
                        CompactControlPolicy.ciwsOwnsMount(true, true, true),
                "only a present, enabled CIWS flag owns the compact controller slot");
        check(CompactControlPolicy.ciwsOwnsMount(true, false, false),
                "malformed explicit CIWS state retains fail-closed controller ownership");
    }

    private static void betterTargetingTickArbitration() throws Exception {
        check(CompactControlPolicy.suppressBetterTargetingTick(true, true),
                "Better Targeting yields for the exact live compact mount owned by CIWS");
        check(!CompactControlPolicy.suppressBetterTargetingTick(false, true),
                "an unloaded, replaced, or non-current mount context cannot suppress another WFC");
        check(!CompactControlPolicy.suppressBetterTargetingTick(true, false),
                "Better Targeting resumes when neither CIWS nor a managed seeker owns the mount");
        check(CompactControlPolicy.suppressBetterTargetingTick(true, GuidanceMode.Configuration.MANAGED.ownsController()),
                "Better Targeting yields to an explicitly managed seeker mode");
        check(CompactControlPolicy.suppressBetterTargetingTick(true, GuidanceMode.Configuration.INVALID.ownsController()),
                "invalid explicit seeker data blocks a competing controller");
        check(CompactControlPolicy.suppressBetterTargetingTick(true,
                        CompactControlPolicy.ciwsOwnsMount(true, false, false)),
                "a malformed explicit mode prevents competing Better Targeting actuation");
        String mixins = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/resources/cmi.mixins.json"));
        String arbitration = java.nio.file.Files.readString(java.nio.file.Path.of(
                "src/main/java/local/cmi/mixin/safety/BetterTargetingControllerExclusivityMixin.java"));
        check(mixins.contains("safety.BetterTargetingControllerExclusivityMixin") &&
                        arbitration.contains("CiwsCoordinator.controlsBetterTargetingTick(wfc)"),
                "the common server-safe tick gate is registered and delegates to the production live-context check");
        check(arbitration.contains("cancellable = true") && arbitration.contains("setReturnValue(true)"),
                "Better Targeting's handled result yields the WFC tick without changing its selector or solver");
    }

    private static void ciwsFirePermit() {
        check(CiwsPolicy.nativeFireAllowed(false, false, null),
                "native and Better Targeting fire paths remain available when CIWS does not own the mount");
        var once = new CiwsPolicy.Once();
        check(!CiwsPolicy.nativeFireAllowed(true, false, once),
                "CIWS ownership rejects an unscoped native fireShot invocation");
        check(CiwsPolicy.nativeFireAllowed(true, true, once),
                "the exact CIWS fire invocation consumes its scoped one-use permit");
        check(!CiwsPolicy.nativeFireAllowed(true, true, once),
                "a consumed permit cannot authorize a second fireShot");
    }

    private static void supportedFamiliesAndLifetime() {
        check(WeaponAdapters.supportsCiwsContraption(MountedRotarycannonContraption.class),
                "Neo Warfare rotary remains in the exact CIWS family allowlist");
        check(WeaponAdapters.supportsCiwsContraption(MountedAutocannonContraption.class),
                "CBC autocannon remains in the exact CIWS family allowlist");
        check(!WeaponAdapters.supportsCiwsContraption(MountedMediumcannonContraption.class),
                "medium cannon is excluded because its pinned native projectile API has no verified lifetime");
        check(!WeaponAdapters.supportsCiwsContraption(MountedBigCannonContraption.class) &&
                        !WeaponAdapters.supportsCiwsContraption(MountedMunitionsLauncherContraption.class) &&
                        !WeaponAdapters.supportsCiwsContraption(net.ato.shupapium.cannons.MountedShupapiumACContraption.class),
                "big cannon, powered launcher and Shupapium subclass are not promoted by inheritance");
        check(!WeaponAdapters.validLifetime(0, 200) && WeaponAdapters.validLifetime(1, 200) &&
                        !WeaponAdapters.validLifetime(201, 200),
                "only a positive, bounded native projectile lifetime can enter a CIWS solution");
    }

    private static void radarBindingAndCleanup() {
        ResourceLocation dimension = ResourceLocation.parse("minecraft:overworld");
        BlockPos controller = new BlockPos(0, 64, 0), radar = new BlockPos(16, 64, 0), secondRadar = new BlockPos(32, 64, 0);
        check(NativeControlsPolicy.exactSingleRadarNetwork(dimension, dimension, controller, controller, radar, List.of(radar)),
                "the selected physical radar is accepted only in the current same-dimension single-radar network");
        check(!NativeControlsPolicy.exactSingleRadarNetwork(dimension, dimension, controller, controller, radar,
                        List.of(radar, secondRadar)),
                "a multi-radar network remains rejected instead of selecting an arbitrary emitter");

        var tracker = new CiwsMotionTracker();
        UUID owner = UUID.fromString("70000000-0000-0000-0000-000000000001");
        UUID platform = UUID.fromString("70000000-0000-0000-0000-000000000002");
        UUID target = UUID.fromString("70000000-0000-0000-0000-000000000003");
        var observer = new CiwsMotionTracker.Observer("minecraft:overworld", controller.asLong(), radar.asLong(), owner, platform);
        var provenance = new CiwsMotionTracker.Provenance(owner, platform);
        check(tracker.observe(observer, target, provenance, 100, new V3(1, 2, 3), new V3(-1, 0, 0), 100).history() != null,
                "a live radar observation creates bounded transient mount history");
        tracker.clearMount("minecraft:overworld", controller.asLong());
        check(tracker.history(observer, target) == null && tracker.activeObserverCount() == 0,
                "disabling or replacing CIWS can clear that mount's target history without affecting another mount");

        CompoundTag state = new CompoundTag();
        for (String key : List.of("cmiCiwsReservedTarget", "cmiCiwsTarget", "cmiCiwsScan", "cmiCiwsSamples",
                "cmiCiwsLastUpdate", "cmiCiwsLastFireScan", "cmiCiwsFireHoldUntil", "cmiCiwsPreparingTarget",
                "cmiCiwsPreparingSince", "cmiCiwsDeferredTarget", "cmiCiwsDeferredUntil")) state.putBoolean(key, true);
        CiwsCoordinator.clearTransientModeState(state);
        check(state.isEmpty(), "CIWS mode changes remove persisted lock, hold, preparation and deferred-target state");
    }

    private static void noCompetingCompactBallisticController() throws Exception {
        String compact = java.nio.file.Files.readString(java.nio.file.Path.of(
                "src/main/java/local/cmi/weapons/CompactCoordinator.java"));
        check(!compact.contains("CombatServices.contacts(level)") && !compact.contains("new FiringSolver"),
                "the compact tick no longer runs a second general target scan and ballistic solver");
        check(compact.contains("CiwsCoordinator.controlMode(mount, ciwsApplicable, guidanceMode)") &&
                        compact.contains("LauncherSupport.configurationMode(entity)"),
                "the production tick uses the actual loaded seeker and applicable current weapon family");
        String guard = java.nio.file.Files.readString(java.nio.file.Path.of(
                "src/main/java/local/cmi/mixin/safety/CiwsFireGuardMixin.java"));
        check(guard.contains("MountedBigCannonContraption") && guard.contains("MountedAutocannonContraption") &&
                        guard.contains("MountedMediumcannonContraption") && guard.contains("MountedRotarycannonContraption") &&
                        guard.contains("MountedMunitionsLauncherContraption") && guard.contains("MountedShupapiumACContraption"),
                "explicit CIWS mode guards all six pinned native CBC/Neo Warfare fireShot families");
    }

    private static void check(boolean condition, String description) {
        assertions++;
        if (!condition) throw new AssertionError(description);
    }
}
