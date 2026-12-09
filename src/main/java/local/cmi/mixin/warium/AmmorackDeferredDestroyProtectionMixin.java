package local.cmi.mixin.warium;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The delayed ammo-rack callback has coordinates only and is rechecked as unattributed work. */
@Mixin(targets = "com.wariumce.procedures.AmmorackDetonatedUpdateTickProcedure", remap = false)
public abstract class AmmorackDeferredDestroyProtectionMixin {
    private static final String DESTROY_BLOCK = "Lnet/minecraft/world/level/LevelAccessor;destroyBlock(" +
            "Lnet/minecraft/core/BlockPos;Z)Z";

    @WrapOperation(method = "lambda$execute$3", at = @At(value = "INVOKE", target = DESTROY_BLOCK),
            remap = false)
    private static boolean cmi$protectDeferredRackDestroy(LevelAccessor level, BlockPos position,
                                                          boolean drops, Operation<Boolean> original) {
        if (!WariumWorldMutationProtection.allowWorldMutation(level, position)) return false;
        return original.call(level, position, drops);
    }
}
