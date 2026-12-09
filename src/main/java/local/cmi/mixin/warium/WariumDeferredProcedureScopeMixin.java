package local.cmi.mixin.warium;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;

/** Coordinate-only queued blast/effect lambdas start fresh operation scopes with no inherited author. */
@Mixin(targets = {
        "com.wariumce.procedures.FissionEffectsProcedure",
        "com.wariumce.procedures.FissionExplosionProcedure",
        "com.wariumce.procedures.FusionEffectsProcedure",
        "com.wariumce.procedures.FusionExplosionProcedure",
        "com.wariumce.procedures.MicroExplosionProcedure",
        "com.wariumce.procedures.NanoExplosionProcedure",
        "com.wariumce.procedures.SmallFragmentExplosionProcedure",
        "com.wariumce.procedures.TinyExplosionProcedure"
}, remap = false)
public abstract class WariumDeferredProcedureScopeMixin {
    @WrapMethod(method = "lambda$execute$0(Lnet/minecraft/world/level/LevelAccessor;DDD)V", remap = false)
    private static void cmi$scopeDeferredProcedure(LevelAccessor level, double x, double y, double z,
            Operation<Void> original) {
        WariumWorldMutationProtection.runOperation(level, () -> original.call(level, x, y, z));
    }
}
