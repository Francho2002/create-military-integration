package local.cmi.mixin.warn;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import local.cmi.diplomacy.WarnauticsEffectProtection;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;

/** Carries exact explosion-object identity only while the audited Warnautics explode call is on the stack. */
@Pseudo
@Mixin(targets = "com.cbc_more_content.effects.WarnauticsExplosion", remap = false)
public abstract class WarnauticsExplosionProtectionMixin {
    @Shadow @Final protected Level level;

    @WrapMethod(method = "explode()V", remap = false)
    private void cmi$scopeExactExplosion(Operation<Void> original) {
        Explosion explosion = (Explosion) (Object) this;
        WariumWorldMutationProtection.runOperation(level,
                () -> WarnauticsEffectProtection.runExplosionInstance(explosion, () -> original.call()));
    }
}
