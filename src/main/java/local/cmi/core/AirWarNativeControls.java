package local.cmi.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import local.cmi.core.AirWarAntiAircraftMenuAccess;
import local.cmi.core.AirWarAntiAircraftUpdateAccess;
import local.cmi.core.AirWarRocketDataLinkAccess;

/** Server-side adapters for the exact, optional Air War control contracts. */
public final class AirWarNativeControls {
    private static final String COMPONENT_ID = "cmiAirWarComponentId";
    private static final String COMPONENT_DIMENSION = "cmiAirWarDimension";
    private static final String LINK_RECORDS = "cmiAirWarLinks";
    private static final String SELECTED_ENGINES = "SelectedEngines";
    private static final String DATA_LINK_ITEM = "create_the_air_wars:rocket_data_link";
    private static final String AA_DENIED = "cmi.airwar.access.denied";
    private static final String AA_FILTER_INVALID = "cmi.airwar.filter.invalid";

    private static final Map<UUID, SelectionSession> SELECTIONS = new HashMap<>();
    private static final Map<UUID, ControllerSession> CONTROLLERS = new HashMap<>();
    private static final AirWarPlacementLifecycle<PlacementCandidate> PENDING_PLACEMENTS =
            new AirWarPlacementLifecycle<>();
    private static final ThreadLocal<UseOnToken> ACTIVE_USE = new ThreadLocal<>();
    private static final ThreadLocal<PlacementScope> ACTIVE_PLACEMENT = new ThreadLocal<>();
    private static final ThreadLocal<ServerPlayer> PACKET_PLAYER = new ThreadLocal<>();
    private static final ThreadLocal<AddPermit> ADD_ROLLBACK = new ThreadLocal<>();
    private static final ThreadLocal<PowerScope> ACTIVE_POWER = new ThreadLocal<>();

    public enum ControllerAction { START, STOP, REMOVE }

    public enum UseMode { BYPASS, DENIED, CLEANUP, SELECT_ENGINE, CONTROLLER, LINK_EXISTING, PLACE }

    public record Endpoint(ResourceLocation dimension, BlockPos position, UUID owner, UUID componentId) {
        public Endpoint {
            if (dimension == null || position == null || owner == null || componentId == null)
                throw new IllegalArgumentException("incomplete Air War endpoint");
            position = position.immutable();
        }
    }

    public static final class UseOnToken {
        private final UseMode mode;
        private final ServerLevel level;
        private final ServerPlayer player;
        private final ItemStack stack;
        private final InteractionHand hand;
        private final BlockPos clickedPosition;
        private final Endpoint selectedEngine;
        private final BlockEntity controller;
        private final UUID controllerId;
        private final UUID owner;
        private final Map<BlockPos, Endpoint> selected;
        private final boolean allowed;
        private PlacementCandidate placementCandidate;

        private UseOnToken(UseMode mode, ServerLevel level, ServerPlayer player, ItemStack stack,
                           InteractionHand hand, BlockPos clickedPosition, Endpoint selectedEngine,
                           BlockEntity controller, UUID controllerId, UUID owner,
                           Map<BlockPos, Endpoint> selected, boolean allowed) {
            this.mode = mode;
            this.level = level;
            this.player = player;
            this.stack = stack;
            this.hand = hand;
            this.clickedPosition = clickedPosition == null ? null : clickedPosition.immutable();
            this.selectedEngine = selectedEngine;
            this.controller = controller;
            this.controllerId = controllerId;
            this.owner = owner;
            this.selected = selected == null ? Map.of() : Map.copyOf(selected);
            this.allowed = allowed;
        }

        public boolean allowed() { return allowed; }
        public UseMode mode() { return mode; }
        public boolean bypass() { return mode == UseMode.BYPASS; }
    }

    public static final class PlacementToken {
        private final UseOnToken use;
        private final PlacementScope previous;
        private final PlacementScope scope;
        private final boolean wrapped;

        private PlacementToken(UseOnToken use, PlacementScope previous, PlacementScope scope, boolean wrapped) {
            this.use = use;
            this.previous = previous;
            this.scope = scope;
            this.wrapped = wrapped;
        }
    }

    public static final class PlacementConfirmation {
        private final AirWarPlacementLifecycle.Confirmation<PlacementCandidate> token;
        private final ServerLevel level;
        private PlacementConfirmation(AirWarPlacementLifecycle.Confirmation<PlacementCandidate> token,
                                      ServerLevel level) {
            this.token = token;
            this.level = level;
        }
    }

    public record AddPermit(BlockEntity controller, BlockEntity engine, Endpoint endpoint,
                            UUID owner, boolean placement, boolean alreadyLinked) {}
    public record AddRollbackToken(AddPermit previous) {}

    private record NativeSelection(boolean valid, List<BlockPos> positions) {}
    private record LinkIdentity(ResourceLocation dimension, BlockPos position, UUID engineId,
                                UUID owner, UUID controllerId) {}
    private record LinkRead(boolean valid, Map<BlockPos, LinkIdentity> links) {}
    private record PlacementCandidate(ServerLevel level, ServerPlayer player, BlockPos targetPosition,
                                      BlockEntity previousComponent,
                                      BlockEntity controller, net.minecraft.world.level.block.Block expectedBlock,
                                      Map<BlockPos, Endpoint> selected, List<BlockPos> nativePositions) {
        private PlacementCandidate {
            targetPosition = targetPosition.immutable();
            selected = Map.copyOf(selected);
            nativePositions = nativePositions.stream().map(BlockPos::immutable).toList();
        }
    }
    private static final class PlacementScope {
        private final UseOnToken use;
        private final BlockPos targetPosition;
        private final BlockEntity previousComponent;
        private final net.minecraft.world.level.block.Block expectedBlock;

        private PlacementScope(UseOnToken use, BlockPos targetPosition, BlockEntity previousComponent,
                               net.minecraft.world.level.block.Block expectedBlock) {
            this.use = use;
            this.targetPosition = targetPosition.immutable();
            this.previousComponent = previousComponent;
            this.expectedBlock = expectedBlock;
        }

        private UseOnToken use() { return use; }
        private BlockPos targetPosition() { return targetPosition; }
        private BlockEntity previousComponent() { return previousComponent; }
        private net.minecraft.world.level.block.Block expectedBlock() { return expectedBlock; }
    }
    private record ControllerSession(ResourceLocation dimension, BlockPos position, UUID componentId,
                                     UUID owner, long lastActivityTick) {}
    private record AuthorizedEndpoint(LinkIdentity link, BlockEntity component) {}
    private record PowerScope(BlockEntity controller, ServerLevel level,
                              Map<BlockPos, AuthorizedEndpoint> endpoints, boolean clientPass) {}

    public static final class PowerToken {
        private final PowerScope previous;
        private final boolean allowed;

        private PowerToken(PowerScope previous, boolean allowed) {
            this.previous = previous;
            this.allowed = allowed;
        }

        public boolean allowed() { return allowed; }
    }

    private static final class SelectionSession {
        final InteractionHand hand;
        final ItemStack stack;
        final ResourceLocation dimension;
        final long createdAtTick;
        long lastUsedTick;
        final LinkedHashMap<BlockPos, Endpoint> endpoints;

        SelectionSession(InteractionHand hand, ItemStack stack, ResourceLocation dimension, long tick,
                         Map<BlockPos, Endpoint> endpoints) {
            this.hand = hand;
            this.stack = stack;
            this.dimension = dimension;
            this.createdAtTick = tick;
            this.lastUsedTick = tick;
            this.endpoints = new LinkedHashMap<>();
            if (endpoints != null) endpoints.forEach((pos, endpoint) -> this.endpoints.put(pos.immutable(), endpoint));
        }
    }

    private AirWarNativeControls() {}

    /** The original tool clears its native selection on shift-use; invalidate the matching CMI session too. */
    public static void beforeToolUse(Level level, net.minecraft.world.entity.player.Player player,
                                     InteractionHand hand) {
        if (level == null || level.isClientSide || !(level instanceof ServerLevel server) ||
                !(player instanceof ServerPlayer serverPlayer)) return;
        ItemStack stack = serverPlayer.getItemInHand(hand);
        if (serverPlayer.isShiftKeyDown() && isDataLinkItem(stack)) {
            clearNativeSelection(stack);
            clearSelection(serverPlayer.getUUID());
        }
    }

    public static boolean isAirWarComponent(BlockEntity component) {
        return component != null && AirWarNativeControlsPolicy.airWarComponent(typeId(component));
    }

    public static boolean isAntiAircraftLauncher(BlockEntity component) {
        return component != null && AirWarNativeControlsPolicy.antiAircraftType(typeId(component));
    }

