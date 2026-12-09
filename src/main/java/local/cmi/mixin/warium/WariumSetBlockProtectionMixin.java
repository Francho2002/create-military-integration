package local.cmi.mixin.warium;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Restricts only direct setBlock writes in audited Warium damage/explosion procedures. */
@Mixin(targets = {
        "com.wariumce.procedures.ArmorDegradeProcedure",
        "com.wariumce.procedures.BreechingProjectileHitProcedure",
        "com.wariumce.procedures.BurnBlockProcedure",
        "com.wariumce.procedures.BurntgrassUpdateTickProcedure",
        "com.wariumce.procedures.ConcreteDamage0Procedure",
        "com.wariumce.procedures.ConcreteDamage1Procedure",
        "com.wariumce.procedures.ConcreteDamage2Procedure",
        "com.wariumce.procedures.ConcreteDamage3Procedure",
        "com.wariumce.procedures.ConcreteDamage4Procedure",
        "com.wariumce.procedures.CrackProcedureProcedure",
        "com.wariumce.procedures.CleaningProcedureProcedure",
        "com.wariumce.procedures.DebrisHitProcedure",
        "com.wariumce.procedures.DecimatorHurtProcedure",
        "com.wariumce.procedures.DestroyedConcreteBlockDestroyedByExplosionProcedure",
        "com.wariumce.procedures.ERAProcedureProcedure",
        "com.wariumce.procedures.EradicatorDamagedProcedure",
        "com.wariumce.procedures.EradicatorMeleeProcedure",
        "com.wariumce.procedures.FuelTankDamagedProcedure",
        "com.wariumce.procedures.FuelTankExplodedProcedure",
        "com.wariumce.procedures.FusionPlasmaCraterProcedure",
        "com.wariumce.procedures.GasDisperseProcedure",
        "com.wariumce.procedures.GiantExplosionProcedure",
        "com.wariumce.procedures.HeavyCrackProcedureProcedure",
        "com.wariumce.procedures.HugeBulletHitProcedure",
        "com.wariumce.procedures.HugeExplosionProcedure",
        "com.wariumce.procedures.HugeFragmentHitProcedure",
        "com.wariumce.procedures.HVParticleProjectileHitsBlockProcedure",
        "com.wariumce.procedures.LargeExplosionProcedure",
        "com.wariumce.procedures.MassBurnBlockProcedure",
        "com.wariumce.procedures.MeltdownProcedure",
        "com.wariumce.procedures.MediumExplosionProcedure",
        "com.wariumce.procedures.PlasmaCraterProcedure",
        "com.wariumce.procedures.RawLithiumBlockNeighbourBlockChangesProcedure",
        "com.wariumce.procedures.ScorchProcedure",
        "com.wariumce.procedures.ScorchDirtOnTickUpdateProcedure",
        "com.wariumce.procedures.FusionScorchProcedure",
        "com.wariumce.procedures.SmallExplosionProcedure",
        "com.wariumce.procedures.SmallFragmentExplosionProcedure",
        "com.wariumce.procedures.SpacePlasmaCraterProcedure",
        "com.wariumce.procedures.SpaceScorchProcedure",
        "com.wariumce.procedures.SummonatorDamagedProcedure",
        "com.wariumce.procedures.ToxicDisperseProcedure",
        "com.wariumce.procedures.TinyExplosionProcedure",
        "com.wariumce.procedures.WallDamage1Procedure",
        "com.wariumce.procedures.WallDamage2Procedure",
        "com.wariumce.procedures.WallDamage3Procedure",
        "com.wariumce.procedures.WallDamage4Procedure",
        "com.wariumce.procedures.WallDamage5Procedure",
        "com.wariumce.procedures.XLBulletHitBlockProcedure"
}, remap = false)
public abstract class WariumSetBlockProtectionMixin {
    private static final String SET_BLOCK = "Lnet/minecraft/world/level/LevelAccessor;setBlock(" +
            "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z";

    @WrapOperation(method = "execute", at = @At(value = "INVOKE", target = SET_BLOCK), remap = false)
    private static boolean cmi$protectDirectSetBlock(LevelAccessor level, BlockPos position, BlockState state,
                                                     int flags, Operation<Boolean> original) {
        if (!WariumWorldMutationProtection.allowWorldMutation(level, position)) return false;
        return original.call(level, position, state, flags);
    }
}
