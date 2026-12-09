package local.cmi.mixin.warium;

import dev.lumareth.moremissiles.compat.createradars.block.block.RadarControlNodeBlock;
import dev.lumareth.moremissiles.compat.createradars.block.entities.RadarControlNodeBlockEntity;
import local.cmi.core.BetterMissilesNativeControls;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Gates only the original empty-hand menu opening; status inspection remains native and read-only. */
@Mixin(value = RadarControlNodeBlock.class, remap = false)
public abstract class RadarControlNodeBlockAuthorizationMixin {
    @Inject(method = "useWithoutItem(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void cmi$authorizeNodeMenu(BlockState state, Level level, BlockPos pos, Player player,
                                       BlockHitResult hit, CallbackInfoReturnable<InteractionResult> callback) {
        if (!(level instanceof ServerLevel serverLevel)) return;
        if (player != null && (player.isShiftKeyDown() || !player.getMainHandItem().isEmpty())) return;
        if (!(level.getBlockEntity(pos) instanceof RadarControlNodeBlockEntity node) ||
                (player != null && BetterMissilesNativeControls.canConfigureNode(serverLevel, player, node))) return;
        BetterMissilesNativeControls.reportNodeDenied(player);
        callback.setReturnValue(InteractionResult.FAIL);
    }
}
