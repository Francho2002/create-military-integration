package local.cmi.core;

import dev.lumareth.moremissiles.block.ModBlockTags;
import dev.lumareth.moremissiles.compat.createradars.block.entities.RadarControlNodeBlockEntity;
import dev.lumareth.moremissiles.item.item.RadarToolkitItem;
import dev.lumareth.moremissiles.utils.ModDataComponents;
import dev.lumareth.moremissiles.utils.itemstates.ToolkitMode;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.plot.LevelPlot;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Server authorization placed in front of Better Missiles' original node menu and toolkit writes. */
public final class BetterMissilesNativeControls {
    private static final long LINK_SELECTION_TTL = 600;
    private static final int MAX_PENDING_LINKS = 1024;
    private static final Map<UUID, PendingLink> PENDING = new HashMap<>();
    enum ToolkitAction { NO_MUTATION, SOURCE_SELECTION, CHANNEL_WRITE, LINK_WRITE }

    private record PendingLink(UUID player, ResourceLocation dimension, BlockPos sourcePos, BlockEntity source,
                               NativeComponentOwnershipPolicy.Endpoint sourceType,
                               NativeConfigurationService.Authorization authorization, InteractionHand hand,
                               ItemStack toolkit, long expiresAt, boolean consumed) {
        PendingLink consume() {
            return new PendingLink(player, dimension, sourcePos, source, sourceType, authorization, hand,
                    toolkit, expiresAt, true);
        }
    }

    private BetterMissilesNativeControls() {}

