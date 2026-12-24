package local.cmi.core;

import com.happysg.radar.api.network.RadarNetworkApi;
import com.happysg.radar.api.network.RadarNetworkView;
import com.happysg.radar.block.controller.networkcontroller.NetworkFiltererBlockEntity;
import com.happysg.radar.block.radar.bearing.RadarBearingBlockEntity;
import com.happysg.radar.block.radar.plane.StationaryRadarBlockEntity;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Revalidates a CMI consumer's persistent references against Create: Radars' live native network. */
public final class NativeRadarNetworkBinding {
    public static final String CONTROLLER_POS = "cmiRadarNetworkControllerPosition";
    public static final String CONTROLLER_INSTANCE = "cmiRadarNetworkControllerInstance";
    public static final String RADAR_EMITTER = "cmiRadarNetworkRadarEmitter";
    public static final String BOUND_OWNER = "cmiRadarNetworkOwner";
    public static final String CONSUMER_INSTANCE = "cmiRadarNetworkConsumerInstance";
    public static final String ASSOCIATION = "cmiRadarNetworkAssociation";
    private static final int ASSOCIATION_VERSION = 1;

    private record Endpoint(MountedBlockReference reference, MountedBlockReference.Resolved resolved, Actor actor) {}

    private record SavedAssociation(MountedBlockReference consumer, MountedBlockReference controller,
                                    MountedBlockReference radar, UUID owner, UUID consumerInstance,
                                    UUID controllerInstance, UUID radarEmitter) {}

    /** A fully resolved binding. The references are locations plus identity evidence, never authority alone. */
    public record CurrentBinding(MountedBlockReference consumerReference,
                                 MountedBlockReference controllerReference,
                                 MountedBlockReference radarReference,
                                 BlockEntity consumer, BlockEntity controller, BlockEntity radar,
                                 UUID owner) {}

    private NativeRadarNetworkBinding() {}

