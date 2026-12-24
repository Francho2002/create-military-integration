package local.cmi.mixin.warn;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import local.cmi.diplomacy.WarnauticsEffectProtection;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

/** Bounds the exact native bomb routine and rejects a whole entity effect flow before damage or impulse. */
@Pseudo
@Mixin(targets = "com.cbc_more_content.effects.BombExplosionHandler", remap = false)
public abstract class WarnauticsBombEffectProtectionMixin {
    @WrapMethod(method = "detonateInternal(Lnet/minecraft/server/level/ServerLevel;" +
            "Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;" +
            "Lnet/minecraft/world/phys/Vec3;FFLcom/cbc_more_content/bomb/BombSize;I" +
            "Lcom/cbc_more_content/effects/BombExplosionHandler$FxStyle;)V", remap = false)
    private static void cmi$scopeNativeBomb(ServerLevel level, Entity source, DamageSource damage,
            Vec3 center, float blockPower, float entityPower, @Coerce Object size, int blockBudget,
            @Coerce Object style, Operation<Void> original) {
        WarnauticsEffectProtection.runNativeEffectOperation(level, source,
                () -> original.call(level, source, damage, center, blockPower, entityPower, size, blockBudget, style));
    }

    @WrapOperation(method = "applyBlastToEntities(Lnet/minecraft/server/level/ServerLevel;" +
            "Lcom/cbc_more_content/effects/WarnauticsExplosion;Lnet/minecraft/world/damagesource/DamageSource;" +
            "Lnet/minecraft/world/phys/Vec3;FLcom/cbc_more_content/bomb/BombSize;" +
            "Lcom/cbc_more_content/effects/BombBurstBudget$Lod;)V", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/Entity;ignoreExplosion(Lnet/minecraft/world/level/Explosion;)Z"),
            remap = false)
    private static boolean cmi$authorizeWholeTargetEffect(Entity target, Explosion explosion,
            Operation<Boolean> original) {
        boolean nativeIgnored = original.call(target, explosion);
        boolean cmiAllowed = nativeIgnored || WarnauticsEffectProtection.allowEntityEffect(target);
        return WarnauticsEffectProtection.skipBlastTarget(nativeIgnored, cmiAllowed);
    }
}
