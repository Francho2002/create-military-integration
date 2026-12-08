package local.cmi.mixin.safety;

import com.happysg.radar.block.behavior.networks.WeaponFiringControl;
import com.mrvew.firecontrol.block.BallisticComputerBlockEntity;
import com.mrvew.firecontrol.control.ComputerFireControl;
import com.mrvew.firecontrol.control.FireControlAccess;
import dev.ryanhcode.sable.companion.SubLevelAccess;
import local.cmi.core.BetterTargetingContactAdapter;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=ComputerFireControl.class, remap=false)
public abstract class TargetAuthorizationMixin {
    @Inject(method="resolveTarget(Lcom/happysg/radar/block/behavior/networks/WeaponFiringControl;Lcom/mrvew/firecontrol/control/FireControlAccess;Lcom/mrvew/firecontrol/control/ComputerFireControl$State;Lcom/mrvew/firecontrol/block/BallisticComputerBlockEntity;Lnet/minecraft/server/level/ServerLevel;Ldev/ryanhcode/sable/companion/SubLevelAccess;JLjava/lang/String;Ljava/lang/String;)Lcom/mrvew/firecontrol/control/ComputerFireControl$Target;", at=@At("RETURN"), cancellable=true, remap=false)
    private static void cmi$authorize(WeaponFiringControl wfc, FireControlAccess access, ComputerFireControl.State state,
            BallisticComputerBlockEntity computer, ServerLevel level, SubLevelAccess ownShip, long now,
            String battery, String gun, CallbackInfoReturnable<Object> result) {
        Object selected = result.getReturnValue();
        if (selected == null) return;
        if (wfc == null || wfc.cannonMount == null || computer == null) { result.setReturnValue(null); return; }
        if (wfc.cannonMount.getLevel() != level) { result.setReturnValue(null); return; }
        String key = ((ComputerTargetAccess)selected).cmi$key();
        if (!BetterTargetingContactAdapter.authorizeResolvedTarget(level, computer,
                wfc.cannonMount.getBlockPos(), key)) result.setReturnValue(null);
    }
}
