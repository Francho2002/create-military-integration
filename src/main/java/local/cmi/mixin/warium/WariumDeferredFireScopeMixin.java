package local.cmi.mixin.warium;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;

/** Fire-spread tasks have only coordinates and start a new bounded, unattributed operation. */
@Mixin(targets = {
        "com.wariumce.procedures.BurnBlockProcedure",
        "com.wariumce.procedures.MassBurnBlockProcedure"
}, remap = false)
public abstract class WariumDeferredFireScopeMixin {
    @WrapMethod(method = "lambda$execute$0(DDDLnet/minecraft/world/level/LevelAccessor;)V", remap = false)
    private static void cmi$scopeFireSpread(double x, double y, double z, LevelAccessor level,
            Operation<Void> original) {
        WariumWorldMutationProtection.runOperation(level, () -> original.call(x, y, z, level));
    }

    @WrapMethod(method = "lambda$execute$2(DDDLnet/minecraft/world/level/LevelAccessor;)V", remap = false)
    private static void cmi$scopeSecondaryFire(double x, double y, double z, LevelAccessor level,
            Operation<Void> original) {
        WariumWorldMutationProtection.runOperation(level, () -> original.call(x, y, z, level));
    }
}
