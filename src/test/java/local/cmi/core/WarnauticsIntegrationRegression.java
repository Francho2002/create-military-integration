package local.cmi.core;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import local.cmi.diplomacy.WarnauticsEffectProtection;

/** Focused deterministic contract regression; it does not start Minecraft or claim runtime validation. */
public final class WarnauticsIntegrationRegression {
    private static int assertions;

    private WarnauticsIntegrationRegression() {}

    public static void main(String[] args) {
        ownershipAndNativeConfigurationBoundary();
        launchScopeIsolation();
        projectileRecognitionAndNeutralizationSeparation();
        targetAuthorizationBoundary();
        mountedAircraftLaunchBoundary();
        entityAndBlockEffectBoundary();
        nativeBombEffectFlows();
        System.out.println("Warnautics integration regression passed: " + assertions + " assertions");
    }

    private static void launchScopeIsolation() {
        ScopedContextStack<String> scopes = new ScopedContextStack<>();
        String outerMounted = "ROCKET_POD";
        String nativePassThrough = "NATIVE_PASSTHROUGH";
        scopes.push(outerMounted);
        check(WarnauticsNativeControlsPolicy.launchScopeMatches(scopes.peek(), "ROCKET_POD"),
                "a mounted frame is visible to its own active native operation");
        scopes.push(nativePassThrough);
        check("NATIVE_PASSTHROUGH".equals(scopes.peek()) &&
                        !WarnauticsNativeControlsPolicy.launchScopeMatches(scopes.peek(), "ROCKET_POD") &&
                        !WarnauticsNativeControlsPolicy.launchScopeMatches(scopes.peek(), "CRUISE_MISSILE"),
                "a nested land launch pass-through masks both mounted launch kinds");
        scopes.pop(nativePassThrough);
        check(WarnauticsNativeControlsPolicy.launchScopeMatches(scopes.peek(), "ROCKET_POD"),
                "leaving native pass-through restores only the still-active outer scope");
        scopes.pop(outerMounted);
        check(scopes.peek() == null && !WarnauticsNativeControlsPolicy.launchScopeMatches(scopes.peek(), "ROCKET_POD"),
                "all launch context is removed after the outer scope completes");
    }

