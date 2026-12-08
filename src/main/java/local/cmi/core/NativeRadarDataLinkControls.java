package local.cmi.core;

import com.happysg.radar.api.datalink.RadarDataLinkContext;
import com.happysg.radar.api.datalink.RadarDataLinkEndpoint;
import com.happysg.radar.api.datalink.RadarDataLinkEndpointType;
import com.happysg.radar.api.datalink.RadarDataLinkInteraction;
import com.happysg.radar.api.datalink.RadarDataLinkInteractionRegistry;
import com.happysg.radar.api.datalink.RadarDataLinkProvider;
import com.happysg.radar.api.datalink.RadarDataLinkRegistry;
import com.happysg.radar.api.network.RadarNetworkApi;
import com.happysg.radar.block.datalink.DataLinkBlockItem;
import com.happysg.radar.block.controller.networkcontroller.NetworkFiltererBlockEntity;
import com.happysg.radar.block.radar.bearing.RadarBearingBlockEntity;
import com.happysg.radar.block.radar.plane.StationaryRadarBlockEntity;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import local.cmi.missiles.RadarSpearAutomation;
import local.cmi.weapons.CiwsCoordinator;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** Adapts Create: Radars' native Data Link selection to the existing, owner-checked CMI radar references. */
public final class NativeRadarDataLinkControls {
    private static final long SELECTION_TTL_TICKS = 600;
    private static final Map<UUID, PendingSelection> PENDING = new HashMap<>();

    private record PendingSelection(UUID player, ResourceLocation dimension, BlockPos controllerPos,
                                    BlockEntity controller, NativeConfigurationService.Authorization authorization,
                                    long expiresAt) {}

    private NativeRadarDataLinkControls() {}

    public static void register() {
        RadarDataLinkProvider provider = NativeRadarDataLinkControls::findEndpoint;
        RadarDataLinkRegistry.register(provider);
        RadarDataLinkInteraction interaction = NativeRadarDataLinkControls::interact;
        RadarDataLinkInteractionRegistry.register(interaction);
    }

