package local.cmi.mixin.warium;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Delayed mine and impact writes are checked at the actual mutation instruction. */
@Mixin(targets = {
        "com.wariumce.procedures.AIMineTriggerProcedure",
        "com.wariumce.procedures.LandMineTriggerProcedure",
        "com.wariumce.procedures.HEATProjectileHitsBlockProcedure"
}, remap = false)
public abstract class WariumDeferredDestroyBlockProtectionMixin {
    private static final String DESTROY_BLOCK = "Lnet/minecraft/world/level/LevelAccessor;destroyBlock(" +
            "Lnet/minecraft/core/BlockPos;Z)Z";

    @WrapOperation(method = "lambda$execute$0", at = @At(value = "INVOKE", target = DESTROY_BLOCK),
            remap = false)
    private static boolean cmi$protectDeferredMineDestroy(LevelAccessor level, BlockPos position,
                                                          boolean drops, Operation<Boolean> original) {
        if (!WariumWorldMutationProtection.allowWorldMutation(level, position)) return false;
        return original.call(level, position, drops);
    }
}
