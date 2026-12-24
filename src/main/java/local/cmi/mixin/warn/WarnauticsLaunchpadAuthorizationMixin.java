package local.cmi.mixin.warn;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import local.cmi.core.WarnauticsNativeControls;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.Coerce;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

/** Stops unauthorized launches before the native target fallback and records only current radar launches. */
@Pseudo
@Mixin(targets = "com.cbc_more_content.block.MissileLaunchpadBlock", remap = false)
public abstract class WarnauticsLaunchpadAuthorizationMixin {
    private static final String LAUNCH = "launch(Lnet/minecraft/server/level/ServerLevel;" +
            "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)" +
            "Lcom/cbc_more_content/block/MissileLaunchpadBlock$Result;";

    @Inject(method = LAUNCH, at = @At("HEAD"), cancellable = true, remap = false)
    private static void cmi$authorizeLaunch(ServerLevel level, BlockPos position, BlockState state,
            CallbackInfoReturnable<Object> callback) {
        if (!WarnauticsNativeControls.allowMissileLaunch(level, position))
            callback.setReturnValue(noTargetResult());
    }

    @WrapOperation(method = LAUNCH, at = @At(value = "INVOKE", target =
            "Lcom/cbc_more_content/munitions/CruiseMissileProjectile;setController(Lnet/minecraft/core/BlockPos;)V"),
            remap = false)
    private static void cmi$recordRadarLaunch(@Coerce Object missile, BlockPos monitor,
            Operation<Void> original) {
        original.call(missile, monitor);
        if (missile instanceof Entity entity && entity.level() instanceof ServerLevel level)
            WarnauticsNativeControls.recordRadarLaunchAttribution(level, monitor, entity);
    }

    private static Object noTargetResult() {
        try {
            Class<?> result = Class.forName("com.cbc_more_content.block.MissileLaunchpadBlock$Result", false,
                    WarnauticsLaunchpadAuthorizationMixin.class.getClassLoader());
            return result.getField("NO_TARGET").get(null);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException unavailable) {
            throw new IllegalStateException("Warnautics launch result contract is unavailable", unavailable);
        }
    }
}
