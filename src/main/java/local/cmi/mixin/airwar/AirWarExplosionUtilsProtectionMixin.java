package local.cmi.mixin.airwar;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import local.cmi.diplomacy.AirWarEffectProtection;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.objectweb.asm.Opcodes;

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
    private static final String SET_DELTA_MOVEMENT = "Lnet/minecraft/world/entity/LivingEntity;setDeltaMovement(" +
            "Lnet/minecraft/world/phys/Vec3;)V";
    private static final String LEVEL_EXPLODE = "Lnet/minecraft/world/level/Level;explode(" +
            "Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;" +
            "Lnet/minecraft/world/level/ExplosionDamageCalculator;DDDFZ" +
            "Lnet/minecraft/world/level/Level$ExplosionInteraction;" +
            "Lnet/minecraft/core/particles/ParticleOptions;Lnet/minecraft/core/particles/ParticleOptions;" +
            "Lnet/minecraft/core/Holder;)Lnet/minecraft/world/level/Explosion;";

    @WrapMethod(method = "safeExplode(Lnet/minecraft/world/level/Level;DDDFZ)V", remap = false)
    private static void cmi$scopeNullSourceExplosion(Level level, double x, double y, double z, float radius,
            boolean breakBlocks, Operation<Void> original) {
        WariumWorldMutationProtection.runAirWarEffectOperation(level, null,
                () -> original.call(level, x, y, z, radius, breakBlocks));
    }

    @WrapOperation(method = "safeExplode(Lnet/minecraft/world/level/Level;DDDFZ)V",
            at = @At(value = "INVOKE", target = LEVEL_EXPLODE), remap = false)
    private static Explosion cmi$scopeExactNullSourceExplosion(Level instance, Entity source,
            DamageSource damageSource, ExplosionDamageCalculator calculator,
            double x, double y, double z, float radius, boolean fire,
            Level.ExplosionInteraction interaction, ParticleOptions smallParticles,
            ParticleOptions largeParticles, Holder<SoundEvent> sound, Operation<Explosion> original) {
        return WariumWorldMutationProtection.runAirWarExplosionCall(instance, source, x, y, z, radius,
                () -> original.call(instance, source, damageSource, calculator, x, y, z, radius, fire,
                        interaction, smallParticles, largeParticles, sound));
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

    @WrapOperation(method = "explodeProjectileImpact(Lnet/minecraft/world/level/LevelAccessor;DDDL" +
            "net/minecraft/world/entity/Entity;Lhi/util/ExplosionUtils$ProjectileExplosionProfile;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Explosion;explode()V"), remap = false)
    private static void cmi$scopeExactProjectileExplosion(Explosion explosion, Operation<Void> original) {
        WariumWorldMutationProtection.runAirWarExplosionInstance(explosion, () -> original.call(explosion));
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
        return WariumWorldMutationProtection.allowAirWarEntityEffect(target.level(), null, target) &&
                original.call(target, damage, amount);
    }

    @WrapMethod(method = "applyDelayedProjectileShockwave(Lnet/minecraft/world/level/Level;DDDF" +
            "Lnet/minecraft/world/entity/Entity;)V", remap = false)
    private static void cmi$scopeDelayedShockwave(Level level, double x, double y, double z, float damage,
            Entity projectile, Operation<Void> original) {
        Entity owner = projectile instanceof Projectile nativeProjectile ? nativeProjectile.getOwner() : null;
        WariumWorldMutationProtection.runAirWarEntityEffectOperation(level,
                new Entity[] {owner, projectile},
                () -> original.call(level, x, y, z, damage, projectile));
    }

    @WrapMethod(method = "lambda$applyDelayedProjectileShockwave$2(Lnet/minecraft/world/entity/LivingEntity;" +
            "Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Entity;" +
            "Lnet/minecraft/world/entity/Entity;FLnet/minecraft/world/phys/Vec3;)V", remap = false)
    private static void cmi$protectDelayedShockwave(LivingEntity target, ServerLevel level, Entity owner,
            Entity projectile, float damage, Vec3 movement, Operation<Void> original) {
        if (!target.isAlive() || target.isRemoved() || target.level() != level) return;
        boolean authorized = WariumWorldMutationProtection.isCurrentAirWarEntityEffectContext(level, projectile)
                ? WariumWorldMutationProtection.allowEntityEffect(target)
                : WariumWorldMutationProtection.allowAirWarEntityEffect(level, projectile, target);
        if (!authorized) return;

        WariumWorldMutationProtection.runAirWarDamageCallback(
                () -> original.call(target, level, owner, projectile, damage, movement));
    }

    @WrapOperation(method = "lambda$applyDelayedProjectileShockwave$2(Lnet/minecraft/world/entity/LivingEntity;" +
            "Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Entity;" +
            "Lnet/minecraft/world/entity/Entity;FLnet/minecraft/world/phys/Vec3;)V",
            at = @At(value = "INVOKE", target = HURT), remap = false)
    private static boolean cmi$recordDelayedDamageResult(LivingEntity target, DamageSource damage, float amount,
            Operation<Boolean> original) {
        boolean applied = original.call(target, damage, amount);
        WariumWorldMutationProtection.recordAirWarDamageResult(applied);
        return applied;
    }

    @WrapOperation(method = "lambda$applyDelayedProjectileShockwave$2(Lnet/minecraft/world/entity/LivingEntity;" +
            "Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Entity;" +
            "Lnet/minecraft/world/entity/Entity;FLnet/minecraft/world/phys/Vec3;)V",
            at = @At(value = "INVOKE", target = SET_DELTA_MOVEMENT), remap = false)
    private static void cmi$guardDelayedImpulse(LivingEntity target, Vec3 movement, Operation<Void> original) {
        WariumWorldMutationProtection.runAirWarSecondaryEffectIfDamageApplied(
                () -> original.call(target, movement));
    }

    @Redirect(method = "lambda$applyDelayedProjectileShockwave$2(Lnet/minecraft/world/entity/LivingEntity;" +
            "Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Entity;" +
            "Lnet/minecraft/world/entity/Entity;FLnet/minecraft/world/phys/Vec3;)V",
            at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/LivingEntity;hurtMarked:Z",
                    opcode = Opcodes.PUTFIELD), remap = false)
    private static void cmi$guardHurtSynchronization(LivingEntity target, boolean hurtMarked) {
        WariumWorldMutationProtection.runAirWarSecondaryEffectIfDamageApplied(
                () -> target.hurtMarked = hurtMarked);
    }

    @WrapOperation(method = "lambda$applyDelayedProjectileShockwave$2(Lnet/minecraft/world/entity/LivingEntity;" +
            "Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Entity;" +
            "Lnet/minecraft/world/entity/Entity;FLnet/minecraft/world/phys/Vec3;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;" +
                    "send(Lnet/minecraft/network/protocol/Packet;)V"), remap = false)
    private static void cmi$guardMotionPacket(ServerGamePacketListenerImpl connection, Packet<?> packet,
            Operation<Void> original) {
        WariumWorldMutationProtection.runAirWarSecondaryEffectIfDamageApplied(
                () -> original.call(connection, packet));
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
