package local.cmi.mixin.airwar;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import local.cmi.core.AirWarNativeControls;
import local.cmi.core.AirWarNativeControls.PlacementToken;
import local.cmi.core.AirWarNativeControls.UseOnToken;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** Keeps Air War's native linking item and data; every mutating path receives a short-lived server gate. */
@Pseudo
@Mixin(targets = "hi.item.RocketDataLinkItem", remap = false)
public abstract class RocketDataLinkItemAuthorizationMixin {
    @WrapMethod(method = "use(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResultHolder;",
            remap = false)
    private InteractionResultHolder<ItemStack> cmi$clearSessionOnNativeShiftUse(
            Level level, Player player, InteractionHand hand,
            Operation<InteractionResultHolder<ItemStack>> original) {
        AirWarNativeControls.beforeToolUse(level, player, hand);
        return original.call(level, player, hand);
    }

    @WrapMethod(method = "useOn(Lnet/minecraft/world/item/context/UseOnContext;)Lnet/minecraft/world/InteractionResult;",
            remap = false)
    private InteractionResult cmi$authorizeNativeLinkInteraction(UseOnContext context,
                                                                  Operation<InteractionResult> original) {
        UseOnToken token = AirWarNativeControls.beginToolUseOn(context);
        if (!token.allowed()) return InteractionResult.FAIL;
        UseOnToken previous = AirWarNativeControls.pushUseOn(token);
        try {
            InteractionResult result = original.call(context);
            AirWarNativeControls.finishToolUseOn(token, result);
            return result;
        } catch (RuntimeException | Error failure) {
            AirWarNativeControls.abortToolUseOn(token);
            throw failure;
        } finally {
            AirWarNativeControls.popUseOn(previous);
        }
    }

    @WrapMethod(method = "placeBlock(Lnet/minecraft/world/item/context/BlockPlaceContext;Lnet/minecraft/world/level/block/state/BlockState;)Z",
            remap = false)
    protected boolean cmi$captureControllerAndScopeLinks(BlockPlaceContext context, BlockState state,
                                                          Operation<Boolean> original) {
        PlacementToken token = AirWarNativeControls.beginPlaceBlock(context, state);
        boolean placed = false;
        try {
            placed = original.call(context, state);
            return placed;
        } finally {
            AirWarNativeControls.finishPlaceBlock(token, context, state, placed);
        }
    }
}
