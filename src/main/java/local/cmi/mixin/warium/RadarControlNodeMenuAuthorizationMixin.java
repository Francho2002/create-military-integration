package local.cmi.mixin.warium;

import dev.lumareth.moremissiles.compat.createradars.block.entities.RadarControlNodeBlockEntity;
import dev.lumareth.moremissiles.compat.createradars.menu.RadarControlNodeMenu;
import local.cmi.core.BetterMissilesNativeControls;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import com.simibubi.create.foundation.gui.menu.MenuBase;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.Unique;

/** Revalidates permissions at the original menu's server-side write boundaries. */
@Mixin(value = RadarControlNodeMenu.class, remap = false)
public abstract class RadarControlNodeMenuAuthorizationMixin {
    @Inject(method = "clickMenuButton(Lnet/minecraft/world/entity/player/Player;I)Z",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void cmi$authorizeButton(Player player, int buttonId, CallbackInfoReturnable<Boolean> callback) {
        if (player != null && player.level().isClientSide) return;
        if (player != null && BetterMissilesNativeControls.canConfigureNode(
                player.level(), player, cmi$node())) return;
        if (player != null) BetterMissilesNativeControls.reportNodeDenied(player);
        callback.setReturnValue(false);
    }

    @Inject(method = "saveData(Ldev/lumareth/moremissiles/compat/createradars/block/entities/RadarControlNodeBlockEntity;)V",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void cmi$authorizeSave(RadarControlNodeBlockEntity node, CallbackInfo callback) {
        MenuBase<?> menu = (MenuBase<?>) (Object) this;
        Player player = menu.player;
        if (player != null && player.level().isClientSide) return;
        if (player != null && node == menu.contentHolder &&
                BetterMissilesNativeControls.canConfigureNode(player.level(), player, node)) return;
        if (player != null) BetterMissilesNativeControls.reportNodeDenied(player);
        callback.cancel();
    }

    @Unique
    private RadarControlNodeBlockEntity cmi$node() {
        Object holder = ((MenuBase<?>) (Object) this).contentHolder;
        return holder instanceof RadarControlNodeBlockEntity node ? node : null;
    }
}
