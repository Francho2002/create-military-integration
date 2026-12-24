package local.cmi.mixin.warn;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import local.cmi.core.WarnauticsNativeControls;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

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
            "Lcom/cbc_more_content/compat/SableDropCompat;resolveLaunch(Lnet/minecraft/server/level/ServerLevel;" +
                    "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/Vec3;" +
                    "Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)" +
                    "Lcom/cbc_more_content/compat/SableDropCompat$LaunchFrame;"), remap = false)
    @Coerce
    private static Object cmi$validateNativeRocketPodFrame(ServerLevel level, BlockPos lookup, Vec3 anchor,
            Vec3 velocity, Vec3 direction, Operation<Object> original) {
        Object frame = original.call(level, lookup, anchor, velocity, direction);
        return WarnauticsNativeControls.acceptNativeRocketPodLaunchFrame(
                level, lookup, anchor, velocity, direction, frame);
    }

    @WrapOperation(method = LAUNCH_ROCKET, at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/level/ServerLevel;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"),
            remap = false)
    private static boolean cmi$recordConfirmedMountedLaunch(ServerLevel level, Entity projectile,
                                                             Operation<Boolean> original) {
        WarnauticsNativeControls.beforeNativeRocketPodSpawn(level, projectile);
        boolean added = original.call(level, projectile);
        return WarnauticsNativeControls.afterNativeRocketPodSpawn(level, projectile, added);
    }
}