    private static void ownershipAndNativeConfigurationBoundary() {
        java.util.UUID owner = java.util.UUID.fromString("f8cc0fb1-ecb5-4488-8a80-661a5d8b96d4");
        java.util.UUID other = java.util.UUID.fromString("d53e1e78-8cdb-40aa-a01b-770ec21fb17a");
        check(NativeConfigurationService.decide(new NativeConfigurationService.AccessFacts(true, true, true, true,
                        true, true, true, true, owner, owner, true)) == NativeConfigurationService.Denial.NONE &&
                        NativeConfigurationService.decide(new NativeConfigurationService.AccessFacts(true, true, true, true,
                                true, true, true, true, owner, other, true)) == NativeConfigurationService.Denial.OWNER_MISMATCH,
                "mounted settings retain current confirmed owner authorization and reject a different player");
        String[] captured = {
                "cbc_more_content:aim9", "cbc_more_content:c4", "cbc_more_content:cruise_missile",
                "cbc_more_content:unguided_rocket", "cbc_more_content:rocket_pod",
                "cbc_more_content:hardpoint", "cbc_more_content:missile_launchpad",
                "cbc_more_content:sea_mine", "cbc_more_content:siren"
        };
        for (String id : captured)
            check(NativeComponentOwnershipPolicy.supportsPlacementCaptureId(id),
                    "authenticated placement capture includes exact component " + id);
        for (String id : new String[]{"cbc_more_content:bounding_mine", "cbc_more_content:tripwire",
                "cbc_more_content:blast_debris", "cbc_more_content:unknown"})
            check(!NativeComponentOwnershipPolicy.supportsPlacementCaptureId(id),
                    "auxiliary or unknown type gains no CMI owner " + id);
        check(WarnauticsNativeControlsPolicy.radarSettingsComponentId("create_radar:stationary_radar") &&
                WarnauticsNativeControlsPolicy.radarSettingsComponentId("create_radar:radar_bearing") &&
                WarnauticsNativeControlsPolicy.radarSettingsComponentId("create_radar:network_filterer"),
                "native radar settings accept only the three audited Create: Radars component types");
        check(!WarnauticsNativeControlsPolicy.radarSettingsComponentId("create_radar:unknown"),
                "unknown radar component does not inherit configuration access");
        String controls;
        try { controls = Files.readString(Path.of("src/main/java/local/cmi/core/WarnauticsNativeControls.java")); }
        catch (java.io.IOException failure) { throw new AssertionError("cannot inspect production Warnautics controls", failure); }
        int ownerGateStart = controls.indexOf("private static boolean authorizedCurrentOwner(");
        int ownerGateEnd = controls.indexOf("/** True when the current launchpad", ownerGateStart);
        String ownerGate = ownerGateStart < 0 || ownerGateEnd < 0 ? "" : controls.substring(ownerGateStart, ownerGateEnd);
        check(ownerGate.contains("MountedBlockReference.currentForLoadedComponent(level, component)") &&
                        ownerGate.contains("NativeConfigurationService.authorize(level, player, reference, component)") &&
                        ownerGate.contains("authorization.owner().owner()") && !ownerGate.contains("sableSubLevelAt"),
                "Warnautics settings reuse current Sable component identity, Cleanup ownership, and the shared server/range authorization gate");
        int radarGateStart = controls.indexOf("public static boolean authorizedRadarSettingsPayload(");
        int radarGateEnd = controls.indexOf("/** The native DropBombBlock", radarGateStart);
        String radarGate = radarGateStart < 0 || radarGateEnd < 0 ? "" : controls.substring(radarGateStart, radarGateEnd);
        check(radarGate.contains("radarSettingsComponentId(componentId)") &&
                        radarGate.contains("authorizedCurrentOwner(level, serverPlayer, position, componentId)") &&
                        !radarGate.contains("sableSubLevelAt"),
                "only exact audited radar settings components can use the shared mounted authorization path");
        check(controls.contains("public static boolean allowMissileLaunch") &&
                        controls.contains("acceptNativeCruiseLaunchFrame") &&
                        !controls.contains("compat.getMethod(\"resolveLaunch\"") &&
                        controls.contains("CombatServices.sableSubLevelAt(level, interceptorPosition) != null"),
                "Aim-9 remains closed and Sable launchpads validate the actual native frame without a second resolver call");
        check(controls.contains("SableDropCompat") &&
                        controls.contains("worldPointFromStoredPlotPosition") &&
                        controls.contains("worldDirectionFromStoredPlotDirection") &&
                        controls.contains("afterNativeRocketPodSpawn") &&
                        controls.contains("afterNativeCruiseMissileSpawn"),
                "mounted Warnautics adapters reuse native Sable launch kinematics and shared coordinate contracts");
        String rocketMixin;
        try { rocketMixin = Files.readString(Path.of("src/main/java/local/cmi/mixin/warn/WarnauticsRocketPodAuthorizationMixin.java")); }
        catch (java.io.IOException failure) { throw new AssertionError("cannot inspect production Rocket Pod mixin", failure); }
        check(rocketMixin.contains("launchRocket(Lnet/minecraft/server/level/ServerLevel;") &&
                        rocketMixin.contains("ServerLevel;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z") &&
                        rocketMixin.contains("SableDropCompat;resolveLaunch(") &&
                        rocketMixin.contains("withRocketPodLaunch") &&
                        rocketMixin.contains("acceptNativeRocketPodLaunchFrame") &&
                        rocketMixin.contains("afterNativeRocketPodSpawn"),
                "Rocket Pod wraps the exact native frame and spawn result inside its mounted launch scope");
        check(rocketMixin.contains("private static boolean cmi$authorizeMountedRocketPod(ServerLevel level, BlockPos position, BlockState state,") &&
                        rocketMixin.contains("Operation<Boolean> original)") &&
                        rocketMixin.contains("original.call(level, position, state)") &&
                        rocketMixin.contains("private static boolean cmi$recordConfirmedMountedLaunch(ServerLevel level, Entity projectile,") &&
                        rocketMixin.contains("beforeNativeRocketPodSpawn(level, projectile)") &&
                        rocketMixin.contains("original.call(level, projectile)"),
                "Rocket Pod WrapMethod and WrapOperation handlers match the static target and addFreshEntity arguments");
        String launchpadMixin;
        try { launchpadMixin = Files.readString(Path.of("src/main/java/local/cmi/mixin/warn/WarnauticsLaunchpadAuthorizationMixin.java")); }
        catch (java.io.IOException failure) { throw new AssertionError("cannot inspect production Cruise Missile mixin", failure); }
        check(launchpadMixin.contains("@WrapMethod(method = LAUNCH") &&
                        launchpadMixin.contains("withCruiseMissileLaunch") &&
                        launchpadMixin.contains("SableDropCompat;resolveLaunch(") &&
                        launchpadMixin.contains("acceptNativeCruiseLaunchFrame") &&
                        launchpadMixin.contains("validateNativeCruiseGuidanceTarget") &&
                        launchpadMixin.contains("validateNativeCruiseTargetEntity") &&
                        launchpadMixin.contains("afterNativeCruiseMissileSpawn") &&
                        !launchpadMixin.contains("setController("),
                "Cruise launches use a launcher-owned scope, exact native frame and effective entity target; radar controller is not the author");
        check(controls.contains("CombatServices.recordLaunchAttribution(projectile.getPersistentData(), level, launcher)") &&
                        controls.contains("scope.launch.actor().owner().equals(launcher.owner())"),
                "historical attribution is written only after spawn acceptance and uses the currently confirmed launcher owner");
        check(controls.contains("ScopedContextStack<LaunchScope> NATIVE_LAUNCH_SCOPES") &&
                        controls.contains("LaunchKind.NATIVE_PASSTHROUGH") &&
                        controls.contains("pushLaunchScope(scope)") && controls.contains("popLaunchScope(scope)") &&
                        controls.contains("finally {\n            popLaunchScope(scope);\n        }") &&
                        controls.contains("scope.frameCaptured || scope.nativeFrame == null") &&
                        controls.contains("scope.spawnAttempted || !scope.frameCaptured") &&
                        controls.contains("!scope.spawnAttempted || scope.spawnConfirmed || !accepted"),
                "nested launch scopes are one-use and cleaned in finally; spawn rejection aborts before native consumption");
        int bombGateStart = controls.indexOf("public static boolean authorizedConfigureBombPayload(");
        int bombGateEnd = controls.indexOf("/** Preserve the native password-protected disarm route", bombGateStart);
        String bombGate = bombGateStart < 0 || bombGateEnd < 0 ? "" : controls.substring(bombGateStart, bombGateEnd);
        check(bombGate.contains("sableSubLevelAt") && bombGate.contains("nativeDropBombBlockId") &&
                        !bombGate.contains("MountedBlockReference.currentForLoadedComponent"),
                "DropBomb keeps its legacy unowned settings path outside Sable; no mounted ownership is inferred");
        for (String id : new String[]{"cbc_more_content:small_bomb", "cbc_more_content:sea_bomb",
                "cbc_more_content:large_sea_bomb", "cbc_more_content:medium_bomb",
                "cbc_more_content:large_bomb", "cbc_more_content:moab"})
            check(WarnauticsNativeControlsPolicy.nativeDropBombBlockId(id),
                    "non-BlockEntity bomb retains only its original settings-key route " + id);
        check(!WarnauticsNativeControlsPolicy.nativeDropBombBlockId("cbc_more_content:bounding_mine"),
                "mine is not admitted to the native bomb settings branch");
    }

