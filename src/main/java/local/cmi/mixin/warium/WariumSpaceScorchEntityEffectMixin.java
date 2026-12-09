package local.cmi.mixin.warium;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Per-target territorial check for the verified space-fission/fusion scorch secondary effect. */
@Mixin(targets = "com.wariumce.procedures.SpaceScorchProcedure", remap = false)
public abstract class WariumSpaceScorchEntityEffectMixin {
    private static final String EXECUTE = "execute(Lnet/minecraft/world/level/LevelAccessor;DDDD)V";
    private static final String HURT = "Lnet/minecraft/world/entity/Entity;hurt(" +
            "Lnet/minecraft/world/damagesource/DamageSource;F)Z";

    @WrapMethod(method = EXECUTE, remap = false)
    private static void cmi$scopeSpaceScorch(LevelAccessor level, double x, double y, double z, double radius,
            Operation<Void> original) {
        WariumWorldMutationProtection.runUnattributedEntityEffectOperation(level,
                () -> original.call(level, x, y, z, radius));
    }

    @WrapOperation(method = EXECUTE, at = @At(value = "INVOKE", target = HURT), remap = false)
    private static boolean cmi$protectSpaceScorchTarget(Entity target, DamageSource damage, float amount,
            Operation<Boolean> original) {
        return WariumWorldMutationProtection.allowEntityEffect(target) && original.call(target, damage, amount);
    }
}
