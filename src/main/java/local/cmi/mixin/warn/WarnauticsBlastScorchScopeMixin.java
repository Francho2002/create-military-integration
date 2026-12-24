package local.cmi.mixin.warn;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** Shares the existing bounded mutation budget across one exact scorch pass, including delayed passes. */
@Pseudo
@Mixin(targets = "com.cbc_more_content.effects.BlastScorch", remap = false)
public abstract class WarnauticsBlastScorchScopeMixin {
    @WrapMethod(method = "scuffAt(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/phys/Vec3;DF)V",
            remap = false)
    private static void cmi$scopeScorchPass(ServerLevel level, Vec3 center, double radius, float strength,
            Operation<Void> original) {
        WariumWorldMutationProtection.runOperation(level,
                () -> original.call(level, center, radius, strength));
    }
}
