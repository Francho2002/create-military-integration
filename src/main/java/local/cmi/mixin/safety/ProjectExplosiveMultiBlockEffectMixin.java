package local.cmi.mixin.safety;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** The auxiliary multi-block entity's exact direct hurt call is guarded without enabling CIWS acquisition. */
@Pseudo
@Mixin(targets = "lil1llilol11.lo1i1iloioil.l0oiil00li01l1i11110ii01", remap = false)
public abstract class ProjectExplosiveMultiBlockEffectMixin {
    @WrapOperation(method = "l1i0o00l00i1iioiiilll000()V", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/LivingEntity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"),
            remap = false)
    private boolean cmi$protectMultiBlockEntityEffect(LivingEntity target, DamageSource source, float amount,
            Operation<Boolean> original) {
        return WariumWorldMutationProtection.allowEntityEffect(target) &&
                original.call(target, source, amount);
    }
}
