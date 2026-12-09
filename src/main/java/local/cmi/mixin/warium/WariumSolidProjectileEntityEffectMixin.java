package local.cmi.mixin.warium;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;

/** Solid-shell impact uses no source parameter, so claimed/unknown targets receive no inferred author. */
@Mixin(targets = "com.wariumce.procedures.SolidEntityHitProcedure", remap = false)
public abstract class WariumSolidProjectileEntityEffectMixin {
    @WrapMethod(method = "execute(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)V",
            remap = false)
    private static void cmi$protectUnattributedSolidHit(LevelAccessor level, Entity target,
            Operation<Void> original) {
        WariumWorldMutationProtection.runUnattributedEntityEffectOperation(level, () -> {
            if (WariumWorldMutationProtection.allowEntityEffect(target)) original.call(level, target);
        });
    }
}
