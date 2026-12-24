package local.cmi.mixin.client.diplomacy;

import dev.ftb.mods.ftbchunks.client.gui.MapTileWidget;
import dev.ftb.mods.ftbchunks.client.map.MapRegion;
import dev.ftb.mods.ftblibrary.ui.Theme;
import local.cmi.client.diplomacy.ColonyMapOverlay;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = MapTileWidget.class, remap = false)
public abstract class ColonyMapTileMixin {
    @Shadow @Final public MapRegion region;

    @Inject(method = "draw(Lnet/minecraft/client/gui/GuiGraphics;Ldev/ftb/mods/ftblibrary/ui/Theme;IIII)V",
            at = @At("TAIL"), remap = false)
    private void cmi$drawColonyBoundary(GuiGraphics graphics, Theme theme, int x, int y, int width, int height,
                                        CallbackInfo ci) {
        var level = net.minecraft.client.Minecraft.getInstance().level;
        if (level != null && region.dimension.dimension.equals(level.dimension()))
            ColonyMapOverlay.draw(graphics, region.pos.x(), region.pos.z(), x, y, width, height);
    }
}
