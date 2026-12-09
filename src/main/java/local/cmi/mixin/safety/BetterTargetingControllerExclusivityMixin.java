package local.cmi.mixin.safety;

import com.happysg.radar.block.behavior.networks.WeaponFiringControl;
import com.mrvew.firecontrol.control.ComputerFireControl;
import com.mrvew.firecontrol.control.FireControlAccess;
import local.cmi.weapons.CiwsCoordinator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Better Targeting's WeaponFiringControl mixin treats a true tick result as ownership of that WFC
 * tick and cancels the underlying tick. Scope the handoff to an exact live mount controlled by CMI.
 */
@Mixin(value = ComputerFireControl.class, remap = false)
public abstract class BetterTargetingControllerExclusivityMixin {
    private static final String TICK = "tick(Lcom/happysg/radar/block/behavior/networks/WeaponFiringControl;" +
            "Lcom/mrvew/firecontrol/control/FireControlAccess;)Z";

    @Inject(method = TICK, at = @At("HEAD"), cancellable = true, require = 1, expect = 1, remap = false)
    private static void cmi$yieldToCmiMountController(WeaponFiringControl wfc, FireControlAccess access,
            CallbackInfoReturnable<Boolean> result) {
        if (CiwsCoordinator.controlsBetterTargetingTick(wfc)) result.setReturnValue(true);
    }
}
