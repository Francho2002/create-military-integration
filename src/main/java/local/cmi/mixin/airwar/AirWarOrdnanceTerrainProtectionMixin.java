package local.cmi.mixin.airwar;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Bounds and protects the exact direct terrain-scar helper used by embedded Air War ordnance. */
@Pseudo
@Mixin(targets = "hi.util.OrdnanceImpactTerrain", remap = false)
public abstract class AirWarOrdnanceTerrainProtectionMixin {
    private static final String SET_BLOCK = "Lnet/minecraft/server/level/ServerLevel;setBlock(" +
            "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z";

    @WrapMethod(method = "scar(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/BlockPos;)" +
            "Lnet/minecraft/core/BlockPos;", remap = false)
    private static BlockPos cmi$scopeTerrainScar(Entity source, BlockPos impact, Operation<BlockPos> original) {
        if (!(source.level() instanceof ServerLevel level)) return original.call(source, impact);
        return WariumWorldMutationProtection.runOperationResult(level,
                () -> original.call(source, impact));
    }

    @WrapOperation(method = "scar(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/BlockPos;)" +
            "Lnet/minecraft/core/BlockPos;", at = @At(value = "INVOKE", target = SET_BLOCK), remap = false)
    private static boolean cmi$protectScarWrite(ServerLevel level, BlockPos position, BlockState state, int flags,
            Operation<Boolean> original) {
        return WariumWorldMutationProtection.allowWorldMutation(level, position) &&
                original.call(level, position, state, flags);
    }
}
