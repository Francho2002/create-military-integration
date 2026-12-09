package local.cmi.mixin.warium;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;

/** Restricts only HEAT's projectile-hit procedure, leaving unrelated cloud and radiation effects native. */
@Mixin(targets = "com.wariumce.procedures.HEATProjectileHitsLivingEntityProcedure", remap = false)
public abstract class WariumHeatProjectileEntityEffectMixin {
    @WrapMethod(method = "execute(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;" +
            "Lnet/minecraft/world/entity/Entity;)V", remap = false)
    private static void cmi$protectHeatHit(LevelAccessor level, Entity target, Entity source,
            Operation<Void> original) {
        WariumWorldMutationProtection.runEntityEffectOperation(level, new Entity[] {source}, () -> {
            if (WariumWorldMutationProtection.allowEntityEffect(target)) original.call(level, target, source);
        });
    }
}
