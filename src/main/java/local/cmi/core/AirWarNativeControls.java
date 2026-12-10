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
    private static final ThreadLocal<UseOnToken> ACTIVE_USE = new ThreadLocal<>();
    private static final ThreadLocal<PlacementScope> ACTIVE_PLACEMENT = new ThreadLocal<>();
    private static final ThreadLocal<ServerPlayer> PACKET_PLAYER = new ThreadLocal<>();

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

    public record AddPermit(BlockEntity controller, BlockEntity engine, Endpoint endpoint,
                            UUID owner, boolean placement) {}

    private record NativeSelection(boolean valid, List<BlockPos> positions) {}
    private record LinkIdentity(ResourceLocation dimension, BlockPos position, UUID engineId,
                                UUID owner, UUID controllerId) {}
    private record LinkRead(boolean valid, Map<BlockPos, LinkIdentity> links) {}
    private record PlacementScope(UseOnToken use, BlockPos targetPosition, BlockEntity previousComponent) {}
    private record ControllerSession(ResourceLocation dimension, BlockPos position, UUID componentId,
                                     UUID owner, long openedAtTick) {}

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
        PlacementScope scope = new PlacementScope(use, target, level.getBlockEntity(target));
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
            if (controller == null || token.use.player == null || !authenticated(level, token.use.player) ||
                    !AirWarNativeControlsPolicy.placementTargetMatches(placed,
                            controller.getBlockPos().equals(token.scope.targetPosition()),
                            controller == token.scope.previousComponent())) return;
            NativeConfigurationService.capturePlacedLandComponent(level, token.use.player, controller.getBlockPos(),
                    controller.getBlockState().getBlock(), controller, true);
            UUID owner = currentOwner(level, controller);
            UUID controllerId = ensureComponentIdentity(controller, owner);
            if (owner == null || controllerId == null) {
                clearNativeLinks(controller);
                return;
            }
            if (!token.use.selected.isEmpty() &&
                    !writeSelectedPlacementLinks(controller, token.use.selected, owner, controllerId))
                clearNativeLinks(controller);
        } finally {
            if (token.previous == null) ACTIVE_PLACEMENT.remove(); else ACTIVE_PLACEMENT.set(token.previous);
            if (token.use != null && token.use.player != null && token.use.stack != null &&
                    readNativeSelection(token.use.stack).positions().isEmpty()) clearSelection(token.use.player.getUUID());
        }
    }

    private static boolean isDataLinkBlock(BlockState state) {
        ResourceLocation key = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return key != null && "create_the_air_wars:rocket_data_link".equals(key.toString());
    }

    public static AddPermit beforeAddEngine(BlockEntity controller, BlockPos enginePos) {
        if (controller == null || enginePos == null || !isDataLinkController(controller) ||
                !(controller.getLevel() instanceof ServerLevel level) || !serverThread(level) ||
                level.getBlockEntity(controller.getBlockPos()) != controller || !level.hasChunkAt(enginePos)) return null;
        PlacementScope placement = ACTIVE_PLACEMENT.get();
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
            return new AddPermit(controller, engine, endpoint, use.player.getUUID(), true);
        }

        if (use.mode != UseMode.LINK_EXISTING || controller != use.controller ||
                !controller.getBlockPos().equals(use.clickedPosition) ||
                !use.player.getUUID().equals(currentOwner(level, controller)) ||
                !use.controllerId.equals(componentIdentity(controller))) return null;
        return new AddPermit(controller, engine, endpoint, use.player.getUUID(), false);
    }

    public static void afterAddEngine(AddPermit permit) {
        if (permit == null || permit.placement() || !(permit.controller() instanceof AirWarRocketDataLinkAccess access)) return;
        if (access.cmi$linkedEngines().contains(permit.endpoint().position()))
            recordLink(permit.controller(), permit.endpoint(), permit.owner());
    }

    public static boolean allowControllerAction(BlockEntity controller, ControllerAction action,
                                                BlockPos targetPosition) {
        ServerPlayer player = PACKET_PLAYER.get();
        if (player == null || action == null || !isDataLinkController(controller) ||
                !(controller.getLevel() instanceof ServerLevel level) || !validControllerSession(player, controller)) return false;
        if (action == ControllerAction.REMOVE)
            return targetPosition != null && controller instanceof AirWarRocketDataLinkAccess access &&
                    access.cmi$linkedEngines().contains(targetPosition);
        return linksCurrent(controller);
    }

    public static boolean allowRedstonePower(BlockEntity controller) {
        if (controller == null || controller.getLevel() == null) return false;
        if (controller.getLevel().isClientSide) return true;
        if (!(controller.getLevel() instanceof ServerLevel level)) return false;
        if (!serverThread(level) || !isDataLinkController(controller) ||
                level.getBlockEntity(controller.getBlockPos()) != controller || !isCurrentLandComponent(level, controller)) return false;
        return componentIdentity(controller) != null && linksCurrent(controller);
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
        if (player != null) clearSelection(player.getUUID());
        if (player != null) CONTROLLERS.remove(player.getUUID());
    }

    public static void onPlayerDimensionChanged(ServerPlayer player) {
        onPlayerLogout(player);
    }

    /** Revokes a native selection as soon as the player changes held stack/hand or it expires. */
    public static void tickPlayer(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if (event == null || !(event.getEntity() instanceof ServerPlayer player) ||
                !(player.level() instanceof ServerLevel level) || !serverThread(level)) return;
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
        ACTIVE_USE.remove();
        ACTIVE_PLACEMENT.remove();
        PACKET_PLAYER.remove();
    }

    private static boolean validControllerSession(ServerPlayer player, BlockEntity controller) {
        if (player == null || controller == null || !(controller.getLevel() instanceof ServerLevel level) ||
                !authenticated(level, player) || !isDataLinkController(controller) ||
                level.getBlockEntity(controller.getBlockPos()) != controller) return false;
        ControllerSession session = CONTROLLERS.get(player.getUUID());
        if (session == null || !session.dimension().equals(level.dimension().location()) ||
                !session.position().equals(controller.getBlockPos()) ||
                serverTick(level) < session.openedAtTick() ||
                serverTick(level) - session.openedAtTick() > AirWarNativeControlsPolicy.CONTROLLER_SESSION_TTL_TICKS ||
                !session.componentId().equals(componentIdentity(controller)) ||
                !session.owner().equals(player.getUUID()) || !session.owner().equals(currentOwner(level, controller))) return false;
        return canConfigureComponent(level, player, controller);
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
                            endpoint.owner(), endpoint.componentId(), componentIdentity(engine),
                            endpoint.dimension(), level.dimension().location(), controllerId, componentIdentity(controller))) return false;
            entries.put(pos.immutable(), new LinkIdentity(level.dimension().location(), pos.immutable(),
                    endpoint.componentId(), owner, controllerId));
        }
        return writeLinkRecords(controller, entries);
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
        if (!(controller instanceof AirWarRocketDataLinkAccess access) ||
                !(controller.getLevel() instanceof ServerLevel level) || !serverThread(level) ||
                !isCurrentLandComponent(level, controller) || level.getBlockEntity(controller.getBlockPos()) != controller) return false;
        List<BlockPos> nativePositions = List.copyOf(access.cmi$linkedEngines());
        if (nativePositions.isEmpty() || nativePositions.size() > AirWarNativeControlsPolicy.MAX_LINKED_ENGINES ||
                new HashSet<>(nativePositions).size() != nativePositions.size()) return false;
        UUID owner = currentOwner(level, controller);
        UUID controllerId = componentIdentity(controller);
        if (owner == null || controllerId == null) return false;
        LinkRead read = readLinkRecords(controller);
        if (!read.valid() || read.links().size() != nativePositions.size()) return false;
        for (BlockPos pos : nativePositions) {
            LinkIdentity link = read.links().get(pos);
            if (link == null || !level.hasChunkAt(pos)) return false;
            BlockEntity engine = level.getBlockEntity(pos);
            UUID engineOwner = currentOwner(level, engine);
            boolean valid = AirWarNativeControlsPolicy.linkIdentityMatches(true, engine != null && !engine.isRemoved(),
                    isRocketEngine(engine), engineOwner != null, owner, engineOwner,
                    link.engineId(), componentIdentity(engine), link.dimension(), level.dimension().location(),
                    link.controllerId(), controllerId);
            if (!valid || !link.position().equals(pos) || !isRocketEngine(engine) ||
                    !componentDimensionMatches(engine, level.dimension().location())) return false;
        }
        return true;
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
