package local.cmi.core;

import java.util.Set;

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
