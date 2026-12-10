package local.cmi.mixin.airwar;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import local.cmi.diplomacy.AirWarEffectProtection;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Protects only the audited Air War explosion utility and its deferred entity effects. */
@Pseudo
@Mixin(targets = "hi.util.ExplosionUtils", remap = false)
public abstract class AirWarExplosionUtilsProtectionMixin {
    private static final String SET_BLOCK = "Lnet/minecraft/world/level/Level;setBlock(" +
            "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z";
    private static final String DESTROY_BLOCK = "Lnet/minecraft/world/level/Level;destroyBlock(" +
            "Lnet/minecraft/core/BlockPos;Z)Z";
    private static final String HURT = "Lnet/minecraft/world/entity/LivingEntity;hurt(" +
            "Lnet/minecraft/world/damagesource/DamageSource;F)Z";

    @WrapMethod(method = "safeExplode(Lnet/minecraft/world/level/Level;DDDFZ)V", remap = false)
    private static void cmi$scopeNullSourceExplosion(Level level, double x, double y, double z, float radius,
            boolean breakBlocks, Operation<Void> original) {
        WariumWorldMutationProtection.runAirWarEffectOperation(level, null,
                () -> original.call(level, x, y, z, radius, breakBlocks));
    }

    @WrapMethod(method = "explodeProjectileImpact(Lnet/minecraft/world/level/LevelAccessor;DDDL" +
            "net/minecraft/world/entity/Entity;Lhi/util/ExplosionUtils$ProjectileExplosionProfile;)V",
            remap = false)
    private static void cmi$scopeProjectileImpact(LevelAccessor level, double x, double y, double z,
            Entity source, @org.spongepowered.asm.mixin.injection.Coerce Object profile,
            Operation<Void> original) {
        WariumWorldMutationProtection.runAirWarEffectOperation(level, source,
                () -> original.call(level, x, y, z, source, profile));
    }

    @WrapOperation(method = "createCustomSphericalCrater(Lnet/minecraft/world/level/Level;DDDF)V",
            at = @At(value = "INVOKE", target = SET_BLOCK), remap = false)
    private static boolean cmi$protectCraterWrite(Level level, BlockPos position, BlockState state, int flags,
            Operation<Boolean> original) {
        if (level.isClientSide) return original.call(level, position, state, flags);
        return WariumWorldMutationProtection.allowWorldMutation(level, position) &&
                original.call(level, position, state, flags);
    }

    @WrapOperation(method = "applyShockwaveEffects(Lnet/minecraft/world/level/Level;DDDF)V",
            at = @At(value = "INVOKE", target = DESTROY_BLOCK), remap = false)
    private static boolean cmi$protectShockwaveBreak(Level level, BlockPos position, boolean drops,
            Operation<Boolean> original) {
        if (level.isClientSide) return original.call(level, position, drops);
        return WariumWorldMutationProtection.allowWorldMutation(level, position) &&
                original.call(level, position, drops);
    }

    @WrapOperation(method = "applyShockwaveEffects(Lnet/minecraft/world/level/Level;DDDF)V",
            at = @At(value = "INVOKE", target = SET_BLOCK), remap = false)
    private static boolean cmi$protectShockwaveLamp(Level level, BlockPos position, BlockState state, int flags,
            Operation<Boolean> original) {
        if (level.isClientSide) return original.call(level, position, state, flags);
        return WariumWorldMutationProtection.allowWorldMutation(level, position) &&
                original.call(level, position, state, flags);
    }

    @WrapOperation(method = "scorchGround(Lnet/minecraft/world/level/LevelAccessor;DDDI)V",
            at = @At(value = "INVOKE", target = SET_BLOCK), remap = false)
    private static boolean cmi$protectScorch(Level level, BlockPos position, BlockState state, int flags,
            Operation<Boolean> original) {
        if (level.isClientSide) return original.call(level, position, state, flags);
        return WariumWorldMutationProtection.allowWorldMutation(level, position) &&
                original.call(level, position, state, flags);
    }

    @WrapOperation(method = "lambda$damageNearbyEntities$0(Lnet/minecraft/world/phys/Vec3;F" +
            "Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;)V",
            at = @At(value = "INVOKE", target = HURT), remap = false)
    private static boolean cmi$protectNullSourceFallback(LivingEntity target, DamageSource damage, float amount,
            Operation<Boolean> original) {
        return WariumWorldMutationProtection.allowEntityEffect(target) &&
                original.call(target, damage, amount);
    }

    @WrapMethod(method = "lambda$applyDelayedProjectileShockwave$2(Lnet/minecraft/world/entity/LivingEntity;" +
            "Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Entity;" +
            "Lnet/minecraft/world/entity/Entity;FLnet/minecraft/world/phys/Vec3;)V", remap = false)
    private static void cmi$protectDelayedShockwave(LivingEntity target, ServerLevel level, Entity owner,
            Entity projectile, float damage, Vec3 movement, Operation<Void> original) {
        WariumWorldMutationProtection.runBoundedEntityEffectOperation(level,
                new Entity[] {owner, projectile}, () -> {
                    if (WariumWorldMutationProtection.allowEntityEffect(target))
                        original.call(target, level, owner, projectile, damage, movement);
                });
    }

    @WrapOperation(method = "explodeProjectileImpact(Lnet/minecraft/world/level/LevelAccessor;DDDL" +
            "net/minecraft/world/entity/Entity;Lhi/util/ExplosionUtils$ProjectileExplosionProfile;)V",
            at = @At(value = "INVOKE", target = "Lhi/util/ProjectileShockwave;pushConstructions(" +
                    "Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/phys/Vec3;F)V"), remap = false)
    private static void cmi$keepUnapprovedSableActuationBlocked(ServerLevel level, Vec3 center, float radius,
            Operation<Void> original) {
        if (AirWarEffectProtection.allowSableConstructionShockwave())
            original.call(level, center, radius);
    }
}