    public static boolean isDataLinkController(BlockEntity component) {
        return component != null && AirWarNativeControlsPolicy.dataLinkType(typeId(component));
    }

    public static boolean isRocketEngine(BlockEntity component) {
        return component != null && AirWarNativeControlsPolicy.rocketEngineType(typeId(component));
    }

    private static String typeId(BlockEntity component) {
        ResourceLocation key = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(component.getType());
        return key == null ? null : key.toString();
    }

    /** Called only after the native placement committed and CMI captured its authenticated placer. */
    public static boolean initializePlacedIdentity(BlockEntity component, UUID placer) {
        return isAirWarComponent(component) && ensureComponentIdentity(component, placer) != null;
    }

    /** A newly observed placement must not inherit the previous component's administrative identity. */
    public static void revokePlacedIdentity(BlockEntity component) {
        if (!isAirWarComponent(component)) return;
        revokeComponentIdentity(component.getPersistentData());
        component.setChanged();
    }

    static void revokeComponentIdentity(CompoundTag data) {
        if (data == null) return;
        data.remove(COMPONENT_ID);
        data.remove(COMPONENT_DIMENSION);
    }

    /** Correlates the event emitted after useOn has returned with its provisional, non-authorizing candidate. */
    public static PlacementConfirmation observePlacementEvent(
            net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent event) {
        if (event == null || !(event.getLevel() instanceof ServerLevel level) ||
                !(event.getEntity() instanceof ServerPlayer player) || !serverThread(level) ||
                !level.hasChunkAt(event.getPos())) return null;
        var blockKey = BuiltInRegistries.BLOCK.getKey(event.getPlacedBlock().getBlock());
        BlockEntity component = level.getBlockEntity(event.getPos());
        if (blockKey == null || component == null) return null;
        var confirmation = PENDING_PLACEMENTS.observe(player.getUUID(), level.dimension().location().toString(),
                event.getPos().asLong(), blockKey.toString(), component, serverTick(level));
        return confirmation == null ? null : new PlacementConfirmation(confirmation, level);
    }

    /** Cancel a correlated event without persisting ownership or link metadata. */
    public static void rejectPlacement(PlacementConfirmation confirmation) {
        if (confirmation == null) return;
        discardProvisionalPlacement(PENDING_PLACEMENTS.cancel(confirmation.token));
    }

    /** Finalize only after event dispatch has completed and the caller rechecked the exact world instance. */
    public static boolean confirmPlacement(PlacementConfirmation confirmation,
            net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent event,
            BlockEntity expectedInstance, boolean finalWorldAccepted) {
        if (confirmation == null) return false;
        PlacementCandidate candidate = confirmationTick(confirmation);
        if (candidate == null) return false;
        boolean success = false;
        try {
            ServerLevel level = candidate.level();
            ServerPlayer player = candidate.player();
            if (event == null || level == null || player == null || !serverThread(level) ||
                    !finalWorldAccepted || event.isCanceled() || event.getLevel() != level ||
                    event.getEntity() != player || !event.getPos().equals(candidate.targetPosition()) ||
                    event.getPlacedBlock().getBlock() != candidate.expectedBlock() ||
                    expectedInstance != candidate.controller() || candidate.controller() == candidate.previousComponent() ||
                    !authenticated(level, player) || !level.hasChunkAt(candidate.targetPosition()) ||
                    currentDataLinkAt(level, candidate.targetPosition()) != candidate.controller() ||
                    candidate.controller().getBlockState().getBlock() != candidate.expectedBlock() ||
                    !(candidate.controller() instanceof AirWarRocketDataLinkAccess access) ||
                    !AirWarNativeControlsPolicy.placementLinksMatch(access.cmi$linkedEngines(),
                            candidate.nativePositions(), candidate.selected().keySet()) ||
                    !allSelectedEndpointsCurrentOrEmpty(level, candidate.selected(), access.cmi$linkedEngines(),
                            player.getUUID())) return false;

            if (!NativeConfigurationService.capturePlacedLandComponent(level, player,
                    candidate.targetPosition(), candidate.expectedBlock(), candidate.controller(), true)) return false;
            if (!initializePlacedIdentity(candidate.controller(), player.getUUID())) return false;
            UUID owner = currentOwner(level, candidate.controller());
            UUID controllerId = ensureComponentIdentity(candidate.controller(), owner);
            if (owner == null || !owner.equals(player.getUUID()) || controllerId == null) return false;

            if (candidate.selected().isEmpty()) {
                success = access.cmi$linkedEngines().isEmpty();
                return success;
            }
            success = writeSelectedPlacementLinks(candidate.controller(), candidate.selected(), owner, controllerId);
            return success;
        } finally {
            if (!success) discardProvisionalPlacement(candidate);
            if (candidate.player() != null) clearSelection(candidate.player().getUUID());
        }
    }

    private static PlacementCandidate confirmationTick(PlacementConfirmation confirmation) {
        if (confirmation == null || confirmation.token == null) return null;
        if (confirmation.level == null || !serverThread(confirmation.level)) {
            discardProvisionalPlacement(PENDING_PLACEMENTS.cancel(confirmation.token));
            return null;
        }
        long tick = serverTick(confirmation.level);
        if (!PENDING_PLACEMENTS.isActive(confirmation.token, tick)) {
            discardProvisionalPlacement(PENDING_PLACEMENTS.cancel(confirmation.token));
            return null;
        }
        return PENDING_PLACEMENTS.complete(confirmation.token, tick);
    }

    /** Exact component, owner, dimension, range, and current instance are checked by the shared service. */
    public static boolean canConfigureComponent(ServerLevel level, ServerPlayer player, BlockEntity component) {
        if (level == null || player == null || !serverThread(level) || !isAirWarComponent(component) ||
                component.getLevel() != level ||
                !isCurrentLandComponent(level, component)) return false;
        return NativeConfigurationService.authorize(level, player,
                MountedBlockReference.world(level.dimension().location(), component.getBlockPos()), component).allowed();
    }

    /** The inherited Create value-settings packet remains native; only this exact optional BE is gated. */
    public static boolean allowCreateValueSettings(ServerPlayer player, SmartBlockEntity component) {
        if (!isAntiAircraftLauncher(component)) return true;
        if (player == null || !(component.getLevel() instanceof ServerLevel level)) return false;
        return canConfigureComponent(level, player, component) && ensureIdentityForCurrentOwner(component) != null;
    }

    public static boolean authorizeAntiAircraftUpdate(ServerPlayer player, Object packetAccess) {
        if (!(packetAccess instanceof AirWarAntiAircraftUpdateAccess packet) || player == null ||
                !(player.level() instanceof ServerLevel level) || !serverThread(level)) return false;
        if (!AirWarNativeControlsPolicy.validAntiAircraftFilter(packet.cmi$targets()))
            return deny(player, AA_FILTER_INVALID);
        BlockPos position = packet.cmi$position();
        if (position == null || !level.hasChunkAt(position)) return deny(player, AA_DENIED);
        BlockEntity component = level.getBlockEntity(position);
        if (!isAntiAircraftLauncher(component) || !canConfigureComponent(level, player, component) ||
                ensureIdentityForCurrentOwner(component) == null) return deny(player, AA_DENIED);
        if (!(player.containerMenu instanceof AirWarAntiAircraftMenuAccess menu) ||
                menu.cmi$boundComponent() != component || !player.containerMenu.stillValid(player))
            return deny(player, AA_DENIED);
        return true;
    }

    public static boolean validAntiAircraftFilter(List<String> targets) {
        return AirWarNativeControlsPolicy.validAntiAircraftFilter(targets);
    }

    /** Called after the original allow/deny-list filter, and again immediately before native launch. */
    public static boolean mayEngageTarget(BlockEntity launcher, Entity target, boolean nativeAccepted) {
        if (!nativeAccepted || !isAntiAircraftLauncher(launcher) || target == null ||
                !(launcher.getLevel() instanceof ServerLevel level) || target.level() != level ||
                !serverThread(level) || !isCurrentLandComponent(level, launcher) ||
                level.getBlockEntity(launcher.getBlockPos()) != launcher ||
                level.getEntity(target.getUUID()) != target || !target.isAlive()) return false;
        if (target instanceof net.minecraft.world.entity.player.Player player &&
                (player.isCreative() || player.isSpectator())) return false;
        if (inSablePlot(level, launcher.getBlockPos()) || inSablePlot(level, target.blockPosition())) return false;

        Actor attacker = CombatServices.actor(level, launcher.getBlockPos());
        if (!CombatServices.identityConfirmed(level, attacker)) return false;
        TargetId targetId = new TargetId(TargetId.Kind.ENTITY, target.getUUID());
        var contact = CombatServices.resolve(level, targetId);
        if (contact.isEmpty()) return false;

        boolean projectile = target instanceof Projectile || CombatServices.projectile(target);
        boolean neutralizationAllowed = projectile && CombatServices.neutralizable(target) &&
                CombatServices.canNeutralize(level, attacker, contact.get());
        boolean combatAllowed = !projectile && CombatServices.canEngage(level, attacker, contact.get());
        return AirWarNativeControlsPolicy.targetActionAllowed(true, true, true, true, false,
                target instanceof net.minecraft.world.entity.player.Player player &&
                        (player.isCreative() || player.isSpectator()), projectile, neutralizationAllowed, combatAllowed);
    }

