package local.cmi.mixin.warium;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Persists an origin marker only on a toxic-cloud entity spawned during a scoped gas-bomb call. */
@Mixin(targets = "com.wariumce.procedures.GasExplosionProcedure", remap = false)
public abstract class GasExplosionToxicCloudMarkingMixin {
    @WrapOperation(method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDD)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;" +
                    "addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"), remap = false)
    private static boolean cmi$persistMilitaryCloudOrigin(ServerLevel level, Entity entity,
            Operation<Boolean> original) {
        WariumWorldMutationProtection.markToxicCloudMilitaryOriginIfCurrent(level, entity);
        return original.call(level, entity);
    }
}
