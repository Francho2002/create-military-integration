package local.cmi.mixin.warium;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Rechecks exact delayed fire and nuclear-effect writes without carrying an earlier authorization. */
@Mixin(targets = {
        "com.wariumce.procedures.BurnBlockProcedure",
        "com.wariumce.procedures.FissionEffectsProcedure",
        "com.wariumce.procedures.FusionEffectsProcedure",
        "com.wariumce.procedures.MassBurnBlockProcedure"
}, remap = false)
public abstract class WariumDeferredSetBlockProtectionMixin {
    private static final String SET_BLOCK = "Lnet/minecraft/world/level/LevelAccessor;setBlock(" +
            "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z";

    @WrapOperation(method = "lambda$execute$0", at = @At(value = "INVOKE", target = SET_BLOCK),
            remap = false)
    private static boolean cmi$protectDeferredSetBlock(LevelAccessor level, BlockPos position, BlockState state,
                                                       int flags, Operation<Boolean> original) {
        if (!WariumWorldMutationProtection.allowWorldMutation(level, position)) return false;
        return original.call(level, position, state, flags);
    }
}