    public static boolean mayLaunchTarget(BlockEntity launcher, Level world, BlockPos position,
                                          Entity target, boolean nativeAccepted) {
        if (launcher == null || world == null || position == null || !(world instanceof ServerLevel) ||
                !AirWarNativeControlsPolicy.launchContextMatches(launcher.getLevel() == world,
                        launcher.getBlockPos().equals(position))) return false;
        return mayEngageTarget(launcher, target, nativeAccepted);
    }

    public static UseOnToken beginToolUseOn(UseOnContext context) {
        if (context == null || context.getLevel() == null) return deniedToken();
        if (context.getLevel().isClientSide) return bypassToken();
        if (!(context.getLevel() instanceof ServerLevel level) || !(context.getPlayer() instanceof ServerPlayer player) ||
                !authenticated(level, player) || !isDataLinkItem(context.getItemInHand()) ||
                player.getItemInHand(context.getHand()) != context.getItemInHand()) return deniedToken();

        ItemStack stack = context.getItemInHand();
        SelectionSession session = prepareSelection(level, player, context.getHand(), stack);
        Map<BlockPos, Endpoint> selected = new LinkedHashMap<>(session.endpoints);
        BlockPos clicked = context.getClickedPos();

        if (player.isShiftKeyDown()) {
            clearNativeSelection(stack);
            clearSelection(player.getUUID());
            return token(UseMode.CLEANUP, level, player, stack, context.getHand(), clicked,
                    null, null, null, null, Map.of(), true);
        }
        if (!level.hasChunkAt(clicked)) return deny(player, token(UseMode.DENIED, level, player, stack,
                context.getHand(), clicked, null, null, null, null, selected, false));

        BlockEntity clickedComponent = level.getBlockEntity(clicked);
        if (isRocketEngine(clickedComponent)) {
            NativeConfigurationService.Authorization authorization = authorize(level, player, clickedComponent);
            if (authorization == null || !authorization.allowed()) return deny(player, token(UseMode.DENIED, level, player, stack,
                    context.getHand(), clicked, null, null, null, null, selected, false));
            UUID owner = authorization.owner().owner();
            UUID id = ensureComponentIdentity(clickedComponent, owner);
            if (id == null) return deny(player, token(UseMode.DENIED, level, player, stack,
                    context.getHand(), clicked, null, null, null, null, selected, false));
            Endpoint endpoint = endpoint(level, clickedComponent, owner, id);
            return token(UseMode.SELECT_ENGINE, level, player, stack, context.getHand(), clicked,
                    endpoint, null, null, owner, selected, true);
        }

        if (isDataLinkController(clickedComponent)) {
            NativeConfigurationService.Authorization authorization = authorize(level, player, clickedComponent);
            if (authorization == null || !authorization.allowed()) return deny(player, token(UseMode.DENIED, level, player, stack,
                    context.getHand(), clicked, null, clickedComponent, null, null, selected, false));
            UUID owner = authorization.owner().owner();
            UUID id = ensureComponentIdentity(clickedComponent, owner);
            if (id == null) return deny(player, token(UseMode.DENIED, level, player, stack,
                    context.getHand(), clicked, null, clickedComponent, null, owner, selected, false));
            NativeSelection nativeSelection = readNativeSelection(stack);
            if (!nativeSelection.valid()) return deny(player, token(UseMode.DENIED, level, player, stack,
                    context.getHand(), clicked, null, clickedComponent, id, owner, selected, false));
            if (!nativeSelection.positions().isEmpty()) {
                if (!selectionMatches(session, nativeSelection.positions(), level, player, context.getHand(), stack) ||
                        !allSelectedEndpointsCurrent(level, selected, owner)) {
                    clearNativeSelection(stack);
                    clearSelection(player.getUUID());
                    return deny(player, token(UseMode.DENIED, level, player, stack,
                            context.getHand(), clicked, null, clickedComponent, id, owner, Map.of(), false));
                }
                return token(UseMode.LINK_EXISTING, level, player, stack, context.getHand(), clicked,
                        null, clickedComponent, id, owner, selected, true);
            }
            return token(UseMode.CONTROLLER, level, player, stack, context.getHand(), clicked,
                    null, clickedComponent, id, owner, Map.of(), true);
        }

        NativeSelection nativeSelection = readNativeSelection(stack);
        if (!nativeSelection.valid()) {
            clearNativeSelection(stack);
            clearSelection(player.getUUID());
            return deny(player, token(UseMode.DENIED, level, player, stack, context.getHand(), clicked,
                    null, null, null, null, Map.of(), false));
        }
        if (!nativeSelection.positions().isEmpty() &&
                !selectionMatches(session, nativeSelection.positions(), level, player, context.getHand(), stack)) {
            clearNativeSelection(stack);
            clearSelection(player.getUUID());
            selected.clear();
        }
        return token(UseMode.PLACE, level, player, stack, context.getHand(), clicked, null, null, null,
                selected.isEmpty() ? null : player.getUUID(), selected, true);
    }

    private static SelectionSession prepareSelection(ServerLevel level, ServerPlayer player,
            InteractionHand hand, ItemStack stack) {
        UUID id = player.getUUID();
        long now = serverTick(level);
        SelectionSession previous = SELECTIONS.get(id);
        NativeSelection nativeSelection = readNativeSelection(stack);
        boolean sessionMatches = AirWarNativeControlsPolicy.selectionSessionMatches(previous != null,
                previous != null && previous.stack == stack,
                previous != null && previous.hand == hand,
                previous != null && previous.dimension.equals(level.dimension().location()), now,
                previous == null ? 0 : previous.lastUsedTick);
        if (!sessionMatches || !nativeSelection.valid() ||
                !AirWarNativeControlsPolicy.selectedCoordinatesMatch(nativeSelection.positions(),
                        previous == null ? Set.of() : previous.endpoints.keySet())) {
            if (previous != null) clearNativeSelection(previous.stack);
            clearNativeSelection(stack);
            SelectionSession fresh = new SelectionSession(hand, stack, level.dimension().location(), now, Map.of());
            SELECTIONS.put(id, fresh);
            return fresh;
        }
        previous.lastUsedTick = now;
        return previous;
    }

    private static boolean selectionMatches(SelectionSession session, List<BlockPos> nativePositions,
            ServerLevel level, ServerPlayer player, InteractionHand hand, ItemStack stack) {
        return session != null && session.stack == stack && session.hand == hand &&
                session.dimension.equals(level.dimension().location()) &&
                AirWarNativeControlsPolicy.selectionSessionMatches(true, true, true, true,
                        serverTick(level), session.lastUsedTick) &&
                AirWarNativeControlsPolicy.selectedCoordinatesMatch(nativePositions, session.endpoints.keySet()) &&
                session.endpoints.values().stream().allMatch(endpoint -> endpoint.owner().equals(player.getUUID()));
    }

    public static UseOnToken pushUseOn(UseOnToken next) {
        UseOnToken previous = ACTIVE_USE.get();
        if (next == null || next.bypass()) ACTIVE_USE.remove(); else ACTIVE_USE.set(next);
        return previous;
    }

    public static void popUseOn(UseOnToken previous) {
        if (previous == null) ACTIVE_USE.remove(); else ACTIVE_USE.set(previous);
    }

