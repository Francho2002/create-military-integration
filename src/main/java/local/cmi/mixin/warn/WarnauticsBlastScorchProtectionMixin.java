package local.cmi.mixin.warn;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Restricts only the audited direct scorch setBlock call; no global Level hook is installed. */
@Pseudo
@Mixin(targets = "com.cbc_more_content.effects.BlastScorch$Change", remap = false)
public abstract class WarnauticsBlastScorchProtectionMixin {
    @Redirect(method = "apply(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;setBlock(" +
                    "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"),
            remap = false)
    private boolean cmi$protectDirectScorch(ServerLevel level, BlockPos position,
                                             BlockState after, int flags) {
        return WariumWorldMutationProtection.allowWorldMutation(level, position) &&
                level.setBlock(position, after, flags);
    }
}
