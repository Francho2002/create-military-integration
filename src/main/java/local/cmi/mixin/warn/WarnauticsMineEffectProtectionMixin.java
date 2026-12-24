package local.cmi.mixin.warn;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import local.cmi.diplomacy.WarnauticsEffectProtection;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Guards the exact Warium-style pressure and block-chip callsites used by Warnautics mine detonation. */
@Pseudo
@Mixin(targets = "com.cbc_more_content.effects.MineExplosionHandler", remap = false)
public abstract class WarnauticsMineEffectProtectionMixin {
    @WrapMethod(method = "detonateSmallShrapnel(Lnet/minecraft/server/level/ServerLevel;" +
            "Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;" +
            "Lnet/minecraft/world/phys/Vec3;F)V", remap = false)
    private static void cmi$scopeMineDetonation(ServerLevel level, Entity source, DamageSource damage,
            Vec3 center, float power, Operation<Void> original) {
        WarnauticsEffectProtection.runMineDetonation(level, source,
                () -> original.call(level, source, damage, center, power));
    }

    @WrapOperation(method = "detonateSmallShrapnel(Lnet/minecraft/server/level/ServerLevel;" +
            "Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;" +
            "Lnet/minecraft/world/phys/Vec3;F)V", at = @At(value = "INVOKE", target =
            "Lrbasamoyai/createbigcannons/CreateBigCannons;handleCustomExplosion(" +
            "Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/Explosion;)V"), remap = false)
    private static void cmi$scopeExactMineExplosion(Level level, Explosion explosion, Operation<Void> original) {
        WarnauticsEffectProtection.runExplosionInstance(explosion,
                () -> original.call(level, explosion));
    }

    @WrapOperation(method = "applyPressure(Lnet/minecraft/server/level/ServerLevel;" +
            "Lnet/minecraft/world/damagesource/DamageSource;Lnet/minecraft/world/phys/Vec3;F)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;hurt(" +
                    "Lnet/minecraft/world/damagesource/DamageSource;F)Z"), remap = false)
    private static boolean cmi$protectPressureDamage(LivingEntity target, DamageSource source,
            float amount, Operation<Boolean> original) {
        return WarnauticsEffectProtection.allowEntityEffect(target) && original.call(target, source, amount);
    }

    @WrapOperation(method = "applyPressure(Lnet/minecraft/server/level/ServerLevel;" +
            "Lnet/minecraft/world/damagesource/DamageSource;Lnet/minecraft/world/phys/Vec3;F)V",
            at = @At(value = "INVOKE", target = "Lcom/cbc_more_content/effects/ConcussionHandler;offer(" +
                    "Lnet/minecraft/server/level/ServerPlayer;FDDZ)V"), remap = false)
    private static void cmi$protectPressureConcussion(ServerPlayer target, float power, double falloff,
            double transmission, boolean lineOfSight, Operation<Void> original) {
        if (WarnauticsEffectProtection.allowEntityEffect(target))
            original.call(target, power, falloff, transmission, lineOfSight);
    }

    @WrapMethod(method = "mayChipBlock(Lnet/minecraft/server/level/ServerLevel;" +
            "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/Vec3;)Z", remap = false)
    private static boolean cmi$protectBlockChip(ServerLevel level, BlockPos position, Vec3 center,
            Operation<Boolean> original) {
        boolean nativeAllowed = original.call(level, position, center);
        return nativeAllowed && WariumWorldMutationProtection.allowWorldMutation(level, position);
    }
}
