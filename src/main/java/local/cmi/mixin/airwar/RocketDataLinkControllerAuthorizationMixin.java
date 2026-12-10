package local.cmi.mixin.airwar;

import java.util.List;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import local.cmi.core.AirWarNativeControls;
import local.cmi.core.AirWarNativeControls.AddPermit;
import local.cmi.core.AirWarNativeControls.ControllerAction;
import local.cmi.core.AirWarRocketDataLinkAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;

/** Revalidates both native link endpoints before any controller mutation or redstone actuation. */
@Pseudo
@Mixin(targets = "hi.block.entity.RocketDataLinkBlockEntity", remap = false)
public abstract class RocketDataLinkControllerAuthorizationMixin implements AirWarRocketDataLinkAccess {
    @Shadow public abstract List<BlockPos> getLinkedEngines();
    @Shadow public abstract void addEngine(BlockPos position);
    @Shadow public abstract void removeEngine(BlockPos position);
    @Shadow public abstract void clearEngines();
    @Shadow public abstract void startAllEngines();
    @Shadow public abstract void stopAllEngines();
    @Shadow public abstract void updateAllEnginesPower(int power);

    @Override public List<BlockPos> cmi$linkedEngines() { return getLinkedEngines(); }
    @Override public void cmi$addEngine(BlockPos position) { addEngine(position); }
    @Override public void cmi$removeEngine(BlockPos position) { removeEngine(position); }
    @Override public void cmi$clearEngines() { clearEngines(); }
    @Override public void cmi$startAllEngines() { startAllEngines(); }
    @Override public void cmi$stopAllEngines() { stopAllEngines(); }
    @Override public void cmi$updateAllEnginesPower(int power) { updateAllEnginesPower(power); }

    @WrapMethod(method = "addEngine(Lnet/minecraft/core/BlockPos;)V", remap = false)
    private void cmi$authorizeEndpointAddition(BlockPos position, Operation<Void> original) {
        AddPermit permit = AirWarNativeControls.beforeAddEngine((BlockEntity) (Object) this, position);
        if (permit == null) return;
        original.call(position);
        AirWarNativeControls.afterAddEngine(permit);
    }

    @WrapMethod(method = "removeEngine(Lnet/minecraft/core/BlockPos;)V", remap = false)
    private void cmi$authorizeEndpointRemoval(BlockPos position, Operation<Void> original) {
        BlockEntity controller = (BlockEntity) (Object) this;
        if (!AirWarNativeControls.allowControllerAction(controller, ControllerAction.REMOVE, position)) return;
        original.call(position);
        AirWarNativeControls.afterRemoveEngine(controller, position);
    }

    @WrapMethod(method = "startAllEngines()V", remap = false)
    private void cmi$authorizeStart(Operation<Void> original) {
        if (AirWarNativeControls.allowControllerAction((BlockEntity) (Object) this, ControllerAction.START, null))
            original.call();
    }

    @WrapMethod(method = "stopAllEngines()V", remap = false)
    private void cmi$authorizeStop(Operation<Void> original) {
        if (AirWarNativeControls.allowControllerAction((BlockEntity) (Object) this, ControllerAction.STOP, null))
            original.call();
    }

    @WrapMethod(method = "updateAllEnginesPower(I)V", remap = false)
    private void cmi$authorizeRedstoneActuation(int power, Operation<Void> original) {
        if (AirWarNativeControls.allowRedstonePower((BlockEntity) (Object) this)) original.call(power);
    }
}
