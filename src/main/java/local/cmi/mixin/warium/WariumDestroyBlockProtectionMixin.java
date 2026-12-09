package local.cmi.mixin.warium;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Restricts only direct destroyBlock writes in audited Warium damage/explosion procedures. */
@Mixin(targets = {
        "com.wariumce.procedures.BirdshotBlockHitProcedure",
        "com.wariumce.procedures.BreechingProjectileHitProcedure",
        "com.wariumce.procedures.BulletHitProcedure",
        "com.wariumce.procedures.BunkerBusterHitBlockProcedure",
        "com.wariumce.procedures.DamagableBlockProcedure",
        "com.wariumce.procedures.DamagesProcedure",
        "com.wariumce.procedures.DebrisHitProcedure",
        "com.wariumce.procedures.DecimatorHurtProcedure",
        "com.wariumce.procedures.DecimatorMeleeProcedure",
        "com.wariumce.procedures.EradicatorDamagedProcedure",
        "com.wariumce.procedures.DrillProjectileHitProcedure",
        "com.wariumce.procedures.ERAProcedureProcedure",
        "com.wariumce.procedures.ExplosiveBarrelTriggerProcedure",
        "com.wariumce.procedures.FissionExplosionProcedure",
        "com.wariumce.procedures.FusionExplosionProcedure",
        "com.wariumce.procedures.GasolineExplosionProcedure",
        "com.wariumce.procedures.HVParticleProjectileHitsBlockProcedure",
        "com.wariumce.procedures.HeavyCrackProcedureProcedure",
        "com.wariumce.procedures.HugeBulletEntityHitProcedure",
        "com.wariumce.procedures.HugeBulletHitProcedure",
        "com.wariumce.procedures.HugeFragmentHitProcedure",
        "com.wariumce.procedures.IncindiaryExplosionProcedure",
        "com.wariumce.procedures.MediumExplosionProcedure",
        "com.wariumce.procedures.MediumFraglessProcedure",
        "com.wariumce.procedures.SmallBulletHitProcedure",
        "com.wariumce.procedures.SmallFragmentExplosionProcedure",
        "com.wariumce.procedures.SmallfirexplosionProcedure",
        "com.wariumce.procedures.SteelGolemEntityFallsProcedure",
        "com.wariumce.procedures.SolidArtilleryHitProcedure",
        "com.wariumce.procedures.SpaceFissionExplosionProcedure",
        "com.wariumce.procedures.SpaceFusionExplosionProcedure",
        "com.wariumce.procedures.XLBulletHitBlockProcedure"
}, remap = false)
public abstract class WariumDestroyBlockProtectionMixin {
    private static final String DESTROY_BLOCK = "Lnet/minecraft/world/level/LevelAccessor;destroyBlock(" +
            "Lnet/minecraft/core/BlockPos;Z)Z";

    @WrapOperation(method = "execute", at = @At(value = "INVOKE", target = DESTROY_BLOCK), remap = false)
    private static boolean cmi$protectDirectDestroyBlock(LevelAccessor level, BlockPos position,
                                                         boolean drops, Operation<Boolean> original) {
        if (!WariumWorldMutationProtection.allowWorldMutation(level, position)) return false;
        return original.call(level, position, drops);
    }
}