    public static void finishToolUseOn(UseOnToken token, InteractionResult result) {
        if (token == null || token.bypass() || token.player == null || token.stack == null) return;
        UUID playerId = token.player.getUUID();
        if (token.mode == UseMode.PLACE && token.placementCandidate != null) {
            PlacementCandidate candidate = token.placementCandidate;
            boolean useOnAccepted = result != null && result.consumesAction();
            boolean currentCandidate = useOnAccepted && authenticated(candidate.level(), candidate.player()) &&
                    candidate.level().hasChunkAt(candidate.targetPosition()) &&
                    currentDataLinkAt(candidate.level(), candidate.targetPosition()) == candidate.controller() &&
                    candidate.controller() != candidate.previousComponent();
            var key = placementKey(candidate);
            boolean staged = key != null && PENDING_PLACEMENTS.stage(key, serverTick(candidate.level()),
                    candidate, true, currentCandidate);
            if (!staged) {
                discardProvisionalPlacement(candidate);
                token.placementCandidate = null;
            }
        }
        if (token.mode == UseMode.CLEANUP) {
            clearSelection(playerId);
            return;
        }
        if (token.mode == UseMode.SELECT_ENGINE) {
            NativeSelection current = readNativeSelection(token.stack);
            if (!current.valid() || current.positions().size() > AirWarNativeControlsPolicy.MAX_LINKED_ENGINES) {
                clearNativeSelection(token.stack);
                clearSelection(playerId);
                return;
            }
            Map<BlockPos, Endpoint> next = new LinkedHashMap<>();
            for (BlockPos position : current.positions()) {
                Endpoint endpoint = position.equals(token.clickedPosition)
                        ? token.selectedEngine : token.selected.get(position);
                if (endpoint == null || !endpoint.dimension().equals(token.level.dimension().location()) ||
                        !endpoint.owner().equals(token.player.getUUID())) {
                    clearNativeSelection(token.stack);
                    clearSelection(playerId);
                    return;
                }
                next.put(position.immutable(), endpoint);
            }
            if (next.isEmpty()) clearSelection(playerId);
            else putSelection(token, next);
            return;
        }
        if (token.mode == UseMode.LINK_EXISTING || token.mode == UseMode.PLACE) {
            NativeSelection current = readNativeSelection(token.stack);
            if (current.valid() && current.positions().isEmpty()) clearSelection(playerId);
            else if (current.valid()) {
                SelectionSession session = SELECTIONS.get(playerId);
                if (session != null) session.lastUsedTick = serverTick(token.level);
            }
        }
        if (token.mode == UseMode.PLACE) token.placementCandidate = null;
    }

    /** Clear a placement candidate if the wrapped item operation throws before returning to NeoForge. */
    public static void abortToolUseOn(UseOnToken token) {
        if (token == null || token.player == null || token.placementCandidate == null) return;
        PlacementCandidate candidate = token.placementCandidate;
        token.placementCandidate = null;
        PlacementCandidate removed = PENDING_PLACEMENTS.remove(token.player.getUUID(), candidate);
        discardProvisionalPlacement(removed == null ? candidate : removed);
    }

    private static void putSelection(UseOnToken token, Map<BlockPos, Endpoint> endpoints) {
        long now = serverTick(token.level);
        SelectionSession prior = SELECTIONS.get(token.player.getUUID());
        long created = prior != null && prior.stack == token.stack && prior.hand == token.hand &&
                prior.dimension.equals(token.level.dimension().location()) ? prior.createdAtTick : now;
        SelectionSession next = new SelectionSession(token.hand, token.stack,
                token.level.dimension().location(), created, endpoints);
        next.lastUsedTick = now;
        SELECTIONS.put(token.player.getUUID(), next);
    }

    public static PlacementToken beginPlaceBlock(BlockPlaceContext context, BlockState state) {
        PlacementScope previous = ACTIVE_PLACEMENT.get();
        UseOnToken use = ACTIVE_USE.get();
        if (context == null || state == null || context.getLevel().isClientSide || use == null || use.bypass() ||
                !use.allowed || !isDataLinkBlock(state)) return new PlacementToken(use, previous, null, false);
        if (!(context.getLevel() instanceof ServerLevel level) || level != use.level ||
                context.getPlayer() != use.player || context.getItemInHand() != use.stack ||
                !authenticated(level, use.player)) return new PlacementToken(use, previous, null, true);
        BlockPos clicked = context.getClickedPos().immutable();
        BlockPos target = state.canSurvive(level, clicked) ? clicked :
                clicked.relative(context.getClickedFace()).immutable();
        if (!level.hasChunkAt(target)) return new PlacementToken(use, previous, null, true);
        PlacementScope scope = new PlacementScope(use, target, level.getBlockEntity(target), state.getBlock());
        ACTIVE_PLACEMENT.set(scope);
        return new PlacementToken(use, previous, scope, true);
    }

    public static void finishPlaceBlock(PlacementToken token, BlockPlaceContext context, BlockState state,
                                        boolean placed) {
        if (token == null || !token.wrapped) return;
        try {
            if (token.scope == null || context == null || state == null ||
                    !(context.getLevel() instanceof ServerLevel level) || token.use == null) return;
            BlockEntity controller = currentDataLinkAt(level, token.scope.targetPosition());
            if (!placed || controller == null || controller == token.scope.previousComponent() ||
                    !AirWarNativeControlsPolicy.placementTargetMatches(true,
                            controller.getBlockPos().equals(token.scope.targetPosition()), false) ||
                    controller.getBlockState().getBlock() != token.scope.expectedBlock() ||
                    !(controller instanceof AirWarRocketDataLinkAccess access)) return;
            List<BlockPos> nativePositions = List.copyOf(access.cmi$linkedEngines());
            if (!AirWarNativeControlsPolicy.placementLinksMatch(nativePositions, nativePositions,
                    token.use.selected.keySet())) {
                clearNativeLinks(controller);
                return;
            }
            token.use.placementCandidate = new PlacementCandidate(level, token.use.player, token.scope.targetPosition(),
                    token.scope.previousComponent(), controller, token.scope.expectedBlock(), token.use.selected,
                    nativePositions);
        } finally {
            if (token.previous == null) ACTIVE_PLACEMENT.remove(); else ACTIVE_PLACEMENT.set(token.previous);
        }
    }

    private static boolean isDataLinkBlock(BlockState state) {
        ResourceLocation key = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return key != null && "create_the_air_wars:rocket_data_link".equals(key.toString());
    }

    public static AddPermit beforeAddEngine(BlockEntity controller, BlockPos enginePos) {
        if (controller == null || enginePos == null || !isDataLinkController(controller) ||
                !(controller.getLevel() instanceof ServerLevel level) || !serverThread(level) ||
                level.getBlockEntity(controller.getBlockPos()) != controller || !level.hasChunkAt(enginePos) ||
                !(controller instanceof AirWarRocketDataLinkAccess access)) return null;
        List<BlockPos> linked = List.copyOf(access.cmi$linkedEngines());
        if (linked.size() > AirWarNativeControlsPolicy.MAX_LINKED_ENGINES ||
                new HashSet<>(linked).size() != linked.size()) return null;
        boolean alreadyLinked = linked.contains(enginePos);
        PlacementScope placement = ACTIVE_PLACEMENT.get();
        LinkRead existingRecords = readLinkRecords(controller);
        boolean otherPositionsRecordable = placement != null || existingRecords.valid() && linked.stream()
                .filter(position -> !position.equals(enginePos))
                .allMatch(existingRecords.links()::containsKey);
        if (!AirWarNativeControlsPolicy.canAddLinkedEngine(linked.size(), alreadyLinked,
                otherPositionsRecordable)) return null;
        UseOnToken use = placement == null ? ACTIVE_USE.get() : placement.use();
        if (use == null || !use.allowed || use.player == null || use.level != level ||
                !authenticated(level, use.player)) return null;
        Endpoint endpoint = use.selected.get(enginePos);
        if (endpoint == null || !endpoint.dimension().equals(level.dimension().location()) ||
                !endpoint.owner().equals(use.player.getUUID())) return null;
        BlockEntity engine = level.getBlockEntity(enginePos);
        if (!endpointCurrent(level, endpoint, engine, use.player.getUUID())) return null;

        if (placement != null) {
            if (!AirWarNativeControlsPolicy.placementTargetMatches(true,
                    controller.getBlockPos().equals(placement.targetPosition()),
                    controller == placement.previousComponent())) return null;
            if (currentOwner(level, controller) != null && !use.player.getUUID().equals(currentOwner(level, controller))) return null;
            return new AddPermit(controller, engine, endpoint, use.player.getUUID(), true, alreadyLinked);
        }

        if (use.mode != UseMode.LINK_EXISTING || controller != use.controller ||
                !controller.getBlockPos().equals(use.clickedPosition) ||
                !use.player.getUUID().equals(currentOwner(level, controller)) ||
                componentIdentity(controller) == null || !use.controllerId.equals(componentIdentity(controller))) return null;
        return new AddPermit(controller, engine, endpoint, use.player.getUUID(), false, alreadyLinked);
    }

    public static boolean afterAddEngine(AddPermit permit) {
        if (permit == null) return false;
        if (permit.placement()) return true;
        if (!(permit.controller() instanceof AirWarRocketDataLinkAccess access) ||
                !(permit.controller().getLevel() instanceof ServerLevel level) ||
                !access.cmi$linkedEngines().contains(permit.endpoint().position()) ||
                access.cmi$linkedEngines().size() > AirWarNativeControlsPolicy.MAX_LINKED_ENGINES ||
                level.getBlockEntity(permit.endpoint().position()) != permit.engine() ||
                !permit.owner().equals(currentOwner(level, permit.controller()))) return false;
        return recordLink(permit.controller(), permit.endpoint(), permit.owner());
    }

