package local.cmi.mixin.warium;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;

/** The rack's delayed chain reaction gets a fresh, unattributed budget at execution time. */
@Mixin(targets = "com.wariumce.procedures.AmmorackDetonatedUpdateTickProcedure", remap = false)
public abstract class AmmorackDeferredScopeMixin {
    @WrapMethod(method = "lambda$execute$3(Lnet/minecraft/world/level/LevelAccessor;DDD)V", remap = false)
    private static void cmi$scopeDeferredRack(LevelAccessor level, double x, double y, double z,
            Operation<Void> original) {
        WariumWorldMutationProtection.runOperation(level, () -> original.call(level, x, y, z));
    }
}