    /** Return null to preserve the original operation; a non-null result cancels it on the server. */
    public static InteractionResult gateToolkitUse(UseOnContext context) {
        if (context == null || context.getLevel().isClientSide || !(context.getLevel() instanceof ServerLevel level)) return null;
        BlockPos clicked = context.getClickedPos().immutable();
        BlockEntity component = level.hasChunkAt(clicked) ? level.getBlockEntity(clicked) : null;
        NativeComponentOwnershipPolicy.Endpoint endpoint = NativeComponentOwnershipPolicy.betterMissilesEndpoint(component);
        Player rawPlayer = context.getPlayer();
        ItemStack toolkit = context.getItemInHand();
        ToolkitMode mode = toolkit.getOrDefault(ModDataComponents.MODE.get(), ToolkitMode.LINKING);
        BlockPos nativeSelection = toolkit.get(ModDataComponents.LINKER_POS.get());
        boolean linkable = component != null && level.getBlockState(clicked).is(ModBlockTags.LINKABLE);
        ToolkitAction action = classifyToolkitUse(mode, component != null, linkable,
                rawPlayer != null && rawPlayer.isShiftKeyDown(), nativeSelection != null);

        if (mode != ToolkitMode.LINKING && rawPlayer instanceof ServerPlayer player)
            clearPending(player.getUUID(), toolkit);

        if (action == ToolkitAction.NO_MUTATION) {
            if (rawPlayer instanceof ServerPlayer player && PENDING.containsKey(player.getUUID()) && nativeSelection == null)
                clearPending(player.getUUID(), toolkit);
            return null;
        }

        if (action == ToolkitAction.SOURCE_SELECTION) {
            if (!(rawPlayer instanceof ServerPlayer player)) return null;
            if (level.getServer() == null || !level.getServer().isSameThread()) {
                clearPending(player.getUUID(), toolkit);
                return reject(player, toolkit, "cmi.control.bm.link_expired");
            }
            clearPending(player.getUUID(), toolkit);
            if (!writeEndpointSupported(endpoint))
                return reject(player, toolkit, "cmi.control.bm.link_source");
            if (endpoint != NativeComponentOwnershipPolicy.Endpoint.RADAR &&
                    endpoint != NativeComponentOwnershipPolicy.Endpoint.CONTROL_NODE)
                return reject(player, toolkit, "cmi.control.bm.link_source");
            NativeConfigurationService.Authorization authorization = authorizeWorldEndpoint(level, player, component);
            if (!authorization.allowed()) return rejectAuthorization(player, toolkit, authorization);
            if (PENDING.size() >= MAX_PENDING_LINKS)
                return reject(player, toolkit, "cmi.control.bm.link_invalid");
            PENDING.put(player.getUUID(), new PendingLink(player.getUUID(), level.dimension().location(), clicked,
                    component, endpoint, authorization, context.getHand(), toolkit,
                    level.getGameTime() + LINK_SELECTION_TTL, false));
            return null;
        }

        if (!(rawPlayer instanceof ServerPlayer player))
            return reject(null, toolkit, "cmi.control.bm.owner_denied");
        if (level.getServer() == null || !level.getServer().isSameThread()) {
            clearPending(player.getUUID(), toolkit);
            return reject(player, toolkit, "cmi.control.bm.link_expired");
        }

        if (action == ToolkitAction.CHANNEL_WRITE) {
            if (!writeEndpointSupported(endpoint)) return reject(player, toolkit, "cmi.control.bm.owner_denied");
            NativeConfigurationService.Authorization authorization = authorizeWorldEndpoint(level, player, component);
            return authorization.allowed() ? null : rejectAuthorization(player, toolkit, authorization);
        }

        PendingLink pending = PENDING.get(player.getUUID());
        if (!hasLivePendingSelection(nativeSelection, pending != null)) {
            if (nativeSelection == null) return null;
            return reject(player, toolkit, "cmi.control.bm.link_expired");
        }
        if (!writeEndpointSupported(endpoint))
            return reject(player, toolkit, "cmi.control.bm.link_invalid");
        boolean sourceStillCurrent = level.hasChunkAt(pending.sourcePos()) &&
                level.getBlockEntity(pending.sourcePos()) == pending.source();
        boolean freshSourceAuthorization = NativeConfigurationService.selectedEndpointStillValid(pending.authorization(), player);
        if (!linkSessionMatches(player.getUUID(), pending.player(), level.dimension().location(), pending.dimension(),
                pending.sourcePos(), pending.sourcePos(), clicked, level.getGameTime(), pending.expiresAt(),
                context.getHand(), pending.hand(), toolkit, pending.toolkit(), nativeSelection,
                mode, pending.consumed(), sourceStillCurrent, freshSourceAuthorization))
            return reject(player, toolkit, "cmi.control.bm.link_expired");

        NativeConfigurationService.Authorization targetAuthorization = authorizeWorldEndpoint(level, player, component);
        if (!targetAuthorization.allowed()) return rejectAuthorization(player, toolkit, targetAuthorization);
        boolean targetLinkable = level.getBlockState(clicked).is(ModBlockTags.LINKABLE);
        if (!linkPair(pending.sourceType(), endpoint, targetLinkable))
            return reject(player, toolkit, "cmi.control.bm.link_invalid");
        if (!sameConfirmedOwner(pending.authorization(), targetAuthorization))
            return reject(player, toolkit, "cmi.control.bm.owner_mismatch");

        PENDING.put(player.getUUID(), pending.consume());
        return null;
    }

    /** Mode cycling is native and harmless, but it cancels the pending link transaction immediately. */
    public static void beforeToolkitModeSwitch(Level level, Player player, InteractionHand hand) {
        if (level == null || level.isClientSide || !(level instanceof ServerLevel serverLevel) ||
                !(player instanceof ServerPlayer serverPlayer) || hand == null ||
                serverLevel.getServer() == null || !serverLevel.getServer().isSameThread() ||
                serverPlayer.serverLevel() != serverLevel) return;
        clearPending(serverPlayer.getUUID(), serverPlayer.getItemInHand(hand));
    }

    /** Clear the original item selection after the native handler has consumed a validated link. */
    public static void afterToolkitUse(UseOnContext context) {
        if (context == null || context.getLevel().isClientSide || !(context.getLevel() instanceof ServerLevel level) ||
                !(context.getPlayer() instanceof ServerPlayer player) || level.getServer() == null ||
                !level.getServer().isSameThread()) return;
        PendingLink pending = PENDING.get(player.getUUID());
        if (pending != null && pending.consumed() && pending.toolkit() == context.getItemInHand() &&
                pending.hand() == context.getHand()) clearPending(player.getUUID(), pending.toolkit());
    }