    public static AddRollbackToken beginAddRollback(AddPermit permit) {
        AddPermit previous = ADD_ROLLBACK.get();
        if (permit == null || permit.placement() || permit.alreadyLinked()) ADD_ROLLBACK.remove();
        else ADD_ROLLBACK.set(permit);
        return new AddRollbackToken(previous);
    }

    public static void endAddRollback(AddRollbackToken token) {
        if (token == null || token.previous() == null) ADD_ROLLBACK.remove();
        else ADD_ROLLBACK.set(token.previous());
    }

    public static boolean authorizeRollbackRemoval(BlockEntity controller, BlockPos position) {
        AddPermit permit = ADD_ROLLBACK.get();
        return permit != null && !permit.alreadyLinked() && permit.controller() == controller &&
                permit.endpoint().position().equals(position) &&
                controller instanceof AirWarRocketDataLinkAccess access && access.cmi$linkedEngines().contains(position);
    }

    public static boolean allowControllerAction(BlockEntity controller, ControllerAction action,
                                                BlockPos targetPosition) {
        ServerPlayer player = PACKET_PLAYER.get();
        if (player == null || action == null || !isDataLinkController(controller) ||
                !(controller.getLevel() instanceof ServerLevel level) || !validControllerSession(player, controller)) return false;
        if (action == ControllerAction.REMOVE)
            return AirWarNativeControlsPolicy.mayRemoveNativeLink(true, targetPosition != null &&
                    controller instanceof AirWarRocketDataLinkAccess access && access.cmi$linkedEngines().contains(targetPosition));
        boolean start = action == ControllerAction.START;
        if (action != ControllerAction.START && action != ControllerAction.STOP) return false;
        boolean allLinksCurrent = start && linksCurrent(controller);
        return AirWarNativeControlsPolicy.manualControllerActionAllowed(true, start, allLinksCurrent);
    }

    /** Installs a synchronous endpoint filter while preserving the Air War power-update algorithm. */
    public static PowerToken beginRedstonePower(BlockEntity controller, int power) {
        PowerScope previous = ACTIVE_POWER.get();
        if (controller != null && controller.getLevel() != null && controller.getLevel().isClientSide) {
            ACTIVE_POWER.set(new PowerScope(controller, null, Map.of(), true));
            return new PowerToken(previous, true);
        }
        if (power < 0 || controller == null || !(controller.getLevel() instanceof ServerLevel level) ||
                !serverThread(level) || !isCurrentController(controller, level)) return new PowerToken(previous, false);
        boolean partialShutdown = !AirWarNativeControlsPolicy.powerUpdateRequiresCompleteLinks(power);
        Map<BlockPos, AuthorizedEndpoint> endpoints = linkedEndpointSnapshot(controller, partialShutdown);
        if (endpoints == null || (!partialShutdown && endpoints.isEmpty())) return new PowerToken(previous, false);
        ACTIVE_POWER.set(new PowerScope(controller, level, endpoints, false));
        return new PowerToken(previous, true);
    }

    public static void endRedstonePower(PowerToken token) {
        if (token == null || token.previous == null) ACTIVE_POWER.remove();
        else ACTIVE_POWER.set(token.previous);
    }

    public static boolean allowControllerEndpoint(BlockEntity controller, BlockPos position,
                                                  BlockEntity endpoint, ControllerAction action) {
        if (controller == null || position == null || endpoint == null || action == null) return false;
        if (controller.getLevel() != null && controller.getLevel().isClientSide) return true;
        return (action == ControllerAction.START || action == ControllerAction.STOP) &&
                isAuthorizedLinkedEndpoint(controller, position, endpoint);
    }

    /** Called before Air War's getBlockEntity invocation so an absent chunk is never requested. */
    public static boolean mayResolveControllerEndpoint(BlockEntity controller, BlockPos position,
                                                       ControllerAction action) {
        if (controller == null || position == null || action == null) return false;
        if (controller.getLevel() != null && controller.getLevel().isClientSide) return true;
        if (action != ControllerAction.START && action != ControllerAction.STOP ||
                !(controller.getLevel() instanceof ServerLevel level)) return false;
        return AirWarNativeControlsPolicy.mayResolveLinkedEndpoint(level.hasChunkAt(position),
                currentLinkRecord(controller, position) != null);
    }

    /** Redstone is already scoped to current endpoints; this precheck blocks unloaded coordinates before lookup. */
    public static boolean mayResolveRedstoneEndpoint(BlockEntity controller, BlockPos position) {
        PowerScope scope = ACTIVE_POWER.get();
        if (scope == null || scope.controller() != controller) return false;
        if (scope.clientPass()) return true;
        AuthorizedEndpoint endpoint = scope.endpoints().get(position);
        return endpoint != null && scope.level().hasChunkAt(position) &&
                AirWarNativeControlsPolicy.mayResolveLinkedEndpoint(true, endpoint.link() != null);
    }

    public static boolean allowRedstoneEndpoint(BlockEntity controller, BlockPos position, BlockEntity endpoint) {
        PowerScope scope = ACTIVE_POWER.get();
        if (scope == null || scope.controller() != controller) return false;
        if (scope.clientPass()) return true;
        AuthorizedEndpoint authorized = scope.endpoints().get(position);
        return authorized != null && authorized.component() == endpoint &&
                isAuthorizedLinkedEndpoint(controller, position, endpoint);
    }

    public static boolean allowRedstoneBlockState(BlockEntity controller, BlockPos position, Level level) {
        PowerScope scope = ACTIVE_POWER.get();
        if (scope == null || scope.controller() != controller) return false;
        if (scope.clientPass()) return true;
        if (scope.level() != level) return false;
        AuthorizedEndpoint authorized = scope.endpoints().get(position);
        return authorized != null && level.hasChunkAt(position) &&
                level.getBlockEntity(position) == authorized.component() &&
                isAuthorizedLinkedEndpoint(controller, position, authorized.component());
    }

    public static boolean openController(ServerLevel level, ServerPlayer player, BlockPos position) {
        if (level == null || player == null || position == null || !serverThread(level) || !authenticated(level, player) ||
                !level.hasChunkAt(position))
            return deny(player, AA_DENIED);
        BlockEntity controller = level.getBlockEntity(position);
        if (!isDataLinkController(controller) || !canConfigureComponent(level, player, controller))
            return deny(player, AA_DENIED);
        UUID owner = currentOwner(level, controller);
        UUID id = ensureComponentIdentity(controller, owner);
        if (owner == null || id == null) return deny(player, AA_DENIED);
        CONTROLLERS.put(player.getUUID(), new ControllerSession(level.dimension().location(), position, id, owner, serverTick(level)));
        return true;
    }

    public static ServerPlayer pushPacketPlayer(IPayloadContext context) {
        ServerPlayer previous = PACKET_PLAYER.get();
        if (context != null && context.player() instanceof ServerPlayer sender) PACKET_PLAYER.set(sender);
        else PACKET_PLAYER.remove();
        return previous;
    }

    public static void popPacketPlayer(ServerPlayer previous) {
        if (previous == null) PACKET_PLAYER.remove(); else PACKET_PLAYER.set(previous);
    }

    public static void onPlayerLogout(ServerPlayer player) {
        if (player != null) {
            clearSelection(player.getUUID());
            CONTROLLERS.remove(player.getUUID());
            discardPendingPlacements(key -> key.player().equals(player.getUUID()));
        }
    }

    public static void onPlayerDimensionChanged(ServerPlayer player) {
        onPlayerLogout(player);
    }

    /** Revokes a native selection as soon as the player changes held stack/hand or it expires. */
    public static void tickPlayer(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if (event == null || !(event.getEntity() instanceof ServerPlayer player) ||
                !(player.level() instanceof ServerLevel level) || !serverThread(level)) return;
        discardProvisionalPlacement(PENDING_PLACEMENTS.expire(player.getUUID(), serverTick(level)));
        SelectionSession session = SELECTIONS.get(player.getUUID());
        if (session == null) return;
        boolean sameHeldStack = player.getItemInHand(session.hand) == session.stack &&
                isDataLinkItem(player.getItemInHand(session.hand));
        if (!AirWarNativeControlsPolicy.selectionSessionMatches(true, sameHeldStack, true,
                session.dimension.equals(level.dimension().location()), serverTick(level), session.lastUsedTick))
            clearSelection(player.getUUID());
    }

