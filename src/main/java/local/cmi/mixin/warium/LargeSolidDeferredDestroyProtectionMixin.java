package local.cmi.mixin.warium;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Rechecks delayed Large Solid projectile destroys when each captured operation actually runs. */
@Mixin(targets = "com.wariumce.procedures.LargeSolidHitProcedure", remap = false)
public abstract class LargeSolidDeferredDestroyProtectionMixin {
    private static final String DESTROY_BLOCK = "Lnet/minecraft/world/level/LevelAccessor;destroyBlock(" +
            "Lnet/minecraft/core/BlockPos;Z)Z";

    @WrapMethod(method = "lambda$execute$1(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
            remap = false)
    private static void cmi$scopeDeferredImpact(LevelAccessor level, double x, double y, double z, Entity source,
            Operation<Void> original) {
        WariumWorldMutationProtection.runSourceOperation(level, source,
                () -> original.call(level, x, y, z, source));
    }

    @WrapOperation(method = "lambda$execute$1", at = @At(value = "INVOKE", target = DESTROY_BLOCK),
            remap = false)
    private static boolean cmi$protectDeferredImpact(LevelAccessor level, BlockPos position,
                                                     boolean drops, Operation<Boolean> original) {
        if (!WariumWorldMutationProtection.allowWorldMutation(level, position)) return false;
        return original.call(level, position, drops);
    }
}
