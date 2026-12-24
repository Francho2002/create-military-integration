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

/** Scopes an authorized Cruise Missile launch around the exact native frame, target and entity insertion. */
@Pseudo
@Mixin(targets = "com.cbc_more_content.block.MissileLaunchpadBlock", remap = false)
public abstract class WarnauticsLaunchpadAuthorizationMixin {
    private static final String LAUNCH = "launch(Lnet/minecraft/server/level/ServerLevel;" +
            "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)" +
            "Lcom/cbc_more_content/block/MissileLaunchpadBlock$Result;";

    @WrapMethod(method = LAUNCH, remap = false)
    @Coerce
    private static Object cmi$scopeAuthorizedCruiseLaunch(ServerLevel level, BlockPos position, BlockState state,
            Operation<Object> original) {
        return WarnauticsNativeControls.withCruiseMissileLaunch(level, position, state,
                () -> original.call(level, position, state));
    }

    @WrapOperation(method = LAUNCH, at = @At(value = "INVOKE", target =
            "Lcom/cbc_more_content/compat/SableDropCompat;resolveLaunch(Lnet/minecraft/server/level/ServerLevel;" +
                    "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/Vec3;" +
                    "Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)" +
                    "Lcom/cbc_more_content/compat/SableDropCompat$LaunchFrame;"), remap = false)
    @Coerce
    private static Object cmi$validateNativeCruiseFrame(ServerLevel level, BlockPos lookup, Vec3 anchor,
            Vec3 velocity, Vec3 direction, Operation<Object> original) {
        Object frame = original.call(level, lookup, anchor, velocity, direction);
        return WarnauticsNativeControls.acceptNativeCruiseLaunchFrame(
                level, lookup, anchor, velocity, direction, frame);
    }

    @WrapOperation(method = LAUNCH, at = @At(value = "INVOKE", target =
            "Lcom/cbc_more_content/munitions/CruiseMissileProjectile;setGuidance(" +
                    "Lcom/cbc_more_content/block/CruiseMissileBlockEntity$Guidance;" +
                    "Lnet/minecraft/core/BlockPos;I)V"), remap = false)
    private static void cmi$validateEffectiveGuidanceTarget(@Coerce Object missile, @Coerce Object guidance,
            BlockPos target, int mode, Operation<Void> original) {
        WarnauticsNativeControls.validateNativeCruiseGuidanceTarget(target);
        original.call(missile, guidance, target, mode);
    }

    @WrapOperation(method = LAUNCH, at = @At(value = "INVOKE", target =
            "Lcom/cbc_more_content/munitions/CruiseMissileProjectile;setTargetEntity(" +
                    "Lnet/minecraft/world/entity/Entity;)V"), remap = false)
    private static void cmi$validateEffectiveRadarEntity(@Coerce Object missile, Entity target,
            Operation<Void> original) {
        WarnauticsNativeControls.validateNativeCruiseTargetEntity(target);
        original.call(missile, target);
    }

    @WrapOperation(method = LAUNCH, at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/level/ServerLevel;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"),
            remap = false)
    private static boolean cmi$confirmNativeMissileSpawn(ServerLevel level, Entity projectile,
            Operation<Boolean> original) {
        WarnauticsNativeControls.beforeNativeCruiseMissileSpawn(level, projectile);
        boolean added = original.call(level, projectile);
        return WarnauticsNativeControls.afterNativeCruiseMissileSpawn(level, projectile, added);
    }
}