    /** Revalidates Better Missiles' original node menu on open, use, and save. */
    public static boolean canConfigureNode(Level level, Player player,
                                           dev.lumareth.moremissiles.compat.createradars.block.entities.RadarControlNodeBlockEntity node) {
        if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer) || node == null ||
                serverLevel.getServer() == null || !serverLevel.getServer().isSameThread()) return false;
        MountedBlockReference reference = referenceForLoadedComponent(serverLevel, node);
        return reference != null && NativeConfigurationService.authorize(serverLevel, serverPlayer, reference, node).allowed();
    }

    public static void reportNodeDenied(Player player) {
        if (player != null) player.displayClientMessage(Component.translatable("cmi.control.bm.owner_denied"), true);
    }

    /** Expires references and rejects a changed hand/tool/source without loading chunks. */
    public static void tickPlayer(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.serverLevel().getServer() == null ||
                !player.serverLevel().getServer().isSameThread()) return;
        PendingLink pending = PENDING.get(player.getUUID());
        if (pending == null) return;
        ItemStack held = player.getItemInHand(pending.hand());
        BlockPos nativeSelection = held.get(ModDataComponents.LINKER_POS.get());
        ServerLevel level = player.serverLevel();
        ToolkitMode mode = held.getOrDefault(ModDataComponents.MODE.get(), ToolkitMode.LINKING);
        boolean sourceCurrent = level.dimension().location().equals(pending.dimension()) &&
                level.hasChunkAt(pending.sourcePos()) && level.getBlockEntity(pending.sourcePos()) == pending.source();
        if (!linkSessionMatches(player.getUUID(), pending.player(), level.dimension().location(), pending.dimension(),
                pending.sourcePos(), pending.sourcePos(), null, level.getGameTime(), pending.expiresAt(),
                pending.hand(), pending.hand(), held, pending.toolkit(), nativeSelection, mode, pending.consumed(),
                sourceCurrent, !pending.consumed() && held == pending.toolkit() &&
                        NativeConfigurationService.selectedEndpointStillValid(pending.authorization(), player)))
            clearPending(player.getUUID(), pending.toolkit());
    }

    public static void clear(UUID player) {
        if (player != null) clearPending(player, null);
    }

    /** Clears both the active server session and any native selection left on the disconnected player's inventory. */
    public static void clear(ServerPlayer player) {
        if (player == null) return;
        clear(player.getUUID());
        var inventory = player.getInventory();
        inventory.items.forEach(BetterMissilesNativeControls::removeNativeSelection);
        inventory.armor.forEach(BetterMissilesNativeControls::removeNativeSelection);
        inventory.offhand.forEach(BetterMissilesNativeControls::removeNativeSelection);
        removeNativeSelection(player.containerMenu.getCarried());
    }

    public static void clearAll() {
        for (PendingLink pending : PENDING.values()) removeNativeSelection(pending.toolkit(), pending.sourcePos());
        PENDING.clear();
    }

    static boolean linkPair(NativeComponentOwnershipPolicy.Endpoint source,
                            NativeComponentOwnershipPolicy.Endpoint target, boolean targetLinkable) {
        if (source == NativeComponentOwnershipPolicy.Endpoint.RADAR &&
                target == NativeComponentOwnershipPolicy.Endpoint.CONTROL_NODE) return !targetLinkable;
        return source == NativeComponentOwnershipPolicy.Endpoint.CONTROL_NODE &&
                target == NativeComponentOwnershipPolicy.Endpoint.HARDPOINT && targetLinkable;
    }

    static boolean writeEndpointSupported(NativeComponentOwnershipPolicy.Endpoint endpoint) {
        return endpoint != null && endpoint != NativeComponentOwnershipPolicy.Endpoint.UNSUPPORTED;
    }

    static boolean hasLivePendingSelection(BlockPos nativeSelection, boolean hasPendingSession) {
        return nativeSelection != null && hasPendingSession;
    }

    static ToolkitAction classifyToolkitUse(ToolkitMode mode, boolean componentPresent, boolean linkable,
                                            boolean shiftDown, boolean nativeSelectionPresent) {
        if (!componentPresent) return ToolkitAction.NO_MUTATION;
        if (mode == ToolkitMode.LINKING) {
            if (!shiftDown) return ToolkitAction.SOURCE_SELECTION;
            return nativeSelectionPresent ? ToolkitAction.LINK_WRITE : ToolkitAction.NO_MUTATION;
        }
        return linkable ? ToolkitAction.CHANNEL_WRITE : ToolkitAction.NO_MUTATION;
    }

    static boolean sameConfirmedOwner(NativeConfigurationService.Authorization first,
                                      NativeConfigurationService.Authorization second) {
        return first != null && second != null && first.owner() != null && second.owner() != null &&
                sameConfirmedOwner(first.owner().owner(), second.owner().owner(), first.allowed(), second.allowed());
    }

    static boolean sameConfirmedOwner(UUID firstOwner, UUID secondOwner, boolean firstAuthorized,
                                      boolean secondAuthorized) {
        return firstAuthorized && secondAuthorized && firstOwner != null && firstOwner.equals(secondOwner);
    }

    static boolean linkSessionMatches(UUID player, UUID selectedPlayer, ResourceLocation dimension,
                                      ResourceLocation selectedDimension, BlockPos selectedSource,
                                      BlockPos expectedSource, BlockPos clickedTarget, long now, long expiresAt,
                                      InteractionHand hand, InteractionHand selectedHand, ItemStack toolkit,
                                      ItemStack selectedToolkit, BlockPos nativeSelection, ToolkitMode mode,
                                      boolean consumed, boolean sourceCurrent, boolean authorizationFresh) {
        return linkSessionMatchesFacts(player, selectedPlayer, dimension, selectedDimension, selectedSource,
                expectedSource, clickedTarget, now, expiresAt, hand, selectedHand,
                toolkit != null && toolkit == selectedToolkit, toolkit != null, nativeSelection,
                mode, consumed, sourceCurrent, authorizationFresh);
    }

    static boolean linkSessionMatchesFacts(UUID player, UUID selectedPlayer, ResourceLocation dimension,
                                           ResourceLocation selectedDimension, BlockPos selectedSource,
                                           BlockPos expectedSource, BlockPos clickedTarget, long now, long expiresAt,
                                           InteractionHand hand, InteractionHand selectedHand, boolean sameToolkit,
                                           boolean toolkitPresent, BlockPos nativeSelection, ToolkitMode mode,
                                           boolean consumed, boolean sourceCurrent, boolean authorizationFresh) {
        return mode == ToolkitMode.LINKING && !consumed && player != null && player.equals(selectedPlayer) &&
                dimension != null && dimension.equals(selectedDimension) &&
                selectedSource != null && selectedSource.equals(expectedSource) &&
                (clickedTarget == null || !clickedTarget.equals(selectedSource)) && hand != null && hand == selectedHand &&
                toolkitPresent && sameToolkit && nativeSelection != null && nativeSelection.equals(selectedSource) &&
                now < expiresAt && sourceCurrent && authorizationFresh;
    }

    private static NativeConfigurationService.Authorization authorizeWorldEndpoint(ServerLevel level, ServerPlayer player,
                                                                                   BlockEntity component) {
        if (level == null || player == null || component == null || component.isRemoved() || component.getLevel() != level ||
                !level.hasChunkAt(component.getBlockPos()) || level.getBlockEntity(component.getBlockPos()) != component)
            return NativeConfigurationService.authorize(null, null, null, null);
        try {
            if (CombatServices.sableSubLevelAt(level, component.getBlockPos()) != null)
                return NativeConfigurationService.authorize(null, null, null, null);
        } catch (RuntimeException | LinkageError unavailable) {
            return NativeConfigurationService.authorize(null, null, null, null);
        }
        if (NativeComponentOwnershipPolicy.betterMissilesEndpoint(component) == NativeComponentOwnershipPolicy.Endpoint.UNSUPPORTED)
            return NativeConfigurationService.authorize(null, null, null, null);
        return NativeConfigurationService.authorize(level, player,
                MountedBlockReference.world(level.dimension().location(), component.getBlockPos()), component);
    }

    private static MountedBlockReference referenceForLoadedComponent(ServerLevel level, BlockEntity component) {
        if (level == null || component == null || component.isRemoved() || component.getLevel() != level ||
                level.getServer() == null || !level.getServer().isSameThread() || !level.hasChunkAt(component.getBlockPos()) ||
                level.getBlockEntity(component.getBlockPos()) != component) return null;
        BlockPos stored = component.getBlockPos();
        try {
            UUID shipId = CombatServices.sableSubLevelAt(level, stored);
            if (shipId == null) return MountedBlockReference.world(level.dimension().location(), stored);
            ServerSubLevelContainer container = ServerSubLevelContainer.getContainer(level);
            if (container == null || !(container.getSubLevel(shipId) instanceof ServerSubLevel ship) || ship.isRemoved() ||
                    !shipId.equals(ship.getUniqueId()) || ship.getLevel() != level) return null;
            LevelPlot plot = ship.getPlot();
            ChunkPos storedChunk = new ChunkPos(stored);
            if (!plot.contains(storedChunk)) return null;
            ChunkPos localChunk = plot.toLocal(storedChunk);
            if (!storedChunk.equals(plot.toGlobal(localChunk))) return null;
            long x = (long) localChunk.x * 16L + Math.floorMod(stored.getX(), 16);
            long z = (long) localChunk.z * 16L + Math.floorMod(stored.getZ(), 16);
            if (x < 0 || x > Integer.MAX_VALUE || z < 0 || z > Integer.MAX_VALUE) return null;
            BlockPos local = new BlockPos((int) x, stored.getY(), (int) z);
            return MountedBlockReference.currentSableComponent(level, shipId, local).orElse(null);
        } catch (RuntimeException | LinkageError unavailable) {
            return null;
        }
    }

    private static InteractionResult rejectAuthorization(ServerPlayer player, ItemStack toolkit,
                                                          NativeConfigurationService.Authorization authorization) {
        String key = authorization == null || authorization.denial() == null ? "cmi.control.bm.owner_denied" :
                "cmi.control.denial." + authorization.denial().name().toLowerCase(java.util.Locale.ROOT);
        return reject(player, toolkit, key);
    }

    private static InteractionResult reject(ServerPlayer player, ItemStack toolkit, String translation) {
        if (player != null) player.displayClientMessage(Component.translatable(translation), true);
        if (player != null) clearPending(player.getUUID(), toolkit);
        else if (toolkit != null) toolkit.remove(ModDataComponents.LINKER_POS.get());
        return InteractionResult.FAIL;
    }

    private static void clearPending(UUID player, ItemStack currentToolkit) {
        PendingLink old = PENDING.remove(player);
        if (old != null) removeNativeSelection(old.toolkit(), old.sourcePos());
        if (currentToolkit != null && (old == null || currentToolkit != old.toolkit()))
            currentToolkit.remove(ModDataComponents.LINKER_POS.get());
    }

    private static void removeNativeSelection(ItemStack toolkit, BlockPos selectedSource) {
        if (toolkit == null) return;
        BlockPos current = toolkit.get(ModDataComponents.LINKER_POS.get());
        if (selectedSource == null || selectedSource.equals(current)) toolkit.remove(ModDataComponents.LINKER_POS.get());
    }

    private static void removeNativeSelection(ItemStack stack) {
        if (stack != null && !stack.isEmpty() && stack.getItem() instanceof RadarToolkitItem)
            stack.remove(ModDataComponents.LINKER_POS.get());
    }
}
