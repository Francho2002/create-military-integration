package local.cmi.weapons;

import net.minecraft.server.level.ServerLevel;
import local.cmi.missiles.GuidanceMode;
import riftyboi.cbcmodernwarfare.cannon_control.compact_mount.CompactCannonMountBlockEntity;

/** Dispatches only explicit CMI modes; ordinary cannons remain under native/Better Targeting control. */
public final class CompactCoordinator {
    private CompactCoordinator() {}

    public static void tick(ServerLevel level, CompactCannonMountBlockEntity mount) {
        var entity = WeaponAdapters.compactContraption(mount);
        GuidanceMode.Configuration guidanceMode = LauncherSupport.configurationMode(entity);
        boolean ciwsApplicable = entity != null && entity.getContraption() != null &&
                WeaponAdapters.supportsCiwsContraption(entity.getContraption().getClass());
        switch (CiwsCoordinator.controlMode(mount, ciwsApplicable, guidanceMode)) {
            case CIWS -> CiwsCoordinator.tick(level, mount);
            case FAIL_CLOSED -> {
                // Keep an explicitly malformed CIWS mount fail-closed and clear its transient state.
                if (CiwsCoordinator.controls(mount)) CiwsCoordinator.tick(level, mount);
            }
            case MANAGED_GUIDED_LAUNCHER -> {
                if (entity != null && !entity.isStalled() && entity.canBeTurnedByController(mount))
                    LauncherCoordinator.tick(level, entity, mount, guidanceMode);
            }
            case NATIVE_OR_BETTER_TARGETING -> {
                // Native input and Better Targeting retain their own controller and firing paths.
            }
        }
    }
}
