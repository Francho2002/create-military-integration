package local.cmi.mixin.warium;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Scopes Rad1Tick only when called by the two audited fission/fusion bomb tick procedures. */
@Mixin(targets = {
        "com.wariumce.procedures.FissionBombOnTickUpdateProcedure",
        "com.wariumce.procedures.FusionBombOnTickUpdateProcedure"
}, remap = false)
public abstract class WariumRadiationEffectProtectionMixin {
    private static final String EXECUTE = "execute(Lnet/minecraft/world/level/LevelAccessor;DDD)V";
    private static final String RAD1_TICK = "Lcom/wariumce/procedures/Rad1TickProcedure;execute(" +
            "Lnet/minecraft/world/level/LevelAccessor;DDD)V";

    @WrapOperation(method = EXECUTE, at = @At(value = "INVOKE", target = RAD1_TICK), remap = false)
    private static void cmi$scopeBombRadiation(LevelAccessor world, double x, double y, double z,
            Operation<Void> original) {
        WariumWorldMutationProtection.runMilitaryRadiationOperation(world,
                () -> original.call(world, x, y, z));
    }
}
