package local.cmi.diplomacy;

import com.minecolonies.api.blocks.AbstractBlockHut;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.items.ModTags;
import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.api.colony.permissions.Explosions;
import com.minecolonies.api.configuration.ServerConfiguration;
import com.minecolonies.core.MineColonies;
import com.minecolonies.core.blocks.BlockDecorationController;
import local.cmi.core.MountedBlockReference;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.tags.BlockTags;
import net.minecraft.core.Direction;
import net.minecraft.world.item.PotionItem;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.VanillaGameEvent;
import net.minecraft.world.level.gameevent.GameEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.animal.horse.Llama;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.ArrowLooseEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import com.ldtteam.structurize.items.ItemScanTool;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;

/** Additional restrictions on native player edits; never uncancels another mod's event. */
public final class MineColoniesEditProtection {
    private static final int MAX_PLACEMENT_SNAPSHOTS = 128;

    private MineColoniesEditProtection() {}

    public static void register() {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(EventPriority.LOWEST, MineColoniesEditProtection::onEntityInteract);
        bus.addListener(EventPriority.LOWEST, MineColoniesEditProtection::onEntityInteractSpecific);
        bus.addListener(EventPriority.LOWEST, MineColoniesEditProtection::onPickup);
        bus.addListener(EventPriority.LOWEST, MineColoniesEditProtection::onToss);
        bus.addListener(EventPriority.LOWEST, MineColoniesEditProtection::onLeftClick);
        bus.addListener(EventPriority.LOWEST, MineColoniesEditProtection::onRightClickItem);
        bus.addListener(EventPriority.LOWEST, MineColoniesEditProtection::onFluidPickup);
        bus.addListener(EventPriority.LOWEST, MineColoniesEditProtection::onDetonate);
        bus.addListener(EventPriority.LOWEST, MineColoniesEditProtection::onExplosionStart);
        bus.addListener(EventPriority.LOWEST, MineColoniesEditProtection::onCitizenAttack);
        bus.addListener(EventPriority.LOWEST, MineColoniesEditProtection::onCitizenDamage);
        bus.addListener(EventPriority.LOWEST, MineColoniesEditProtection::onArrowLoose);
        bus.addListener(EventPriority.LOWEST, ColonyPlayerProtection::onAttack);
        bus.addListener(EventPriority.LOWEST, ColonyPlayerProtection::onDamage);
    }

    /** Follow the native free-block, toggleable and container checks before applying CMI restrictions. */
    public static void onRightClick(PlayerInteractEvent.RightClickBlock event) {
        if (event.getUseBlock() != TriState.FALSE) onBlockInteraction(event, true);
    }

