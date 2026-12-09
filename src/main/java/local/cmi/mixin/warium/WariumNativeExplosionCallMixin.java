package local.cmi.mixin.warium;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Marks only audited Warium Level.explode invocations so null-source event effects can be filtered. */
@Mixin(targets = {
        "com.wariumce.procedures.ArtilleryHitProcedure",
        "com.wariumce.procedures.ERAProcedureProcedure",
        "com.wariumce.procedures.FissionEffectsProcedure",
        "com.wariumce.procedures.FissionExplosionProcedure",
        "com.wariumce.procedures.FusionBlastTickProcedure",
        "com.wariumce.procedures.FusionEffectsProcedure",
        "com.wariumce.procedures.FusionExplosionProcedure",
        "com.wariumce.procedures.GasExplosionProcedure",
        "com.wariumce.procedures.GiantExplosionProcedure",
        "com.wariumce.procedures.HugeExplosionProcedure",
        "com.wariumce.procedures.IncindiaryExplosionProcedure",
        "com.wariumce.procedures.LargeExplosionProcedure",
        "com.wariumce.procedures.LargeSmokeExplosionProcedure",
        "com.wariumce.procedures.LargeFraglessProcedure",
        "com.wariumce.procedures.LargeFragmentProjectileHitsBlockProcedure",
        "com.wariumce.procedures.LargeTorpedoHitProcedure",
        "com.wariumce.procedures.MediumExplosionProcedure",
        "com.wariumce.procedures.MediumFraglessProcedure",
        "com.wariumce.procedures.MicroExplosionProcedure",
        "com.wariumce.procedures.NanoExplosionProcedure",
        "com.wariumce.procedures.NuclearBlastEntityTickProcedure",
        "com.wariumce.procedures.SmallExplosionProcedure",
        "com.wariumce.procedures.SmallFraglessProcedure",
        "com.wariumce.procedures.SmallFragmentExplosionProcedure",
        "com.wariumce.procedures.SmallSmokeExplosionProcedure",
        "com.wariumce.procedures.SmallfirexplosionProcedure",
        "com.wariumce.procedures.SmokeExplosionProcedure",
        "com.wariumce.procedures.SpaceFissionExplosionProcedure",
        "com.wariumce.procedures.SpaceFusionExplosionProcedure",
        "com.wariumce.procedures.SpaceFusionThermalRadEntityProcedureProcedure",
        "com.wariumce.procedures.SpaceThermalExplosionProcedure",
        "com.wariumce.procedures.SummonatorDamagedProcedure",
        "com.wariumce.procedures.TinyExplosionProcedure",
        "com.wariumce.procedures.TorpedoHitProcedure"
}, remap = false)
public abstract class WariumNativeExplosionCallMixin {
    private static final String EXPLODE = "Lnet/minecraft/world/level/Level;explode(" +
            "Lnet/minecraft/world/entity/Entity;DDDFLnet/minecraft/world/level/Level$ExplosionInteraction;)" +
            "Lnet/minecraft/world/level/Explosion;";

    @WrapOperation(method = "execute", at = @At(value = "INVOKE", target = EXPLODE), remap = false)
    private static Explosion cmi$scopeNativeExplosion(Level level, Entity source, double x, double y, double z,
            float power, Level.ExplosionInteraction interaction, Operation<Explosion> original) {
        return WariumWorldMutationProtection.runNativeExplosion(level, source,
                x, y, z, power,
                () -> original.call(level, source, x, y, z, power, interaction));
    }
}
