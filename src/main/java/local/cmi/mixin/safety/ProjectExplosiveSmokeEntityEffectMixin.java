package local.cmi.mixin.safety;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Restricts the exact smoke-trail damage calls; native auxiliary behavior remains otherwise unchanged. */
@Pseudo
@Mixin(targets = "lil1llilol11.lo1i1iloioil.lo1iioil1oo1i0io01l1i1lo", remap = false)
public abstract class ProjectExplosiveSmokeEntityEffectMixin {
    @WrapMethod(method = "ll1ol00o111oioool0l011lo(Lnet/minecraft/server/level/ServerLevel;" +
            "Ljava/lang/Iterable;Lnet/minecraft/world/phys/Vec3;)V", remap = false)
    private static void cmi$scopeSmokeStaticEntityEffects(ServerLevel level, Iterable<?> targets, Vec3 center,
            Operation<Void> original) {
        WariumWorldMutationProtection.runBoundedUnattributedProjectExplosiveEffectOperation(level,
                () -> original.call(level, targets, center));
    }

    @WrapOperation(method = {
            "ll1ol00o111oioool0l011lo(Lnet/minecraft/world/entity/LivingEntity;)Z",
            "lllo0i1lil0lioi010lil111()V",
            "lliolo11liolol000ililil0(Lnet/minecraft/server/level/ServerLevel;)V"
    }, at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/LivingEntity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"),
            remap = false)
    private static boolean cmi$protectSmokeEntityDamage(LivingEntity target, DamageSource source, float amount,
            Operation<Boolean> original) {
        return WariumWorldMutationProtection.allowProjectExplosiveEntityEffect(target) &&
                original.call(target, source, amount);
    }

    @WrapOperation(method = "ll1ol00o111oioool0l011lo(Lnet/minecraft/server/level/ServerLevel;" +
            "Ljava/lang/Iterable;Lnet/minecraft/world/phys/Vec3;)V", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/player/Player;addEffect(Lnet/minecraft/world/effect/MobEffectInstance;)Z"),
            remap = false)
    private static boolean cmi$protectSmokePlayerEffect(Player target, MobEffectInstance effect,
            Operation<Boolean> original) {
        return WariumWorldMutationProtection.allowProjectExplosiveEntityEffect(target) &&
                original.call(target, effect);
    }
}
