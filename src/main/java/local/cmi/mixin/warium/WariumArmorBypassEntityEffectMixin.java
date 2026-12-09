package local.cmi.mixin.warium;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;

/** Localized authorization for Warium ballistics and projectile-on-hit armor bypass procedures. */
@Mixin(targets = {
        "com.wariumce.procedures.ArmorBypassHeavyGenericProcedure",
        "com.wariumce.procedures.ArmorBypassSpallProcedure",
        "com.wariumce.procedures.GeneralArmorBypassProcedure",
        "com.wariumce.procedures.GenericArmorBypassProcedure",
        "com.wariumce.procedures.WhitePhosphorusHitEntityProcedure"
}, remap = false)
public abstract class WariumArmorBypassEntityEffectMixin {
    @WrapMethod(method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;" +
            "Lnet/minecraft/world/entity/Entity;)V", remap = false)
    private static void cmi$protectProjectileHit(LevelAccessor level, double x, double y, double z,
            Entity target, Entity source, Operation<Void> original) {
        WariumWorldMutationProtection.runEntityEffectOperation(level, new Entity[] {source}, () -> {
            if (WariumWorldMutationProtection.allowEntityEffect(target))
                original.call(level, x, y, z, target, source);
        });
    }
}
