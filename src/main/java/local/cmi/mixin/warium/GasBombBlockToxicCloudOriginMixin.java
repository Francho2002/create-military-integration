package local.cmi.mixin.warium;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Marks only the GasBombBlock.wasExploded route as a military cloud source. */
@Mixin(targets = "com.wariumce.block.GasBombBlock", remap = false)
public abstract class GasBombBlockToxicCloudOriginMixin {
    @WrapOperation(method = "wasExploded(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;" +
            "Lnet/minecraft/world/level/Explosion;)V",
            at = @At(value = "INVOKE", target = "Lcom/wariumce/procedures/GasExplosionProcedure;execute(" +
                    "Lnet/minecraft/world/level/LevelAccessor;DDD)V"), remap = false)
    private void cmi$markBlockGasBombOrigin(LevelAccessor world, double x, double y, double z,
            Operation<Void> original) {
        WariumWorldMutationProtection.runMilitaryToxicCloudSpawnOperation(world,
                () -> original.call(world, x, y, z));
    }
}
