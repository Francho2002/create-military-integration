package local.cmi.diplomacy.network;

import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.savedata.IServerColonySaveData;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import local.cmi.diplomacy.MineColoniesTerritory;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.core.BlockPos;

/** Builds a viewer-specific snapshot from native permissions without creating FTB claims. */
public final class ColonyMapService {
    private static final long REQUEST_INTERVAL_NANOS = 5_000_000_000L;
    private static final int MAX_COLONIES_INSPECTED = 4096;
    private static final int MAX_NATIVE_CLAIMS_INSPECTED = 65536;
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
        var visible = new java.util.HashSet<Integer>();
        boolean complete = true;
        try {
            var saved = IServerColonySaveData.getSaveData(level);
            if (saved != null) {
                int inspected = 0;
                for (var colony : saved.getColonies()) {
                    if (++inspected > MAX_COLONIES_INSPECTED || markers.size() >= ColonyMapPayloads.MAX_MARKERS) {
                        complete = false;
                        break;
                    }
                    try {
                        if (colony == null || colony.getPermissions() == null ||
                                !colony.getPermissions().hasPermission(player, Action.MAP_BORDER)) continue;
                        var identity = colonyIdentity(colony, level.dimension());
                        if (identity != null && MineColoniesTerritory.physicalMapPosition(level, identity.center())) {
                            markers.add(new ColonyMapPayloads.Marker(identity.id(), identity.name(), identity.center()));
                            visible.add(identity.id());
                        }
                    } catch (RuntimeException | LinkageError unavailable) { complete = false; }
                }
            }
        } catch (RuntimeException | LinkageError unavailable) { markers.clear(); complete = false; }
        if (!complete) return new ColonyMapPayloads.Response(level.dimension().location(), markers, java.util.List.of(), false);
        try {
            var manager = IColonyManager.getInstance();
            if (manager == null) return new ColonyMapPayloads.Response(level.dimension().location(), markers, java.util.List.of(), false);
            // The native bulk API copies its key set. It never loads chunks.
            var claims = manager.getClaimData(level.dimension());
            if (claims == null || claims.size() > MAX_NATIVE_CLAIMS_INSPECTED)
                return new ColonyMapPayloads.Response(level.dimension().location(), markers, java.util.List.of(), false);
            var boundaries = new ArrayList<ColonyMapPayloads.Boundary>();
            for (var entry : claims.entrySet()) {
                var claim = entry.getValue();
                if (claim == null || !visible.contains(claim.getOwningColony())) continue;
                if (MineColoniesTerritory.claimStatus(claim) != MineColoniesTerritory.Status.CLAIMED)
                    return new ColonyMapPayloads.Response(level.dimension().location(), markers, java.util.List.of(), false);
                ChunkPos chunk = entry.getKey();
                var center = new BlockPos(chunk.getMinBlockX() + 8, level.getMinBuildHeight(), chunk.getMinBlockZ() + 8);
                if (!MineColoniesTerritory.physicalMapPosition(level, center))
                    return new ColonyMapPayloads.Response(level.dimension().location(), markers, java.util.List.of(), false);
                int[][] offsets = {{0,-1},{1,0},{0,1},{-1,0}};
                int mask = boundaryMask(claim.getOwningColony(), i -> {
                    var adjacent = claims.get(new ChunkPos(chunk.x + offsets[i][0], chunk.z + offsets[i][1]));
                    var status = MineColoniesTerritory.claimStatus(adjacent);
                    return status == MineColoniesTerritory.Status.UNKNOWN ? -1 :
                            adjacent == null ? 0 : adjacent.getOwningColony();
                });
                if (mask < 0) return new ColonyMapPayloads.Response(level.dimension().location(), markers, java.util.List.of(), false);
                if (mask != 0) {
                    if (boundaries.size() >= ColonyMapPayloads.MAX_BOUNDARY_CHUNKS)
                        return new ColonyMapPayloads.Response(level.dimension().location(), markers, java.util.List.of(), false);
                    boundaries.add(new ColonyMapPayloads.Boundary(claim.getOwningColony(), chunk.x, chunk.z, mask));
                }
            }
            return new ColonyMapPayloads.Response(level.dimension().location(), markers, boundaries, true);
        } catch (RuntimeException | LinkageError unavailable) {
            return new ColonyMapPayloads.Response(level.dimension().location(), markers, java.util.List.of(), false);
        }
    }

    /** N/E/S/W neighbors; a negative value denotes an unverified native claim. */
    public static int boundaryMask(int colony, java.util.function.IntUnaryOperator neighbor) {
        if (colony <= 0 || neighbor == null) return -1;
        int mask = 0;
        for (int i = 0; i < 4; i++) {
            int other = neighbor.applyAsInt(i);
            if (other < 0) return -1;
            if (other != colony) mask |= 1 << i;
        }
        return mask;
    }

    private static MineColoniesTerritory.Colony colonyIdentity(com.minecolonies.api.colony.IColony colony,
            net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension) {
        return MineColoniesTerritory.identity(colony, dimension);
    }

    public static void clear(UUID player) { if (player != null) LAST_REQUEST.remove(player); }
    public static void clearAll() { LAST_REQUEST.clear(); }
}
