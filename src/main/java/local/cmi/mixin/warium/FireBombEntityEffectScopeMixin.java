package local.cmi.mixin.warium;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Carries only the explicit projectile source into the incendiary fire-bomb impact operation. */
@Mixin(targets = "com.wariumce.procedures.FireBombProjectileHitProcedure", remap = false)
public abstract class FireBombEntityEffectScopeMixin {
    private static final String INCENDIARY = "Lcom/wariumce/procedures/IncindiaryExplosionProcedure;execute(" +
            "Lnet/minecraft/world/level/LevelAccessor;DDD)V";

    @WrapOperation(method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
            at = @At(value = "INVOKE", target = INCENDIARY), remap = false)
    private static void cmi$scopeFireBombSecondary(LevelAccessor level, double x, double y, double z,
            Operation<Void> original, @Local(argsOnly = true) Entity source) {
        WariumWorldMutationProtection.runEntityEffectOperation(level, new Entity[] {source},
                () -> original.call(level, x, y, z));
    }
}