    private static void projectileRecognitionAndNeutralizationSeparation() {
        Set<String> registeredMunitions = Set.of(
                "cbc_more_content:aim9", "cbc_more_content:c4", "cbc_more_content:cruise_missile",
                "cbc_more_content:unguided_rocket", "cbc_more_content:hydra_70", "cbc_more_content:grenade",
                "cbc_more_content:small_bomb", "cbc_more_content:sea_bomb",
                "cbc_more_content:large_sea_bomb", "cbc_more_content:medium_bomb",
                "cbc_more_content:large_bomb", "cbc_more_content:moab");
        for (String id : registeredMunitions) {
            check(WarnauticsNativeControlsPolicy.projectileId(id), "exact registered munition is recognized " + id);
            check(CombatServices.projectileClassification(Entity.class, id, false, null),
                    "custom Entity munitions remain identifiable as munitions " + id);
            check(!CombatServices.neutralizableClassification(id, Entity.class, true),
                    "recognition does not grant new neutralization authority " + id);
        }
        for (String id : new String[]{"cbc_more_content:tripwire", "cbc_more_content:bounding_mine",
                "cbc_more_content:blast_debris", "cbc_more_content:unregistered"}) {
            check(!WarnauticsNativeControlsPolicy.projectileId(id), "auxiliary entity is not a munition " + id);
            check(!CombatServices.projectileClassification(Entity.class, id, false, null),
                    "auxiliary entity is not recognized as a projectile " + id);
        }
    }

