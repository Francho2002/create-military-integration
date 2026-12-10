package local.cmi.mixin.safety;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Rechecks only the Mk 82 direct entity-damage callsite. */
@Pseudo
@Mixin(targets = "lil1llilol11.lo1i1iloioil.l0io0i1o00lll00olo0110ii", remap = false)
public abstract class ProjectExplosiveSmallBombEffectMixin {
    @WrapOperation(method = "l0o001o0ol0ilooioooil11i(Lnet/minecraft/server/level/ServerLevel;D)V",
            at = @At(value = "INVOKE", target =
                    "Lnet/minecraft/world/entity/LivingEntity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"),
            remap = false)
    private boolean cmi$protectSmallBombEntityEffect(LivingEntity target, DamageSource source, float amount,
            Operation<Boolean> original) {
        return WariumWorldMutationProtection.allowProjectExplosiveEntityEffect(target) &&
                original.call(target, source, amount);
    }

    @WrapOperation(method = "l0o001o0ol0ilooioooil11i(Lnet/minecraft/server/level/ServerLevel;D)V",
            at = @At(value = "INVOKE", target =
                    "Lnet/minecraft/world/entity/LivingEntity;setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"),
            remap = false)
    private static void cmi$protectSmallBombImpulse(LivingEntity target, Vec3 movement, Operation<Void> original) {
        if (WariumWorldMutationProtection.allowProjectExplosiveEntityEffect(target)) original.call(target, movement);
    }
}
