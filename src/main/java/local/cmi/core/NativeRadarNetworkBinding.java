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
import java.util.UUID;

/** Revalidates CMI's selected physical radar against Create: Radars' live, native network view. */
public final class NativeRadarNetworkBinding {
    public static final String CONTROLLER_POS = "cmiRadarNetworkControllerPosition";
    public static final String CONTROLLER_INSTANCE = "cmiRadarNetworkControllerInstance";
    public static final String RADAR_EMITTER = "cmiRadarNetworkRadarEmitter";
    public static final String BOUND_OWNER = "cmiRadarNetworkOwner";

    private NativeRadarNetworkBinding() {}

    /** Current single-emitter view used by optional consumers that expose contacts through a native monitor. */
    public static boolean singleRadarControllerCurrent(ServerLevel level, BlockPos controllerPos, UUID consumerOwner) {
        if (level == null || controllerPos == null || consumerOwner == null || level.getServer() == null ||
                !level.getServer().isSameThread() || !level.hasChunkAt(controllerPos)) return false;
        try {
            BlockEntity controller = level.getBlockEntity(controllerPos);
            if (!(controller instanceof NetworkFiltererBlockEntity)) return false;
            Actor currentOwner = CombatServices.actor(level, controllerPos);
            if (!CombatServices.identityConfirmed(level, currentOwner) ||
                    !consumerOwner.equals(currentOwner.owner())) return false;
            RadarNetworkView view = RadarNetworkApi.getNetworkView(level, controllerPos).orElse(null);
            if (view == null || view.radarPositions().size() != 1) return false;
            return currentNetworkContains(level, controllerPos, view.radarPositions().iterator().next(), consumerOwner);
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    /** The context view and the current API view must both describe the same single-radar network. */
    public static boolean selectedNetworkIsCurrent(ServerLevel level, BlockPos controllerPos,
                                                   RadarNetworkView selectedView, BlockPos radarPos,
                                                   UUID consumerOwner) {
        if (level == null || controllerPos == null || selectedView == null || radarPos == null || consumerOwner == null) return false;
        ResourceLocation dimension = level.dimension().location();
        if (!NativeControlsPolicy.exactSingleRadarNetwork(dimension, dimension, controllerPos,
                selectedView.controllerPos(), radarPos, selectedView.radarPositions())) return false;
        return currentNetworkContains(level, controllerPos, radarPos, consumerOwner);
    }

    /** Persisted CMI references are valid only while the pinned native network still contains that radar. */
    public static boolean persistedNetworkIsCurrent(ServerLevel level, CompoundTag data,
                                                    String dimensionKey, String radarPosKey, UUID consumerOwner) {
        if (level == null || data == null || dimensionKey == null || radarPosKey == null ||
                !data.contains(dimensionKey, Tag.TAG_STRING) || !data.contains(radarPosKey, Tag.TAG_LONG) ||
                !data.contains(CONTROLLER_POS, Tag.TAG_LONG) || !data.hasUUID(CONTROLLER_INSTANCE) ||
                !data.hasUUID(RADAR_EMITTER) || !data.hasUUID(BOUND_OWNER) || consumerOwner == null ||
                !consumerOwner.equals(data.getUUID(BOUND_OWNER)) ||
                !level.dimension().location().toString().equals(data.getString(dimensionKey))) return false;
        BlockPos controllerPos = BlockPos.of(data.getLong(CONTROLLER_POS));
        BlockPos radarPos = BlockPos.of(data.getLong(radarPosKey));
        if (!currentNetworkContains(level, controllerPos, radarPos, consumerOwner)) return false;
        BlockEntity controller = level.getBlockEntity(controllerPos);
        BlockEntity radar = level.getBlockEntity(radarPos);
        UUID currentControllerInstance = controller == null ? null : controller.getPersistentData().hasUUID(CONTROLLER_INSTANCE)
                ? controller.getPersistentData().getUUID(CONTROLLER_INSTANCE) : null;
        UUID currentEmitter = emitterId(radar);
        return storedBindingIdentityMatches(data, consumerOwner, currentControllerInstance, currentEmitter);
    }

    /** Writes a fresh binding only after all three live components still resolve to the same owner. */
    public static boolean write(CompoundTag data, ServerLevel level, BlockPos controllerPos, BlockPos radarPos,
                                String dimensionKey, String radarPosKey, UUID consumerOwner) {
        if (data == null || dimensionKey == null || radarPosKey == null || consumerOwner == null ||
                !currentNetworkContains(level, controllerPos, radarPos, consumerOwner)) return false;
        BlockEntity controller = level.getBlockEntity(controllerPos);
        BlockEntity radar = level.getBlockEntity(radarPos);
        if (controller == null || radar == null) return false;
        CompoundTag controllerData = controller.getPersistentData();
        if (controllerData.contains(CONTROLLER_INSTANCE) && !controllerData.hasUUID(CONTROLLER_INSTANCE)) return false;
        UUID instance = controllerData.hasUUID(CONTROLLER_INSTANCE)
                ? controllerData.getUUID(CONTROLLER_INSTANCE) : UUID.randomUUID();
        UUID emitter = emitterId(radar);
        if (emitter == null) return false;
        if (!controllerData.hasUUID(CONTROLLER_INSTANCE)) {
            controllerData.putUUID(CONTROLLER_INSTANCE, instance);
            controller.setChanged();
        }
        if (!writeBindingIdentity(data, consumerOwner, instance, emitter)) return false;
        data.putString(dimensionKey, level.dimension().location().toString());
        data.putLong(radarPosKey, radarPos.asLong());
        data.putLong(CONTROLLER_POS, controllerPos.asLong());
        return true;
    }

    static boolean writeBindingIdentity(CompoundTag data, UUID owner, UUID controllerInstance, UUID radarEmitter) {
        if (data == null || owner == null || controllerInstance == null || radarEmitter == null) return false;
        data.putUUID(BOUND_OWNER, owner);
        data.putUUID(CONTROLLER_INSTANCE, controllerInstance);
        data.putUUID(RADAR_EMITTER, radarEmitter);
        return true;
    }

    static boolean storedBindingIdentityMatches(CompoundTag data, UUID currentOwner,
                                                 UUID currentControllerInstance, UUID currentRadarEmitter) {
        return data != null && data.hasUUID(BOUND_OWNER) && data.hasUUID(CONTROLLER_INSTANCE) &&
                data.hasUUID(RADAR_EMITTER) && bindingIdentityMatches(currentOwner, data.getUUID(BOUND_OWNER),
                data.getUUID(CONTROLLER_INSTANCE), currentControllerInstance,
                data.getUUID(RADAR_EMITTER), currentRadarEmitter);
    }

    static boolean ownersMatch(UUID consumerOwner, UUID controllerOwner, UUID radarOwner) {
        return consumerOwner != null && consumerOwner.equals(controllerOwner) && consumerOwner.equals(radarOwner);
    }

    static boolean bindingIdentityMatches(UUID currentConsumerOwner, UUID savedOwner,
                                          UUID savedControllerInstance, UUID currentControllerInstance,
                                          UUID savedRadarEmitter, UUID currentRadarEmitter) {
        return currentConsumerOwner != null && currentConsumerOwner.equals(savedOwner) &&
                savedControllerInstance != null && savedControllerInstance.equals(currentControllerInstance) &&
                savedRadarEmitter != null && savedRadarEmitter.equals(currentRadarEmitter);
    }

    private static boolean currentNetworkContains(ServerLevel level, BlockPos controllerPos, BlockPos radarPos,
                                                  UUID consumerOwner) {
        if (level == null || controllerPos == null || radarPos == null || level.getServer() == null ||
                consumerOwner == null || !level.getServer().isSameThread() ||
                !level.hasChunkAt(controllerPos) || !level.hasChunkAt(radarPos)) return false;
        try {
            BlockEntity controller = level.getBlockEntity(controllerPos);
            BlockEntity radar = level.getBlockEntity(radarPos);
            if (!(controller instanceof NetworkFiltererBlockEntity) || !realRadar(radar)) return false;
            UUID controllerOwner = CombatServices.actor(level, controllerPos).owner();
            UUID radarOwner = CombatServices.actor(level, radarPos).owner();
            if (!ownersMatch(consumerOwner, controllerOwner, radarOwner)) return false;
            RadarNetworkView current = RadarNetworkApi.getNetworkView(level, controllerPos).orElse(null);
            if (current == null || !NativeControlsPolicy.exactSingleRadarNetwork(level.dimension().location(),
                    level.dimension().location(), controllerPos, current.controllerPos(), radarPos,
                    current.radarPositions())) return false;
            return RadarNetworkApi.getNetworkController(level, radarPos).filter(controllerPos::equals).isPresent();
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    private static UUID emitterId(BlockEntity blockEntity) {
        if (blockEntity instanceof StationaryRadarBlockEntity radar) return radar.getEmitterId();
        if (blockEntity instanceof RadarBearingBlockEntity radar) return radar.getEmitterId();
        return null;
    }

    private static boolean realRadar(BlockEntity blockEntity) {
        return blockEntity instanceof StationaryRadarBlockEntity || blockEntity instanceof RadarBearingBlockEntity;
    }
}
