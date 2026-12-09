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

/** Per-target territorial check for verified fission/fusion scorch secondary effects. */
@Mixin(targets = {
        "com.wariumce.procedures.FusionScorchProcedure",
        "com.wariumce.procedures.ScorchProcedure"
}, remap = false)
public abstract class WariumCoordinateEntityDamageProtectionMixin {
    private static final String EXECUTE = "execute(Lnet/minecraft/world/level/LevelAccessor;DDD)V";
    private static final String HURT = "Lnet/minecraft/world/entity/Entity;hurt(" +
            "Lnet/minecraft/world/damagesource/DamageSource;F)Z";

    @WrapMethod(method = EXECUTE, remap = false)
    private static void cmi$scopeScorch(LevelAccessor level, double x, double y, double z,
            Operation<Void> original) {
        WariumWorldMutationProtection.runUnattributedEntityEffectOperation(level,
                () -> original.call(level, x, y, z));
    }

    @WrapOperation(method = EXECUTE, at = @At(value = "INVOKE", target = HURT), remap = false)
    private static boolean cmi$protectScorchTarget(Entity target, DamageSource damage, float amount,
            Operation<Boolean> original) {
        return WariumWorldMutationProtection.allowEntityEffect(target) && original.call(target, damage, amount);
    }
}
