package local.cmi.mixin.safety;

import local.cmi.weapons.CiwsCoordinator;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import rbasamoyai.createbigcannons.cannon_control.contraption.PitchOrientedContraptionEntity;

/** CIWS owns an explicit mount mode and blocks every other pinned CBC/Neo Warfare fireShot path. */
@Mixin(targets = {
        "rbasamoyai.createbigcannons.cannon_control.contraption.MountedBigCannonContraption",
        "rbasamoyai.createbigcannons.cannon_control.contraption.MountedAutocannonContraption",
        "riftyboi.cbcmodernwarfare.cannon_control.contraption.MountedMediumcannonContraption",
        "riftyboi.cbcmodernwarfare.cannon_control.contraption.MountedRotarycannonContraption",
        "riftyboi.cbcmodernwarfare.cannon_control.contraption.MountedMunitionsLauncherContraption",
        "net.ato.shupapium.cannons.MountedShupapiumACContraption"
}, remap = false)
public abstract class CiwsFireGuardMixin {
    @Inject(method = "fireShot", at = @At("HEAD"), cancellable = true, remap = false)
    private void cmi$requireCiwsPermit(ServerLevel level, PitchOrientedContraptionEntity cannon, CallbackInfo ci) {
        if (!CiwsCoordinator.permitsNativeFire(level, cannon)) ci.cancel();
    }
}
