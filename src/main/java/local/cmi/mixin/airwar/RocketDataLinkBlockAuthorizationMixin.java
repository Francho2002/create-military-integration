package local.cmi.mixin.airwar;

import local.cmi.core.AirWarNativeControls;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Starts a bounded controller session only for its current, nearby component owner. */
@Pseudo
@Mixin(targets = "hi.block.RocketDataLinkBlock", remap = false)
public abstract class RocketDataLinkBlockAuthorizationMixin {
    @Inject(method = "useWithoutItem(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void cmi$authorizeNativeControllerUi(BlockState state, Level level, BlockPos position,
                                                 Player player, BlockHitResult hit,
                                                 CallbackInfoReturnable<InteractionResult> callback) {
        if (level == null || level.isClientSide) return;
        if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer) ||
                !AirWarNativeControls.openController(serverLevel, serverPlayer, position))
            callback.setReturnValue(InteractionResult.FAIL);
    }
}
