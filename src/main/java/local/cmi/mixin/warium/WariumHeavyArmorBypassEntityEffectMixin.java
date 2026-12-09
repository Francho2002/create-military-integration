package local.cmi.mixin.warium;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;

/** The exact three-entity Warium armor-bypass family; first entity is the hit target. */
@Mixin(targets = {
        "com.wariumce.procedures.ArmorBypassHeavyProcedure",
        "com.wariumce.procedures.ArmorBypassMediumProcedure",
        "com.wariumce.procedures.ArmorBypassPelletProcedure",
        "com.wariumce.procedures.ArmorBypassTinyProcedure"
}, remap = false)
public abstract class WariumHeavyArmorBypassEntityEffectMixin {
    @WrapMethod(method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;" +
            "Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;)V", remap = false)
    private static void cmi$protectProjectileHit(LevelAccessor level, double x, double y, double z,
            Entity target, Entity source, Entity attacker, Operation<Void> original) {
        WariumWorldMutationProtection.runEntityEffectOperation(level, new Entity[] {source, attacker}, () -> {
            if (WariumWorldMutationProtection.allowEntityEffect(target))
                original.call(level, x, y, z, target, source, attacker);
        });
    }
}
