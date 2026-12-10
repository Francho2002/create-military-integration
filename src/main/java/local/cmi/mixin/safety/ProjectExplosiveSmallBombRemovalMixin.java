package local.cmi.mixin.safety;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Restricts the extra removeBlock call in the exact Mk 82 terrain routine. */
@Pseudo
@Mixin(targets = "lil1llilol11.lo1i1iloioil.l0io0i1o00lll00olo0110ii", remap = false)
public abstract class ProjectExplosiveSmallBombRemovalMixin {
    @WrapOperation(method = "ll1ol00o111oioool0l011lo(Lnet/minecraft/server/level/ServerLevel;DDD)V",
            at = @At(value = "INVOKE", target =
                    "Lnet/minecraft/server/level/ServerLevel;removeBlock(Lnet/minecraft/core/BlockPos;Z)Z"),
            remap = false)
    private static boolean cmi$protectSmallBombRemoval(ServerLevel level, BlockPos position, boolean moving,
            Operation<Boolean> original) {
        return WariumWorldMutationProtection.allowWorldMutation(level, position) &&
                original.call(level, position, moving);
    }
}
