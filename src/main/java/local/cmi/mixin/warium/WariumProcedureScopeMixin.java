package local.cmi.mixin.warium;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;

/** Bounds territorial reads to one exact Warium procedure invocation and cleans up on exceptions. */
@Mixin(targets = {
        "com.wariumce.procedures.DamagesProcedure",
        "com.wariumce.procedures.ArmorDegradeProcedure",
        "com.wariumce.procedures.BurnBlockProcedure",
        "com.wariumce.procedures.BurntgrassUpdateTickProcedure",
        "com.wariumce.procedures.HeavyCrackProcedureProcedure",
        "com.wariumce.procedures.ERAProcedureProcedure",
        "com.wariumce.procedures.SmallExplosionProcedure",
        "com.wariumce.procedures.MediumExplosionProcedure",
        "com.wariumce.procedures.LargeExplosionProcedure",
        "com.wariumce.procedures.GiantExplosionProcedure",
        "com.wariumce.procedures.HugeExplosionProcedure",
        "com.wariumce.procedures.SmallFragmentExplosionProcedure",
        "com.wariumce.procedures.SmallfirexplosionProcedure",
        "com.wariumce.procedures.SpaceFissionExplosionProcedure",
        "com.wariumce.procedures.SpaceFusionExplosionProcedure",
        "com.wariumce.procedures.FissionExplosionProcedure",
        "com.wariumce.procedures.FusionExplosionProcedure",
        "com.wariumce.procedures.TinyExplosionProcedure",
        "com.wariumce.procedures.GasolineExplosionProcedure",
        "com.wariumce.procedures.IncindiaryExplosionProcedure",
        "com.wariumce.procedures.DestroyedConcreteBlockDestroyedByExplosionProcedure",
        "com.wariumce.procedures.FuelTankDamagedProcedure",
        "com.wariumce.procedures.FuelTankExplodedProcedure",
        "com.wariumce.procedures.AmmoRackHitSystemProcedure",
        "com.wariumce.procedures.AmmorackDetonatedUpdateTickProcedure",
        "com.wariumce.procedures.GasExplosionProcedure",
        "com.wariumce.procedures.GasDisperseProcedure",
        "com.wariumce.procedures.MassBurnBlockProcedure",
        "com.wariumce.procedures.CrackProcedureProcedure",
        "com.wariumce.procedures.SmallFraglessProcedure",
        "com.wariumce.procedures.MediumFraglessProcedure",
        "com.wariumce.procedures.LargeFraglessProcedure",
        "com.wariumce.procedures.MicroExplosionProcedure",
        "com.wariumce.procedures.NanoExplosionProcedure",
        "com.wariumce.procedures.ToxicDisperseProcedure",
        "com.wariumce.procedures.MeltdownProcedure",
        "com.wariumce.procedures.FissionEffectsProcedure",
        "com.wariumce.procedures.FusionEffectsProcedure",
        "com.wariumce.procedures.ScorchDirtOnTickUpdateProcedure",
        "com.wariumce.procedures.SummonatorDamagedProcedure"
}, remap = false)
public abstract class WariumProcedureScopeMixin {
    private static final String EXECUTE = "execute(Lnet/minecraft/world/level/LevelAccessor;DDD)V";

    @WrapMethod(method = EXECUTE, remap = false)
    private static void cmi$scope(LevelAccessor level, double x, double y, double z,
                                  Operation<Void> original) {
        WariumWorldMutationProtection.runOperation(level, () -> original.call(level, x, y, z));
    }
}
