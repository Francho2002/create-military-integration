package local.cmi.mixin.safety;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import java.util.List;
import local.cmi.diplomacy.FtbTerritoryExplosionContext;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Narrow reciprocal-war exception at FTB Chunks' per-chunk explosion filter. */
@Mixin(targets = "dev.ftb.mods.ftbchunks.FTBChunks", remap = false)
public abstract class FtbChunksWarExplosionMixin {
    @WrapMethod(method = "explosionDetonate(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/Explosion;Ljava/util/List;)V", remap = false)
    private void cmi$scopeWarExplosion(Level level, Explosion explosion, List<Entity> affectedEntities,
                                       Operation<Void> original) {
        FtbTerritoryExplosionContext.runFtbExplosion(level, explosion,
                () -> original.call(level, explosion, affectedEntities));
    }

    @Inject(method = "lambda$explosionDetonate$6(Ldev/ftb/mods/ftblibrary/math/ChunkDimPos;)Ljava/lang/Boolean;",
            at = @At("HEAD"), cancellable = true, remap = false)
    private static void cmi$allowAccreditedWarChunk(ChunkDimPos chunk,
                                                     CallbackInfoReturnable<Boolean> callback) {
        if (FtbTerritoryExplosionContext.allows(chunk)) callback.setReturnValue(Boolean.TRUE);
    }
}
