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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Adapts Create: Radars' native Data Link selection to the existing, owner-checked CMI radar references. */
public final class NativeRadarDataLinkControls {
    private static final long SELECTION_TTL_TICKS = 600;
    private static final int MAX_PENDING_SELECTIONS = 1024;
    private static final Map<UUID, PendingSelection> PENDING = new HashMap<>();

    private record PendingSelection(UUID player, ResourceLocation dimension, BlockPos controllerPos,
                                    BlockEntity controller, MountedBlockReference controllerReference,
                                    NativeConfigurationService.Authorization authorization,
                                    InteractionHand hand, ItemStack dataLinkStack, long expiresAt) {}

    private NativeRadarDataLinkControls() {}

    public static void register() {
        RadarDataLinkProvider provider = NativeRadarDataLinkControls::findEndpoint;
        RadarDataLinkRegistry.register(provider);
        RadarDataLinkInteraction interaction = NativeRadarDataLinkControls::interact;
        RadarDataLinkInteractionRegistry.register(interaction);
    }

    /** Captures the first, in-reach click on a native network filterer; the Data Link item still handles selection. */
    public static void captureSelection(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof ServerPlayer player)) return;
        if (!level.getServer().isSameThread()) return;
        UUID playerId = player.getUUID();
        ItemStack stack = event.getItemStack();
        if (!NativeControlsPolicy.canCaptureDataLink(event.isCanceled(),
                event.getUseBlock() == TriState.FALSE, event.getUseItem() == TriState.FALSE) ||
                !(stack.getItem() instanceof DataLinkBlockItem) || player.isCrouching()) {
            PENDING.remove(playerId);
            return;
        }
        BlockPos clickedPos = event.getPos().immutable();
        BlockEntity controller = level.getBlockEntity(clickedPos);
        if (weaponEndpoint(controller)) return;
        if (!(controller instanceof NetworkFiltererBlockEntity)) {
            PENDING.remove(playerId);
            return;
        }

        // A fresh source click replaces any older selection before authorization is evaluated.
        PENDING.remove(playerId);

        MountedBlockReference controllerReference = MountedBlockReference.currentForLoadedComponent(level, controller).orElse(null);
        MountedBlockReference.Resolved controllerResolved = controllerReference == null ? null : controllerReference.resolve(level).orElse(null);
        if (controllerReference == null || controllerResolved == null || controllerResolved.blockEntity() != controller) {
            player.displayClientMessage(Component.translatable("cmi.control.datalink.selection_expired"), true);
            return;
        }
        BlockPos pos = controllerResolved.storedPosition();
        NativeConfigurationService.Authorization authorization = NativeConfigurationService.authorize(level, player,
                controllerReference, controller);
        if (!authorization.allowed()) {
            player.displayClientMessage(Component.translatable("cmi.control.datalink.select_denied"), true);
            return;
        }
        try {
            var view = RadarNetworkApi.getNetworkView(level, pos).orElse(null);
            if (view == null || !pos.equals(view.controllerPos()) || view.radarPositions().isEmpty()) {
                player.displayClientMessage(Component.translatable("cmi.control.datalink.no_radar"), true);
                return;
            }
        } catch (RuntimeException unavailable) {
            player.displayClientMessage(Component.translatable("cmi.control.datalink.network_unavailable"), true);
            return;
        }
        if (PENDING.size() >= MAX_PENDING_SELECTIONS) {
            player.displayClientMessage(Component.translatable("cmi.control.datalink.network_unavailable"), true);
            return;
        }
        PENDING.put(playerId, new PendingSelection(playerId, level.dimension().location(), pos,
                controller, controllerReference, authorization, event.getHand(), stack, level.getGameTime() + SELECTION_TTL_TICKS));
    }

    public static void clear(UUID player) {
        if (player != null) PENDING.remove(player);
    }

    public static void clearAll() { PENDING.clear(); }

    /** Expiry and hand replacement release captured block-entity/authorization references promptly. */
    public static void tickPlayer(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.serverLevel().getServer().isSameThread()) return;
        PendingSelection pending = PENDING.get(player.getUUID());
        if (pending == null) return;
        ItemStack held = player.getItemInHand(pending.hand());
        if (!pendingSelectionHeld(player, pending, held, player.serverLevel().getGameTime())) PENDING.remove(player.getUUID());
    }

    private static boolean pendingSelectionHeld(ServerPlayer player, PendingSelection pending, ItemStack held, long now) {
        if (player == null || pending == null || !NativeControlsPolicy.pendingLinkSessionMatches(
                player.getUUID(), pending.player(), player.level().dimension().location(), pending.dimension(),
                pending.controllerPos(), pending.controllerPos(), now, pending.expiresAt(),
                held == pending.dataLinkStack(), held == pending.dataLinkStack(),
                held != null && held.getItem() instanceof DataLinkBlockItem)) return false;
        ServerLevel level = player.serverLevel();
        if (!level.hasChunkAt(pending.controllerPos()) || level.getBlockEntity(pending.controllerPos()) != pending.controller()) return false;
        MountedBlockReference current = MountedBlockReference.currentForLoadedComponent(level, pending.controller()).orElse(null);
        return pending.controllerReference().equals(current);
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
        if (!context.level().getServer().isSameThread()) return RadarDataLinkInteraction.Result.FAIL;

        PendingSelection pending = PENDING.remove(player.getUUID());
        var selectedNetwork = context.selectedNetwork().orElse(null);
        ItemStack held = pending == null ? ItemStack.EMPTY : player.getItemInHand(pending.hand());
        if (!pendingSelectionMatches(player.getUUID(), context.level().dimension().location(),
                        context.selectedNetworkControllerPos(), context.level().getGameTime(), pending) ||
                !pendingSelectionHeld(player, pending, held, context.level().getGameTime()) ||
                context.dataLinkStack() != pending.dataLinkStack() ||
                !NativeConfigurationService.selectedEndpointStillValid(pending.authorization(), player) ||
                pending.controller() != context.level().getBlockEntity(pending.controllerPos()) ||
                !(pending.controller() instanceof NetworkFiltererBlockEntity) || selectedNetwork == null ||
                !pending.controllerPos().equals(context.selectedNetworkControllerPos()) ||
                !pending.controllerPos().equals(selectedNetwork.controllerPos()))
            return fail(context, "cmi.control.datalink.selection_expired");

        ServerLevel level = context.level();
        BlockEntity component = level.getBlockEntity(context.clickedPos());
        MountedBlockReference targetReference = MountedBlockReference.currentForLoadedComponent(level, component).orElse(null);
        if (targetReference == null) return fail(context, "cmi.control.datalink.target_denied");
        var targetAuthorization = NativeConfigurationService.authorize(level, player, targetReference, component);
        if (!targetAuthorization.allowed())
            return fail(context, "cmi.control.datalink.target_denied");
        if (!pending.authorization().owner().owner().equals(targetAuthorization.owner().owner()))
            return fail(context, "cmi.control.datalink.owner_mismatch");
        if (selectedNetwork.radarPositions() == null || selectedNetwork.radarPositions().size() != 1)
            return fail(context, "cmi.control.datalink.single_radar_required");

        BlockPos radarPos = selectedNetwork.radarPositions().iterator().next();
        if (radarPos == null || !level.hasChunkAt(radarPos)) return fail(context, "cmi.control.datalink.radar_unavailable");
        if (!NativeRadarNetworkBinding.selectedNetworkIsCurrent(level, pending.controllerPos(), selectedNetwork, radarPos,
                targetAuthorization.owner().owner()))
            return fail(context, "cmi.control.datalink.network_unavailable");
        BlockEntity radar = level.getBlockEntity(radarPos);
        if (!(radar instanceof StationaryRadarBlockEntity) && !(radar instanceof RadarBearingBlockEntity))
            return fail(context, "cmi.control.datalink.radar_unavailable");
        Actor radarOwner = CombatServices.actor(level, radarPos);
        if (radarOwner.owner() == null || !radarOwner.owner().equals(targetAuthorization.owner().owner()))
            return fail(context, "cmi.control.datalink.owner_mismatch");

        String error;
        if (component instanceof riftyboi.cbcmodernwarfare.cannon_control.compact_mount.CompactCannonMountBlockEntity)
            error = CiwsCoordinator.bindRadar(level, context.clickedPos(), radarPos, pending.controllerPos(), selectedNetwork, player.getUUID());
        else
            error = RadarSpearAutomation.bindRadar(level, context.clickedPos(), radarPos, pending.controllerPos(), selectedNetwork, player.getUUID());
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
