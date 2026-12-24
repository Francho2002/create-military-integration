package local.cmi.client.diplomacy;

import dev.ftb.mods.ftbchunks.api.client.event.MapIconEvent;
import dev.ftb.mods.ftbchunks.api.client.icon.MapIcon;
import dev.ftb.mods.ftblibrary.icon.ItemIcon;
import dev.ftb.mods.ftblibrary.util.TooltipList;
import local.cmi.CreateMilitaryIntegration;
import local.cmi.diplomacy.network.ColonyMapClientDispatch;
import local.cmi.diplomacy.network.ColonyMapPayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** FTB map markers only. No claim, force-load, or clickable map action is created. */
@SuppressWarnings("removal")
@EventBusSubscriber(modid = CreateMilitaryIntegration.ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ColonyMapClient {
    private static final long REFRESH_NANOS = 15_000_000_000L;
    private static long lastRequest;
    private static ResourceLocation requestedDimension;
    private static ColonyMapPayloads.Response renderedSnapshot;
    private static ColonyMapPayloads.Response refreshedSnapshot;
    private static java.util.List<ColonyMarker> markers = java.util.List.of();
    private ColonyMapClient() {}

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            MapIconEvent.LARGE_MAP.register(ColonyMapClient::draw);
            MapIconEvent.MINIMAP.register(ColonyMapClient::draw);
        });
    }

    private static void draw(MapIconEvent event) {
        var minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.getConnection() == null) return;
        ResourceLocation dimension = event.getDimension().location();
        if (!dimension.equals(minecraft.level.dimension().location())) return;
        request(dimension);
        var response = ColonyMapClientDispatch.snapshot();
        if (response == null || !dimension.equals(response.dimension())) return;
        if (response != renderedSnapshot) {
            renderedSnapshot = response;
            markers = response.markers().stream().map(ColonyMarker::new).toList();
        }
        for (var marker : markers) event.add(marker);
    }

    /** FTB builds large-map icons on widget refresh, so refresh after receiving a snapshot. */
    public static void tick() {
        var minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.getConnection() == null ||
                !(minecraft.screen instanceof dev.ftb.mods.ftblibrary.ui.ScreenWrapper wrapper) ||
                !(wrapper.getGui() instanceof dev.ftb.mods.ftbchunks.client.gui.LargeMapScreen)) return;
        request(minecraft.level.dimension().location());
        var snapshot = ColonyMapClientDispatch.snapshot();
        if (snapshot != refreshedSnapshot) {
            refreshedSnapshot = snapshot;
            dev.ftb.mods.ftbchunks.client.gui.LargeMapScreen.refreshIconsIfOpen();
        }
    }

    private static void request(ResourceLocation dimension) {
        long now = System.nanoTime();
        if (!dimension.equals(requestedDimension) || lastRequest == 0 || now - lastRequest >= REFRESH_NANOS) {
            if (!dimension.equals(requestedDimension)) ColonyMapClientDispatch.clear();
            requestedDimension = dimension;
            lastRequest = now;
            PacketDistributor.sendToServer(new ColonyMapPayloads.Request());
        }
    }

    public static void clear() {
        requestedDimension = null;
        lastRequest = 0;
        renderedSnapshot = null;
        refreshedSnapshot = null;
        markers = java.util.List.of();
        ColonyMapClientDispatch.clear();
        ColonyMapOverlay.clear();
    }

    private static final class ColonyMarker extends MapIcon.SimpleMapIcon {
        private final String name;
        ColonyMarker(ColonyMapPayloads.Marker marker) {
            super(Vec3.atCenterOf(marker.center()), ItemIcon.getItemIcon(Items.BELL));
            name = marker.name();
        }
        @Override public void addTooltip(TooltipList list) {
            list.add(Component.translatable("cmi.colony_map.marker", name));
        }
    }
}
