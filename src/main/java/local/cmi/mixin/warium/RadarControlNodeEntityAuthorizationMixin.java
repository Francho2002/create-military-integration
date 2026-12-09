package local.cmi.mixin.warium;

import dev.lumareth.moremissiles.compat.createradars.block.entities.RadarControlNodeBlockEntity;
import local.cmi.core.BetterMissilesNativeControls;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Rechecks exact component identity and current owner for the original menu's validity test. */
@Mixin(value = RadarControlNodeBlockEntity.class, remap = false)
public abstract class RadarControlNodeEntityAuthorizationMixin {
    @Inject(method = "canPlayerUse(Lnet/minecraft/world/entity/player/Player;)Z",
            at = @At("RETURN"), cancellable = true, remap = false)
    private void cmi$requireCurrentOwner(Player player, CallbackInfoReturnable<Boolean> callback) {
        if (!callback.getReturnValueZ()) return;
        Level level = ((RadarControlNodeBlockEntity) (Object) this).getLevel();
        if (level instanceof ServerLevel serverLevel &&
                !BetterMissilesNativeControls.canConfigureNode(serverLevel, player,
                        (RadarControlNodeBlockEntity) (Object) this))
            callback.setReturnValue(false);
    }
}
