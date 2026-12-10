package local.cmi.mixin.safety;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

import java.util.Set;

/**
 * Restricts the exact shared PE explosion-helper callsites found in the pinned artifact.
 * This does not hook Level or entity effects globally and keeps each helper's query budget scoped.
 */
@Pseudo
@Mixin(targets = "lil1llilol11.lo1i1iloioil.l10i1l1l0o0io01l10liiooi", remap = false)
public abstract class ProjectExplosiveSharedEffectsMixin {
    private static final String SET_BLOCK = "Lnet/minecraft/server/level/ServerLevel;setBlock(" +
            "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z";
    private static final String CHUNK_SET_BLOCK = "Lnet/minecraft/world/level/chunk/LevelChunk;setBlockState(" +
            "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)" +
            "Lnet/minecraft/world/level/block/state/BlockState;";

    @WrapMethod(method = "ll1ol00o111oioool0l011lo(" +
            "Lnet/minecraft/server/level/ServerLevel;Llil1llilol11/lo1i1iloioil/liioooi00lo1l1io11lilolo;DDDD)V",
            remap = false)
    private static void cmi$scopeBlastTerrain(ServerLevel level, @Coerce Object blastShape,
            double x, double y, double z, double radius, Operation<Void> original) {
        WariumWorldMutationProtection.runOperation(level,
                () -> original.call(level, blastShape, x, y, z, radius));
    }

    @WrapMethod(method = "ll1ol00o111oioool0l011lo(Lnet/minecraft/server/level/ServerLevel;" +
            "Lnet/minecraft/core/BlockPos;)V", remap = false)
    private static void cmi$scopeHelperBlock(ServerLevel level, BlockPos position, Operation<Void> original) {
        WariumWorldMutationProtection.runOperation(level, () -> original.call(level, position));
    }

    @WrapMethod(method = "l0o001o0ol0ilooioooil11i(Lnet/minecraft/server/level/ServerLevel;" +
            "Lnet/minecraft/core/BlockPos;)V", remap = false)
    private static void cmi$scopeHelperBlockVariant(ServerLevel level, BlockPos position,
            Operation<Void> original) {
        WariumWorldMutationProtection.runOperation(level, () -> original.call(level, position));
    }

    @WrapMethod(method = "ll1ol00o111oioool0l011lo(Lnet/minecraft/server/level/ServerLevel;DDDF)Z",
            remap = false)
    private static boolean cmi$scopeHelperBlockCheck(ServerLevel level, double x, double y, double z,
            float radius, Operation<Boolean> original) {
        return WariumWorldMutationProtection.runOperationResult(level,
                () -> original.call(level, x, y, z, radius));
    }

    @WrapMethod(method = "l0o001o0ol0ilooioooil11i(Lnet/minecraft/server/level/ServerLevel;DDDF)" +
            "Lnet/minecraft/world/entity/item/FallingBlockEntity;", remap = false)
    private static FallingBlockEntity cmi$scopeFallingBlock(ServerLevel level, double x, double y, double z,
            float radius, Operation<FallingBlockEntity> original) {
        return WariumWorldMutationProtection.runFallingBlockConversion(level, BlockPos.containing(x, y, z),
                () -> original.call(level, x, y, z, radius));
    }

    @WrapMethod(method = "ll1ol00o111oioool0l011lo(Lnet/minecraft/server/level/ServerLevel;" +
            "Lnet/minecraft/world/level/chunk/LevelChunk;II)V", remap = false)
    private static void cmi$scopeChunkMutation(ServerLevel level, LevelChunk chunk, int x, int z,
            Operation<Void> original) {
        WariumWorldMutationProtection.runOperation(level, () -> original.call(level, chunk, x, z));
    }

    @WrapMethod(method = "ll1ol00o111oioool0l011lo(Lnet/minecraft/server/level/ServerLevel;DDDI)V",
            remap = false)
    private static void cmi$scopeBlockPattern(ServerLevel level, double x, double y, double z, int mode,
            Operation<Void> original) {
        WariumWorldMutationProtection.runOperation(level, () -> original.call(level, x, y, z, mode));
    }

    @WrapOperation(method = {
            "ll1ol00o111oioool0l011lo(Lnet/minecraft/server/level/ServerLevel;Llil1llilol11/lo1i1iloioil/liioooi00lo1l1io11lilolo;DDDD)V",
            "ll1ol00o111oioool0l011lo(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;)V",
            "l0o001o0ol0ilooioooil11i(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;)V",
            "ll1ol00o111oioool0l011lo(Lnet/minecraft/server/level/ServerLevel;DDDF)Z",
            "ll1ol00o111oioool0l011lo(Lnet/minecraft/server/level/ServerLevel;DDDI)V"
    }, at = @At(value = "INVOKE", target = SET_BLOCK), remap = false)
    private static boolean cmi$protectSharedBlockMutation(ServerLevel level, BlockPos position, BlockState state,
            int flags, Operation<Boolean> original) {
        return WariumWorldMutationProtection.allowWorldMutation(level, position) &&
                original.call(level, position, state, flags);
    }

