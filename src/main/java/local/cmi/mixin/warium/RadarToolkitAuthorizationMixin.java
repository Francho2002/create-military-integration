package local.cmi.mixin.warium;

import dev.lumareth.moremissiles.item.item.RadarToolkitItem;
import local.cmi.core.BetterMissilesNativeControls;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keeps Better Missiles' native toolkit and data format, with a server ownership gate. */
@Mixin(value = RadarToolkitItem.class, remap = false)
public abstract class RadarToolkitAuthorizationMixin {
    @Inject(method = "useOn(Lnet/minecraft/world/item/context/UseOnContext;)Lnet/minecraft/world/InteractionResult;",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void cmi$authorizeNativeToolkitUse(UseOnContext context,
                                               CallbackInfoReturnable<InteractionResult> callback) {
        InteractionResult result = BetterMissilesNativeControls.gateToolkitUse(context);
        if (result != null) callback.setReturnValue(result);
    }
}
