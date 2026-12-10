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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** The auxiliary multi-block entity's exact direct hurt call is guarded without enabling CIWS acquisition. */
@Pseudo
@Mixin(targets = "lil1llilol11.lo1i1iloioil.l0oiil00li01l1i11110ii01", remap = false)
public abstract class ProjectExplosiveMultiBlockEffectMixin {
    @WrapMethod(method = "ll1ol00o111oioool0l011lo(Lnet/minecraft/core/BlockPos;" +
            "Lnet/minecraft/world/level/block/state/BlockState;)Z", remap = false)
    private boolean cmi$protectDebrisConversion(BlockPos origin, BlockState sourceState,
            Operation<Boolean> original) {
        Entity debris = (Entity) (Object) this;
        Level world = debris.level();
        if (!(world instanceof ServerLevel level) || origin == null || sourceState == null) {
            return original.call(origin, sourceState);
        }

        BlockState fallingState = sourceState;
        if (fallingState.hasProperty(BlockStateProperties.WATERLOGGED)) {
            fallingState = fallingState.setValue(BlockStateProperties.WATERLOGGED, false);
        }
        if (sourceState.isAir() || !fallingState.getFluidState().isEmpty()) {
            return original.call(origin, sourceState);
        }

        BlockPos eligible = null;
        for (int offset = 0; offset <= 2; offset++) {
            BlockPos candidate = origin.above(offset);
            boolean inBounds = level.isInWorldBounds(candidate);
            boolean loaded = inBounds && level.hasChunkAt(candidate);
            boolean air = loaded && level.getBlockState(candidate).isAir();
            if (WariumWorldMutationProtection.hasEligibleFallingPosition(true, true, inBounds, loaded, air)) {
                eligible = candidate;
                break;
            }
        }
        if (eligible == null) return original.call(origin, sourceState);

        BlockPos conversionPosition = eligible;
        return WariumWorldMutationProtection.runOperationResult(level, () -> {
            if (!WariumWorldMutationProtection.allowWorldMutation(level, conversionPosition)) return false;
            return original.call(origin, sourceState);
        });
    }

    @WrapOperation(method = "l1i0o00l00i1iioiiilll000()V", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/LivingEntity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"),
            remap = false)
    private boolean cmi$protectMultiBlockEntityEffect(LivingEntity target, DamageSource source, float amount,
            Operation<Boolean> original) {
        return WariumWorldMutationProtection.allowProjectExplosiveEntityEffect(target) &&
                original.call(target, source, amount);
    }
}