    public static void onChunkUnload(ServerLevel level, net.minecraft.world.level.ChunkPos chunk) {
        if (level == null || chunk == null) return;
        String dimension = level.dimension().location().toString();
        discardPendingPlacements(key -> {
            if (!key.dimension().equals(dimension)) return false;
            if (new net.minecraft.world.level.ChunkPos(BlockPos.of(key.position())).equals(chunk)) return true;
            for (long packed : key.relatedPositions())
                if (new net.minecraft.world.level.ChunkPos(BlockPos.of(packed)).equals(chunk)) return true;
            return false;
        });
        SELECTIONS.entrySet().removeIf(entry -> {
            SelectionSession session = entry.getValue();
            boolean matches = session.dimension.equals(level.dimension().location()) &&
                    session.endpoints.keySet().stream().anyMatch(pos -> new net.minecraft.world.level.ChunkPos(pos).equals(chunk));
            if (matches) clearNativeSelection(session.stack);
            return matches;
        });
        CONTROLLERS.entrySet().removeIf(entry -> entry.getValue().dimension().equals(level.dimension().location()) &&
                new net.minecraft.world.level.ChunkPos(entry.getValue().position()).equals(chunk));
    }

    public static void onLevelUnload(ServerLevel level) {
        if (level == null) return;
        String dimension = level.dimension().location().toString();
        discardPendingPlacements(key -> key.dimension().equals(dimension));
        SELECTIONS.entrySet().removeIf(entry -> {
            SelectionSession session = entry.getValue();
            boolean matches = session.dimension.equals(level.dimension().location());
            if (matches) clearNativeSelection(session.stack);
            return matches;
        });
        CONTROLLERS.entrySet().removeIf(entry -> entry.getValue().dimension().equals(level.dimension().location()));
    }

    public static void clearAll() {
        for (SelectionSession session : SELECTIONS.values()) clearNativeSelection(session.stack);
        SELECTIONS.clear();
        CONTROLLERS.clear();
        for (PlacementCandidate candidate : PENDING_PLACEMENTS.clear())
            discardProvisionalPlacement(candidate);
        ACTIVE_USE.remove();
        ACTIVE_PLACEMENT.remove();
        PACKET_PLAYER.remove();
        ADD_ROLLBACK.remove();
        ACTIVE_POWER.remove();
    }

    private static boolean validControllerSession(ServerPlayer player, BlockEntity controller) {
        if (player == null || controller == null || !(controller.getLevel() instanceof ServerLevel level) ||
                !authenticated(level, player) || !isDataLinkController(controller) ||
                level.getBlockEntity(controller.getBlockPos()) != controller) return false;
        ControllerSession session = CONTROLLERS.get(player.getUUID());
        long now = serverTick(level);
        UUID currentId = componentIdentity(controller);
        UUID currentOwner = currentOwner(level, controller);
        if (!AirWarNativeControlsPolicy.controllerSessionMatches(session != null,
                session != null && session.dimension().equals(level.dimension().location()),
                session != null && session.position().equals(controller.getBlockPos()),
                session != null && session.componentId().equals(currentId),
                session != null && session.owner().equals(player.getUUID()) && session.owner().equals(currentOwner),
                now, session == null ? -1 : session.lastActivityTick()) ||
                !canConfigureComponent(level, player, controller)) return false;
        CONTROLLERS.put(player.getUUID(), new ControllerSession(level.dimension().location(),
                controller.getBlockPos(), currentId, currentOwner, now));
        return true;
    }

    private static boolean writeSelectedPlacementLinks(BlockEntity controller, Map<BlockPos, Endpoint> selected,
                                                       UUID owner, UUID controllerId) {
        if (!(controller instanceof AirWarRocketDataLinkAccess access) ||
                !(controller.getLevel() instanceof ServerLevel level) || access.cmi$linkedEngines().size() >
                AirWarNativeControlsPolicy.MAX_LINKED_ENGINES) return false;
        Map<BlockPos, LinkIdentity> entries = new LinkedHashMap<>();
        for (BlockPos pos : access.cmi$linkedEngines()) {
            Endpoint endpoint = selected.get(pos);
            BlockEntity engine = level.hasChunkAt(pos) ? level.getBlockEntity(pos) : null;
            if (endpoint == null || !endpointCurrent(level, endpoint, engine, owner) ||
                    !AirWarNativeControlsPolicy.linkIdentityMatches(true, true, true, true, owner,
                            owner, endpoint.owner(), endpoint.componentId(), componentIdentity(engine),
                            endpoint.dimension(), level.dimension().location(), controllerId, componentIdentity(controller))) return false;
            entries.put(pos.immutable(), new LinkIdentity(level.dimension().location(), pos.immutable(),
                    endpoint.componentId(), owner, controllerId));
        }
        return writeLinkRecords(controller, entries);
    }

    private static AirWarPlacementLifecycle.Key placementKey(PlacementCandidate candidate) {
        if (candidate == null || candidate.level() == null || candidate.player() == null) return null;
        ResourceLocation blockId = BuiltInRegistries.BLOCK.getKey(candidate.expectedBlock());
        return blockId == null ? null : new AirWarPlacementLifecycle.Key(candidate.player().getUUID(),
                candidate.level().dimension().location().toString(), candidate.targetPosition().asLong(),
                blockId.toString(), candidate.selected().keySet().stream().map(BlockPos::asLong).toList(),
                candidate.previousComponent(), candidate.controller());
    }

    private static void discardProvisionalPlacement(PlacementCandidate candidate) {
        if (candidate == null || candidate.level() == null || !serverThread(candidate.level())) return;
        ServerLevel level = candidate.level();
        BlockPos position = candidate.targetPosition();
        if (candidate.controller() == candidate.previousComponent() || !level.hasChunkAt(position) ||
                level.getBlockEntity(position) != candidate.controller() ||
                candidate.controller().getBlockState().getBlock() != candidate.expectedBlock()) return;
        clearNativeLinks(candidate.controller());
    }

    private static boolean allSelectedEndpointsCurrentOrEmpty(ServerLevel level,
            Map<BlockPos, Endpoint> selected, List<BlockPos> nativePositions, UUID owner) {
        if (selected == null || nativePositions == null || selected.size() > AirWarNativeControlsPolicy.MAX_LINKED_ENGINES ||
                !AirWarNativeControlsPolicy.selectedCoordinatesMatch(nativePositions, selected.keySet())) return false;
        return selected.isEmpty() || allSelectedEndpointsCurrent(level, selected, owner);
    }

    private static void discardPendingPlacements(java.util.function.Predicate<AirWarPlacementLifecycle.Key> predicate) {
        for (PlacementCandidate candidate : PENDING_PLACEMENTS.removeIf(predicate))
            discardProvisionalPlacement(candidate);
    }

    private static boolean recordLink(BlockEntity controller, Endpoint endpoint, UUID owner) {
        if (!(controller instanceof AirWarRocketDataLinkAccess access) ||
                !(controller.getLevel() instanceof ServerLevel level) ||
                access.cmi$linkedEngines().size() > AirWarNativeControlsPolicy.MAX_LINKED_ENGINES ||
                !access.cmi$linkedEngines().contains(endpoint.position()) ||
                !endpointCurrent(level, endpoint, level.hasChunkAt(endpoint.position())
                        ? level.getBlockEntity(endpoint.position()) : null, owner)) return false;
        UUID controllerId = componentIdentity(controller);
        if (controllerId == null || !owner.equals(currentOwner(level, controller))) return false;
        LinkRead read = readLinkRecords(controller);
        if (!read.valid()) return false;
        Map<BlockPos, LinkIdentity> next = new LinkedHashMap<>();
        Set<BlockPos> nativeLinks = new HashSet<>();
        for (BlockPos pos : access.cmi$linkedEngines()) nativeLinks.add(pos.immutable());
        read.links().forEach((pos, link) -> { if (nativeLinks.contains(pos)) next.put(pos, link); });
        next.put(endpoint.position(), new LinkIdentity(level.dimension().location(), endpoint.position(),
                endpoint.componentId(), owner, controllerId));
        if (next.size() > AirWarNativeControlsPolicy.MAX_LINKED_ENGINES) return false;
        return writeLinkRecords(controller, next);
    }

    private static boolean linksCurrent(BlockEntity controller) {
        Map<BlockPos, AuthorizedEndpoint> endpoints = linkedEndpointSnapshot(controller, false);
        return endpoints != null && !endpoints.isEmpty();
    }

    private static boolean isCurrentController(BlockEntity controller, ServerLevel level) {
        return controller instanceof AirWarRocketDataLinkAccess && isDataLinkController(controller) &&
                controller.getLevel() == level && !controller.isRemoved() && serverThread(level) &&
                isCurrentLandComponent(level, controller) && level.hasChunkAt(controller.getBlockPos()) &&
                level.getBlockEntity(controller.getBlockPos()) == controller && currentOwner(level, controller) != null &&
                componentIdentity(controller) != null;
    }

