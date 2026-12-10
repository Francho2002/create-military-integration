package local.cmi.mixin.airwar;

import java.util.List;
import local.cmi.core.AirWarAntiAircraftUpdateAccess;
import local.cmi.core.AirWarNativeControls;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Gates only Air War's native list-update packet, before its server-side writes. */
@Pseudo
@Mixin(targets = "hi.network.AntiAircraftLauncherUpdatePacket", remap = false)
public abstract class AntiAircraftUpdateAuthorizationMixin implements AirWarAntiAircraftUpdateAccess {
    @Shadow public abstract BlockPos pos();
    @Shadow public abstract List<String> targets();

    @Override
    @Unique
    public BlockPos cmi$position() {
        return pos();
    }

    @Override
    @Unique
    public List<String> cmi$targets() {
        return targets();
    }

    @Inject(method = "lambda$handleData$1(Lnet/neoforged/neoforge/network/handling/IPayloadContext;Lhi/network/AntiAircraftLauncherUpdatePacket;)V",
            at = @At("HEAD"), cancellable = true, remap = false)
    private static void cmi$authorizeUpdate(IPayloadContext context, @Coerce Object packet, CallbackInfo callback) {
        if (context == null || !AirWarNativeControls.authorizeAntiAircraftUpdate(
                context.player() instanceof net.minecraft.server.level.ServerPlayer player ? player : null, packet))
            callback.cancel();
    }
}
