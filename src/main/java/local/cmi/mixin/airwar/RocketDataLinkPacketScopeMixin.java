package local.cmi.mixin.airwar;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import local.cmi.core.AirWarNativeControls;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.Coerce;

/** Carries the authenticated packet sender only across the original synchronous action dispatch. */
@Pseudo
@Mixin(targets = "hi.network.RocketDataLinkPacket", remap = false)
public abstract class RocketDataLinkPacketScopeMixin {
    @WrapMethod(method = "lambda$handleData$1(Lnet/neoforged/neoforge/network/handling/IPayloadContext;Lhi/network/RocketDataLinkPacket;)V",
            remap = false)
    private static void cmi$scopeNativeAction(IPayloadContext context, @Coerce Object packet,
                                               Operation<Void> original) {
        ServerPlayer previous = AirWarNativeControls.pushPacketPlayer(context);
        try {
            original.call(context, packet);
        } finally {
            AirWarNativeControls.popPacketPlayer(previous);
        }
    }
}
