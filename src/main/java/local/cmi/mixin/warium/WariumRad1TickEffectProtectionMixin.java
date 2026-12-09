package local.cmi.mixin.warium;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Guards Rad1Tick only while an exact fission/fusion bomb caller is active. */
@Mixin(targets = "com.wariumce.procedures.Rad1TickProcedure", remap = false)
public abstract class WariumRad1TickEffectProtectionMixin {
    private static final String EXECUTE = "execute(Lnet/minecraft/world/level/LevelAccessor;DDD)V";
    private static final String ADD_EFFECT = "Lnet/minecraft/world/entity/LivingEntity;addEffect(" +
            "Lnet/minecraft/world/effect/MobEffectInstance;)Z";

    @WrapMethod(method = EXECUTE, remap = false)
    private static void cmi$guardDirectBombRadiation(LevelAccessor world, double x, double y, double z,
            Operation<Void> original) {
        if (!WariumWorldMutationProtection.isCurrentMilitaryRadiationOperation(world)) {
            original.call(world, x, y, z);
            return;
        }
        WariumWorldMutationProtection.runBoundedUnattributedEntityEffectOperation(world,
                () -> original.call(world, x, y, z));
    }

    @WrapOperation(method = EXECUTE, at = @At(value = "INVOKE", target = ADD_EFFECT), remap = false)
    private static boolean cmi$protectDirectBombRadiation(LivingEntity target, MobEffectInstance effect,
            Operation<Boolean> original) {
        return WariumWorldMutationProtection.allowEntityEffect(target) && original.call(target, effect);
    }
}
