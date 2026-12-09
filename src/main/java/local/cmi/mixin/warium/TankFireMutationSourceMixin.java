package local.cmi.mixin.warium;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;

/** Captures only the projectile explicitly passed by Warium and re-resolves it at deferred execution. */
@Mixin(targets = "com.wariumce.procedures.TankFireProjectileHitsBlockProcedure", remap = false)
public abstract class TankFireMutationSourceMixin {
    @WrapMethod(method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
            remap = false)
    private static void cmi$scopeHit(LevelAccessor level, double x, double y, double z, Entity source,
                                     Operation<Void> original) {
        WariumWorldMutationProtection.runSourceOperation(level, source,
                () -> original.call(level, x, y, z, source));
    }

    @WrapMethod(method = "lambda$execute$0(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)V",
            remap = false)
    private static void cmi$scopeDeferredHit(LevelAccessor level, Entity source, Operation<Void> original) {
        WariumWorldMutationProtection.runSourceOperation(level, source,
                () -> original.call(level, source));
    }
}