    public static void onLeftClick(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getUseBlock() != TriState.FALSE) onBlockInteraction(event, false);
    }

    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        onBlockInteraction(event, false);
    }

    private static <T extends PlayerInteractEvent & net.neoforged.bus.api.ICancellableEvent>
            void onBlockInteraction(T event, boolean rightClickBlock) {
        if (event.isCanceled() ||
                !(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof ServerPlayer player) ||
                MineColoniesTerritory.placementScope(level, event.getPos()) == MineColoniesTerritory.PlacementScope.OUTSIDE) return;
        var pos = event.getPos();
        if (!MountedBlockReference.isPhysicalWorldPosition(level, pos)) { event.setCanceled(true); return; }
        var state = level.getBlockState(pos);
        var block = state.getBlock();
        if (rightClickBlock && block instanceof AbstractBlockHut && !allows(level, pos, player, Action.ACCESS_HUTS, event)) {
            event.setCanceled(true); return;
        }
        var colony = nativeColony(level, pos);
        if (colony != null) {
            var permissions = colony.getPermissions();
            var rank = permissions == null ? null : permissions.getRank(player);
            if (rank != null && !rank.isHostile() && (state.getBlock().defaultBlockState().is(ModTags.colonyProtectionException)
                    || colony instanceof com.minecolonies.core.colony.Colony nativeColony &&
                    (nativeColony.getFreeBlocks().contains(block) || nativeColony.getFreePositions().contains(pos)))) {
                if (!MineColoniesTerritory.allowsNativeInteractionException(level, pos, player, Action.RIGHTCLICK_BLOCK, event.getHand()))
                    event.setCanceled(true);
                return;
            }
            if ((state.is(BlockTags.DOORS) || state.is(BlockTags.FENCE_GATES)) && permissions != null &&
                    permissions.hasPermission(player, Action.ACCESS_TOGGLEABLES)) {
                if (!MineColoniesTerritory.allowsNativeEdit(level, pos, player, Action.ACCESS_TOGGLEABLES, event.getHand()))
                    event.setCanceled(true);
                return;
            }
        }
        if (!state.isAir() && !allows(level, pos, player, Action.RIGHTCLICK_BLOCK, event)) {
            event.setCanceled(true); return;
        }
        var be = level.getBlockEntity(pos);
        boolean container = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, state, be, null) != null;
        for (Direction face : Direction.values()) {
            if (container) break;
            container = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, state, be, face) != null;
        }
        if (container) {
            if (!allows(level, pos, player, Action.OPEN_CONTAINER, event)) event.setCanceled(true);
            return;
        }
        if (be != null) {
            if (!allows(level, pos, player, Action.RIGHTCLICK_ENTITY, event)) event.setCanceled(true);
            return;
        }
        var item = event.getItemStack().getItem();
        if (item instanceof PotionItem && !allows(level, pos, player, Action.THROW_POTION, event) ||
                item instanceof ItemScanTool && !allows(level, pos, player, Action.USE_SCAN_TOOL, event)) event.setCanceled(true);
    }

    private static boolean allows(ServerLevel level, net.minecraft.core.BlockPos pos, ServerPlayer player,
                                  Action action, PlayerInteractEvent event) {
        return MineColoniesTerritory.allowsNativeEdit(level, pos, player, action, event.getHand());
    }

    private static com.minecolonies.api.colony.IColony nativeColony(ServerLevel level, net.minecraft.core.BlockPos pos) {
        try {
            var manager = IColonyManager.getInstance();
            var claim = manager == null ? null : manager.getClaimData(level.dimension(), new net.minecraft.world.level.ChunkPos(pos));
            return MineColoniesTerritory.claimStatus(claim) == MineColoniesTerritory.Status.CLAIMED
                    ? manager.getColonyByDimension(claim.getOwningColony(), level.dimension()) : null;
        } catch (RuntimeException | LinkageError unavailable) { return null; }
    }

    /** Native entity interaction exceptions are evaluated before the rank check. */
    private static boolean freeEntityInteraction(ServerLevel level, net.minecraft.core.BlockPos pos, ServerPlayer player) {
        var colony = nativeColony(level, pos);
        if (colony == null || colony.getPermissions() == null) return false;
        try {
            return player.getType().is(ModTags.freeToInteractWith);
        } catch (RuntimeException | LinkageError unavailable) { return false; }
    }

    private static boolean entityInteractionAllowed(PlayerInteractEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof ServerPlayer player))
            return true;
        var pos = event.getPos();
        if (MineColoniesTerritory.placementScope(level, pos) == MineColoniesTerritory.PlacementScope.OUTSIDE) return true;
        return freeEntityInteraction(level, pos, player)
                ? MineColoniesTerritory.allowsNativeInteractionException(level, pos, player, Action.RIGHTCLICK_ENTITY, event.getHand())
                : allows(level, pos, player, Action.RIGHTCLICK_ENTITY, event);
    }

    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (!event.isCanceled() && !entityInteractionAllowed(event)) event.setCanceled(true);
    }

    public static void onEntityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        if (!event.isCanceled() && !entityInteractionAllowed(event)) event.setCanceled(true);
    }

    public static void onPickup(ItemEntityPickupEvent.Pre event) {
        if (!(event.getPlayer() instanceof ServerPlayer player) || event.canPickup() == TriState.FALSE ||
                player.equals(event.getItemEntity().getOwner())) return;
        var level = player.serverLevel();
        if (MineColoniesTerritory.placementScope(level, player.blockPosition()) != MineColoniesTerritory.PlacementScope.OUTSIDE &&
                !MineColoniesTerritory.allowsNativeEdit(level, player.blockPosition(), player, Action.PICKUP_ITEM))
            event.setCanPickup(TriState.FALSE);
    }

    public static void onToss(ItemTossEvent event) {
        if (event.isCanceled() || !(event.getPlayer() instanceof ServerPlayer player)) return;
        var level = player.serverLevel();
        if (MineColoniesTerritory.placementScope(level, player.blockPosition()) == MineColoniesTerritory.PlacementScope.OUTSIDE ||
                MineColoniesTerritory.allowsNativeEdit(level, player.blockPosition(), player, Action.TOSS_ITEM)) return;
        // NeoForge has already removed the stack from the inventory. Match the native
        // MineColonies cancellation path by returning it before cancelling the spawn.
        player.getInventory().placeItemBackInInventory(event.getEntity().getItem());
        event.setCanceled(true);
    }

    public static void onFluidPickup(VanillaGameEvent event) {
        if (event.isCanceled() || event.getVanillaEvent() != GameEvent.FLUID_PICKUP ||
                !(event.getContext().sourceEntity() instanceof ServerPlayer player) ||
                !(player.level() instanceof ServerLevel level)) return;
        var pos = net.minecraft.core.BlockPos.containing(event.getEventPosition());
        if (MineColoniesTerritory.placementScope(level, pos) != MineColoniesTerritory.PlacementScope.OUTSIDE &&
                !MineColoniesTerritory.allowsNativeEdit(level, pos, player, Action.FILL_BUCKET)) event.setCanceled(true);
    }

    private static Explosions explosionPolicy() {
        try {
            var config = (ServerConfiguration) MineColonies.getConfig().getServer();
            return config.turnOffExplosionsInColonies.get();
        } catch (RuntimeException | LinkageError unavailable) { return Explosions.DAMAGE_NOTHING; }
    }

    /** Preserve the native whole-explosion veto when its policy requires it. */
    public static void onExplosionStart(ExplosionEvent.Start event) {
        if (event.isCanceled() || !(event.getLevel() instanceof ServerLevel level)) return;
        var policy = explosionPolicy();
        if (policy != Explosions.DAMAGE_NOTHING) return;
        var pos = net.minecraft.core.BlockPos.containing(event.getExplosion().center());
        if (shouldCancelExplosionStart(event.isCanceled(), policy,
                MineColoniesTerritory.physicalMapPosition(level, pos), MineColoniesTerritory.hasIndexedClaim(level, pos)))
            event.setCanceled(true);
    }

    static boolean shouldCancelExplosionStart(boolean alreadyCanceled, Explosions policy,
                                              boolean physicalPosition, boolean claimed) {
        return !alreadyCanceled && policy == Explosions.DAMAGE_NOTHING && physicalPosition && claimed;
    }

    /** Restrict the remaining lists only; never restore blocks or entities removed by another mod. */
    public static void onDetonate(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.getServer() == null ||
                !level.getServer().isSameThread()) return;
        var protectedChunks = new java.util.HashMap<Long, Boolean>();
        java.util.function.Predicate<net.minecraft.core.BlockPos> inColony = pos ->
                MineColoniesTerritory.physicalMapPosition(level, pos) && protectedChunks.computeIfAbsent(
                        new net.minecraft.world.level.ChunkPos(pos).toLong(),
                        ignored -> MineColoniesTerritory.hasIndexedClaim(level, pos));
        var policy = explosionPolicy();
        if (policy == Explosions.DAMAGE_EVERYTHING) return;
        event.getAffectedBlocks().removeIf(inColony);
        if (policy == Explosions.DAMAGE_NOTHING || policy == Explosions.DAMAGE_PLAYERS)
            event.getAffectedEntities().removeIf(entity -> !(entity instanceof ServerPlayer) &&
                    (policy == Explosions.DAMAGE_NOTHING || entity instanceof Enemy && !(entity instanceof Llama)) &&
                    inColony.test(entity.blockPosition()));
    }

    /** Native attack checks concern the attacker's location and exempt hostile mobs. */
    public static void onCitizenAttack(AttackEntityEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player) ||
                event.getTarget() instanceof net.minecraft.world.entity.player.Player ||
                event.getTarget() instanceof Monster || event.getTarget() instanceof Enemy) return;
        var level = player.serverLevel();
        var pos = player.blockPosition();
        if (MineColoniesTerritory.placementScope(level, pos) == MineColoniesTerritory.PlacementScope.OUTSIDE) return;
        Action action = event.getTarget() instanceof com.minecolonies.core.entity.citizen.EntityCitizen
                ? Action.ATTACK_CITIZEN : Action.ATTACK_ENTITY;
        if (!MineColoniesTerritory.allowsNativeEdit(level, pos, player, action)) event.setCanceled(true);
    }

    /** Preserve MineColonies' SHOOT_ARROW action even when its optional colony event handler is disabled. */
    public static void onArrowLoose(ArrowLooseEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player)) return;
        var level = player.serverLevel();
        var scope = MineColoniesTerritory.placementScope(level, player.blockPosition());
        if (!allowsRemoteAction(scope, scope == MineColoniesTerritory.PlacementScope.CLAIMED &&
                MineColoniesTerritory.allowsNativeEdit(level, player.blockPosition(), player, Action.SHOOT_ARROW)))
            event.setCanceled(true);
    }

    static boolean allowsRemoteAction(MineColoniesTerritory.PlacementScope scope, boolean nativeAllowed) {
        return scope == MineColoniesTerritory.PlacementScope.OUTSIDE ||
                scope == MineColoniesTerritory.PlacementScope.CLAIMED && nativeAllowed;
    }

    /** Preserve the native protection for non-hostile players during a colony raid. */
    public static void onCitizenDamage(LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof ServerPlayer player) ||
                !(event.getSource().getEntity() instanceof com.minecolonies.core.entity.citizen.EntityCitizen citizen) ||
                citizen.level() != player.serverLevel()) return;
        try {
            var handler = citizen.getCitizenColonyHandler();
            var manager = IColonyManager.getInstance();
            var colony = handler == null || manager == null ? null :
                    manager.getColonyByDimension(handler.getColonyId(), player.serverLevel().dimension());
            if (colony == null || colony.getRaiderManager() == null || !colony.getRaiderManager().isRaided()) return;
            var permissions = colony.getPermissions();
            var rank = permissions == null ? null : permissions.getRank(player);
            if (rank == null || !rank.isHostile()) event.setNewDamage(0);
        } catch (RuntimeException | LinkageError unavailable) { /* the native handler remains active */ }
    }

    public static void onBreak(BlockEvent.BreakEvent event) {
        if (event.isCanceled() || !(event.getLevel() instanceof ServerLevel level) ||
                !(event.getPlayer() instanceof ServerPlayer player)) return;
        // Plot storage is not a physical colony position. Leave its native handling untouched.
        if (MineColoniesTerritory.placementScope(level, event.getPos()) == MineColoniesTerritory.PlacementScope.OUTSIDE) return;
        Action action = event.getState().getBlock() instanceof AbstractBlockHut ||
                event.getState().getBlock() instanceof BlockDecorationController ? Action.BREAK_HUTS : Action.BREAK_BLOCKS;
        if (!MineColoniesTerritory.allowsNativeEdit(level, event.getPos(), player, action)) event.setCanceled(true);
    }

    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.isCanceled() || !(event.getLevel() instanceof ServerLevel level) ||
                !(event.getEntity() instanceof ServerPlayer player)) return;
        if (event instanceof BlockEvent.EntityMultiPlaceEvent multi) {
            var snapshots = multi.getReplacedBlockSnapshots();
            boolean allowed = allowsPlacements(snapshots, snapshot -> snapshot.getLevel() != level
                            ? MineColoniesTerritory.PlacementScope.UNKNOWN
                            : MineColoniesTerritory.placementScope(level, snapshot.getPos()),
                    snapshot -> allowsPlace(level, snapshot.getPos(), player, snapshot.getCurrentState()));
            if (!allowed) event.setCanceled(true);
        } else if (!allowsPlace(level, event.getPos(), player, event.getPlacedBlock())) {
            event.setCanceled(true);
        }
    }

    /** The expensive authorization budget applies only to positions inside colonies. */
    static <T> boolean allowsPlacements(Iterable<T> positions,
            java.util.function.Function<T, MineColoniesTerritory.PlacementScope> scope,
            java.util.function.Predicate<T> authorize) {
        int protectedPositions = 0;
        for (T position : positions) {
            var result = scope.apply(position);
            if (result == MineColoniesTerritory.PlacementScope.OUTSIDE) continue;
            if (result != MineColoniesTerritory.PlacementScope.CLAIMED ||
                    ++protectedPositions > MAX_PLACEMENT_SNAPSHOTS || !authorize.test(position)) return false;
        }
        return true;
    }

    private static boolean allowsPlace(ServerLevel level, net.minecraft.core.BlockPos pos, ServerPlayer player, BlockState state) {
        var scope = MineColoniesTerritory.placementScope(level, pos);
        if (scope == MineColoniesTerritory.PlacementScope.OUTSIDE) return true;
        if (scope != MineColoniesTerritory.PlacementScope.CLAIMED) return false;
        Action action = state.getBlock() instanceof AbstractBlockHut ? Action.PLACE_HUTS : Action.PLACE_BLOCKS;
        return MineColoniesTerritory.allowsNativeEdit(level, pos, player, action);
    }
}
