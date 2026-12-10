package local.cmi.mixin.safety;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Restricts the nuclear-bomb onHit direct block write without intercepting Level globally. */
@Pseudo
@Mixin(targets = "lil1llilol11.lo1i1iloioil.l0ii1100ol1i0i00oiiliioo", remap = false)
public abstract class ProjectExplosiveNuclearBlockMutationMixin {
    @WrapOperation(method = "onHit(Lnet/minecraft/world/phys/HitResult;)V", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/level/ServerLevel;setBlock(Lnet/minecraft/core/BlockPos;" +
                    "Lnet/minecraft/world/level/block/state/BlockState;I)Z"), remap = false)
    private boolean cmi$protectNuclearBombBlockWrite(ServerLevel level, BlockPos position, BlockState state,
            int flags, Operation<Boolean> original) {
        return WariumWorldMutationProtection.allowWorldMutation(level, position) &&
                original.call(level, position, state, flags);
    }
}