    @WrapOperation(method = "l0o001o0ol0ilooioooil11i(Lnet/minecraft/server/level/ServerLevel;DDDF)" +
            "Lnet/minecraft/world/entity/item/FallingBlockEntity;", at = @At(value = "INVOKE", target = SET_BLOCK),
            remap = false)
    private static boolean cmi$protectFallingBlockSourceRemoval(ServerLevel level, BlockPos position,
            BlockState state, int flags, Operation<Boolean> original) {
        return WariumWorldMutationProtection.attemptFallingBlockSourceRemoval(level, position,
                () -> WariumWorldMutationProtection.allowWorldMutation(level, position),
                () -> original.call(level, position, state, flags));
    }

    @WrapOperation(method = "l0o001o0ol0ilooioooil11i(Lnet/minecraft/server/level/ServerLevel;DDDF)" +
            "Lnet/minecraft/world/entity/item/FallingBlockEntity;", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/item/FallingBlockEntity;fall(Lnet/minecraft/world/level/Level;" +
            "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)" +
            "Lnet/minecraft/world/entity/item/FallingBlockEntity;"), remap = false)
    private static FallingBlockEntity cmi$requireRemovedSourceBeforeDebris(Level level, BlockPos position,
            BlockState state, Operation<FallingBlockEntity> original) {
        return WariumWorldMutationProtection.runFallingBlockFall(level, position,
                () -> original.call(level, position, state), null);
    }

    @WrapOperation(method = "ll1ol00o111oioool0l011lo(Lnet/minecraft/server/level/ServerLevel;" +
            "Lnet/minecraft/world/level/chunk/LevelChunk;II)V", at = @At(value = "INVOKE", target = CHUNK_SET_BLOCK),
            remap = false)
    private static BlockState cmi$protectSharedChunkMutation(LevelChunk chunk, BlockPos position, BlockState state,
            boolean moving, Operation<BlockState> original) {
        if (!WariumWorldMutationProtection.allowWorldMutation(chunk.getLevel(), position)) return null;
        return original.call(chunk, position, state, moving);
    }

    @WrapMethod(method = "ll1ol00o111oioool0l011lo(Lnet/minecraft/server/level/ServerLevel;" +
            "Lnet/minecraft/world/entity/Entity;DDDF)V", remap = false)
    private static void cmi$scopeEntityDamage(ServerLevel level, Entity source, double x, double y, double z,
            float radius, Operation<Void> original) {
        WariumWorldMutationProtection.runBoundedProjectExplosiveEffectOperation(level, new Entity[] {source},
                () -> original.call(level, source, x, y, z, radius));
    }

    @WrapOperation(method = "ll1ol00o111oioool0l011lo(Lnet/minecraft/server/level/ServerLevel;" +
            "Lnet/minecraft/world/entity/Entity;DDDF)V", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/Entity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"),
            remap = false)
    private static boolean cmi$protectSharedEntityDamage(Entity target, DamageSource source, float amount,
            Operation<Boolean> original) {
        return WariumWorldMutationProtection.allowProjectExplosiveEntityEffect(target) &&
                original.call(target, source, amount);
    }

    @WrapOperation(method = "ll1ol00o111oioool0l011lo(Lnet/minecraft/server/level/ServerLevel;" +
            "Lnet/minecraft/world/entity/Entity;DDDF)V", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/Entity;setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"),
            remap = false)
    private static void cmi$protectSharedEntityImpulse(Entity target, Vec3 movement, Operation<Void> original) {
        if (WariumWorldMutationProtection.allowProjectExplosiveEntityEffect(target)) original.call(target, movement);
    }

    @WrapOperation(method = "ll1ol00o111oioool0l011lo(Lnet/minecraft/server/level/ServerLevel;" +
            "Lnet/minecraft/world/entity/Entity;DDDF)V", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/Entity;onExplosionHit(Lnet/minecraft/world/entity/Entity;)V"),
            remap = false)
    private static void cmi$protectSharedExplosionHit(Entity target, Entity source, Operation<Void> original) {
        if (WariumWorldMutationProtection.allowProjectExplosiveEntityEffect(target)) original.call(target, source);
    }

    @WrapMethod(method = "ll1ol00o111oioool0l011lo(Lnet/minecraft/server/level/ServerLevel;" +
            "Lnet/minecraft/world/phys/Vec3;FLnet/minecraft/core/BlockPos;DLjava/util/Set;" +
            "Lnet/minecraft/world/damagesource/DamageSource;Z)V", remap = false)
    private static void cmi$scopeSecondaryEntityDamage(ServerLevel level, Vec3 center, float radius,
            BlockPos impact, double intensity, Set<Integer> affectedIds, DamageSource damageSource,
            boolean fire, Operation<Void> original) {
        Entity[] sources = damageSource == null ? null :
                new Entity[] {damageSource.getEntity(), damageSource.getDirectEntity()};
        WariumWorldMutationProtection.runBoundedProjectExplosiveEffectOperation(level, sources,
                () -> original.call(level, center, radius, impact, intensity, affectedIds, damageSource, fire));
    }

    @WrapOperation(method = "ll1ol00o111oioool0l011lo(Lnet/minecraft/server/level/ServerLevel;" +
            "Lnet/minecraft/world/phys/Vec3;FLnet/minecraft/core/BlockPos;DLjava/util/Set;" +
            "Lnet/minecraft/world/damagesource/DamageSource;Z)V", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/LivingEntity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"),
            remap = false)
    private static boolean cmi$protectSecondaryEntityDamage(LivingEntity target, DamageSource source, float amount,
            Operation<Boolean> original) {
        return WariumWorldMutationProtection.allowProjectExplosiveEntityEffect(target) &&
                original.call(target, source, amount);
    }

}
