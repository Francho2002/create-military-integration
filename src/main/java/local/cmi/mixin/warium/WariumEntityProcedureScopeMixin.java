package local.cmi.mixin.warium;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;

/** Revalidates the explicit source entity when a hit procedure executes. */
@Mixin(targets = {
        "com.wariumce.procedures.EradicatorDamagedProcedure",
        "com.wariumce.procedures.XLBulletHitBlockProcedure"
}, remap = false)
public abstract class WariumEntityProcedureScopeMixin {
    @WrapMethod(method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
            remap = false)
    private static void cmi$scopeEntityHit(LevelAccessor level, double x, double y, double z, Entity source,
            Operation<Void> original) {
        WariumWorldMutationProtection.runSourceOperation(level, source,
                () -> original.call(level, x, y, z, source));
    }
}
