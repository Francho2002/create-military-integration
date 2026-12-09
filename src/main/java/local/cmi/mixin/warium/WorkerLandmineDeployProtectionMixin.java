package local.cmi.mixin.warium;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;

/** Applies the territorial gate to the complete audited deployment, including its success-side event. */
@Mixin(targets = "com.wariumce.procedures.WorkerLandmineDeployProcedure", remap = false)
public abstract class WorkerLandmineDeployProtectionMixin {
    @WrapMethod(method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDD)V", remap = false)
    private static void cmi$gateLandmineDeployment(LevelAccessor world, double x, double y, double z,
            Operation<Void> original) {
        BlockPos target = BlockPos.containing(x, y, z);
        WariumWorldMutationProtection.runWorldMutationIfAllowed(world, target,
                () -> original.call(world, x, y, z));
    }
}
