package local.cmi.mixin.warium;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Carries provenance only from the two verified gas-bomb callsites into the cloud spawn call. */
@Mixin(targets = "com.wariumce.procedures.GasBombHitsBlockProcedure", remap = false)
public abstract class GasBombToxicCloudOriginMixin {
    private static final String GAS_EXPLOSION =
            "Lcom/wariumce/procedures/GasExplosionProcedure;execute(" +
                    "Lnet/minecraft/world/level/LevelAccessor;DDD)V";

    @WrapOperation(method = "execute(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)V",
            at = @At(value = "INVOKE", target = GAS_EXPLOSION), remap = false)
    private static void cmi$markProjectileGasBombOrigin(LevelAccessor world, double x, double y, double z,
            Operation<Void> original) {
        WariumWorldMutationProtection.runMilitaryToxicCloudSpawnOperation(world,
                () -> original.call(world, x, y, z));
    }

}
