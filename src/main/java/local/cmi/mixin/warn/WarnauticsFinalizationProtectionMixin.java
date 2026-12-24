package local.cmi.mixin.warn;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import local.cmi.diplomacy.WarnauticsEffectProtection;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;

/** Filters exact Warnautics explosion block positions before CBC's native finalizer can mutate them. */
@Pseudo
@Mixin(targets = "com.cbc_more_content.effects.WarnauticsExplosion", remap = false)
public abstract class WarnauticsFinalizationProtectionMixin {
    @Shadow @Final protected Level level;

    @WrapMethod(method = "finalizeExplosion(Z)V", remap = false)
    private void cmi$protectFinalization(boolean spawnParticles, Operation<Void> original) {
        if (level instanceof ServerLevel serverLevel) {
            WariumWorldMutationProtection.runOperation(serverLevel, () -> {
                WarnauticsEffectProtection.restrictExplosionBlocks(serverLevel, (Explosion) (Object) this);
                original.call(spawnParticles);
            });
        } else {
            original.call(spawnParticles);
        }
    }
}
