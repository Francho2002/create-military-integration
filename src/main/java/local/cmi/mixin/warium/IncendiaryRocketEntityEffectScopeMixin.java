package local.cmi.mixin.warium;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Establishes the source scope when the deferred incendiary-rocket callback actually executes. */
@Mixin(targets = "com.wariumce.procedures.IncindiaryRocketHitProcedure", remap = false)
public abstract class IncendiaryRocketEntityEffectScopeMixin {
    private static final String INCENDIARY = "Lcom/wariumce/procedures/IncindiaryExplosionProcedure;execute(" +
            "Lnet/minecraft/world/level/LevelAccessor;DDD)V";

    @WrapOperation(method = "lambda$execute$0(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)V",
            at = @At(value = "INVOKE", target = INCENDIARY), remap = false)
    private static void cmi$scopeRocketHit(LevelAccessor level, double x, double y, double z,
            Operation<Void> original, @Local(argsOnly = true) Entity source) {
        WariumWorldMutationProtection.runEntityEffectOperation(level, new Entity[] {source},
                () -> original.call(level, x, y, z));
    }
}
