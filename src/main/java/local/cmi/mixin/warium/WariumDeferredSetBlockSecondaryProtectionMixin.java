package local.cmi.mixin.warium;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Rechecks second delayed fire-spread callbacks at the actual setBlock instruction. */
@Mixin(targets = {
        "com.wariumce.procedures.BurnBlockProcedure",
        "com.wariumce.procedures.MassBurnBlockProcedure"
}, remap = false)
public abstract class WariumDeferredSetBlockSecondaryProtectionMixin {
    private static final String SET_BLOCK = "Lnet/minecraft/world/level/LevelAccessor;setBlock(" +
            "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z";

    @WrapOperation(method = "lambda$execute$2", at = @At(value = "INVOKE", target = SET_BLOCK),
            remap = false)
    private static boolean cmi$protectSecondaryFire(LevelAccessor level, BlockPos position, BlockState state,
                                                    int flags, Operation<Boolean> original) {
        if (!WariumWorldMutationProtection.allowWorldMutation(level, position)) return false;
        return original.call(level, position, state, flags);
    }
}