    private static void targetAuthorizationBoundary() {
        check(WarnauticsNativeControlsPolicy.targetActionAllowed(true, true, true,
                false, false, false, true, false), "current diplomatically authorized entity target may pass");
        check(!WarnauticsNativeControlsPolicy.targetActionAllowed(false, true, true,
                false, false, false, true, false), "unknown launcher ownership is denied");
        check(!WarnauticsNativeControlsPolicy.targetActionAllowed(true, false, true,
                false, false, false, true, false), "stale target identity is denied");
        check(!WarnauticsNativeControlsPolicy.targetActionAllowed(true, true, false,
                false, false, false, true, false), "cross-dimension target is denied");
        check(!WarnauticsNativeControlsPolicy.targetActionAllowed(true, true, true,
                true, false, false, true, false), "Sable target remains blocked");
        check(!WarnauticsNativeControlsPolicy.targetActionAllowed(true, true, true,
                false, true, false, true, false), "protected target is denied");
        check(!WarnauticsNativeControlsPolicy.targetActionAllowed(true, true, true,
                false, false, false, false, false), "unresolved diplomacy does not authorize a launch");
        check(!WarnauticsNativeControlsPolicy.targetActionAllowed(true, true, true,
                false, false, true, true, false), "projectile targeting requires existing neutralization permission");
        check(WarnauticsNativeControlsPolicy.targetActionAllowed(true, true, true,
                false, false, true, false, true), "projectile gate uses only the existing neutralization decision");
    }

    private static void mountedAircraftLaunchBoundary() {
        check(WarnauticsNativeControlsPolicy.mountedRocketPodLaunchAllowed(true, true, true),
                "a current owned Rocket Pod with a verified Sable frame may use the native launch path");
        check(!WarnauticsNativeControlsPolicy.mountedRocketPodLaunchAllowed(false, true, true) &&
                        !WarnauticsNativeControlsPolicy.mountedRocketPodLaunchAllowed(true, false, true) &&
                        !WarnauticsNativeControlsPolicy.mountedRocketPodLaunchAllowed(true, true, false),
                "unknown component, owner, or physical frame cannot authorize a mounted rocket launch");
        check(WarnauticsNativeControlsPolicy.mountedCruiseLaunchAllowed(true, true, true, true, true),
                "mounted cruise launch requires the native radar route, current owner, authorized target and frame");
        check(!WarnauticsNativeControlsPolicy.mountedCruiseLaunchAllowed(true, false, true, true, true) &&
                        !WarnauticsNativeControlsPolicy.mountedCruiseLaunchAllowed(true, true, false, true, true) &&
                        !WarnauticsNativeControlsPolicy.mountedCruiseLaunchAllowed(true, true, true, false, true) &&
                        !WarnauticsNativeControlsPolicy.mountedCruiseLaunchAllowed(true, true, true, true, false),
                "mounted coordinate mode, stale owner, unauthorized target, or invalid frame remains blocked");
        Vec3 muzzle = new Vec3(10.5, 64.5, -3.5);
        check(WarnauticsNativeControlsPolicy.launchFramePositionMatches(muzzle.add(0.006, -0.006, 0.006),
                        muzzle, 0.006000001) &&
                        !WarnauticsNativeControlsPolicy.launchFramePositionMatches(muzzle.add(0.0061, 0.0, 0.0),
                                muzzle, 0.006000001),
                "physical Rocket Pod frame accepts only the native +/-0.006 muzzle scatter");
        BlockPos launchBlock = new BlockPos(10, 64, -4);
        BlockPos exactLookup = launchBlock.relative(net.minecraft.core.Direction.EAST);
        Vec3 baseAnchor = Vec3.atCenterOf(launchBlock).add(1.75, 0.0, 0.0);
        Vec3 nativeDirection = new Vec3(1.0, 0.0, 0.0);
        check(WarnauticsNativeControlsPolicy.nativeLaunchArgumentsMatch(exactLookup, exactLookup,
                        baseAnchor.add(-0.006, 0.004, 0.001), baseAnchor, Vec3.ZERO, nativeDirection,
                        nativeDirection, 0.006000001),
                "actual Rocket Pod resolver arguments accept only the documented scatter around its native muzzle");
        check(!WarnauticsNativeControlsPolicy.nativeLaunchArgumentsMatch(exactLookup.offset(1, 0, 0), exactLookup,
                        baseAnchor, baseAnchor, Vec3.ZERO, nativeDirection, nativeDirection, 0.006000001) &&
                        !WarnauticsNativeControlsPolicy.nativeLaunchArgumentsMatch(exactLookup, exactLookup,
                                baseAnchor.add(0.0061, 0.0, 0.0), baseAnchor, Vec3.ZERO, nativeDirection,
                                nativeDirection, 0.006000001) &&
                        !WarnauticsNativeControlsPolicy.nativeLaunchArgumentsMatch(exactLookup, exactLookup,
                                baseAnchor, baseAnchor, new Vec3(0.0, 0.1, 0.0), nativeDirection,
                                nativeDirection, 0.006000001),
                "a different endpoint, excessive scatter or substituted launch velocity is rejected");
        check(WarnauticsNativeControlsPolicy.nativeLaunchFrameMatches(muzzle.add(20, 1, -8),
                        new Vec3(0.0, 1.0, 0.0), muzzle.add(20, 1, -8), new Vec3(0.0, 1.0, 0.0), 1.0e-6) &&
                        !WarnauticsNativeControlsPolicy.nativeLaunchFrameMatches(muzzle,
                                new Vec3(0.0, 1.0, 0.0), muzzle.add(100, 0, 0),
                                new Vec3(0.0, 1.0, 0.0), 1.0e-6),
                "the frame validator accepts the exact physical pose and rejects an untransformed stored-coordinate fallback");
        check(WarnauticsNativeControlsPolicy.launchResultMatchesSpawn(true, true) &&
                        WarnauticsNativeControlsPolicy.launchResultMatchesSpawn(false, false) &&
                        !WarnauticsNativeControlsPolicy.launchResultMatchesSpawn(true, false),
                "native launch success is consistent only with a confirmed addFreshEntity result");
        check(!CombatServices.neutralizableClassification("cbc_more_content:cruise_missile", Entity.class, true) &&
                        !CombatServices.neutralizableClassification("cbc_more_content:hydra_70", Entity.class, true),
                "mounted Warnautics integration does not expand Aim-9 or CIWS neutralization policy");
    }

