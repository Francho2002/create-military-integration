package local.cmi.mixin.warn;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import local.cmi.core.WarnauticsNativeControls;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Keeps mounted Warnautics Rocket Pod firing on its native Sable launch and physics path. */
@Pseudo
@Mixin(targets = "com.cbc_more_content.block.RocketPodBlock", remap = false)
public abstract class WarnauticsRocketPodAuthorizationMixin {
    private static final String LAUNCH_ROCKET = "launchRocket(Lnet/minecraft/server/level/ServerLevel;" +
            "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z";

    @WrapMethod(method = LAUNCH_ROCKET, remap = false)
    private static boolean cmi$authorizeMountedRocketPod(ServerLevel level, BlockPos position, BlockState state,
                                                          Operation<Boolean> original) {
        return WarnauticsNativeControls.withRocketPodLaunch(level, position, state,
                () -> original.call(level, position, state));
    }

    @WrapOperation(method = LAUNCH_ROCKET, at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/level/ServerLevel;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"),
            remap = false)
    private static boolean cmi$recordConfirmedMountedLaunch(ServerLevel level, Entity projectile,
                                                             Operation<Boolean> original) {
        boolean added = original.call(level, projectile);
        if (added) WarnauticsNativeControls.recordMountedRocketPodProjectile(level, projectile);
        return added;
    }
}
