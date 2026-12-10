package local.cmi.mixin.safety;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Rechecks the fire-bomb's own direct damage path; secondary entities are not assigned its identity. */
@Pseudo
@Mixin(targets = "lil1llilol11.lo1i1iloioil.l0l1o0io1lol11iioiooii0i", remap = false)
public abstract class ProjectExplosiveFireBombEffectMixin {
    @WrapOperation(method = "ll1ol00o111oioool0l011lo(Lnet/minecraft/server/level/ServerLevel;)V",
            at = @At(value = "INVOKE", target =
                    "Lnet/minecraft/world/entity/LivingEntity;igniteForSeconds(F)V"), remap = false)
    private static void cmi$protectFireBombIgnition(LivingEntity target, float seconds, Operation<Void> original) {
        if (WariumWorldMutationProtection.allowProjectExplosiveEntityEffect(target)) original.call(target, seconds);
    }

    @WrapOperation(method = "ll1ol00o111oioool0l011lo(Lnet/minecraft/server/level/ServerLevel;)V",
            at = @At(value = "INVOKE", target =
                    "Lnet/minecraft/world/entity/LivingEntity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"),
            remap = false)
    private boolean cmi$protectFireBombEntityEffect(LivingEntity target, DamageSource source, float amount,
            Operation<Boolean> original) {
        return WariumWorldMutationProtection.allowProjectExplosiveEntityEffect(target) &&
                original.call(target, source, amount);
    }
}
