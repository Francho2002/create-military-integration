package local.cmi.mixin.warn;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import local.cmi.core.WarnauticsNativeControls;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.Coerce;

/** Keeps Aim-9 selection inside the existing CMI neutralization allowlist. */
@Pseudo
@Mixin(targets = "com.cbc_more_content.block.Aim9BlockEntity", remap = false)
public abstract class WarnauticsAim9TargetAuthorizationMixin {
    @WrapMethod(method = "lambda$serverTick$3(Lnet/minecraft/server/level/ServerLevel;" +
            "Lnet/minecraft/core/BlockPos;Lcom/cbc_more_content/munitions/CruiseMissileProjectile;)Z",
            remap = false)
    private static boolean cmi$authorizeCruiseMissileTarget(ServerLevel level, BlockPos position,
            @Coerce Object target, Operation<Boolean> original) {
        return original.call(level, position, target) && target instanceof Entity entity &&
                WarnauticsNativeControls.allowAim9Target(level, position, entity);
    }
}
