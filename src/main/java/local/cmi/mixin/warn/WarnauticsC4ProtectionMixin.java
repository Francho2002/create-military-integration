package local.cmi.mixin.warn;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import local.cmi.diplomacy.WarnauticsEffectProtection;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Prevents C4's follow-up detonation when the direct source-block removal did not succeed. */
@Pseudo
@Mixin(targets = "com.cbc_more_content.block.C4BlockEntity", remap = false)
public abstract class WarnauticsC4ProtectionMixin {
    @WrapMethod(method = "blow(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;)V",
            remap = false)
    private void cmi$scopeC4Removal(ServerLevel level, BlockPos position, Operation<Void> original) {
        WarnauticsEffectProtection.runC4Removal(level, position,
                () -> WariumWorldMutationProtection.runOperation(level,
                        () -> original.call(level, position)));
    }

    @WrapOperation(method = "blow(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;setBlock(" +
                    "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"),
            remap = false)
    private boolean cmi$recordC4Removal(ServerLevel level, BlockPos position, BlockState replacement,
            int flags, Operation<Boolean> original) {
        boolean allowed = WariumWorldMutationProtection.allowWorldMutation(level, position);
        boolean removed = allowed && original.call(level, position, replacement, flags);
        WarnauticsEffectProtection.recordC4Removal(level, position, removed);
        return removed;
    }

    @WrapOperation(method = "blow(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;)V",
            at = @At(value = "INVOKE", target = "Lcom/cbc_more_content/block/C4BlockEntity;explode(" +
                    "Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/phys/Vec3;)V"), remap = false)
    private static void cmi$requireSuccessfulSourceRemoval(ServerLevel level, Vec3 center,
            Operation<Void> original) {
        if (WarnauticsEffectProtection.c4FollowUpAllowed(level)) original.call(level, center);
    }
}
