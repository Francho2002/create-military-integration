package local.cmi.mixin.airwar;

import local.cmi.core.AirWarAntiAircraftMenuAccess;
import local.cmi.core.AirWarNativeControls;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keeps the native menu while making its server validity depend on current component ownership. */
@Pseudo
@Mixin(targets = "hi.world.inventory.AntiAircraftLauncherMenu", remap = false)
public abstract class AntiAircraftMenuAuthorizationMixin implements AirWarAntiAircraftMenuAccess {
    @Shadow public abstract BlockEntity getBlockEntity();

    @Override
    @Unique
    public BlockEntity cmi$boundComponent() {
        return getBlockEntity();
    }

    @Inject(method = "stillValid(Lnet/minecraft/world/entity/player/Player;)Z",
            at = @At("RETURN"), cancellable = true, remap = false)
    private void cmi$requireCurrentOwner(Player player, CallbackInfoReturnable<Boolean> callback) {
        if (!callback.getReturnValueZ() || player == null || player.level().isClientSide) return;
        if (!(player instanceof ServerPlayer serverPlayer) ||
                !(player.level() instanceof ServerLevel level) ||
                !AirWarNativeControls.canConfigureComponent(level, serverPlayer, getBlockEntity()))
            callback.setReturnValue(false);
    }
}
