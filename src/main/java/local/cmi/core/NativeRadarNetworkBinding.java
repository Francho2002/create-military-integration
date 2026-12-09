package local.cmi.core;

import com.happysg.radar.api.network.RadarNetworkApi;
import com.happysg.radar.api.network.RadarNetworkView;
import com.happysg.radar.block.controller.networkcontroller.NetworkFiltererBlockEntity;
import com.happysg.radar.block.radar.bearing.RadarBearingBlockEntity;
import com.happysg.radar.block.radar.plane.StationaryRadarBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Revalidates CMI's selected physical radar against Create: Radars' live, native network view. */
public final class NativeRadarNetworkBinding {
    public static final String CONTROLLER_POS = "cmiRadarNetworkControllerPosition";

    private NativeRadarNetworkBinding() {}

    /** The context view and the current API view must both describe the same single-radar network. */
    public static boolean selectedNetworkIsCurrent(ServerLevel level, BlockPos controllerPos,
                                                   RadarNetworkView selectedView, BlockPos radarPos) {
        if (level == null || controllerPos == null || selectedView == null || radarPos == null) return false;
        ResourceLocation dimension = level.dimension().location();
        if (!NativeControlsPolicy.exactSingleRadarNetwork(dimension, dimension, controllerPos,
                selectedView.controllerPos(), radarPos, selectedView.radarPositions())) return false;
        return currentNetworkContains(level, controllerPos, radarPos);
    }

    /** Persisted CMI references are valid only while the pinned native network still contains that radar. */
    public static boolean persistedNetworkIsCurrent(ServerLevel level, CompoundTag data,
                                                    String dimensionKey, String radarPosKey) {
        if (level == null || data == null || dimensionKey == null || radarPosKey == null ||
                !data.contains(dimensionKey, Tag.TAG_STRING) || !data.contains(radarPosKey, Tag.TAG_LONG) ||
                !data.contains(CONTROLLER_POS, Tag.TAG_LONG) ||
                !level.dimension().location().toString().equals(data.getString(dimensionKey))) return false;
        return currentNetworkContains(level, BlockPos.of(data.getLong(CONTROLLER_POS)),
                BlockPos.of(data.getLong(radarPosKey)));
    }

    public static void write(CompoundTag data, ServerLevel level, BlockPos controllerPos, BlockPos radarPos,
                             String dimensionKey, String radarPosKey) {
        data.putString(dimensionKey, level.dimension().location().toString());
        data.putLong(radarPosKey, radarPos.asLong());
        data.putLong(CONTROLLER_POS, controllerPos.asLong());
    }

    private static boolean currentNetworkContains(ServerLevel level, BlockPos controllerPos, BlockPos radarPos) {
        if (level == null || controllerPos == null || radarPos == null || level.getServer() == null ||
                !level.getServer().isSameThread() || !level.hasChunkAt(controllerPos) || !level.hasChunkAt(radarPos)) return false;
        try {
            BlockEntity controller = level.getBlockEntity(controllerPos);
            BlockEntity radar = level.getBlockEntity(radarPos);
            if (!(controller instanceof NetworkFiltererBlockEntity) || !realRadar(radar)) return false;
            RadarNetworkView current = RadarNetworkApi.getNetworkView(level, controllerPos).orElse(null);
            if (current == null || !NativeControlsPolicy.exactSingleRadarNetwork(level.dimension().location(),
                    level.dimension().location(), controllerPos, current.controllerPos(), radarPos,
                    current.radarPositions())) return false;
            return RadarNetworkApi.getNetworkController(level, radarPos).filter(controllerPos::equals).isPresent();
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    private static boolean realRadar(BlockEntity blockEntity) {
        return blockEntity instanceof StationaryRadarBlockEntity || blockEntity instanceof RadarBearingBlockEntity;
    }
}
