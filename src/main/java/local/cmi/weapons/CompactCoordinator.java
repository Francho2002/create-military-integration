package local.cmi.weapons;

import net.minecraft.server.level.ServerLevel;
import riftyboi.cbcmodernwarfare.cannon_control.compact_mount.CompactCannonMountBlockEntity;

/** Dispatches only explicit CMI modes; ordinary cannons remain under native/Better Targeting control. */
public final class CompactCoordinator {
    private CompactCoordinator() {}

    public static void tick(ServerLevel level, CompactCannonMountBlockEntity mount) {
        var entity = WeaponAdapters.compactContraption(mount);
        boolean guidedLauncher = entity != null && LauncherSupport.isLauncher(entity);
        switch (CiwsCoordinator.controlMode(mount, guidedLauncher)) {
            case CIWS, FAIL_CLOSED -> CiwsCoordinator.tick(level, mount);
            case MANAGED_GUIDED_LAUNCHER -> {
                if (entity != null && !entity.isStalled() && entity.canBeTurnedByController(mount))
                    LauncherCoordinator.tick(level, entity, mount);
            }
            case NATIVE_OR_BETTER_TARGETING -> {
                // Native input and Better Targeting retain their own controller and firing paths.
            }
        }
    }
}
