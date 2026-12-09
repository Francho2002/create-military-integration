package local.cmi.mixin.warium;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Coordinate-only delayed explosion lambdas receive a fresh unattributed scope when they execute. */
@Mixin(targets = {
        "com.wariumce.procedures.ArtilleryFireScriptProcedure",
        "com.wariumce.procedures.BCFireScriptProcedure",
        "com.wariumce.procedures.MicroExplosionProcedure",
        "com.wariumce.procedures.NanoExplosionProcedure",
        "com.wariumce.procedures.SolidArtilleryHitProcedure",
        "com.wariumce.procedures.SmallFragmentExplosionProcedure",
        "com.wariumce.procedures.TinyExplosionProcedure"
}, remap = false)
public abstract class WariumDeferredNativeExplosionCallMixin {
    private static final String EXPLODE = "Lnet/minecraft/world/level/Level;explode(" +
            "Lnet/minecraft/world/entity/Entity;DDDFLnet/minecraft/world/level/Level$ExplosionInteraction;)" +
            "Lnet/minecraft/world/level/Explosion;";

    @WrapOperation(method = "lambda$execute$0", at = @At(value = "INVOKE", target = EXPLODE),
            remap = false)
    private static Explosion cmi$scopeDeferredExplosion(Level level, Entity source, double x, double y, double z,
            float power, Level.ExplosionInteraction interaction, Operation<Explosion> original) {
        return WariumWorldMutationProtection.runNativeExplosion(level, source,
                x, y, z, power,
                () -> original.call(level, source, x, y, z, power, interaction));
    }
}
