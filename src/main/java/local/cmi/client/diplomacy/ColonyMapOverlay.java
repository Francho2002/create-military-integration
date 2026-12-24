package local.cmi.client.diplomacy;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import local.cmi.diplomacy.network.ColonyMapClientDispatch;
import local.cmi.diplomacy.network.ColonyMapPayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** Draws native colony chunk edges over FTB map tiles without creating FTB claims. */
public final class ColonyMapOverlay {
    private static ColonyMapPayloads.Response indexed;
    private static Map<Long, List<ColonyMapPayloads.Boundary>> regions = Map.of();
    private static Map<Long, List<ColonyMapPayloads.Marker>> labels = Map.of();
    private ColonyMapOverlay() {}

    static long regionKey(int x, int z) { return ((long)x << 32) | (z & 0xffffffffL); }

    public static void draw(GuiGraphics graphics, int regionX, int regionZ, int x, int y, int width, int height) {
        var mc = Minecraft.getInstance();
        var snapshot = ColonyMapClientDispatch.snapshot();
        if (snapshot == null || !snapshot.complete() || mc.level == null || width <= 0 || height <= 0 ||
                !mc.level.dimension().location().equals(snapshot.dimension())) return;
        if (snapshot != indexed) {
            var next = new HashMap<Long, List<ColonyMapPayloads.Boundary>>();
            for (var edge : snapshot.boundaries()) {
                long key = regionKey(Math.floorDiv(edge.x(), 32), Math.floorDiv(edge.z(), 32));
                next.computeIfAbsent(key, ignored -> new ArrayList<>()).add(edge);
            }
            var nextLabels = new HashMap<Long, List<ColonyMapPayloads.Marker>>();
            for (var marker : snapshot.markers()) {
                var center = marker.center();
                long key = regionKey(Math.floorDiv(center.getX(), 512), Math.floorDiv(center.getZ(), 512));
                nextLabels.computeIfAbsent(key, ignored -> new ArrayList<>()).add(marker);
            }
            regions = next;
            labels = nextLabels;
            indexed = snapshot;
        }
        var edges = regions.get(regionKey(regionX, regionZ));
        if (edges != null) for (var edge : edges) {
            int cx = Math.floorMod(edge.x(), 32), cz = Math.floorMod(edge.z(), 32);
            int x1 = x + Math.round(cx * width / 32.0f), x2 = x + Math.round((cx + 1) * width / 32.0f);
            int y1 = y + Math.round(cz * height / 32.0f), y2 = y + Math.round((cz + 1) * height / 32.0f);
            int color = 0xffe6a64b, mask = edge.edges();
            if ((mask & ColonyMapPayloads.NORTH) != 0) graphics.fill(x1, y1, x2 + 1, y1 + 1, color);
            if ((mask & ColonyMapPayloads.EAST) != 0) graphics.fill(x2 - 1, y1, x2, y2, color);
            if ((mask & ColonyMapPayloads.SOUTH) != 0) graphics.fill(x1, y2 - 1, x2, y2, color);
            if ((mask & ColonyMapPayloads.WEST) != 0) graphics.fill(x1, y1, x1 + 1, y2, color);
        }
        var names = labels.get(regionKey(regionX, regionZ));
        if (names != null && width >= 128 && height >= 128) for (var marker : names) {
            int mx = x + Math.round(Math.floorMod(marker.center().getX(), 512) * width / 512.0f);
            int my = y + Math.round(Math.floorMod(marker.center().getZ(), 512) * height / 512.0f);
            graphics.drawString(mc.font, marker.name(), mx - mc.font.width(marker.name()) / 2, my + 8, 0xffffd394, true);
        }
    }

    public static void clear() { indexed = null; regions = Map.of(); labels = Map.of(); }
}
