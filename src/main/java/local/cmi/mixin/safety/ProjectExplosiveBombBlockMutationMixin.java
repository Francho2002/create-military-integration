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

/** Guards only direct Mk 82/Mk 84 terrain writes found in the pinned PE classes. */
@Pseudo
@Mixin(targets = {
        "lil1llilol11.lo1i1iloioil.l0io0i1o00lll00olo0110ii",
        "lil1llilol11.lo1i1iloioil.llooi0ilol1o11oiliioo1ll"
}, remap = false)
public abstract class ProjectExplosiveBombBlockMutationMixin {
    private static final String BOMB_TERRAIN_METHOD =
            "ll1ol00o111oioool0l011lo(Lnet/minecraft/server/level/ServerLevel;DDD)V";
    private static final String BOMB_CRATER_METHOD =
            "l0o001o0ol0ilooioooil11i(Lnet/minecraft/server/level/ServerLevel;DDD)V";
    private static final String BOMB_REPLACEMENT_METHOD =
            "ll1ol00o111oioool0l011lo(Lnet/minecraft/server/level/ServerLevel;II)V";

    @WrapOperation(method = BOMB_TERRAIN_METHOD, at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/level/ServerLevel;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;" +
                    "Lnet/minecraft/world/level/block/state/BlockState;)Z"), remap = false)
    private static boolean cmi$protectBombTerrain(ServerLevel level, BlockPos position, BlockState state,
            Operation<Boolean> original) {
        return WariumWorldMutationProtection.allowWorldMutation(level, position) &&
                original.call(level, position, state);
    }

    @WrapOperation(method = {BOMB_CRATER_METHOD, BOMB_REPLACEMENT_METHOD}, at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/level/ServerLevel;setBlock(Lnet/minecraft/core/BlockPos;" +
                    "Lnet/minecraft/world/level/block/state/BlockState;I)Z"), remap = false)
    private static boolean cmi$protectBombBlockWrites(ServerLevel level, BlockPos position, BlockState state,
            int flags, Operation<Boolean> original) {
        return WariumWorldMutationProtection.allowWorldMutation(level, position) &&
                original.call(level, position, state, flags);
    }
}
