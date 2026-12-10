package local.cmi.mixin.airwar;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Revalidates every delayed window break when its scheduled callback actually runs. */
@Pseudo
@Mixin(targets = "hi.util.WindowShockwave", remap = false)
public abstract class AirWarWindowShockwaveProtectionMixin {
    private static final String DESTROY_BLOCK = "Lnet/minecraft/server/level/ServerLevel;destroyBlock(" +
            "Lnet/minecraft/core/BlockPos;Z)Z";

    @WrapMethod(method = "lambda$schedule$0(Lnet/minecraft/server/level/ServerLevel;" +
            "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;" +
            "Lnet/minecraft/world/phys/Vec3;)V", remap = false)
    private static void cmi$scopeDelayedWindowBreak(ServerLevel level, BlockPos position, BlockState state,
            Vec3 origin, Operation<Void> original) {
        WariumWorldMutationProtection.runOperation(level,
                () -> original.call(level, position, state, origin));
    }

    @WrapOperation(method = "lambda$schedule$0(Lnet/minecraft/server/level/ServerLevel;" +
            "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;" +
            "Lnet/minecraft/world/phys/Vec3;)V", at = @At(value = "INVOKE", target = DESTROY_BLOCK),
            remap = false)
    private static boolean cmi$protectWindowBreak(ServerLevel level, BlockPos position, boolean drops,
            Operation<Boolean> original) {
        return WariumWorldMutationProtection.allowWorldMutation(level, position) &&
                original.call(level, position, drops);
    }
}