    /** Captures the first, in-reach click on a native network filterer; the Data Link item still handles selection. */
    public static void captureSelection(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof ServerPlayer player) ||
                !(event.getItemStack().getItem() instanceof DataLinkBlockItem)) return;
        if (!level.getServer().isSameThread()) return;
        BlockPos pos = event.getPos().immutable();
        BlockEntity controller = level.getBlockEntity(pos);
        if (!(controller instanceof NetworkFiltererBlockEntity)) return;

        NativeConfigurationService.Authorization authorization = NativeConfigurationService.authorize(level, player,
                MountedBlockReference.world(level.dimension().location(), pos), controller);
        if (!authorization.allowed()) {
            PENDING.remove(player.getUUID());
            player.displayClientMessage(Component.translatable("cmi.control.datalink.select_denied"), true);
            return;
        }
        try {
            if (RadarNetworkApi.getRadarPositions(level, pos).isEmpty()) {
                PENDING.remove(player.getUUID());
                player.displayClientMessage(Component.translatable("cmi.control.datalink.no_radar"), true);
                return;
            }
        } catch (RuntimeException unavailable) {
            PENDING.remove(player.getUUID());
            player.displayClientMessage(Component.translatable("cmi.control.datalink.network_unavailable"), true);
            return;
        }
        PENDING.put(player.getUUID(), new PendingSelection(player.getUUID(), level.dimension().location(), pos,
                controller, authorization, level.getGameTime() + SELECTION_TTL_TICKS));
    }

    public static void clear(UUID player) {
        if (player != null) PENDING.remove(player);
    }

    static boolean pendingSelectionMatches(UUID player, ResourceLocation dimension, BlockPos selected,
                                           long now, PendingSelection pending) {
        return pending != null && NativeControlsPolicy.pendingLinkMatches(player, pending.player(), dimension,
                pending.dimension(), selected, pending.controllerPos(), now, pending.expiresAt());
    }

    private static RadarDataLinkEndpoint findEndpoint(Level level, BlockPos pos) {
        if (level == null || pos == null || !level.hasChunkAt(pos)) return null;
        try {
            BlockEntity component = level.getBlockEntity(pos);
            if (!weaponEndpoint(component)) return null;
            if (level instanceof ServerLevel serverLevel && CombatServices.sableSubLevelAt(serverLevel, pos) != null) return null;
            return new RadarDataLinkEndpoint(pos.immutable(), RadarDataLinkEndpointType.CUSTOM);
        } catch (RuntimeException | LinkageError unavailable) {
            return null;
        }
    }

    private static RadarDataLinkInteraction.Result interact(RadarDataLinkContext context) {
        if (context == null || context.level() == null || context.player() == null ||
                !weaponEndpoint(context.level().getBlockEntity(context.clickedPos())))
            return RadarDataLinkInteraction.Result.PASS;
        if (!(context.player() instanceof ServerPlayer player)) return RadarDataLinkInteraction.Result.FAIL;

        PendingSelection pending = PENDING.remove(player.getUUID());
        if (!context.level().getServer().isSameThread() ||
                !pendingSelectionMatches(player.getUUID(), context.level().dimension().location(),
                        context.selectedNetworkControllerPos(), context.level().getGameTime(), pending) ||
                !NativeConfigurationService.selectedEndpointStillValid(pending.authorization(), player) ||
                pending.controller() != context.level().getBlockEntity(pending.controllerPos()) ||
                !(pending.controller() instanceof NetworkFiltererBlockEntity))
            return fail(context, "cmi.control.datalink.selection_expired");

        ServerLevel level = context.level();
        BlockEntity component = level.getBlockEntity(context.clickedPos());
        var targetAuthorization = NativeConfigurationService.authorize(level, player,
                MountedBlockReference.world(level.dimension().location(), context.clickedPos()), component);
        if (!targetAuthorization.allowed())
            return fail(context, "cmi.control.datalink.target_denied");
        if (!pending.authorization().owner().owner().equals(targetAuthorization.owner().owner()))
            return fail(context, "cmi.control.datalink.owner_mismatch");
        if (context.selectedNetwork().isEmpty()) return fail(context, "cmi.control.datalink.network_unavailable");

        BlockPos radarPos;
        try {
            var radarPositions = RadarNetworkApi.getRadarPositions(level, pending.controllerPos());
            if (radarPositions == null || radarPositions.size() != 1)
                return fail(context, "cmi.control.datalink.single_radar_required");
            radarPos = new ArrayList<>(radarPositions).stream().filter(java.util.Objects::nonNull)
                    .min(Comparator.comparingLong(BlockPos::asLong)).orElse(null);
        } catch (RuntimeException unavailable) {
            return fail(context, "cmi.control.datalink.network_unavailable");
        }
        if (radarPos == null || !level.hasChunkAt(radarPos)) return fail(context, "cmi.control.datalink.radar_unavailable");
        BlockEntity radar = level.getBlockEntity(radarPos);
        if (!(radar instanceof StationaryRadarBlockEntity) && !(radar instanceof RadarBearingBlockEntity))
            return fail(context, "cmi.control.datalink.radar_unavailable");
        Actor radarOwner = CombatServices.actor(level, radarPos);
        if (radarOwner.owner() == null || !radarOwner.owner().equals(targetAuthorization.owner().owner()))
            return fail(context, "cmi.control.datalink.owner_mismatch");

        String error;
        if (component instanceof riftyboi.cbcmodernwarfare.cannon_control.compact_mount.CompactCannonMountBlockEntity)
            error = CiwsCoordinator.bindRadar(level, context.clickedPos(), radarPos, player.getUUID());
        else
            error = RadarSpearAutomation.bindRadar(level, context.clickedPos(), radarPos, player.getUUID());
        if (error != null) return fail(context, "cmi.control.datalink.rejected", error);
        context.sendSuccess(Component.translatable("cmi.control.datalink.linked"));
        return RadarDataLinkInteraction.Result.SUCCESS;
    }

    private static boolean weaponEndpoint(BlockEntity component) {
        return component instanceof riftyboi.cbcmodernwarfare.cannon_control.compact_mount.CompactCannonMountBlockEntity ||
                component instanceof com.wariumce.block.entity.RadarSpearMissileHardpointBlockEntity ||
                component instanceof com.wariumce.block.entity.EmptyMissileHardpointBlockEntity;
    }

    private static RadarDataLinkInteraction.Result fail(RadarDataLinkContext context, String key, Object... args) {
        context.sendFailure(Component.translatable(key, args));
        return RadarDataLinkInteraction.Result.FAIL;
    }
}
