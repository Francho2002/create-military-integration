package local.cmi.mixin.warium;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Scopes the fire-shell effect without changing the source-less secondary procedure globally. */
@Mixin(targets = "com.wariumce.procedures.FireShellHitsBlockProcedure", remap = false)
public abstract class FireShellEntityEffectScopeMixin {
    private static final String SMALL_FIRE = "Lcom/wariumce/procedures/SmallfirexplosionProcedure;execute(" +
            "Lnet/minecraft/world/level/LevelAccessor;DDD)V";

    @WrapOperation(method = "execute(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)V",
            at = @At(value = "INVOKE", target = SMALL_FIRE), remap = false)
    private static void cmi$scopeFireShellHit(LevelAccessor level, double x, double y, double z,
            Operation<Void> original, @Local(argsOnly = true) Entity source) {
        WariumWorldMutationProtection.runEntityEffectOperation(level, new Entity[] {source},
                () -> original.call(level, x, y, z));
    }
}
