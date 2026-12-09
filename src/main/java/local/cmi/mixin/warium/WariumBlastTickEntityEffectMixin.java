package local.cmi.mixin.warium;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;

/** Per-entity callback from the exact Warium fusion and nuclear blast tick paths. */
@Mixin(targets = {
        "com.wariumce.procedures.FusionBlastTickProcedure",
        "com.wariumce.procedures.NuclearBlastEntityTickProcedure"
}, remap = false)
public abstract class WariumBlastTickEntityEffectMixin {
    @WrapMethod(method = "lambda$execute$2(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;" +
            "DDDLnet/minecraft/world/level/LevelAccessor;)V", remap = false)
    private static void cmi$protectBlastTarget(Entity source, Entity target, double x, double y, double z,
            LevelAccessor level, Operation<Void> original) {
        WariumWorldMutationProtection.runEntityEffectOperation(level, new Entity[] {source}, () -> {
            if (WariumWorldMutationProtection.allowEntityEffect(target))
                original.call(source, target, x, y, z, level);
        });
    }
}
