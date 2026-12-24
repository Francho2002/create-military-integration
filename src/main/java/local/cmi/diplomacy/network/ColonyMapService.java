package local.cmi.diplomacy.network;

import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.api.colony.savedata.IServerColonySaveData;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import local.cmi.diplomacy.MineColoniesTerritory;
import net.minecraft.server.level.ServerPlayer;

/** Builds a viewer-specific snapshot from native permissions without creating FTB claims. */
public final class ColonyMapService {
    private static final long REQUEST_INTERVAL_NANOS = 5_000_000_000L;
    private static final int MAX_COLONIES_INSPECTED = 4096;
    private static final Map<UUID, Long> LAST_REQUEST = new HashMap<>();
    private ColonyMapService() {}

    public static ColonyMapPayloads.Response snapshot(ServerPlayer player) {
        if (player == null || player.serverLevel() == null) return null;
        var level = player.serverLevel();
        var server = level.getServer();
        if (server == null || !server.isSameThread() || player.isRemoved() ||
                server.getPlayerList().getPlayer(player.getUUID()) != player) return null;
        long now = System.nanoTime();
        Long previous = LAST_REQUEST.get(player.getUUID());
        if (previous != null && now - previous < REQUEST_INTERVAL_NANOS) return null;
        LAST_REQUEST.put(player.getUUID(), now);
        var markers = new ArrayList<ColonyMapPayloads.Marker>();
        try {
            var saved = IServerColonySaveData.getSaveData(level);
            if (saved != null) {
                int inspected = 0;
                for (var colony : saved.getColonies()) {
                    if (++inspected > MAX_COLONIES_INSPECTED || markers.size() >= ColonyMapPayloads.MAX_MARKERS) break;
                    try {
                        if (colony == null || colony.getPermissions() == null ||
                                !colony.getPermissions().hasPermission(player, Action.MAP_BORDER)) continue;
                        var identity = colonyIdentity(colony, level.dimension());
                        if (identity != null && MineColoniesTerritory.physicalMapPosition(level, identity.center()))
                            markers.add(new ColonyMapPayloads.Marker(identity.id(), identity.name(), identity.center()));
                    } catch (RuntimeException | LinkageError unavailable) { /* omit unverified entries */ }
                }
            }
        } catch (RuntimeException | LinkageError unavailable) { markers.clear(); }
        return new ColonyMapPayloads.Response(level.dimension().location(), markers);
    }

    private static MineColoniesTerritory.Colony colonyIdentity(com.minecolonies.api.colony.IColony colony,
            net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension) {
        return MineColoniesTerritory.identity(colony, dimension);
    }

    public static void clear(UUID player) { if (player != null) LAST_REQUEST.remove(player); }
    public static void clearAll() { LAST_REQUEST.clear(); }
}