    private static void entityAndBlockEffectBoundary() {
        check(WarnauticsNativeControlsPolicy.knownEntityEffectAllowed(true, true, true, true, true),
                "known effect requires live, current author and current combat permission");
        check(!WarnauticsNativeControlsPolicy.knownEntityEffectAllowed(true, true, true, false, true),
                "unknown author cannot use a combat exception");
        check(!WarnauticsNativeControlsPolicy.knownEntityEffectAllowed(true, true, false, true, true),
                "exhausted per-operation effect budget denies the next check");
        check(WarnauticsNativeControlsPolicy.unknownEntityEffectAllowed(true, true, true, false, false),
                "unknown source preserves only loaded unprotected non-player effect behavior");
        check(!WarnauticsNativeControlsPolicy.unknownEntityEffectAllowed(true, true, true, true, false),
                "unknown source cannot affect a player");
        check(!WarnauticsNativeControlsPolicy.unknownEntityEffectAllowed(true, true, true, false, true),
                "unknown source cannot affect a protected position");
        check(!WarnauticsNativeControlsPolicy.unknownEntityEffectAllowed(false, true, true, false, false),
                "entity-effect mutation is server-thread only");
        check(WarnauticsNativeControlsPolicy.c4FollowUpAllowed(true, true, true, true),
                "C4 follow-up requires same exact operation and successful native block removal");
        check(!WarnauticsNativeControlsPolicy.c4FollowUpAllowed(true, true, true, false),
                "failed or independently rejected C4 removal suppresses dependent explosion");
        check(!WarnauticsNativeControlsPolicy.c4FollowUpAllowed(false, true, true, true),
                "C4 operation without a live scope cannot detonate");
    }

    private static void nativeBombEffectFlows() {
        check(!WarnauticsEffectProtection.skipBlastTarget(false, true),
                "an authorized entity keeps its original native blast flow");
        check(WarnauticsEffectProtection.skipBlastTarget(false, false),
                "an unauthorized entity skips both native damage and impulse effects");
        check(WarnauticsEffectProtection.skipBlastTarget(true, true),
                "native explosion immunity remains authoritative");
        ArrayList<BlockPos> positions = new ArrayList<>(List.of(
                new BlockPos(1, 64, 1), new BlockPos(2, 64, 2), new BlockPos(3, 64, 3)));
        int removed = WarnauticsEffectProtection.removeDeniedExplosionBlocks(positions,
                position -> position.getX() != 2);
        check(removed == 1 && positions.size() == 2 && positions.stream().noneMatch(pos -> pos.getX() == 2),
                "the production finalization filter removes only denied block effects");
        ArrayList<BlockPos> overflow = new ArrayList<>(12_001);
        for (int i = 0; i < 12_001; i++) overflow.add(BlockPos.ZERO);
        check(WarnauticsEffectProtection.removeDeniedExplosionBlocks(overflow, position -> true) == 12_001 &&
                overflow.isEmpty(), "oversized custom explosion mutation lists fail closed");
    }

    private static void check(boolean value, String message) {
        assertions++;
        if (!value) throw new AssertionError(message);
    }
}
