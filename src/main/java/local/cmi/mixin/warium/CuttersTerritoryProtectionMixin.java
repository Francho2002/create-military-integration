package local.cmi.mixin.warium;

import local.cmi.diplomacy.CuttersBlockEditProtection;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Applies FTB's native block-break permission before Warium's Cutters procedure has side effects. */
@Mixin(targets = "com.wariumce.item.CuttersItem", remap = false)
public abstract class CuttersTerritoryProtectionMixin {
    @Inject(method = "useOn(Lnet/minecraft/world/item/context/UseOnContext;)Lnet/minecraft/world/InteractionResult;",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void cmi$checkNativeBreakPermission(UseOnContext context,
            CallbackInfoReturnable<InteractionResult> callback) {
        if (!CuttersBlockEditProtection.allows(context)) callback.setReturnValue(InteractionResult.FAIL);
    }
}
