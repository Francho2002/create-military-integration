package local.cmi.mixin.warium;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Guards only toxic-cloud effects carrying the exact versioned military-origin marker. */
@Mixin(targets = "com.wariumce.procedures.ToxicCloudEntityProcedure", remap = false)
public abstract class ToxicCloudEntityEffectProtectionMixin {
    private static final String EXECUTE = "execute(Lnet/minecraft/world/level/LevelAccessor;DDDL" +
            "net/minecraft/world/entity/Entity;)V";
    private static final String HURT = "Lnet/minecraft/world/entity/Entity;hurt(" +
            "Lnet/minecraft/world/damagesource/DamageSource;F)Z";
    private static final String ADD_EFFECT = "Lnet/minecraft/world/entity/LivingEntity;addEffect(" +
            "Lnet/minecraft/world/effect/MobEffectInstance;)Z";

    @WrapMethod(method = EXECUTE, remap = false)
    private static void cmi$scopeMilitaryToxicCloud(LevelAccessor world, double x, double y, double z,
            Entity cloud, Operation<Void> original) {
        if (!WariumWorldMutationProtection.shouldGuardToxicCloudEffects(cloud)) {
            original.call(world, x, y, z, cloud);
            return;
        }
        // The marker is provenance only. No author is inferred from cloud position or entity fields.
        WariumWorldMutationProtection.runBoundedUnattributedEntityEffectOperation(world,
                () -> original.call(world, x, y, z, cloud));
    }

    @WrapOperation(method = EXECUTE, at = @At(value = "INVOKE", target = ADD_EFFECT), remap = false)
    private static boolean cmi$protectMilitaryCloudEffect(LivingEntity target, MobEffectInstance effect,
            Operation<Boolean> original) {
        return WariumWorldMutationProtection.allowEntityEffect(target) && original.call(target, effect);
    }

    @WrapOperation(method = EXECUTE, at = @At(value = "INVOKE", target = HURT), remap = false)
    private static boolean cmi$protectMilitaryCloudDamage(Entity target, DamageSource source, float amount,
            Operation<Boolean> original) {
        return WariumWorldMutationProtection.allowEntityEffect(target) &&
                original.call(target, source, amount);
    }
}
