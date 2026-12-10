package local.cmi.mixin.safety;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Covers only the smoke-trail direct terrain writes, including its checked LevelChunk setter path. */
@Pseudo
@Mixin(targets = "lil1llilol11.lo1i1iloioil.lo1iioil1oo1i0io01l1i1lo", remap = false)
public abstract class ProjectExplosiveSmokeBlockMutationMixin {
    private static final String SET_BLOCK =
            "Lnet/minecraft/server/level/ServerLevel;setBlock(Lnet/minecraft/core/BlockPos;" +
                    "Lnet/minecraft/world/level/block/state/BlockState;I)Z";
    @WrapOperation(method = {
            "ll1ol00o111oioool0l011lo(Lnet/minecraft/server/level/ServerLevel;DDDDD)V",
            "ll1ol00o111oioool0l011lo(Lnet/minecraft/server/level/ServerLevel;IIIDDD)V",
            "ll1ol00o111oioool0l011lo(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/LevelChunk;IIIII)V",
            "ll1ol00o111oioool0l011lo(Lnet/minecraft/server/level/ServerLevel;III)V",
            "ll1ol00o111oioool0l011lo(Lnet/minecraft/server/level/ServerLevel;DDDD)V",
            "l0lo0il1ll1ii1ol111ol001(Lnet/minecraft/server/level/ServerLevel;)V",
            "ll1ol00o111oioool0l011lo(Lnet/minecraft/server/level/ServerLevel;I)V"
    }, at = @At(value = "INVOKE", target = SET_BLOCK), remap = false)
    private static boolean cmi$protectSmokeBlockWrites(ServerLevel level, BlockPos position, BlockState state,
            int flags, Operation<Boolean> original) {
        return WariumWorldMutationProtection.allowWorldMutation(level, position) &&
                original.call(level, position, state, flags);
    }

    @WrapOperation(method = "l1ol0lo1loi0ii0o0lii0i0l(Lnet/minecraft/server/level/ServerLevel;)V",
            at = @At(value = "INVOKE", target =
                    "Lnet/minecraft/server/level/ServerLevel;removeBlock(Lnet/minecraft/core/BlockPos;Z)Z"),
            remap = false)
    private static boolean cmi$protectSmokeBlockRemoval(ServerLevel level, BlockPos position, boolean moving,
            Operation<Boolean> original) {
        return WariumWorldMutationProtection.allowWorldMutation(level, position) &&
                original.call(level, position, moving);
    }

    @WrapOperation(method = {
            "ll1ol00o111oioool0l011lo(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/LevelChunk;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)V",
            "ll1ol00o111oioool0l011lo(Lnet/minecraft/server/level/ServerLevel;II)V"
    }, at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/chunk/LevelChunk;setBlockState(Lnet/minecraft/core/BlockPos;" +
                    "Lnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;"),
            remap = false)
    private static BlockState cmi$protectSmokeChunkWrites(LevelChunk chunk, BlockPos position, BlockState state,
            boolean moving, Operation<BlockState> original) {
        if (!WariumWorldMutationProtection.allowWorldMutation(chunk.getLevel(), position)) return null;
        return original.call(chunk, position, state, moving);
    }
}
