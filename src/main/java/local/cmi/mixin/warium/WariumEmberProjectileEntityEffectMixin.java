package local.cmi.mixin.warium;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;

/** Flame-thrower and ember munition impacts are restricted; flares and jet exhaust remain native. */
@Mixin(targets = "com.wariumce.procedures.EmberParticleProjectileHitsLivingEntityProcedure", remap = false)
public abstract class WariumEmberProjectileEntityEffectMixin {
    @WrapMethod(method = "execute(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;" +
            "Lnet/minecraft/world/entity/Entity;)V", remap = false)
    private static void cmi$protectWeaponEmber(LevelAccessor level, Entity target, Entity source,
            Operation<Void> original) {
        var key = source == null ? null : BuiltInRegistries.ENTITY_TYPE.getKey(source.getType());
        String id = key == null ? null : key.toString();
        if (!WariumWorldMutationProtection.isMilitaryEmberSource(id)) {
            original.call(level, target, source);
            return;
        }
        WariumWorldMutationProtection.runEntityEffectOperation(level, new Entity[] {source}, () -> {
            if (WariumWorldMutationProtection.allowEntityEffect(target)) original.call(level, target, source);
        });
    }
}
