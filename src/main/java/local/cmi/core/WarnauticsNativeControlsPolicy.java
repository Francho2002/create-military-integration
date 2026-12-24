package local.cmi.core;

import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** Exact 1.2.1 registry vocabulary and fail-closed gates for optional Warnautics adapters. */
public final class WarnauticsNativeControlsPolicy {
    private static final Set<String> PLACEMENT_COMPONENTS = Set.of(
            "cbc_more_content:aim9", "cbc_more_content:c4", "cbc_more_content:cruise_missile",
            "cbc_more_content:unguided_rocket", "cbc_more_content:rocket_pod", "cbc_more_content:hardpoint",
            "cbc_more_content:missile_launchpad", "cbc_more_content:sea_mine", "cbc_more_content:siren");
    private static final Set<String> PROJECTILES = Set.of(
            "cbc_more_content:aim9", "cbc_more_content:c4", "cbc_more_content:cruise_missile",
            "cbc_more_content:unguided_rocket", "cbc_more_content:hydra_70", "cbc_more_content:grenade",
            "cbc_more_content:small_bomb", "cbc_more_content:sea_bomb", "cbc_more_content:large_sea_bomb",
            "cbc_more_content:medium_bomb", "cbc_more_content:large_bomb", "cbc_more_content:moab");
    private static final Set<String> DROP_BOMB_BLOCKS = Set.of(
            "cbc_more_content:small_bomb", "cbc_more_content:sea_bomb",
            "cbc_more_content:large_sea_bomb", "cbc_more_content:medium_bomb",
            "cbc_more_content:large_bomb", "cbc_more_content:moab");
    private static final Set<String> RADAR_SETTINGS_COMPONENTS = Set.of(
            "create_radar:stationary_radar", "create_radar:radar_bearing",
            "create_radar:network_filterer");

    private WarnauticsNativeControlsPolicy() {}

    /** A native pass-through scope deliberately masks any outer managed launch scope. */
    public static boolean launchScopeMatches(String topKind, String requestedKind) {
        return topKind != null && requestedKind != null && !"NATIVE_PASSTHROUGH".equals(topKind) &&
                topKind.equals(requestedKind);
    }

    public static boolean placementCaptureType(String registryId) {
        return registryId != null && PLACEMENT_COMPONENTS.contains(registryId);
    }

    public static boolean projectileId(String registryId) {
        return registryId != null && PROJECTILES.contains(registryId);
    }

    public static boolean nativeDropBombBlockId(String registryId) {
        return registryId != null && DROP_BOMB_BLOCKS.contains(registryId);
    }

    public static boolean radarSettingsComponentId(String registryId) {
        return registryId != null && RADAR_SETTINGS_COMPONENTS.contains(registryId);
    }

    /** Radar target launches use diplomacy for entities and the existing neutralization policy for projectiles. */
    public static boolean targetActionAllowed(boolean ownerConfirmed, boolean targetCurrent,
            boolean sameDimension, boolean targetInSable, boolean protectedTarget,
            boolean projectile, boolean combatAllowed, boolean neutralizationAllowed) {
        if (!ownerConfirmed || !targetCurrent || !sameDimension || targetInSable || protectedTarget) return false;
        return projectile ? neutralizationAllowed : combatAllowed;
    }

    /** Sable-mounted aircraft Rocket Pods retain the native launch only with a current owner and verified physical frame. */
    public static boolean mountedRocketPodLaunchAllowed(boolean componentCurrent, boolean ownerConfirmed,
                                                         boolean physicalFrameCurrent) {
        return componentCurrent && ownerConfirmed && physicalFrameCurrent;
    }

    /** Mounted cruise launches require a current radar target and native physical frame; coordinates remain world-only. */
    public static boolean mountedCruiseLaunchAllowed(boolean sableMounted, boolean radarMode,
                                                      boolean ownerConfirmed, boolean targetAuthorized,
                                                      boolean physicalFrameCurrent) {
        return ownerConfirmed && targetAuthorized &&
                (!sableMounted || radarMode && physicalFrameCurrent);
    }

    /** Accepts only the native launch-point scatter documented by the exact Rocket Pod implementation. */
    public static boolean launchFramePositionMatches(Vec3 actual, Vec3 expected, double tolerance) {
        return finite(actual) && finite(expected) && Double.isFinite(tolerance) && tolerance >= 0.0 &&
                Math.abs(actual.x - expected.x) <= tolerance &&
                Math.abs(actual.y - expected.y) <= tolerance &&
                Math.abs(actual.z - expected.z) <= tolerance;
    }

    /** The native resolver must receive the exact loaded endpoint, muzzle, zero launch velocity and orientation. */
    public static boolean nativeLaunchArgumentsMatch(BlockPos actualLookup, BlockPos expectedLookup,
            Vec3 actualAnchor, Vec3 expectedAnchor, Vec3 actualVelocity, Vec3 actualDirection,
            Vec3 expectedDirection, double anchorTolerance) {
        return actualLookup != null && actualLookup.equals(expectedLookup) &&
                launchFramePositionMatches(actualAnchor, expectedAnchor, anchorTolerance) &&
                finite(actualVelocity) && actualVelocity.lengthSqr() <= 1.0e-12 &&
                finite(actualDirection) && finite(expectedDirection) &&
                actualDirection.distanceToSqr(expectedDirection) <= 1.0e-12;
    }

    /** Confirms the physical frame returned by the native Sable resolver, not a second independently resolved frame. */
    public static boolean nativeLaunchFrameMatches(Vec3 actualPosition, Vec3 actualDirection,
            Vec3 expectedPhysicalPosition, Vec3 expectedPhysicalDirection, double positionTolerance) {
        return launchFramePositionMatches(actualPosition, expectedPhysicalPosition, positionTolerance) &&
                finite(actualDirection) && finite(expectedPhysicalDirection) &&
                actualDirection.distanceToSqr(expectedPhysicalDirection) <= 1.0e-10;
    }

    /** The native caller may report a launch only when the exact entity was accepted by the server level. */
    public static boolean launchResultMatchesSpawn(boolean nativeReportedSuccess, boolean spawnAccepted) {
        return nativeReportedSuccess == spawnAccepted;
    }

    private static boolean finite(Vec3 point) {
        return point != null && Double.isFinite(point.x) && Double.isFinite(point.y) && Double.isFinite(point.z);
    }

    /** An unattributed native effect is limited to loaded, unprotected non-player entities. */
    public static boolean unknownEntityEffectAllowed(boolean serverThread, boolean exactCurrentTarget,
            boolean budgetAvailable, boolean player, boolean protectedPosition) {
        return serverThread && exactCurrentTarget && budgetAvailable && !player && !protectedPosition;
    }

    /** A known author must pass the current CMI combat decision; unknown identity never gets that branch. */
    public static boolean knownEntityEffectAllowed(boolean serverThread, boolean exactCurrentTarget,
            boolean budgetAvailable, boolean authorConfirmed, boolean combatAllowed) {
        return serverThread && exactCurrentTarget && budgetAvailable && authorConfirmed && combatAllowed;
    }

    /** Preserve native immunity and skip the entire target effect flow when CMI denies it. */
    public static boolean skipBlastTarget(boolean nativeIgnored, boolean cmiAllowed) {
        return nativeIgnored || !cmiAllowed;
    }

    public static boolean c4FollowUpAllowed(boolean exactScope, boolean sameLevel,
            boolean samePosition, boolean sourceRemovalSucceeded) {
        return exactScope && sameLevel && samePosition && sourceRemovalSucceeded;
    }
}
