package local.cmi.mixin.airwar;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Restricts only the audited block-destruction call on a machine-gun shell impact. */
@Pseudo
@Mixin(targets = "hi.entity.MachinegunShellEntity", remap = false)
public abstract class AirWarMachinegunBlockImpactProtectionMixin {
    private static final String DESTROY_BLOCK = "Lnet/minecraft/world/level/Level;destroyBlock(" +
            "Lnet/minecraft/core/BlockPos;Z)Z";

    @WrapOperation(method = "onHitBlock(Lnet/minecraft/world/phys/BlockHitResult;)V",
            at = @At(value = "INVOKE", target = DESTROY_BLOCK), remap = false)
    private boolean cmi$protectBulletBlockImpact(Level level, BlockPos position, boolean drops,
            Operation<Boolean> original) {
        if (level.isClientSide) return original.call(level, position, drops);
        return WariumWorldMutationProtection.allowWorldMutation(level, position) &&
                original.call(level, position, drops);
    }
}
