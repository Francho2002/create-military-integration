package local.cmi.mixin.airwar;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueSettingsPacket;
import local.cmi.core.AirWarNativeControls;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;

/** Preserves Create's packet and value behavior, gating only the optional Air War AA component. */
@Mixin(value = ValueSettingsPacket.class, remap = false)
public abstract class AirWarValueSettingsAuthorizationMixin {
    @WrapMethod(method = "applySettings(Lnet/minecraft/server/level/ServerPlayer;Lcom/simibubi/create/foundation/blockEntity/SmartBlockEntity;)V",
            remap = false)
    protected void cmi$authorizeAirWarValueSettings(ServerPlayer player, SmartBlockEntity component,
                                                     Operation<Void> original) {
        if (AirWarNativeControls.allowCreateValueSettings(player, component)) original.call(player, component);
    }
}