    /** Strict mode requires every native coordinate to have current CMI identity; partial mode returns only safe endpoints. */
    private static Map<BlockPos, AuthorizedEndpoint> linkedEndpointSnapshot(BlockEntity controller, boolean partial) {
        if (!(controller instanceof AirWarRocketDataLinkAccess access) ||
                !(controller.getLevel() instanceof ServerLevel level) || !isCurrentController(controller, level)) return null;
        List<BlockPos> nativePositions = List.copyOf(access.cmi$linkedEngines());
        if (nativePositions.size() > AirWarNativeControlsPolicy.MAX_LINKED_ENGINES ||
                new HashSet<>(nativePositions).size() != nativePositions.size()) return null;
        LinkRead records = readLinkRecords(controller);
        if (!records.valid() || (!partial && records.links().size() != nativePositions.size())) return null;
        Map<BlockPos, AuthorizedEndpoint> authorized = new LinkedHashMap<>();
        for (BlockPos position : nativePositions) {
            LinkIdentity link = records.links().get(position);
            if (link == null || !level.hasChunkAt(position)) {
                if (!partial) return null;
                continue;
            }
            BlockEntity engine = level.getBlockEntity(position);
            if (!isAuthorizedLinkIdentity(controller, position, engine, link)) {
                if (!partial) return null;
                continue;
            }
            authorized.put(position.immutable(), new AuthorizedEndpoint(link, engine));
        }
        if (!partial && authorized.size() != nativePositions.size()) return null;
        return Map.copyOf(authorized);
    }

    private static boolean isAuthorizedLinkedEndpoint(BlockEntity controller, BlockPos position, BlockEntity engine) {
        LinkIdentity link = currentLinkRecord(controller, position);
        return link != null && isAuthorizedLinkIdentity(controller, position, engine, link);
    }

    private static LinkIdentity currentLinkRecord(BlockEntity controller, BlockPos position) {
        if (!(controller instanceof AirWarRocketDataLinkAccess access) || position == null ||
                !(controller.getLevel() instanceof ServerLevel level) || !isCurrentController(controller, level) ||
                !access.cmi$linkedEngines().contains(position)) return null;
        LinkRead records = readLinkRecords(controller);
        LinkIdentity link = records.valid() ? records.links().get(position) : null;
        UUID owner = currentOwner(level, controller);
        UUID controllerId = componentIdentity(controller);
        if (link == null || owner == null || controllerId == null || !link.owner().equals(owner) ||
                !link.controllerId().equals(controllerId) || !link.dimension().equals(level.dimension().location()) ||
                !link.position().equals(position)) return null;
        return link;
    }

    private static boolean isAuthorizedLinkIdentity(BlockEntity controller, BlockPos position,
                                                    BlockEntity engine, LinkIdentity link) {
        if (controller == null || position == null || engine == null || link == null ||
                !(controller.getLevel() instanceof ServerLevel level) || !isCurrentController(controller, level) ||
                !level.hasChunkAt(position) || level.getBlockEntity(position) != engine ||
                !currentComponent(level, engine) || !isRocketEngine(engine) || !componentDimensionMatches(engine,
                        level.dimension().location()) || !link.position().equals(position)) return false;
        UUID controllerOwner = currentOwner(level, controller);
        UUID engineOwner = currentOwner(level, engine);
        boolean ownerAndIdentityContract = AirWarNativeControlsPolicy.linkIdentityMatches(true, !engine.isRemoved(), true,
                engineOwner != null, link.owner(), controllerOwner, engineOwner,
                link.engineId(), componentIdentity(engine), link.dimension(), level.dimension().location(),
                link.controllerId(), componentIdentity(controller));
        return AirWarNativeControlsPolicy.currentEndpointMayAct(
                controller instanceof AirWarRocketDataLinkAccess access && access.cmi$linkedEngines().contains(position),
                ownerAndIdentityContract && engine.getBlockPos().equals(position) && currentComponent(level, engine),
                link.owner() != null && link.owner().equals(controllerOwner) && link.owner().equals(engineOwner));
    }

    private static LinkRead readLinkRecords(BlockEntity controller) {
        if (controller == null) return new LinkRead(false, Map.of());
        CompoundTag data = controller.getPersistentData();
        if (!data.contains(LINK_RECORDS)) return new LinkRead(true, Map.of());
        if (!data.contains(LINK_RECORDS, Tag.TAG_LIST)) return new LinkRead(false, Map.of());
        ListTag list = data.getList(LINK_RECORDS, Tag.TAG_COMPOUND);
        if (list.size() > AirWarNativeControlsPolicy.MAX_LINKED_ENGINES) return new LinkRead(false, Map.of());
        Map<BlockPos, LinkIdentity> links = new LinkedHashMap<>();
        for (int index = 0; index < list.size(); index++) {
            CompoundTag entry = list.getCompound(index);
            if (!entry.contains("version", Tag.TAG_INT) || entry.getInt("version") != 1 ||
                    !entry.contains("dimension", Tag.TAG_STRING) || !entry.contains("position", Tag.TAG_LONG) ||
                    !entry.hasUUID("engine") || !entry.hasUUID("owner") || !entry.hasUUID("controller"))
                return new LinkRead(false, Map.of());
            ResourceLocation dimension;
            try { dimension = ResourceLocation.parse(entry.getString("dimension")); }
            catch (IllegalArgumentException malformed) { return new LinkRead(false, Map.of()); }
            BlockPos pos = BlockPos.of(entry.getLong("position"));
            LinkIdentity identity = new LinkIdentity(dimension, pos, entry.getUUID("engine"),
                    entry.getUUID("owner"), entry.getUUID("controller"));
            if (links.put(pos, identity) != null) return new LinkRead(false, Map.of());
        }
        return new LinkRead(true, Map.copyOf(links));
    }

    private static boolean writeLinkRecords(BlockEntity controller, Map<BlockPos, LinkIdentity> links) {
        if (controller == null || !(controller.getLevel() instanceof ServerLevel level) || !serverThread(level) ||
                links == null || links.size() > AirWarNativeControlsPolicy.MAX_LINKED_ENGINES) return false;
        ListTag records = new ListTag();
        for (LinkIdentity link : links.values()) {
            if (link == null || link.dimension() == null || link.position() == null || link.engineId() == null ||
                    link.owner() == null || link.controllerId() == null) return false;
            CompoundTag entry = new CompoundTag();
            entry.putInt("version", 1);
            entry.putString("dimension", link.dimension().toString());
            entry.putLong("position", link.position().asLong());
            entry.putUUID("engine", link.engineId());
            entry.putUUID("owner", link.owner());
            entry.putUUID("controller", link.controllerId());
            records.add(entry);
        }
        CompoundTag data = controller.getPersistentData();
        if (records.isEmpty()) data.remove(LINK_RECORDS); else data.put(LINK_RECORDS, records);
        controller.setChanged();
        return true;
    }

    private static void removeLinkRecord(BlockEntity controller, BlockPos target) {
        if (controller == null || target == null) return;
        LinkRead read = readLinkRecords(controller);
        if (!read.valid()) return;
        Map<BlockPos, LinkIdentity> next = new LinkedHashMap<>(read.links());
        next.remove(target);
        writeLinkRecords(controller, next);
    }

    private static void clearNativeLinks(BlockEntity controller) {
        if (controller instanceof AirWarRocketDataLinkAccess access) {
            access.cmi$clearEngines();
            CompoundTag data = controller.getPersistentData();
            data.remove(LINK_RECORDS);
            controller.setChanged();
        }
    }

    public static void afterRemoveEngine(BlockEntity controller, BlockPos target) {
        if (controller instanceof AirWarRocketDataLinkAccess access && access.cmi$linkedEngines().isEmpty()) {
            CompoundTag data = controller.getPersistentData();
            if (data.contains(LINK_RECORDS)) {
                data.remove(LINK_RECORDS);
                controller.setChanged();
            }
            return;
        }
        removeLinkRecord(controller, target);
    }

    private static boolean endpointCurrent(ServerLevel level, Endpoint expected, BlockEntity current, UUID owner) {
        if (level == null || expected == null || current == null || !expected.dimension().equals(level.dimension().location()) ||
                !expected.position().equals(current.getBlockPos()) || !isRocketEngine(current) ||
                !currentComponent(level, current) || owner == null || !owner.equals(expected.owner())) return false;
        UUID currentOwner = currentOwner(level, current);
        return owner.equals(currentOwner) && expected.componentId().equals(componentIdentity(current)) &&
                componentDimensionMatches(current, level.dimension().location());
    }

    private static Endpoint endpoint(ServerLevel level, BlockEntity component, UUID owner, UUID id) {
        return new Endpoint(level.dimension().location(), component.getBlockPos(), owner, id);
    }

