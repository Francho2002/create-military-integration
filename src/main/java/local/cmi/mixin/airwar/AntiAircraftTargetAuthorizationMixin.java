package local.cmi.mixin.airwar;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import local.cmi.core.AirWarNativeControls;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Adds CMI authorization after the original filter and repeats it at the native launch boundary. */
@Pseudo
@Mixin(targets = "hi.block.entity.AntiAircraftLauncherBlockEntity", remap = false)
public abstract class AntiAircraftTargetAuthorizationMixin {
    @Shadow(remap = false)
    private boolean isTargetAllowed(Entity target) { throw new AssertionError(); }

    @WrapMethod(method = "isTargetAllowed(Lnet/minecraft/world/entity/Entity;)Z", remap = false)
    private boolean cmi$filterAuthorizedTargets(Entity target, Operation<Boolean> original) {
        boolean nativeAllowed = original.call(target);
        return AirWarNativeControls.mayEngageTarget((BlockEntity) (Object) this, target, nativeAllowed);
    }

    @Inject(method = "launchRocket(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/entity/Entity;)V",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void cmi$revalidateBeforeLaunch(Level level, BlockPos position, BlockState state,
                                            Entity target, CallbackInfo callback) {
        boolean nativeAccepted = isTargetAllowed(target);
        if (!AirWarNativeControls.mayLaunchTarget((BlockEntity) (Object) this, level, position, target,
                nativeAccepted))
            callback.cancel();
    }

    /** Sable target coordinates are not mapped to a safe physical target in 08.B; keep that route closed. */
    @Inject(method = "launchRocketAtSubLevel(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lhi/util/Aim9xTargetingHelper$TrackedSubLevelTarget;)V",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void cmi$keepSableTargetingClosed(Level level, BlockPos position, BlockState state,
                                               @Coerce Object target, CallbackInfo callback) {
        callback.cancel();
    }
}
