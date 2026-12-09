package local.cmi.mixin.warium;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Applies the caller's scoped authorization only to effects in these weapon-secondary procedures. */
@Mixin(targets = {
        "com.wariumce.procedures.IncindiaryExplosionProcedure",
        "com.wariumce.procedures.SmallfirexplosionProcedure"
}, remap = false)
public abstract class WariumIncendiaryEntityEffectMixin {
    private static final String EXECUTE = "execute(Lnet/minecraft/world/level/LevelAccessor;DDD)V";
    private static final String ADD_EFFECT = "Lnet/minecraft/world/entity/LivingEntity;addEffect(" +
            "Lnet/minecraft/world/effect/MobEffectInstance;)Z";

    @WrapOperation(method = EXECUTE, at = @At(value = "INVOKE", target = ADD_EFFECT), remap = false)
    private static boolean cmi$protectIncendiaryTarget(LivingEntity target, MobEffectInstance effect,
            Operation<Boolean> original) {
        return WariumWorldMutationProtection.allowEntityEffect(target) && original.call(target, effect);
    }
}