    private static UUID ensureIdentityForCurrentOwner(BlockEntity component) {
        if (!(component != null && component.getLevel() instanceof ServerLevel level)) return null;
        UUID owner = currentOwner(level, component);
        return ensureComponentIdentity(component, owner);
    }

    private static UUID ensureComponentIdentity(BlockEntity component, UUID expectedOwner) {
        if (!isAirWarComponent(component) || expectedOwner == null ||
                !(component.getLevel() instanceof ServerLevel level) || !serverThread(level) ||
                !currentComponent(level, component) || !isCurrentLandComponent(level, component) ||
                !expectedOwner.equals(currentOwner(level, component))) return null;
        CompoundTag data = component.getPersistentData();
        boolean hasId = data.contains(COMPONENT_ID);
        boolean hasDimension = data.contains(COMPONENT_DIMENSION);
        if (hasId || hasDimension) {
            if (!data.hasUUID(COMPONENT_ID) || !data.contains(COMPONENT_DIMENSION, Tag.TAG_STRING) ||
                    !data.getString(COMPONENT_DIMENSION).equals(level.dimension().location().toString())) return null;
            return data.getUUID(COMPONENT_ID);
        }
        UUID id = UUID.randomUUID();
        data.putUUID(COMPONENT_ID, id);
        data.putString(COMPONENT_DIMENSION, level.dimension().location().toString());
        component.setChanged();
        return id;
    }

    private static UUID componentIdentity(BlockEntity component) {
        if (!isAirWarComponent(component) || component.getLevel() == null) return null;
        CompoundTag data = component.getPersistentData();
        if (!data.hasUUID(COMPONENT_ID) || !data.contains(COMPONENT_DIMENSION, Tag.TAG_STRING)) return null;
        try {
            ResourceLocation recorded = ResourceLocation.parse(data.getString(COMPONENT_DIMENSION));
            if (component.getLevel() instanceof ServerLevel level && recorded.equals(level.dimension().location()))
                return data.getUUID(COMPONENT_ID);
        } catch (IllegalArgumentException malformed) {
            return null;
        }
        return null;
    }

    private static boolean componentDimensionMatches(BlockEntity component, ResourceLocation dimension) {
        if (component == null || dimension == null || componentIdentity(component) == null) return false;
        return dimension.toString().equals(component.getPersistentData().getString(COMPONENT_DIMENSION));
    }

    private static UUID currentOwner(ServerLevel level, BlockEntity component) {
        if (level == null || component == null || !isAirWarComponent(component) ||
                !currentComponent(level, component) || !isCurrentLandComponent(level, component)) return null;
        LandComponentOwnership.Resolution ownership = LandComponentOwnership.resolve(component);
        Actor actor = ownership.actor();
        return ownership.confirmed() && !ownership.conflict() && actor != null && actor.owner() != null &&
                CombatServices.identityConfirmed(level, actor) ? actor.owner() : null;
    }

    private static boolean isCurrentLandComponent(ServerLevel level, BlockEntity component) {
        return level != null && component != null && component.getLevel() == level &&
                component.getBlockPos() != null && !inSablePlot(level, component.getBlockPos());
    }

    private static boolean currentComponent(ServerLevel level, BlockEntity component) {
        return level != null && component != null && !component.isRemoved() && component.getLevel() == level &&
                level.hasChunkAt(component.getBlockPos()) && level.getBlockEntity(component.getBlockPos()) == component;
    }

    private static boolean inSablePlot(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null || !level.hasChunkAt(pos)) return true;
        try { return CombatServices.sableSubLevelAt(level, pos) != null; }
        catch (RuntimeException | LinkageError unavailable) { return true; }
    }

    private static NativeConfigurationService.Authorization authorize(ServerLevel level, ServerPlayer player,
                                                                        BlockEntity component) {
        if (level == null || player == null || component == null || !isAirWarComponent(component) ||
                !isCurrentLandComponent(level, component)) return null;
        return NativeConfigurationService.authorize(level, player,
                MountedBlockReference.world(level.dimension().location(), component.getBlockPos()), component);
    }

    private static boolean isDataLinkItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return key != null && DATA_LINK_ITEM.equals(key.toString());
    }

    private static NativeSelection readNativeSelection(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return new NativeSelection(false, List.of());
        CustomData custom = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        if (custom == null) return new NativeSelection(true, List.of());
        CompoundTag data = custom.copyTag();
        if (!data.contains(SELECTED_ENGINES)) return new NativeSelection(true, List.of());
        if (!data.contains(SELECTED_ENGINES, Tag.TAG_LIST)) return new NativeSelection(false, List.of());
        ListTag list = data.getList(SELECTED_ENGINES, Tag.TAG_COMPOUND);
        if (list.size() > AirWarNativeControlsPolicy.MAX_LINKED_ENGINES) return new NativeSelection(false, List.of());
        List<BlockPos> positions = new ArrayList<>(list.size());
        Set<BlockPos> unique = new HashSet<>();
        for (int index = 0; index < list.size(); index++) {
            CompoundTag item = list.getCompound(index);
            if (!item.contains("X", Tag.TAG_INT) || !item.contains("Y", Tag.TAG_INT) || !item.contains("Z", Tag.TAG_INT))
                return new NativeSelection(false, List.of());
            BlockPos position = new BlockPos(item.getInt("X"), item.getInt("Y"), item.getInt("Z"));
            if (!unique.add(position)) return new NativeSelection(false, List.of());
            positions.add(position);
        }
        return new NativeSelection(true, List.copyOf(positions));
    }

    private static void clearNativeSelection(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return;
        CustomData custom = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        if (custom == null) return;
        CompoundTag data = custom.copyTag();
        if (!data.contains(SELECTED_ENGINES)) return;
        data.remove(SELECTED_ENGINES);
        if (data.isEmpty()) stack.remove(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        else stack.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA, CustomData.of(data));
    }

    private static boolean allSelectedEndpointsCurrent(ServerLevel level, Map<BlockPos, Endpoint> selected, UUID owner) {
        if (selected == null || selected.isEmpty() || selected.size() > AirWarNativeControlsPolicy.MAX_LINKED_ENGINES) return false;
        for (var entry : selected.entrySet()) {
            if (!entry.getKey().equals(entry.getValue().position()) || !level.hasChunkAt(entry.getKey())) return false;
            if (!endpointCurrent(level, entry.getValue(), level.getBlockEntity(entry.getKey()), owner)) return false;
        }
        return true;
    }

    private static boolean authenticated(ServerLevel level, ServerPlayer player) {
        return level != null && player != null && level.getServer() != null && serverThread(level) && player.isAlive() &&
                !player.isSpectator() && player.serverLevel() == level &&
                level.getServer().getPlayerList().getPlayer(player.getUUID()) == player;
    }

    private static boolean serverThread(ServerLevel level) {
        return level != null && level.getServer() != null && level.getServer().isSameThread();
    }

    private static long serverTick(ServerLevel level) {
        return level.getServer().getTickCount();
    }

    private static void clearSelection(UUID player) {
        if (player == null) return;
        SelectionSession session = SELECTIONS.remove(player);
        if (session != null) clearNativeSelection(session.stack);
    }

    private static BlockEntity currentDataLinkAt(ServerLevel level, BlockPos position) {
        if (level == null || position == null || !level.hasChunkAt(position)) return null;
        BlockEntity component = level.getBlockEntity(position);
        return isDataLinkController(component) && currentComponent(level, component) ? component : null;
    }

    private static UseOnToken token(UseMode mode, ServerLevel level, ServerPlayer player, ItemStack stack,
            InteractionHand hand, BlockPos clicked, Endpoint selectedEngine, BlockEntity controller,
            UUID controllerId, UUID owner, Map<BlockPos, Endpoint> selected, boolean allowed) {
        return new UseOnToken(mode, level, player, stack, hand, clicked, selectedEngine,
                controller, controllerId, owner, selected, allowed);
    }

    private static UseOnToken bypassToken() {
        return new UseOnToken(UseMode.BYPASS, null, null, null, null, null,
                null, null, null, null, Map.of(), true);
    }

    private static UseOnToken deniedToken() {
        return new UseOnToken(UseMode.DENIED, null, null, null, null, null,
                null, null, null, null, Map.of(), false);
    }

    private static UseOnToken deny(ServerPlayer player, UseOnToken token) {
        if (player != null) player.displayClientMessage(net.minecraft.network.chat.Component.translatable(AA_DENIED), true);
        return token;
    }

    private static boolean deny(ServerPlayer player, String reason) {
        if (player != null && player.level() instanceof ServerLevel level && serverThread(level))
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable(reason), true);
        return false;
    }
}