    /** Current single-emitter view used by consumers that expose contacts through a native monitor. */
    public static boolean singleRadarControllerCurrent(ServerLevel level, BlockPos controllerPos, UUID consumerOwner) {
        Endpoint controller = endpointAt(level, controllerPos);
        if (controller == null || !(controller.resolved().blockEntity() instanceof NetworkFiltererBlockEntity) ||
                consumerOwner == null || !consumerOwner.equals(controller.actor().owner())) return false;
        try {
            RadarNetworkView view = RadarNetworkApi.getNetworkView(level, controller.resolved().storedPosition()).orElse(null);
            if (view == null || view.radarPositions().size() != 1) return false;
            Endpoint radar = endpointAt(level, view.radarPositions().iterator().next());
            return radar != null && currentNetworkContains(level, controller, radar, consumerOwner);
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    /** The selection-time view and current native view must describe the same one-radar network. */
    public static boolean selectedNetworkIsCurrent(ServerLevel level, BlockPos controllerPos,
                                                   RadarNetworkView selectedView, BlockPos radarPos,
                                                   UUID consumerOwner) {
        if (level == null || controllerPos == null || selectedView == null || radarPos == null || consumerOwner == null) return false;
        Endpoint controller = endpointAt(level, controllerPos);
        Endpoint radar = endpointAt(level, radarPos);
        if (controller == null || radar == null) return false;
        BlockPos controllerStored = controller.resolved().storedPosition();
        BlockPos radarStored = radar.resolved().storedPosition();
        ResourceLocation dimension = level.dimension().location();
        if (!NativeControlsPolicy.exactSingleRadarNetwork(dimension, dimension, controllerStored,
                selectedView.controllerPos(), radarStored, selectedView.radarPositions())) return false;
        return currentNetworkContains(level, controller, radar, consumerOwner);
    }

    /** Persists all three current endpoints after a fresh native network check. */
    public static boolean write(CompoundTag data, ServerLevel level, BlockEntity consumer,
                                BlockPos controllerPos, BlockPos radarPos,
                                String dimensionKey, String radarPosKey, UUID consumerOwner) {
        if (data == null || level == null || consumer == null || dimensionKey == null || radarPosKey == null ||
                consumerOwner == null || consumer.getPersistentData() != data) return false;
        Endpoint consumerEndpoint = endpointForLoaded(level, consumer);
        Endpoint controllerEndpoint = endpointAt(level, controllerPos);
        Endpoint radarEndpoint = endpointAt(level, radarPos);
        if (consumerEndpoint == null || controllerEndpoint == null || radarEndpoint == null ||
                !(controllerEndpoint.resolved().blockEntity() instanceof NetworkFiltererBlockEntity) ||
                !realRadar(radarEndpoint.resolved().blockEntity()) ||
                !ownersMatch(consumerOwner, consumerEndpoint.actor().owner(), controllerEndpoint.actor().owner()) ||
                !ownersMatch(consumerOwner, consumerEndpoint.actor().owner(), radarEndpoint.actor().owner()) ||
                !currentNetworkContains(level, controllerEndpoint, radarEndpoint, consumerOwner)) return false;

        BlockEntity controller = controllerEndpoint.resolved().blockEntity();
        CompoundTag controllerData = controller.getPersistentData();
        UUID consumerInstance = instanceOrNew(data, CONSUMER_INSTANCE);
        UUID controllerInstance = instanceOrNew(controllerData, CONTROLLER_INSTANCE);
        UUID emitter = emitterId(radarEndpoint.resolved().blockEntity());
        if (consumerInstance == null || controllerInstance == null || emitter == null) return false;

        CompoundTag association = associationTag(consumerEndpoint.reference(), controllerEndpoint.reference(),
                radarEndpoint.reference(), consumerOwner, consumerInstance, controllerInstance, emitter);
        if (association == null) return false;
        data.putUUID(CONSUMER_INSTANCE, consumerInstance);
        controllerData.putUUID(CONTROLLER_INSTANCE, controllerInstance);
        if (!writeBindingIdentity(data, consumerOwner, controllerInstance, emitter)) return false;
        data.putString(dimensionKey, level.dimension().location().toString());
        data.putLong(radarPosKey, radarEndpoint.resolved().storedPosition().asLong());
        data.putLong(CONTROLLER_POS, controllerEndpoint.resolved().storedPosition().asLong());
        data.put(ASSOCIATION, association);
        consumer.setChanged();
        controller.setChanged();
        return true;
    }

    /** Resolves every endpoint without chunk loading and verifies owner, instance and current native membership. */
    public static Optional<CurrentBinding> resolvePersisted(ServerLevel level, CompoundTag data, BlockEntity consumer,
                                                              String dimensionKey, String radarPosKey, UUID consumerOwner) {
        if (level == null || data == null || consumer == null || dimensionKey == null || radarPosKey == null ||
                consumerOwner == null || level.getServer() == null || !level.getServer().isSameThread() ||
                !data.contains(dimensionKey, Tag.TAG_STRING) || !data.contains(radarPosKey, Tag.TAG_LONG) ||
                !data.contains(CONTROLLER_POS, Tag.TAG_LONG) || !level.dimension().location().toString().equals(data.getString(dimensionKey)))
            return Optional.empty();
        SavedAssociation saved = readAssociation(data).orElse(null);
        if (saved == null) return Optional.empty();
        Endpoint currentConsumer = endpointForLoaded(level, consumer);
        Endpoint currentController = endpointForReference(level, saved.controller());
        Endpoint currentRadar = endpointForReference(level, saved.radar());
        if (currentConsumer == null || currentController == null || currentRadar == null ||
                currentConsumer.resolved().blockEntity() != consumer ||
                !(currentController.resolved().blockEntity() instanceof NetworkFiltererBlockEntity) ||
                !realRadar(currentRadar.resolved().blockEntity())) return Optional.empty();

        BlockEntity controller = currentController.resolved().blockEntity();
        BlockEntity radar = currentRadar.resolved().blockEntity();
        UUID controllerInstance = controller.getPersistentData().hasUUID(CONTROLLER_INSTANCE)
                ? controller.getPersistentData().getUUID(CONTROLLER_INSTANCE) : null;
        UUID currentEmitter = emitterId(radar);
        if (!associationIdentityMatches(saved, currentConsumer.reference(), currentController.reference(), currentRadar.reference(),
                consumerOwner, currentConsumer.actor().owner(), currentController.actor().owner(), currentRadar.actor().owner(),
                data.hasUUID(CONSUMER_INSTANCE) ? data.getUUID(CONSUMER_INSTANCE) : null,
                controllerInstance, currentEmitter) ||
                !storedBindingIdentityMatches(data, consumerOwner, controllerInstance, currentEmitter) ||
                !saved.controller().position().equals(currentController.reference().position()) ||
                !saved.radar().position().equals(currentRadar.reference().position()) ||
                data.getLong(CONTROLLER_POS) != currentController.resolved().storedPosition().asLong() ||
                data.getLong(radarPosKey) != currentRadar.resolved().storedPosition().asLong() ||
                !currentNetworkContains(level, currentController, currentRadar, consumerOwner)) return Optional.empty();

        return Optional.of(new CurrentBinding(currentConsumer.reference(), currentController.reference(), currentRadar.reference(),
                consumer, controller, radar, consumerOwner));
    }

    /** Old position-only links deliberately fail closed until the player creates a new complete binding. */
    public static boolean persistedNetworkIsCurrent(ServerLevel level, CompoundTag data, BlockEntity consumer,
                                                    String dimensionKey, String radarPosKey, UUID consumerOwner) {
        return resolvePersisted(level, data, consumer, dimensionKey, radarPosKey, consumerOwner).isPresent();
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

    static CompoundTag associationTag(MountedBlockReference consumer, MountedBlockReference controller,
                                      MountedBlockReference radar, UUID owner, UUID consumerInstance,
                                      UUID controllerInstance, UUID radarEmitter) {
        if (consumer == null || controller == null || radar == null || owner == null || consumerInstance == null ||
                controllerInstance == null || radarEmitter == null || !consumer.dimension().equals(controller.dimension()) ||
                !consumer.dimension().equals(radar.dimension()) ||
                (consumer.space() == MountedBlockReference.Space.SABLE && !consumer.hasBoundSableIdentity()) ||
                (controller.space() == MountedBlockReference.Space.SABLE && !controller.hasBoundSableIdentity()) ||
                (radar.space() == MountedBlockReference.Space.SABLE && !radar.hasBoundSableIdentity())) return null;
        CompoundTag tag = new CompoundTag();
        tag.putInt("version", ASSOCIATION_VERSION);
        tag.put("consumer", consumer.save());
        tag.put("controller", controller.save());
        tag.put("radar", radar.save());
        tag.putUUID("owner", owner);
        tag.putUUID("consumerInstance", consumerInstance);
        tag.putUUID("controllerInstance", controllerInstance);
        tag.putUUID("radarEmitter", radarEmitter);
        return tag;
    }

    static Optional<SavedAssociation> readAssociation(CompoundTag data) {
        if (data == null || !data.contains(ASSOCIATION, Tag.TAG_COMPOUND)) return Optional.empty();
        CompoundTag tag = data.getCompound(ASSOCIATION);
        if (!tag.contains("version", Tag.TAG_INT) || tag.getInt("version") != ASSOCIATION_VERSION ||
                !tag.contains("consumer", Tag.TAG_COMPOUND) || !tag.contains("controller", Tag.TAG_COMPOUND) ||
                !tag.contains("radar", Tag.TAG_COMPOUND) || !tag.hasUUID("owner") || !tag.hasUUID("consumerInstance") ||
                !tag.hasUUID("controllerInstance") || !tag.hasUUID("radarEmitter")) return Optional.empty();
        var consumer = MountedBlockReference.load(tag.getCompound("consumer")).orElse(null);
        var controller = MountedBlockReference.load(tag.getCompound("controller")).orElse(null);
        var radar = MountedBlockReference.load(tag.getCompound("radar")).orElse(null);
        if (consumer == null || controller == null || radar == null ||
                (consumer.space() == MountedBlockReference.Space.SABLE && !consumer.hasBoundSableIdentity()) ||
                (controller.space() == MountedBlockReference.Space.SABLE && !controller.hasBoundSableIdentity()) ||
                (radar.space() == MountedBlockReference.Space.SABLE && !radar.hasBoundSableIdentity())) return Optional.empty();
        return Optional.of(new SavedAssociation(consumer, controller, radar, tag.getUUID("owner"),
                tag.getUUID("consumerInstance"), tag.getUUID("controllerInstance"), tag.getUUID("radarEmitter")));
    }

    static boolean associationIdentityMatches(SavedAssociation saved, MountedBlockReference consumer,
                                               MountedBlockReference controller, MountedBlockReference radar,
                                               UUID expectedOwner, UUID currentConsumerOwner,
                                               UUID currentControllerOwner, UUID currentRadarOwner,
                                               UUID currentConsumerInstance, UUID currentControllerInstance,
                                               UUID currentRadarEmitter) {
        return saved != null && saved.consumer().equals(consumer) && saved.controller().equals(controller) &&
                saved.radar().equals(radar) && ownersMatch(expectedOwner, currentConsumerOwner, currentControllerOwner) &&
                ownersMatch(expectedOwner, currentConsumerOwner, currentRadarOwner) && expectedOwner.equals(saved.owner()) &&
                saved.consumerInstance().equals(currentConsumerInstance) &&
                saved.controllerInstance().equals(currentControllerInstance) && saved.radarEmitter().equals(currentRadarEmitter);
    }

    static boolean associationIdentityMatches(CompoundTag data, MountedBlockReference consumer,
                                               MountedBlockReference controller, MountedBlockReference radar,
                                               UUID expectedOwner, UUID currentConsumerOwner,
                                               UUID currentControllerOwner, UUID currentRadarOwner,
                                               UUID currentConsumerInstance, UUID currentControllerInstance,
                                               UUID currentRadarEmitter) {
        return associationIdentityMatches(readAssociation(data).orElse(null), consumer, controller, radar, expectedOwner,
                currentConsumerOwner, currentControllerOwner, currentRadarOwner, currentConsumerInstance,
                currentControllerInstance, currentRadarEmitter);
    }

    static boolean nativeNetworkMembershipMatches(BlockPos controller, BlockPos radar, Collection<BlockPos> members) {
        return controller != null && radar != null && members != null && members.size() == 1 && members.contains(radar);
    }

    private static UUID instanceOrNew(CompoundTag data, String key) {
        if (data.contains(key)) return data.hasUUID(key) ? data.getUUID(key) : null;
        return UUID.randomUUID();
    }

    private static Endpoint endpointAt(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null || level.getServer() == null || !level.getServer().isSameThread() ||
                !level.hasChunkAt(pos)) return null;
        try {
            BlockEntity component = level.getBlockEntity(pos);
            return endpointForLoaded(level, component);
        } catch (RuntimeException | LinkageError unavailable) {
            return null;
        }
    }

    private static Endpoint endpointForReference(ServerLevel level, MountedBlockReference reference) {
        if (level == null || reference == null || !level.dimension().location().equals(reference.dimension())) return null;
        MountedBlockReference.Resolved resolved = reference.resolve(level).orElse(null);
        if (resolved == null) return null;
        Endpoint endpoint = endpointForLoaded(level, resolved.blockEntity());
        return endpoint != null && endpoint.reference().equals(reference) ? endpoint : null;
    }

    private static Endpoint endpointForLoaded(ServerLevel level, BlockEntity component) {
        if (level == null || component == null) return null;
        MountedBlockReference reference = MountedBlockReference.currentForLoadedComponent(level, component).orElse(null);
        if (reference == null) return null;
        MountedBlockReference.Resolved resolved = reference.resolve(level).orElse(null);
        if (resolved == null || resolved.blockEntity() != component) return null;
        Actor actor = reference.actor(level);
        if (actor == null || actor.owner() == null || !CombatServices.identityConfirmed(resolved.level(), actor)) return null;
        return new Endpoint(reference, resolved, actor);
    }

    private static boolean currentNetworkContains(ServerLevel level, Endpoint controller, Endpoint radar,
                                                  UUID consumerOwner) {
        if (level == null || controller == null || radar == null || consumerOwner == null ||
                !(controller.resolved().blockEntity() instanceof NetworkFiltererBlockEntity) ||
                !realRadar(radar.resolved().blockEntity()) ||
                !ownersMatch(consumerOwner, controller.actor().owner(), radar.actor().owner())) return false;
        BlockPos controllerPos = controller.resolved().storedPosition();
        BlockPos radarPos = radar.resolved().storedPosition();
        try {
            RadarNetworkView current = RadarNetworkApi.getNetworkView(level, controllerPos).orElse(null);
            if (current == null || !NativeControlsPolicy.exactSingleRadarNetwork(level.dimension().location(),
                    level.dimension().location(), controllerPos, current.controllerPos(), radarPos,
                    current.radarPositions()) || !nativeNetworkMembershipMatches(controllerPos, radarPos, current.radarPositions()))
                return false;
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
